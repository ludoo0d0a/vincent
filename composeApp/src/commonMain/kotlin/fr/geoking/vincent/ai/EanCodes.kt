package fr.geoking.vincent.ai

/**
 * EAN-13 / UPC-A helpers for offline barcode matching.
 * Pure Kotlin — used by the live-scan stabilizer and unit tests.
 */
object EanCodes {

    /** Digits only; empty when the value has no digits. */
    fun digits(raw: String): String = raw.filter { it.isDigit() }

    /**
     * Normalize to a canonical EAN-13 string when possible:
     * - EAN-13 kept as-is when checksum is valid
     * - UPC-A (12 digits) zero-padded to EAN-13 when checksum is valid
     * - EAN-8 kept as 8 digits when checksum is valid
     * Returns null when the code is not a valid retail barcode.
     */
    fun normalize(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val d = digits(raw)
        return when (d.length) {
            13 -> d.takeIf { isValidEan13(it) }
            12 -> ("0$d").takeIf { isValidEan13(it) }
            8 -> d.takeIf { isValidEan8(it) }
            else -> null
        }
    }

    fun isValid(raw: String?): Boolean = normalize(raw) != null

    fun isValidEan13(digits: String): Boolean {
        if (digits.length != 13 || digits.any { !it.isDigit() }) return false
        return checkDigit(digits.dropLast(1)) == digits.last().digitToInt()
    }

    fun isValidEan8(digits: String): Boolean {
        if (digits.length != 8 || digits.any { !it.isDigit() }) return false
        return checkDigit(digits.dropLast(1)) == digits.last().digitToInt()
    }

    /** GS1 check digit: from the right, alternate weights 3,1,3,1… */
    private fun checkDigit(data: String): Int {
        var sum = 0
        for (i in data.indices) {
            val n = data[i].digitToInt()
            val fromRight = data.length - 1 - i
            val weight = if (fromRight % 2 == 0) 3 else 1
            sum += n * weight
        }
        return (10 - (sum % 10)) % 10
    }
}
