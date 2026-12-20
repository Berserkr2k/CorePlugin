package com.github.berserkr2k.coreplugin.infrastructure.economy

import com.github.berserkr2k.coreplugin.api.core.config.ConfigService
import com.github.berserkr2k.coreplugin.api.core.filesystem.FeatureFolderProvider
import org.bukkit.plugin.Plugin
import java.io.File
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

internal class EconomyCurrencyStore(
    private val plugin: Plugin,
    private val configService: ConfigService,
    private val folderProvider: FeatureFolderProvider
) {

    fun loadCurrencies(strict: Boolean): Map<String, CurrencyConfig> {
        val currenciesFolder = folderProvider.getFeatureDataFolder("economy").toFile()
        seedDefaults(currenciesFolder)

        val result = LinkedHashMap<String, CurrencyConfig>()
        val configFiles = currenciesFolder.listFiles { _, name -> name.endsWith(".conf") } ?: emptyArray()
        for (file in configFiles) {
            if (strict) {
                val loadedConfig = configService.loadConfig(file, CurrencyConfig::class.java, CurrencyConfig())
                result[loadedConfig.id] = loadedConfig
            } else {
                try {
                    val loadedConfig = configService.loadConfig(file, CurrencyConfig::class.java, CurrencyConfig())
                    result[loadedConfig.id] = loadedConfig
                } catch (e: Exception) {
                    plugin.logger.severe("Error al cargar la divisa desde ${file.name}: ${e.message}")
                }
            }
        }
        return result
    }

    private fun seedDefaults(currenciesFolder: File) {
        seedIfMissing(
            File(currenciesFolder, "credits.conf"),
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
        seedIfMissing(
            File(currenciesFolder, "points.conf"),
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

    private fun seedIfMissing(file: File, defaultConfig: CurrencyConfig) {
        if (!file.exists()) {
            configService.saveConfig(file, CurrencyConfig::class.java, defaultConfig)
        }
    }

    fun parseShorthand(input: String): BigDecimal? {
        val trimmed = input.trim()
        val match = SHORTHAND_REGEX.matchEntire(trimmed) ?: return null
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
        } catch (_: Exception) {
            null
        }
    }

    fun formatBalance(currency: CurrencyConfig?, amount: BigDecimal): String {
        if (currency == null) return amount.toPlainString()
        val scale = if (currency.isDecimal) currency.maxDecimal?.length ?: 2 else 0
        val rounded = amount.setScale(scale, RoundingMode.HALF_UP)
        val pattern = if (scale > 0) "#,##0." + "0".repeat(scale) else "#,##0"
        val formatter = DecimalFormat(pattern, DecimalFormatSymbols(Locale.US))
        val amountStr = formatter.format(rounded)

        return currency.format
            .replace("%symbol%", currency.symbol ?: "")
            .replace("%amount%", amountStr)
    }

    companion object {
        private val SHORTHAND_REGEX = Regex("^(\\d+(?:\\.\\d+)?)([kmKM]?)$")
    }
}
