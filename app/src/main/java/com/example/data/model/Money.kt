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
 * Eliminates IEEE 754 binary floating-point drift across ledger and reconciliation operations.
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

    fun totalChargesMinor(
        feeMinor: Long = 0L,
        levyMinor: Long = 0L,
        interestMinor: Long = 0L,
        penaltyMinor: Long = 0L,
        otherChargesMinor: Long = 0L
    ): Long = feeMinor + levyMinor + interestMinor + penaltyMinor + otherChargesMinor

    fun totalChargesMinor(txn: Transaction): Long =
        totalChargesMinor(
            feeMinor = txn.feeMinor,
            levyMinor = txn.levyMinor,
            interestMinor = txn.interestMinor,
            penaltyMinor = txn.penaltyMinor,
            otherChargesMinor = txn.otherChargesMinor
        )

    /**
     * Exact deduction formula for outgoing transactions when confirmed balances bracket the event:
     * Total Deduction = Previous Confirmed Balance - New Confirmed Balance.
     */
    fun calculateActualTotalDeductionMinor(previousBalanceMinor: Long, newBalanceMinor: Long): Long =
        previousBalanceMinor - newBalanceMinor

    /**
     * Exact additional charges formula for outgoing transactions:
     * Actual Additional Charges = Total Deduction - Principal Transaction Amount.
     */
    fun calculateActualAdditionalChargesMinor(
        previousBalanceMinor: Long,
        newBalanceMinor: Long,
        principalAmountMinor: Long
    ): Long = calculateActualTotalDeductionMinor(previousBalanceMinor, newBalanceMinor) - principalAmountMinor

    /**
     * Exact net credit formula for incoming transactions:
     * Actual Net Credit = New Confirmed Balance - Previous Confirmed Balance.
     */
    fun calculateActualNetCreditMinor(previousBalanceMinor: Long, newBalanceMinor: Long): Long =
        newBalanceMinor - previousBalanceMinor

    /**
     * Canonical single-source-of-truth wallet movement formula in exact minor units.
     * Must match AccountingEngine double-entry posting 1:1.
     */
    fun walletDeltaMinor(
        status: String,
        direction: String,
        amountMinor: Long,
        feeMinor: Long,
        levyMinor: Long = 0L,
        interestMinor: Long = 0L,
        penaltyMinor: Long = 0L,
        otherChargesMinor: Long = 0L,
        reconciliationStatus: String = ReconciliationStatus.VERIFIED
    ): Long {
        if (reconciliationStatus == ReconciliationStatus.DUPLICATE) return 0L
        if ((status != "SUCCESSFUL" && status != "REVERSED") || amountMinor <= 0L) return 0L
        val totalCharges = totalChargesMinor(feeMinor, levyMinor, interestMinor, penaltyMinor, otherChargesMinor)
        return when (direction.uppercase(Locale.ENGLISH)) {
            "CREDIT" -> amountMinor - totalCharges
            "DEBIT" -> -(amountMinor + totalCharges)
            else -> 0L
        }
    }

    fun walletDeltaMinor(status: String, direction: String, amountMinor: Long, feeMinor: Long): Long =
        walletDeltaMinor(
            status = status,
            direction = direction,
            amountMinor = amountMinor,
            feeMinor = feeMinor,
            levyMinor = 0L,
            interestMinor = 0L,
            penaltyMinor = 0L,
            otherChargesMinor = 0L
        )

    fun walletDeltaMinor(txn: Transaction): Long =
        walletDeltaMinor(
            status = txn.status,
            direction = txn.direction,
            amountMinor = txn.amountMinor,
            feeMinor = txn.feeMinor,
            levyMinor = txn.levyMinor,
            interestMinor = txn.interestMinor,
            penaltyMinor = txn.penaltyMinor,
            otherChargesMinor = txn.otherChargesMinor,
            reconciliationStatus = txn.reconciliationStatus
        )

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
