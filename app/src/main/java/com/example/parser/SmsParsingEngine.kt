package com.example.parser

import java.security.MessageDigest

object SmsParsingEngine {

    fun hashMessage(sender: String?, body: String): String {
        val input = "${(sender ?: "").trim().lowercase()}:${body.trim()}"
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun parse(sender: String?, body: String): ParsedTransaction? {
        if (SmsMessageClassifier.isNonTransactionalMessage(sender, body)) {
            return null
        }

        val detectedProvider = SmsProviderDetector.detectProvider(sender, body)

        return when (detectedProvider) {
            "AIRTEL" -> AirtelSmsParser.parse(body)
            "MTN" -> MtnSmsParser.parse(body)
            else -> {
                if (!SmsMessageClassifier.hasMobileMoneyEvidence(sender, body)) {
                    null
                } else {
                    AirtelSmsParser.parse(body) ?: MtnSmsParser.parse(body)
                }
            }
        }
    }
}
