package org.banana.project.utils

import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Utility for formatting monetary amounts using whole-peso Colombian Peso (COP) conventions.
 * Output format: $#,##0 (e.g., $45.000)
 */
object CurrencyFormatter {
    private val colSymbols = DecimalFormatSymbols(Locale.forLanguageTag("es-CO")).apply {
        currencySymbol = "$"
        groupingSeparator = '.'
        decimalSeparator = ','
    }

    private val copFormat = DecimalFormat("$#,##0", colSymbols).apply {
        roundingMode = RoundingMode.HALF_UP
    }

    /**
     * Formats a monetary amount into a whole-peso Colombian Peso (COP) string.
     * Example: 45000.0 -> "$45.000"
     */
    fun formatCop(amount: Double): String {
        synchronized(copFormat) {
            return copFormat.format(amount)
        }
    }
}

/**
 * Extension function to format any Double into a COP currency string.
 */
fun Double.toCopCurrency(): String = CurrencyFormatter.formatCop(this)
