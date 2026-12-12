package com.ezfinance.app.data.repository

/**
 * Audit H1: PostgREST silently caps a single select at the project max-rows
 * (default 1000), truncating oldest rows from every balance/KPI computation.
 * Pages through with range requests until a short page arrives. Callers must
 * keep a stable `order(...)` in their select for pages not to overlap.
 */
suspend fun <T> fetchAllPages(
    pageSize: Int = 1000,
    fetch: suspend (from: Long, to: Long) -> List<T>,
): List<T> {
    val out = mutableListOf<T>()
    var from = 0L
    while (true) {
        val page = fetch(from, from + pageSize - 1)
        out += page
        if (page.size < pageSize) return out
        from += pageSize
    }
}
