package com.ezfinance.app.data.capture

/**
 * Starter catalogue of finance apps whose notifications AutoCapture may listen to
 * (Phase 9). Only entries actually installed on the device are ever shown, so an
 * incorrect or removed package id is harmless — it simply never appears.
 * Card-app alerts mostly arrive inside the issuing bank's own app (already listed
 * under Banks); anything else can be added manually from installed apps.
 */
data class CuratedFinanceApp(
    val packageName: String,
    val fallbackLabel: String,
    val group: String,
)

const val FINANCE_GROUP_BANKS = "Banks"
const val FINANCE_GROUP_UPI = "UPI & payments"
const val FINANCE_GROUP_CARDS = "Cards"
const val FINANCE_GROUP_WALLETS = "Wallets"

/** Display order for Advanced-settings groups. */
val FINANCE_APP_GROUPS: List<String> = listOf(
    FINANCE_GROUP_BANKS,
    FINANCE_GROUP_UPI,
    FINANCE_GROUP_CARDS,
    FINANCE_GROUP_WALLETS,
)

val CURATED_FINANCE_APPS: List<CuratedFinanceApp> = listOf(
    CuratedFinanceApp("com.sbi.SBINewApp", "SBI YONO", FINANCE_GROUP_BANKS),
    CuratedFinanceApp("com.hdfcbank.mobilebanking", "HDFC Bank MobileBanking", FINANCE_GROUP_BANKS),
    CuratedFinanceApp("icici.bank.imobile", "ICICI iMobile Pay", FINANCE_GROUP_BANKS),
    CuratedFinanceApp("com.axis.mobile", "Axis Mobile", FINANCE_GROUP_BANKS),
    CuratedFinanceApp("com.kotak811", "Kotak811", FINANCE_GROUP_BANKS),
    CuratedFinanceApp("com.google.android.apps.nbu.payeasy", "Google Pay", FINANCE_GROUP_UPI),
    CuratedFinanceApp("com.phonepe.app", "PhonePe", FINANCE_GROUP_UPI),
    CuratedFinanceApp("com.paytm.android.app", "Paytm", FINANCE_GROUP_UPI),
    CuratedFinanceApp("com.amazon.mshop.android.shopping", "Amazon (Amazon Pay)", FINANCE_GROUP_UPI),
    CuratedFinanceApp("com.freecharge.android", "Freecharge", FINANCE_GROUP_WALLETS),
    CuratedFinanceApp("com.mobikwik_new.mobikwik", "MobiKwik", FINANCE_GROUP_WALLETS),
)
