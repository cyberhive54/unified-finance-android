package com.ezfinance.app.ui.feature.contacts

/** Nine web-parity contact sorts; keys mirror the canonical names exactly. */
enum class ContactSort(val key: String) {
    RELEVANCE("relevance"),
    NAME_ASC("name-asc"),
    NAME_DESC("name-desc"),
    ADDED_DESC("added-desc"),
    ADDED_ASC("added-asc"),
    BALANCE_DESC("balance-desc"),
    BALANCE_ASC("balance-asc"),
    RECENT_DESC("recent-desc"),
    RECENT_ASC("recent-asc"),
}
