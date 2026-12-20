package com.github.berserkr2k.coreplugin.api.text

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import net.kyori.adventure.text.format.TextDecoration
import java.util.regex.Pattern

/**
 * Public API Utility for parsing and translating Minecraft color and format codes.
 *
 * Supports:
 * - MiniMessage tags (<red>, <bold>, <gradient:...>)
 * - Legacy section and ampersand codes (&c, &l, §a)
 * - Hex color codes (&#FF5733, &x&f&f&5&7&3&3)
 * - Automatic italic suppression for ItemMeta (unless explicitly specified)
 */
object ColorUtility {
    private val miniMessage = MiniMessage.miniMessage()
    private val legacySectionSerializer = LegacyComponentSerializer.legacySection()
    private val HEX_PATTERN = Pattern.compile("&#([A-Fa-f0-9]{6})")

    /**
     * Parses text supporting both MiniMessage tags and legacy format codes (&c, &#FF0000).
     */
    @JvmStatic
    fun parse(text: String?): Component {
        if (text.isNullOrEmpty()) return Component.empty()

        var processed = text.replace(Regex("(?i)<purple>"), "<dark_purple>")
        processed = processed.replace(Regex("(?i)</purple>"), "</dark_purple>")

        val processedHex = translateHexColorCodes(processed)
        val mmComp = miniMessage.deserialize(processedHex)
        val legacyStr = legacySectionSerializer.serialize(mmComp)
        val translated = legacyStr.replace('&', '§')
        val result = legacySectionSerializer.deserialize(translated)

        return if (result.decoration(TextDecoration.ITALIC) == TextDecoration.State.NOT_SET) {
            result.decoration(TextDecoration.ITALIC, TextDecoration.State.FALSE)
        } else {
            result
        }
    }

    /**
     * Parses a list of strings into Adventure Components.
     */
    @JvmStatic
    fun parse(lines: List<String>): List<Component> {
        return lines.map { parse(it) }
    }

    private fun translateHexColorCodes(text: String): String {
        val matcher = HEX_PATTERN.matcher(text)
        val sb = StringBuffer()
        while (matcher.find()) {
            val hex = matcher.group(1)
            val replacement = StringBuilder("&x")
            for (char in hex) {
                replacement.append("&").append(char)
            }
            matcher.appendReplacement(sb, replacement.toString())
        }
        matcher.appendTail(sb)
        return sb.toString()
    }
}

/** Kotlin extension function for quick parsing */
fun String?.toComponent(): Component = ColorUtility.parse(this)

/** Kotlin extension function for parsing lists of strings */
fun List<String>.toComponents(): List<Component> = ColorUtility.parse(this)
