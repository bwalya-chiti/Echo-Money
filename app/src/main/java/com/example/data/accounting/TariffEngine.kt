package com.example.data.accounting

import com.example.data.model.Money
import com.example.data.model.TariffRule

data class TariffMatch(
    val rule: TariffRule,
    val feeMinor: Long,
    val levyMinor: Long
) {
    val totalChargesMinor: Long
        get() = feeMinor + levyMinor
}

/**
 * Extensible Tariff Rule Engine.
 *
 * IMPORTANT: Starts empty by default — NEVER fabricates or guesses Zambian telco/bank fee tiers.
 * Rules are only applied when configured/imported by the user and valid at [transactionTimestamp].
 * When applied because an SMS omitted fee details and lacked a confirmed balance deduction,
 * transactions must be marked ESTIMATED (never VERIFIED).
 */
object TariffEngine {

    fun findMatchingTariff(
        provider: String,
        transactionType: String,
        amountMinor: Long,
        transactionTimestamp: Long,
        rules: List<TariffRule>
    ): TariffMatch? {
        if (rules.isEmpty() || amountMinor <= 0L) return null
        val normalizedProvider = provider.trim().uppercase()
        val normalizedType = transactionType.trim().uppercase()

        val candidates = rules.filter { rule ->
            if (!rule.isActive) return@filter false
            if (rule.provider.trim().uppercase() != normalizedProvider) return@filter false
            val ruleType = rule.transactionType.trim().uppercase()
            if (ruleType != normalizedType && ruleType != "ANY" && ruleType != "ALL") return@filter false
            if (amountMinor < rule.minimumAmountMinor || amountMinor > rule.maximumAmountMinor) return@filter false
            if (rule.effectiveFrom > 0L && transactionTimestamp < rule.effectiveFrom) return@filter false
            if (rule.effectiveUntil != null && transactionTimestamp > rule.effectiveUntil) return@filter false
            true
        }

        // Prefer most specific rule: exact transactionType over ANY, then latest effectiveFrom, then narrowest tier band
        val best = candidates.sortedWith(
            compareByDescending<TariffRule> { it.transactionType.trim().uppercase() == normalizedType }
                .thenByDescending { it.effectiveFrom }
                .thenBy { (it.maximumAmountMinor - it.minimumAmountMinor).coerceAtLeast(0L) }
                .thenByDescending { it.id }
        ).firstOrNull() ?: return null

        return TariffMatch(
            rule = best,
            feeMinor = best.feeMinor.coerceAtLeast(0L),
            levyMinor = best.levyMinor.coerceAtLeast(0L)
        )
    }

    /**
     * Checks whether an explicit tariff rule matches an unexplained additional deduction amount
     * calculated from confirmed before/after wallet balances.
     */
    fun matchAdditionalChargeAgainstTariffs(
        provider: String,
        transactionType: String,
        principalMinor: Long,
        actualAdditionalChargesMinor: Long,
        transactionTimestamp: Long,
        rules: List<TariffRule>
    ): TariffMatch? {
        if (actualAdditionalChargesMinor <= 0L) return null
        val match = findMatchingTariff(provider, transactionType, principalMinor, transactionTimestamp, rules)
            ?: return null
        return if (match.totalChargesMinor == actualAdditionalChargesMinor) match else null
    }
}
