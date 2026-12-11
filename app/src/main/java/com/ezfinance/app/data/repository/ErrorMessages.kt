package com.ezfinance.app.data.repository

/**
 * Turns raw data-layer exceptions into UI-safe messages.
 *
 * Supabase-kt errors embed the full request (URL with query params and the
 * Authorization/apikey headers) in their message — that must never reach the
 * screen (the Overview error state once displayed a bearer-token header).
 * Strips everything from "Headers:" on, replaces URLs with a placeholder,
 * and caps the length with a friendly fallback for empty results.
 */
fun userVisibleError(error: Throwable?, fallback: String): String {
    val raw = error?.message?.trim().orEmpty()
    if (raw.isEmpty()) return fallback
    val withoutHeaders = raw.substringBefore("\nHeaders:").substringBefore("Headers:")
    val cleaned = withoutHeaders
        .replace(Regex("https?://\\S+"), "[server]")
        .lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .joinToString(" ")
        .trim()
    if (cleaned.isEmpty()) return fallback
    return if (cleaned.length > 180) cleaned.take(177) + "..." else cleaned
}
