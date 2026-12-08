package com.example.data.model

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Exact financial precision utilities.
 *
 * Implements integer minor units (Ngwee) for Zambian Kwacha (ZMW):
 * K1.00 = 100 minor units.
 * K10.50 = 1050 minor units.
 * K0.01 = 1 minor unit.
 *
 * Eliminates IEEE 754 binary floating-point drift across ledger operations.
 */
object Money {
    const val MINOR_UNITS_PER_ZMW = 100L
    private val HUNDRED = BigDecimal(100)

    fun fromZmw(amountZmw: Double): Long {
        if (!amountZmw.isFinite()) return 0L
        return BigDecimal.valueOf(amountZmw)
            .multiply(HUNDRED)
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    fun toZmw(minorUnits: Long): Double {
        return minorUnits.toDouble() / MINOR_UNITS_PER_ZMW
    }

    fun parseToMinor(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val cleaned = raw.replace("ZMW", "", ignoreCase = true)
            .replace("ZMK", "", ignoreCase = true)
            .replace("K", "", ignoreCase = true)
            .replace(",", "")
            .trim()
            .trimEnd('.', ',', ';')
        if (cleaned.isBlank()) return 0L
        return try {
            BigDecimal(cleaned)
                .multiply(HUNDRED)
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
        } catch (_: Exception) {
            0L
        }
    }

    /**
     * Canonical single-source-of-truth wallet movement formula in exact minor units.
     * Must match AccountingEngine double-entry posting 1:1.
     */
    fun walletDeltaMinor(status: String, direction: String, amountMinor: Long, feeMinor: Long): Long {
        if ((status != "SUCCESSFUL" && status != "REVERSED") || amountMinor <= 0L) return 0L
        return when (direction.uppercase(Locale.ENGLISH)) {
            "CREDIT" -> amountMinor - feeMinor
            "DEBIT" -> -(amountMinor + feeMinor)
            else -> 0L
        }
    }

    fun walletDeltaMinor(txn: Transaction): Long =
        walletDeltaMinor(txn.status, txn.direction, txn.amountMinor, txn.feeMinor)

    fun format(minorUnits: Long, includeCurrency: Boolean = true): String {
        val symbols = DecimalFormatSymbols(Locale.ENGLISH)
        val df = DecimalFormat("#,##0.00", symbols)
        val value = toZmw(minorUnits)
        val formattedNumber = df.format(value)
        return if (includeCurrency) "ZMW $formattedNumber" else formattedNumber
    }

    fun formatShort(minorUnits: Long): String {
        val symbols = DecimalFormatSymbols(Locale.ENGLISH)
        val df = DecimalFormat("#,##0.00", symbols)
        return "K${df.format(toZmw(minorUnits))}"
    }

    fun formatSigned(minorUnits: Long, direction: String): String {
        val prefix = when (direction.uppercase()) {
            "CREDIT" -> "+ "
            "DEBIT" -> "- "
            else -> ""
        }
        return "$prefix${format(minorUnits)}"
    }
}
