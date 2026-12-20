package com.github.berserkr2k.coreplugin.infrastructure.economy

import com.github.berserkr2k.coreplugin.api.core.config.ConfigService
import com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider
import com.github.berserkr2k.coreplugin.api.core.lifecycle.Reloadable
import com.github.berserkr2k.coreplugin.api.core.user.ProfileRegistry
import com.github.berserkr2k.coreplugin.api.core.user.UserProfile
import com.github.berserkr2k.coreplugin.api.framework.economy.EconomyService as APIEconomyService
import org.bukkit.plugin.Plugin
import java.math.BigDecimal
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap

class EconomyService(
    private val plugin: Plugin,
    private val configService: ConfigService,
    private val economyRepository: EconomyRepository,
    private val profileRegistry: ProfileRegistry,
    private val folderProvider: FeatureFolderProvider
) : APIEconomyService, Reloadable {
    override val currencies = ConcurrentHashMap<String, CurrencyConfig>()
    val initFuture = CompletableFuture<Void>()

    private val currencyStore = EconomyCurrencyStore(plugin, configService, folderProvider)
    private val tempCurrencies = ConcurrentHashMap<String, CurrencyConfig>()

    init {
        try {
            currencies.clear()
            currencies.putAll(currencyStore.loadCurrencies(strict = false))
            plugin.logger.info("¡Módulo de Economía Multi-Divisa inicializado con ${currencies.size} monedas!")
            initFuture.complete(null)
        } catch (ex: Exception) {
            initFuture.completeExceptionally(ex)
            throw ex
        }
    }

    override suspend fun prepare(): Result<Unit> = runCatching {
        tempCurrencies.clear()
        tempCurrencies.putAll(currencyStore.loadCurrencies(strict = true))
    }

    override suspend fun commit() {
        currencies.clear()
        currencies.putAll(tempCurrencies)
        tempCurrencies.clear()
        plugin.logger.info("¡Módulo de Economía Multi-Divisa recargado con ${currencies.size} monedas!")
    }

    /**
     * Verifica si el balance de un jugador está cargado en el caché (jugador online).
     */
    fun isCached(uuid: UUID): Boolean = profileRegistry.getProfile(uuid) != null

    /**
     * Obtiene el balance de una divisa específica para un jugador.
     * Consulta el caché del UserProfile para jugadores online y la base de datos para offline.
     */
    override fun getBalance(uuid: UUID, currencyId: String): BigDecimal {
        val currency = currencies[currencyId] ?: throw IllegalArgumentException("Divisa no registrada: $currencyId")

        val profile = profileRegistry.getProfile(uuid)
        if (profile != null) {
            val ecoData = profile.getOrDefault(EconomyProfileData.TYPE) { EconomyProfileData() }
            val cached = ecoData.getBalance(currencyId)
            if (cached == BigDecimal.ZERO && !ecoData.balances.containsKey(currencyId.lowercase())) {
                val initial = BigDecimal(currency.initialBalance)
                ecoData.setBalance(currencyId, initial)
                profile.markDirty()
                return initial
            }
            return cached
        }

        return economyRepository.findBalance(uuid, currencyId).join()
            ?: BigDecimal(currency.initialBalance)
    }

    /**
     * Modifica el balance de una divisa de forma asíncrona.
     * Si el jugador está online, actualiza la caché (0ms). Si está offline, ejecuta la query relacional.
     */
    fun modifyBalance(uuid: UUID, currencyId: String, amount: BigDecimal, type: String): CompletableFuture<Boolean> {
        val currency = currencies[currencyId] ?: return CompletableFuture.completedFuture(false)
        val profile = profileRegistry.getProfile(uuid)

        if (profile != null) {
            val current = getBalance(uuid, currencyId)
            val finalBal = current.add(amount)
            if (isOutOfRange(finalBal, currency)) return CompletableFuture.completedFuture(false)

            val ecoData = profile.getOrDefault(EconomyProfileData.TYPE) { EconomyProfileData() }
            ecoData.setBalance(currencyId, finalBal)
            profile.markDirty()

            economyRepository.insertTransactionLog(null, uuid, currencyId, amount.abs(), type, current, finalBal)
            return CompletableFuture.completedFuture(true)
        }

        val current = economyRepository.findBalance(uuid, currencyId).join()
            ?: BigDecimal(currency.initialBalance)
        val finalBal = current.add(amount)
        if (isOutOfRange(finalBal, currency)) return CompletableFuture.completedFuture(false)

        return economyRepository.upsertBalance(uuid, currencyId, current, finalBal, amount.abs(), type)
            .exceptionally { e ->
                plugin.logger.severe("Fallo en modifyBalance offline para $uuid ($currencyId): ${e.message}")
                false
            }
    }

    fun withdrawCacheBehind(uuid: UUID, currencyId: String, amount: BigDecimal, type: String): CompletableFuture<Boolean> =
        modifyBalance(uuid, currencyId, amount.negate(), type)

    fun depositCacheBehind(uuid: UUID, currencyId: String, amount: BigDecimal, type: String): CompletableFuture<Boolean> =
        modifyBalance(uuid, currencyId, amount, type)

    override fun deposit(uuid: UUID, amount: BigDecimal, currencyId: String): CompletableFuture<Boolean> =
        depositCacheBehind(uuid, currencyId, amount, "API_DEPOSIT")

    override fun withdraw(uuid: UUID, amount: BigDecimal, currencyId: String): CompletableFuture<Boolean> =
        withdrawCacheBehind(uuid, currencyId, amount, "API_WITHDRAW")

    override fun hasAccount(uuid: UUID): Boolean = true

    /**
     * Transfiere balance de un emisor a un receptor de manera transaccional y libre de deadlocks.
     */
    fun transferP2P(sender: UUID, receiver: UUID, currencyId: String, amount: BigDecimal): CompletableFuture<Boolean> {
        val currency = currencies[currencyId] ?: return CompletableFuture.completedFuture(false)
        if (amount <= BigDecimal.ZERO) return CompletableFuture.completedFuture(false)

        val senderProfile = profileRegistry.getProfile(sender)
        val receiverProfile = profileRegistry.getProfile(receiver)

        if (senderProfile != null && receiverProfile != null) {
            return transferOnlineP2P(sender, receiver, senderProfile, receiverProfile, currency, amount)
        }
        return transferOfflineP2P(sender, receiver, senderProfile, receiverProfile, currency, amount)
    }

    private fun transferOnlineP2P(
        sender: UUID,
        receiver: UUID,
        senderProfile: UserProfile,
        receiverProfile: UserProfile,
        currency: CurrencyConfig,
        amount: BigDecimal
    ): CompletableFuture<Boolean> = synchronized(this) {
        val sBal = getBalance(sender, currency.id)
        if (sBal < amount) return@synchronized CompletableFuture.completedFuture(false)

        val rBal = getBalance(receiver, currency.id)
        val newRBal = rBal.add(amount)
        if (newRBal > BigDecimal(currency.maxBalance)) return@synchronized CompletableFuture.completedFuture(false)

        val newSBal = sBal.subtract(amount)
        senderProfile.getOrDefault(EconomyProfileData.TYPE) { EconomyProfileData() }.setBalance(currency.id, newSBal)
        receiverProfile.getOrDefault(EconomyProfileData.TYPE) { EconomyProfileData() }.setBalance(currency.id, newRBal)
        senderProfile.markDirty()
        receiverProfile.markDirty()

        economyRepository.insertTransactionLog(sender, receiver, currency.id, amount, "P2P", sBal, newSBal)
        CompletableFuture.completedFuture(true)
    }

    private fun transferOfflineP2P(
        sender: UUID,
        receiver: UUID,
        senderProfile: UserProfile?,
        receiverProfile: UserProfile?,
        currency: CurrencyConfig,
        amount: BigDecimal
    ): CompletableFuture<Boolean> {
        val initialBalance = BigDecimal(currency.initialBalance)
        val senderBalFuture = economyRepository.findBalance(sender, currency.id)
            .thenApply { stored -> senderProfile?.get(EconomyProfileData.TYPE)?.getBalance(currency.id) ?: stored ?: initialBalance }
        val receiverBalFuture = economyRepository.findBalance(receiver, currency.id)
            .thenApply { stored -> receiverProfile?.get(EconomyProfileData.TYPE)?.getBalance(currency.id) ?: stored ?: initialBalance }

        return senderBalFuture.thenCombine(receiverBalFuture) { senderBal, receiverBal ->
            if (senderBal < amount) throw IllegalStateException("Fondos insuficientes.")
            val newSBal = senderBal.subtract(amount)
            val newRBal = receiverBal.add(amount)
            if (newRBal > BigDecimal(currency.maxBalance)) throw IllegalStateException("El receptor superaría el saldo máximo.")
            Triple(senderBal, newSBal, newRBal)
        }.thenCompose { (senderBal, newSBal, newRBal) ->
            senderProfile?.getOrDefault(EconomyProfileData.TYPE) { EconomyProfileData() }?.setBalance(currency.id, newSBal)
            senderProfile?.markDirty()
            receiverProfile?.getOrDefault(EconomyProfileData.TYPE) { EconomyProfileData() }?.setBalance(currency.id, newRBal)
            receiverProfile?.markDirty()
            economyRepository.transferP2P(sender, receiver, currency.id, amount, newSBal, newRBal, senderBal)
        }.exceptionally { e ->
            plugin.logger.severe("Fallo en transferencia P2P entre $sender y $receiver: ${e.message}")
            false
        }
    }

    private fun isOutOfRange(balance: BigDecimal, currency: CurrencyConfig): Boolean =
        balance < BigDecimal.ZERO || balance > BigDecimal(currency.maxBalance)

    /**
     * Purga registros de usuarios que no se han conectado en los últimos X días.
     */
    fun purgeInactiveRecords(daysThreshold: Int): CompletableFuture<Int> {
        val thresholdMillis = System.currentTimeMillis() - (daysThreshold.toLong() * 24 * 60 * 60 * 1000)
        return economyRepository.purgeInactiveRecords(thresholdMillis)
    }

    /**
     * Parser utilitario estricto para traducir abreviaturas como "1.5k" a 1500 directamente en BigDecimal.
     */
    fun parseShorthand(input: String): BigDecimal? = currencyStore.parseShorthand(input)

    /**
     * Formatea un balance numérico BigDecimal según el HOCON de la divisa especificada.
     */
    override fun formatBalance(currencyId: String, amount: BigDecimal): String =
        currencyStore.formatBalance(currencies[currencyId], amount)
}
