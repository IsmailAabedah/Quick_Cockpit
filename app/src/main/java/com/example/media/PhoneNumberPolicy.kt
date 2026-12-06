package com.example.media

/**
 * Strict, side-effect-free validation for phone numbers and serial command text.
 * The serial writer accepts only this allowlist and validated AT#CW numbers.
 */
object PhoneNumberPolicy {
    private val dialCommandPattern = Regex("^AT#CW\\+?[0-9]{3,20}$")
    private val bluetoothAddressPattern = Regex("(?i)^[0-9a-f]{2}(:[0-9a-f]{2}){5}$")

    fun normalize(input: String): String? {
        val output = StringBuilder(input.length)
        for (character in input.trim()) {
            when {
                character in '0'..'9' -> output.append(character)
                character.code in 0x0660..0x0669 ->
                    output.append(('0'.code + character.code - 0x0660).toChar())
                character.code in 0x06F0..0x06F9 ->
                    output.append(('0'.code + character.code - 0x06F0).toChar())
                character == '+' && output.isEmpty() -> output.append(character)
                character.isWhitespace() || character in "-()." ||
                    character.code in 0x2010..0x2014 -> Unit
                else -> return null
            }
        }
        val normalized = output.toString()
        val digits = normalized.removePrefix("+")
        if (digits.length !in 3..20 || digits.any { it !in '0'..'9' }) return null
        return normalized.takeIf { dialCommandPattern.matches("AT#CW$it") }
    }

    /**
     * Applies the selected international-prefix mode only at dial time.
     * The default is to send '+' unchanged. Conversion is rejected if it exceeds 20 digits.
     */
    fun prepareForDial(input: String, replaceLeadingPlusWith00: Boolean): String? {
        val normalized = normalize(input) ?: return null
        if (!replaceLeadingPlusWith00 || !normalized.startsWith("+")) return normalized
        val converted = "00" + normalized.drop(1)
        if (converted.length !in 3..20 || converted.any { it !in '0'..'9' }) return null
        return converted
    }

    fun extractBluetoothAddress(remotePhoneInfo: String?): String? {
        val info = remotePhoneInfo ?: return null
        // The factory setting is "<Bluetooth address>_<device info>".
        // A bare MAC must not be treated as a current phone identity.
        if ('_' !in info) return null
        val raw = info.substringBefore('_').trim().uppercase(java.util.Locale.US)
        return raw.takeIf { bluetoothAddressPattern.matches(it) }
    }

    fun isAllZeroNumber(number: String?): Boolean {
        if (number.isNullOrBlank()) return false
        val digits = buildString {
            number.forEach { character ->
                when {
                    character in '0'..'9' -> append(character)
                    character.code in 0x0660..0x0669 ->
                        append(('0'.code + character.code - 0x0660).toChar())
                    character.code in 0x06F0..0x06F9 ->
                        append(('0'.code + character.code - 0x06F0).toChar())
                }
            }
        }
        return digits.isNotEmpty() && digits.all { it == '0' }
    }

    fun isAllowedWireCommand(command: String): Boolean {
        val fixed = setOf(
            "AT#MA", "AT#MS", "AT#MJ", "AT#MC", "AT#MD", "AT#ME", "AT#VA", "AT#VB",
            "AT#CE", "AT#CF", "AT#CG", "AT#CI", "AT#CJ", "AT#CM0", "AT#CM1",
            "AT#CN", "AT#CP", "AT#CH", "AT#CA", "AT#CB", "AT#SD", "AT#ST"
        )
        return command in fixed || dialCommandPattern.matches(command)
    }
}
