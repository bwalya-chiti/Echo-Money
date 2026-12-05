package com.example.parser

object SmsProviderDetector {
    private val AIRTEL_TID_PREFIX = Regex("""\b(?:TID|Txn\.?\s*ID)\s*:?\s*(?:MP|LN|XX|RV|AT|CO|BK)\d{4,}""", RegexOption.IGNORE_CASE)

    fun detectProvider(sender: String?, body: String): String {
        val s = (sender ?: "").trim().uppercase()
        val b = body.uppercase()

        // 1. Explicit sender checks
        if (s.contains("AIRTEL") || s == "115") return "AIRTEL"
        if (s.contains("MTN") || s.contains("MOMO") || s == "303") return "MTN"

        // 2. Explicit provider branding in body (checked BEFORE USSD code *115# because MTN receipts can mention "Dial *115# ... Momo from MTN")
        if (b.contains("AIRTEL MONEY") || b.contains("TILL NUMBER MNOWALLET") || b.contains("NASOVA")) {
            return "AIRTEL"
        }
        if (b.contains("MOMO FROM MTN") || b.contains("MTN MOBILE MONEY") || b.contains("FINANCIAL TRANSACTION ID") || b.contains("YELLO")) {
            return "MTN"
        }

        // 3. Reference format & USSD heuristics
        if (AIRTEL_TID_PREFIX.containsMatchIn(body) || b.contains("*115#")) {
            return "AIRTEL"
        }
        if (b.contains("TID") && (b.contains("BAL IS ZMW") || b.contains("YOUR AVAILABLE BALANCE IS") || b.contains("BAL ZMW"))) {
            return "AIRTEL"
        }

        return "UNKNOWN"
    }
}
