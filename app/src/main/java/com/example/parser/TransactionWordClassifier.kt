package com.example.parser

/**
 * Compatibility facade delegating to the canonical [SmsMessageClassifier] ruleset
 * so all parts of the app share one consistent transaction word classifier.
 */
object TransactionWordClassifier {

    fun isPromotionalOrSpam(body: String): Boolean {
        return SmsMessageClassifier.isPromotionalOrSpam(body)
    }

    fun isSecurityOrOtp(body: String): Boolean {
        return SmsMessageClassifier.isSecurityOrOtp(body)
    }

    fun hasTransactionReference(body: String): Boolean {
        return SmsMessageClassifier.hasTransactionReference(body)
    }

    fun hasFinancialAction(body: String): Boolean {
        return SmsMessageClassifier.hasFinancialAction(body)
    }

    fun hasCurrencyAmount(body: String): Boolean {
        return SmsMessageClassifier.hasCurrencyAmount(body)
    }

    fun isValidFinancialTransactionCandidate(sender: String?, body: String): Boolean {
        return !SmsMessageClassifier.isNonTransactionalMessage(sender, body)
    }
}
