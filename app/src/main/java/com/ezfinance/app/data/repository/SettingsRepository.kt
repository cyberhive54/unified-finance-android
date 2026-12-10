package com.ezfinance.app.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import com.ezfinance.app.data.AuthOutcome
import com.ezfinance.app.data.SessionRepository
import com.ezfinance.app.ui.theme.Palette
import com.ezfinance.app.ui.theme.ThemeMode
import com.ezfinance.app.ui.theme.ThemePreferences
import com.ezfinance.app.ui.theme.ThemeStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.notificationDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ezfinance_notifications",
)

/** Client-side visibility only: rows are still recorded, so toggles are instant. */
data class NotificationPreferences(
    val expenses: Boolean = true,
    val settlements: Boolean = true,
    val comments: Boolean = true,
    val members: Boolean = true,
    val other: Boolean = true,
)

fun categoryForKind(kind: String): String = when {
    kind.startsWith("expense") -> "expenses"
    kind == "settlement" -> "settlements"
    kind == "comment" -> "comments"
    kind.startsWith("member") -> "members"
    else -> "other"
}

fun readNotificationPreferences(stored: Map<String, Boolean>): NotificationPreferences {
    val defaults = NotificationPreferences()
    return NotificationPreferences(
        expenses = stored["expenses"] ?: defaults.expenses,
        settlements = stored["settlements"] ?: defaults.settlements,
        comments = stored["comments"] ?: defaults.comments,
        members = stored["members"] ?: defaults.members,
        other = stored["other"] ?: defaults.other,
    )
}

fun validatePasswordChange(current: String, next: String, confirm: String): String? = when {
    current.isBlank() -> "Enter your current password"
    next.isBlank() -> "Enter a new password"
    next != confirm -> "New passwords do not match"
    else -> null
}

private object NotificationKeys {
    val EXPENSES = booleanPreferencesKey("expenses")
    val SETTLEMENTS = booleanPreferencesKey("settlements")
    val COMMENTS = booleanPreferencesKey("comments")
    val MEMBERS = booleanPreferencesKey("members")
    val OTHER = booleanPreferencesKey("other")
}

class SettingsRepository(
    private val context: Context,
    private val themeStore: ThemeStore,
    private val sessions: SessionRepository,
) {
    val themePreferences: Flow<ThemePreferences> = themeStore.preferences

    val notificationPreferences: Flow<NotificationPreferences> = context.notificationDataStore.data.map { prefs ->
        readNotificationPreferences(
            mapOf(
                "expenses" to (prefs[NotificationKeys.EXPENSES] ?: true),
                "settlements" to (prefs[NotificationKeys.SETTLEMENTS] ?: true),
                "comments" to (prefs[NotificationKeys.COMMENTS] ?: true),
                "members" to (prefs[NotificationKeys.MEMBERS] ?: true),
                "other" to (prefs[NotificationKeys.OTHER] ?: true),
            ),
        )
    }

    suspend fun setPalette(palette: Palette) = themeStore.setPalette(palette)
    suspend fun setMode(mode: ThemeMode) = themeStore.setMode(mode)
    suspend fun setAmoled(enabled: Boolean) = themeStore.setAmoled(enabled)
    suspend fun setReduceMotion(enabled: Boolean) = themeStore.setReduceMotion(enabled)
    suspend fun setReduceTransparency(enabled: Boolean) = themeStore.setReduceTransparency(enabled)
    suspend fun setMunimEnabled(enabled: Boolean) = themeStore.setMunimEnabled(enabled)
    suspend fun setGlassRefraction(enabled: Boolean) = themeStore.setGlassRefraction(enabled)
    suspend fun setGlassBlurPct(pct: Int) = themeStore.setGlassBlurPct(pct)
    suspend fun setGlassRimDp(dp: Float) = themeStore.setGlassRimDp(dp)
    suspend fun setGlassTintPct(pct: Int) = themeStore.setGlassTintPct(pct)
    suspend fun setDockMaterial(material: com.ezfinance.app.ui.theme.DockMaterial) = themeStore.setDockMaterial(material)
    suspend fun setMunimEdgeThicknessDp(dp: Float) = themeStore.setMunimEdgeThicknessDp(dp)
    suspend fun setMunimEdgeHeightDp(dp: Float) = themeStore.setMunimEdgeHeightDp(dp)
    suspend fun setMunimEdgeLeftEnabled(enabled: Boolean) = themeStore.setMunimEdgeLeftEnabled(enabled)
    suspend fun setMunimEdgeRightEnabled(enabled: Boolean) = themeStore.setMunimEdgeRightEnabled(enabled)

    suspend fun setNotification(category: String, enabled: Boolean) {
        val key = when (category) {
            "expenses" -> NotificationKeys.EXPENSES
            "settlements" -> NotificationKeys.SETTLEMENTS
            "comments" -> NotificationKeys.COMMENTS
            "members" -> NotificationKeys.MEMBERS
            else -> NotificationKeys.OTHER
        }
        context.notificationDataStore.edit { it[key] = enabled }
    }

    /** Verify the current password first: the hosted project does not enforce current_password. */
    suspend fun changePassword(current: String, next: String, confirm: String): AuthOutcome<Unit> {
        validatePasswordChange(current, next, confirm)?.let { return AuthOutcome.Failure(
            com.ezfinance.app.data.AuthFailure.INVALID_INPUT,
            it,
        ) }
        val email = sessions.currentSession()?.email
            ?: return AuthOutcome.Failure(com.ezfinance.app.data.AuthFailure.NOT_CONFIGURED, "Not signed in")
        return when (val verified = sessions.signIn(email, current)) {
            is AuthOutcome.Failure -> verified
            is AuthOutcome.Success -> sessions.updatePassword(next)
        }
    }

    suspend fun signOut(): AuthOutcome<Unit> {
        // BYOK key never outlives the session (threat model §5.5).
        runCatching { com.ezfinance.app.data.munim.MunimStore(context).clearKey() }
        return sessions.signOut()
    }
}
