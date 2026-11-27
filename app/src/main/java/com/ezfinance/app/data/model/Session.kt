package com.ezfinance.app.data.model

import io.github.jan.supabase.auth.user.UserSession

/** Domain view of an auth session. Never carries tokens into UI or logs. */
data class Session(
    val userId: String,
    val email: String?,
    val isRecovery: Boolean = false,
)

fun UserSession.toDomain(): Session = Session(
    userId = user?.id.orEmpty(),
    email = user?.email,
    isRecovery = type.equals("recovery", ignoreCase = true),
)
