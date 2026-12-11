package com.ezfinance.app.ui.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Deep-link targets for shortcuts, widgets, QS tile and share intents (plan §3.2). */
enum class DeepLinkTarget { ADD_TRANSACTION, VOICE, SCAN, MUNIM, INBOX }

/**
 * Pure mapper from an `ezfinance://…` URI string to a target. Auth links
 * (`ezfinance://auth/reset`) return null — they stay on the supabase-kt path.
 */
fun deepLinkTarget(uri: String?): DeepLinkTarget? {
    if (uri.isNullOrBlank()) return null
    val trimmed = uri.trim().lowercase()
    if (!trimmed.startsWith("ezfinance://")) return null
    val host = trimmed.removePrefix("ezfinance://").substringBefore("/").substringBefore("?")
    return when (host) {
        "add" -> DeepLinkTarget.ADD_TRANSACTION
        "voice" -> DeepLinkTarget.VOICE
        "scan" -> DeepLinkTarget.SCAN
        "munim" -> DeepLinkTarget.MUNIM
        "inbox" -> DeepLinkTarget.INBOX
        else -> null
    }
}

/**
 * One-shot pending deep link stashed by MainActivity/share intents and consumed
 * by AppNavHost once authenticated (survives the auth guard because the holder
 * is process-level state, not composition).
 */
object DeepLinkHolder {
    var pending by mutableStateOf<String?>(null)
        private set

    fun offer(uri: String?) {
        if (!uri.isNullOrBlank() && deepLinkTarget(uri) != null) pending = uri
    }

    fun consume(): String? {
        val value = pending
        pending = null
        return value
    }
}
