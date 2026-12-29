package com.finanzasiglesia.util

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

/**
 * Utilidades monetarias. TODA la aplicación almacena y calcula dinero en centavos (Long).
 * Nunca se usa Double/Float para importes.
 */
object Money {
    private val usdFormat: NumberFormat = NumberFormat.getCurrencyInstance(Locale.US)

    fun format(cents: Long): String = usdFormat.format(BigDecimal.valueOf(cents, 2))

    fun formatSigned(cents: Long): String {
        val sign = if (cents < 0) "−" else "+"
        return "$sign${format(kotlin.math.abs(cents))}"
    }

    /** Convierte una cadena escrita por el usuario a centavos. Acepta "1,234.56", "1234.56", "1,50". */
    fun parseToCents(input: String): Long? {
        val raw = input.trim().replace("$", "").replace(" ", "").replace("\u00A0", "")
        if (raw.isEmpty() || !raw.matches(Regex("^\\d[\\d.,]*$"))) return null
        if (raw.endsWith(".") || raw.endsWith(",")) return null
        val normalized = when {
            raw.contains('.') && raw.contains(',') -> {
                // Formato inglés con separadores de miles: 1,234.56 o 1,234,567.89
                if (!raw.matches(Regex("^\\d{1,3}(,\\d{3})+\\.\\d{1,2}$"))) return null
                raw.replace(",", "")
            }
            raw.contains(',') -> when {
                raw.count { it == ',' } == 1 -> raw.replace(',', '.')
                raw.matches(Regex("^\\d{1,3}(,\\d{3})+$")) -> raw.replace(",", "")
                else -> return null
            }
            // "1.000" o "1.000.000" se interpretan como separadores de miles
            raw.matches(Regex("^\\d{1,3}(\\.\\d{3})+$")) -> raw.replace(".", "")
            raw.count { it == '.' } > 1 -> return null
            else -> raw
        }
        val decimal = try {
            BigDecimal(normalized)
        } catch (_: NumberFormatException) {
            return null
        }
        if (decimal < BigDecimal.ZERO) return null
        if (decimal.scale() > 2) return null
        return try {
            decimal.setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact()
        } catch (_: ArithmeticException) {
            null
        }
    }

    fun centsToPlain(cents: Long): String =
        BigDecimal.valueOf(cents, 2).setScale(2, RoundingMode.UNNECESSARY).toPlainString()

    fun centsToDecimal(cents: Long): BigDecimal =
        BigDecimal.valueOf(cents, 2).setScale(2, RoundingMode.UNNECESSARY)
}
