package com.ezfinance.app.data.capture

/** Source classes for capture items (refinement plan §2). */
enum class SenderKind { BANK_SMS, UPI_APP, BANK_APP, WALLET, SCAN, UNKNOWN }

data class SenderClass(
    val kind: SenderKind,
    /** Registry bank key from the SMS sender id or notification package (links key). */
    val bankKey: String? = null,
    val label: String? = null,
) {
    /** Unknown senders never exceed 74% confidence and never auto-merge. */
    val confidenceCap: Int get() = if (kind == SenderKind.UNKNOWN) 74 else 99
}

private val BANK_SMS_LABELS = mapOf(
    "HDFCBK" to "HDFC Bank", "HDFCBN" to "HDFC Bank", "SBIINB" to "State Bank of India",
    "SBICARD" to "SBI Card", "ICICIB" to "ICICI Bank", "ICICIC" to "ICICI Bank",
    "AXISBK" to "Axis Bank", "KOTAKB" to "Kotak Bank", "KOTAKM" to "Kotak Mahindra",
    "PNBSMS" to "Punjab National Bank", "BOBSMS" to "Bank of Baroda", "CANBNK" to "Canara Bank",
    "UBIBNK" to "Union Bank", "IOBSMS" to "Indian Overseas Bank", "BOIIND" to "Bank of India",
    "INDUSB" to "IndusInd Bank", "FEDBNK" to "Federal Bank", "RBLBNK" to "RBL Bank",
    "IDFCFB" to "IDFC First Bank", "YESBNK" to "YES Bank", "HSBCBK" to "HSBC",
    "SCBNIN" to "Standard Chartered", "DBSBNK" to "DBS Bank",
)

private val PACKAGE_CLASSES: Map<String, SenderClass> = mapOf(
    "com.google.android.apps.nbu.files" to SenderClass(SenderKind.UPI_APP, "GPAY", "Google Pay"),
    "com.phonepe.app" to SenderClass(SenderKind.UPI_APP, "PHONEPE", "PhonePe"),
    "net.one97.paytm" to SenderClass(SenderKind.UPI_APP, "PAYTM", "Paytm"),
    "in.org.npci.upi_lite" to SenderClass(SenderKind.UPI_APP, "BHIM", "BHIM UPI"),
    "com.amazon.mShop.android.shopping" to SenderClass(SenderKind.WALLET, "AMAZONPAY", "Amazon Pay"),
    "com.mobikwik_new" to SenderClass(SenderKind.WALLET, "MOBIKWIK", "Mobikwik"),
    "com.sbi.lotusintouch" to SenderClass(SenderKind.BANK_APP, "SBIINB", "State Bank of India"),
    "com.hdfcbankmobile" to SenderClass(SenderKind.BANK_APP, "HDFCBK", "HDFC Bank"),
    "com.icicibank.mainista" to SenderClass(SenderKind.BANK_APP, "ICICIB", "ICICI Bank"),
    "com.axis.mobile" to SenderClass(SenderKind.BANK_APP, "AXISBK", "Axis Bank"),
)

/**
 * Classify a capture sender: SMS sender id (`VM-HDFCBK`), notification package,
 * or scan source. Pure regex/map logic — JVM-testable without Android.
 */
fun classifySender(sender: String, sourceName: String = ""): SenderClass {
    if (sourceName == "scan") return SenderClass(SenderKind.SCAN)
    PACKAGE_CLASSES[sender.lowercase()]?.let { return it }
    val smsMatch = Regex("""^(?:VM|AD|BP|VK|CM|CP|JM)-([A-Za-z]+)""").find(sender.trim())
    if (smsMatch != null) {
        val key = smsMatch.groupValues[1].uppercase().take(10)
        return SenderClass(SenderKind.BANK_SMS, bankKey = key, label = BANK_SMS_LABELS[key])
    }
    return SenderClass(SenderKind.UNKNOWN)
}

/** Stable key for learned account links (capture_rules acct: rows). */
fun accountLinkKey(bankKey: String?, last4: String?): String? {
    val key = bankKey?.uppercase()?.takeIf { it.isNotBlank() } ?: return null
    val digits = last4?.filter { it.isDigit() }?.takeIf { it.length >= 4 } ?: return null
    return "acct:$key:${digits.takeLast(4)}"
}
