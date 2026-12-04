package com.example.engine

object PhoneNormalizer {

    /**
     * Strips formatting characters while preserving an optional leading '+'.
     */
    fun normalizeRaw(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val hasPlus = trimmed.startsWith("+")
        val digits = buildString(trimmed.length) {
            for (ch in trimmed) {
                if (ch.isDigit()) append(ch)
            }
        }
        if (digits.length < 3) return ""
        return if (hasPlus) "+$digits" else digits
    }

    /**
     * Produces a canonical grouping key for duplicate matching.
     * - Short codes (< 7 digits): exact digit match.
     * - Medium numbers (7..9 digits): trimmed leading zeros.
     * - Standard numbers (>= 10 digits): trailing 10 digits so local formats (09876543210, 9876543210)
     *   and international formats (+919876543210) match reliably.
     */
    fun canonicalMatchKey(raw: String): String {
        val normalized = normalizeRaw(raw)
        if (normalized.isEmpty()) return ""
        val digits = normalized.removePrefix("+")
        return when {
            digits.length < 7 -> "short:$digits"
            digits.length in 7..9 -> "p:${digits.trimStart('0').ifEmpty { digits }}"
            else -> "p10:${digits.takeLast(10)}"
        }
    }

    /**
     * Extracts explicit international country prefix when '+' is present and length > 10,
     * used as a safety check so +1-234-567-8901 and +44-234-567-8901 are never falsely merged.
     */
    fun explicitCountryPrefixOrNull(normalized: String): String? {
        if (!normalized.startsWith("+")) return null
        val digits = normalized.removePrefix("+")
        if (digits.length <= 10) return null
        return digits.dropLast(10)
    }

    fun areNumbersCompatible(normalizedA: String, normalizedB: String): Boolean {
        val keyA = canonicalMatchKey(normalizedA)
        val keyB = canonicalMatchKey(normalizedB)
        if (keyA.isEmpty() || keyA != keyB) return false
        val prefixA = explicitCountryPrefixOrNull(normalizedA)
        val prefixB = explicitCountryPrefixOrNull(normalizedB)
        if (prefixA != null && prefixB != null && prefixA != prefixB) {
            return false
        }
        return true
    }

    fun normalizeEmail(raw: String): String = raw.trim().lowercase()

    fun normalizeName(raw: String): String =
        raw.trim().lowercase().replace(Regex("\\s+"), " ")
}
