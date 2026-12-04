package com.example.parser

object SmsProviderDetector {
    fun detectProvider(sender: String?, body: String): String {
        val s = (sender ?: "").trim().uppercase()
        val b = body.uppercase()

        // Explicit sender checks
        if (s.contains("AIRTEL") || s == "115") return "AIRTEL"
        if (s.contains("MTN") || s.contains("MOMO") || s == "303") return "MTN"

        // Body content checks
        if (b.contains("*115#") || b.contains("AIRTEL MONEY") || b.contains("TILL NUMBER MNOWALLET") || b.contains("NASOVA")) {
            return "AIRTEL"
        }
        if (b.contains("YELLO") || b.contains("FINANCIAL TRANSACTION ID") || b.contains("MTN MOBILE MONEY") || b.contains("MOMO FROM MTN")) {
            return "MTN"
        }

        // Generic Airtel Money checks
        if (b.contains("TID") && (b.contains("BAL IS ZMW") || b.contains("YOUR AVAILABLE BALANCE IS") || b.contains("BAL ZMW"))) {
            return "AIRTEL"
        }

        return "UNKNOWN"
    }
}
