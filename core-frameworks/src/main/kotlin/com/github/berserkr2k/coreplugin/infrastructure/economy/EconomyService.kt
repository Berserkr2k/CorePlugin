package com.github.berserkr2k.coreplugin.infrastructure.economy

import com.github.berserkr2k.coreplugin.api.core.config.ConfigService
import com.github.berserkr2k.coreplugin.api.core.user.ProfileRegistry
import com.github.berserkr2k.coreplugin.api.core.user.UserProfile
import com.github.berserkr2k.coreplugin.infrastructure.economy.EconomyProfileData
import org.bukkit.plugin.Plugin
import java.io.File
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap

class EconomyService(
    private val plugin: Plugin,
    private val configService: ConfigService,
    private val economyRepository: EconomyRepository,
    private val profileRegistry: ProfileRegistry,
    private val folderProvider: com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider
) : com.github.berserkr2k.coreplugin.api.framework.economy.EconomyService, com.github.berserkr2k.coreplugin.api.core.lifecycle.Reloadable {
    override val currencies = ConcurrentHashMap<String, CurrencyConfig>()
    val initFuture = CompletableFuture<Void>()

    init {
        try {
            setupCurrencies()
            initFuture.complete(null)
        } catch (ex: Exception) {
            initFuture.completeExceptionally(ex)
            throw ex
        }
    }

    private val tempCurrencies = ConcurrentHashMap<String, CurrencyConfig>()

    override suspend fun prepare(): Result<Unit> {
        return kotlin.runCatching {
            tempCurrencies.clear()
            val currenciesFolder = folderProvider.getFeatureDataFolder("economy").toFile()
            
            val creditsFile = File(currenciesFolder, "credits.conf")
            if (!creditsFile.exists()) {
                configService.saveConfig(
                    creditsFile,
                    CurrencyConfig::class.java,
                    CurrencyConfig(
                        id = "credits",
                        displayName = "Créditos",
                        symbol = "$",
                        format = "%symbol%%amount%",
                        isDecimal = true,
                        maxDecimal = "##",
                        initialBalance = "100.0",
                        maxBalance = "10000000.0",
                        dbColumn = "balance_credits",
                        commands = listOf("money", "coins")
                    )
                )
            }
            val pointsFile = File(currenciesFolder, "points.conf")
            if (!pointsFile.exists()) {
                configService.saveConfig(
                    pointsFile,
                    CurrencyConfig::class.java,
                    CurrencyConfig(
                        id = "points",
                        displayName = "Puntos",
                        symbol = "🔶",
                        format = "%symbol%%amount%",
                        isDecimal = false,
                        maxDecimal = null,
                        initialBalance = "0",
                        maxBalance = "5000000",
                        dbColumn = "balance_points",
                        commands = listOf("points")
                    )
                )
            }

            val configFiles = currenciesFolder.listFiles { _, name -> name.endsWith(".conf") } ?: emptyArray()
            for (file in configFiles) {
                val loadedConfig = configService.loadConfig(file, CurrencyConfig::class.java, CurrencyConfig())
                tempCurrencies[loadedConfig.id] = loadedConfig
            }
        }
    }

    override suspend fun commit() {
        currencies.clear()
        currencies.putAll(tempCurrencies)
        tempCurrencies.clear()
        plugin.logger.info("¡Módulo de Economía Multi-Divisa recargado con ${currencies.size} monedas!")
    }

    private fun setupCurrencies() {
        val currenciesFolder = folderProvider.getFeatureDataFolder("economy").toFile()
        
        val creditsFile = File(currenciesFolder, "credits.conf")
        if (!creditsFile.exists()) {
            configService.saveConfig(
                creditsFile,
                CurrencyConfig::class.java,
                CurrencyConfig(
                    id = "credits",
                    displayName = "Créditos",
                    symbol = "$",
                    format = "%symbol%%amount%",
                    isDecimal = true,
                    maxDecimal = "##",
                    initialBalance = "100.0",
                    maxBalance = "10000000.0",
                    dbColumn = "balance_credits",
                    commands = listOf("money", "coins")
                )
            )
        }
        val pointsFile = File(currenciesFolder, "points.conf")
        if (!pointsFile.exists()) {
            configService.saveConfig(
                pointsFile,
                CurrencyConfig::class.java,
                CurrencyConfig(
                    id = "points",
                    displayName = "Puntos",
                    symbol = "🔶",
                    format = "%symbol%%amount%",
                    isDecimal = false,
                    maxDecimal = null,
                    initialBalance = "0",
                    maxBalance = "5000000",
                    dbColumn = "balance_points",
                    commands = listOf("points")
                )
            )
        }

        currencies.clear()
        val configFiles = currenciesFolder.listFiles { _, name -> name.endsWith(".conf") } ?: emptyArray()
        for (file in configFiles) {
            try {
                val loadedConfig = configService.loadConfig(file, CurrencyConfig::class.java, CurrencyConfig())
                currencies[loadedConfig.id] = loadedConfig
            } catch (e: Exception) {
                plugin.logger.severe("Error al cargar la divisa desde ${file.name}: ${e.message}")
            }
        }
        plugin.logger.info("¡Módulo de Economía Multi-Divisa inicializado con ${currencies.size} monedas!")
    }

    /**
     * Verifica si el balance de un jugador está cargado en el caché (jugador online).
     */
    fun isCached(uuid: UUID): Boolean {
        return profileRegistry.getProfile(uuid) != null
    }

    /**
     * Obtiene el balance de una divisa específica para un jugador.
     * Consulta el caché del UserProfile para jugadores online y la base de datos para offline.
     */
    override fun getBalance(uuid: UUID, currencyId: String): BigDecimal {
        val currency = currencies[currencyId] ?: throw IllegalArgumentException("Divisa no registrada: $currencyId")

        // 1. Consultar caché en EconomyProfileData (jugador online)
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

        // 2. Jugador Offline -> Consultar Base de Datos directamente (Síncrono)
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
            // JUGADOR ONLINE -> Operación en caché instantánea (0ms Spigot Tick)
            val current = getBalance(uuid, currencyId)
            val finalBal = current.add(amount)
            val maxBal = BigDecimal(currency.maxBalance)

            if (finalBal < BigDecimal.ZERO || finalBal > maxBal) {
                return CompletableFuture.completedFuture(false)
            }

            val ecoData = profile.getOrDefault(EconomyProfileData.TYPE) { EconomyProfileData() }
            ecoData.setBalance(currencyId, finalBal)
            profile.markDirty()

            // Registrar transacción en la BD de forma asíncrona para auditoría
            economyRepository.insertTransactionLog(
                null,
                uuid,
                currencyId,
                amount.abs(),
                type,
                current,
                finalBal
            )
            return CompletableFuture.completedFuture(true)
        } else {
            // JUGADOR OFFLINE -> Transacción SQL relacional directa
            val current = economyRepository.findBalance(uuid, currencyId).join()
                ?: BigDecimal(currency.initialBalance)
            val finalBal = current.add(amount)
            val maxBal = BigDecimal(currency.maxBalance)

            if (finalBal < BigDecimal.ZERO || finalBal > maxBal) {
                return CompletableFuture.completedFuture(false)
            }

            return economyRepository.upsertBalance(
                uuid, currencyId, current, finalBal, amount.abs(), type
            ).exceptionally { e ->
                plugin.logger.severe("Fallo en modifyBalance offline para $uuid ($currencyId): ${e.message}")
                false
            }
        }
    }

    fun withdrawCacheBehind(uuid: UUID, currencyId: String, amount: BigDecimal, type: String): CompletableFuture<Boolean> {
        return modifyBalance(uuid, currencyId, amount.negate(), type)
    }

    fun depositCacheBehind(uuid: UUID, currencyId: String, amount: BigDecimal, type: String): CompletableFuture<Boolean> {
        return modifyBalance(uuid, currencyId, amount, type)
    }

    override fun deposit(uuid: UUID, amount: BigDecimal, currencyId: String): CompletableFuture<Boolean> {
        return depositCacheBehind(uuid, currencyId, amount, "API_DEPOSIT")
    }

    override fun withdraw(uuid: UUID, amount: BigDecimal, currencyId: String): CompletableFuture<Boolean> {
        return withdrawCacheBehind(uuid, currencyId, amount, "API_WITHDRAW")
    }

    override fun hasAccount(uuid: UUID): Boolean {
        return true
    }

    /**
     * Transfiere balance de un emisor a un receptor de manera transaccional y libre de deadlocks.
     */
    fun transferP2P(sender: UUID, receiver: UUID, currencyId: String, amount: BigDecimal): CompletableFuture<Boolean> {
        val currency = currencies[currencyId] ?: return CompletableFuture.completedFuture(false)
        if (amount <= BigDecimal.ZERO) return CompletableFuture.completedFuture(false)

        val senderProfile = profileRegistry.getProfile(sender)
        val receiverProfile = profileRegistry.getProfile(receiver)

        if (senderProfile != null && receiverProfile != null) {
            // Ambos online -> Operar en memoria atómicamente
            synchronized(this) {
                val sBal = getBalance(sender, currencyId)
                if (sBal < amount) return java.util.concurrent.CompletableFuture.completedFuture(false)

                val rBal = getBalance(receiver, currencyId)
                val newRBal = rBal.add(amount)
                if (newRBal > BigDecimal(currency.maxBalance)) return java.util.concurrent.CompletableFuture.completedFuture(false)

                val newSBal = sBal.subtract(amount)
                senderProfile.getOrDefault(EconomyProfileData.TYPE) { EconomyProfileData() }.setBalance(currencyId, newSBal)
                receiverProfile.getOrDefault(EconomyProfileData.TYPE) { EconomyProfileData() }.setBalance(currencyId, newRBal)
                senderProfile.markDirty()
                receiverProfile.markDirty()

                // Guardar registro de transacción asíncrono para logs
                economyRepository.insertTransactionLog(
                    sender, receiver, currencyId, amount, "P2P", sBal, newSBal
                )
                return CompletableFuture.completedFuture(true)
            }
        } else {
            // Al menos uno offline -> Bloqueo y transacción SQL relacional
            // Read current balances from DB, override with in-memory values when available,
            // then execute the atomic upsert + audit log via the repository.
            val initialBalance = BigDecimal(currency.initialBalance)

            val senderBalFuture = economyRepository.findBalance(sender, currencyId)
                .thenApply { stored -> senderProfile?.get(EconomyProfileData.TYPE)?.getBalance(currencyId) ?: stored ?: initialBalance }
            val receiverBalFuture = economyRepository.findBalance(receiver, currencyId)
                .thenApply { stored -> receiverProfile?.get(EconomyProfileData.TYPE)?.getBalance(currencyId) ?: stored ?: initialBalance }

            return senderBalFuture.thenCombine(receiverBalFuture) { senderBal, receiverBal ->
                if (senderBal < amount) throw IllegalStateException("Fondos insuficientes.")
                val newSBal = senderBal.subtract(amount)
                val newRBal = receiverBal.add(amount)
                if (newRBal > BigDecimal(currency.maxBalance)) throw IllegalStateException("El receptor superaría el saldo máximo.")
                Triple(senderBal, newSBal, newRBal)
            }.thenCompose { (senderBal, newSBal, newRBal) ->
                // Update in-memory caches immediately for online participants
                senderProfile?.getOrDefault(EconomyProfileData.TYPE) { EconomyProfileData() }?.setBalance(currencyId, newSBal)
                senderProfile?.markDirty()
                receiverProfile?.getOrDefault(EconomyProfileData.TYPE) { EconomyProfileData() }?.setBalance(currencyId, newRBal)
                receiverProfile?.markDirty()
                economyRepository.transferP2P(
                    senderUuid     = sender,
                    receiverUuid   = receiver,
                    currencyId     = currencyId,
                    amount         = amount,
                    newSenderBal   = newSBal,
                    newReceiverBal = newRBal,
                    senderInitial  = senderBal
                )
            }.exceptionally { e ->
                plugin.logger.severe("Fallo en transferencia P2P entre $sender y $receiver: ${e.message}")
                false
            }
        }
    }


    /**
     * Purga registros de usuarios que no se han conectado en los últimos X días.
     * Por cascada, elimina automáticamente sus economías, cooldowns, estelas, etc.
     */
    fun purgeInactiveRecords(daysThreshold: Int): CompletableFuture<Int> {
        val thresholdMillis = System.currentTimeMillis() - (daysThreshold.toLong() * 24 * 60 * 60 * 1000)
        return economyRepository.purgeInactiveRecords(thresholdMillis)
    }

    /**
     * Parser utilitario estricto para traducir abreviaturas como "1.5k" a 1500 directamente en BigDecimal.
     */
    fun parseShorthand(input: String): BigDecimal? {
        val trimmed = input.trim()
        val regex = Regex("^(\\d+(?:\\.\\d+)?)([kmKM]?)$")
        val match = regex.matchEntire(trimmed) ?: return null
        val numberPart = match.groupValues[1]
        val multiplierPart = match.groupValues[2].uppercase()

        return try {
            val value = BigDecimal(numberPart)
            val multiplier = when (multiplierPart) {
                "K" -> BigDecimal("1000")
                "M" -> BigDecimal("1000000")
                else -> BigDecimal.ONE
            }
            value.multiply(multiplier)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Formatea un balance numérico BigDecimal según el HOCON de la divisa especificada.
     */
    override fun formatBalance(currencyId: String, amount: BigDecimal): String {
        val currency = currencies[currencyId] ?: return amount.toPlainString()
        val scale = if (currency.isDecimal) {
            currency.maxDecimal?.length ?: 2
        } else {
            0
        }
        val rounded = amount.setScale(scale, RoundingMode.HALF_UP)
        val pattern = if (scale > 0) "#,##0." + "0".repeat(scale) else "#,##0"
        val formatter = DecimalFormat(pattern, DecimalFormatSymbols(Locale.US))
        val amountStr = formatter.format(rounded)
        
        return currency.format
            .replace("%symbol%", currency.symbol ?: "")
            .replace("%amount%", amountStr)
    }
}
