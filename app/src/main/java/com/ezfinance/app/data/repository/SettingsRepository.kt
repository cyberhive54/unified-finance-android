package com.ezfinance.app.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import com.ezfinance.app.data.AuthOutcome
import com.ezfinance.app.data.SessionRepository
import com.ezfinance.app.data.SupabaseProvider
import com.ezfinance.app.data.model.SettingsFormatPatch
import com.ezfinance.app.data.model.SettingsNotificationsPatch
import com.ezfinance.app.data.model.SettingsRow
import com.ezfinance.app.data.model.SettingsThemePatch
import com.ezfinance.app.ui.common.FormatPreferences
import com.ezfinance.app.ui.common.formatPreferencesOf
import com.ezfinance.app.ui.common.normalized
import com.ezfinance.app.ui.theme.Palette
import com.ezfinance.app.ui.theme.ThemeMode
import com.ezfinance.app.ui.theme.ThemePreferences
import com.ezfinance.app.ui.theme.ThemeStore
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import java.time.Instant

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

// --- DB settings sync (step 35): the shared settings row is the cross-device
// truth; local stores are the cache/first-frame paint. Writes patch only their
// own columns, so deferred fields (density, modules) are never wiped.

fun paletteToDb(palette: Palette): String = palette.name.lowercase()

fun paletteFromDb(value: String?): Palette =
    runCatching { Palette.valueOf(value?.uppercase().orEmpty()) }.getOrNull() ?: Palette.FOREST

fun modeToDb(mode: ThemeMode): String = mode.name.lowercase()

fun modeFromDb(value: String?): ThemeMode =
    runCatching { ThemeMode.valueOf(value?.uppercase().orEmpty()) }.getOrNull() ?: ThemeMode.SYSTEM

fun notificationMapFromJson(json: JsonObject): Map<String, Boolean> =
    json.mapValues { (_, value) -> (value as? JsonPrimitive)?.booleanOrNull ?: true }

fun notificationsJson(prefs: NotificationPreferences): JsonObject = JsonObject(
    mapOf(
        "expenses" to JsonPrimitive(prefs.expenses),
        "settlements" to JsonPrimitive(prefs.settlements),
        "comments" to JsonPrimitive(prefs.comments),
        "members" to JsonPrimitive(prefs.members),
        "other" to JsonPrimitive(prefs.other),
    ),
)

data class SyncedLocalPrefs(
    val palette: Palette,
    val mode: ThemeMode,
    val amoled: Boolean,
    val format: FormatPreferences,
    val notifications: NotificationPreferences,
)

fun syncedLocalPrefs(row: SettingsRow): SyncedLocalPrefs = SyncedLocalPrefs(
    palette = paletteFromDb(row.theme),
    mode = modeFromDb(row.mode),
    amoled = row.amoled,
    format = FormatPreferences(
        defaultCurrency = row.defaultCurrency,
        numberLocale = row.numberLocale,
        dateFormat = row.dateFormat,
        weekStart = row.weekStart,
        timezone = row.timezone,
    ).normalized(),
    notifications = readNotificationPreferences(notificationMapFromJson(row.notifications)),
)

fun themePatch(palette: Palette, mode: ThemeMode, amoled: Boolean, now: String): SettingsThemePatch =
    SettingsThemePatch(theme = paletteToDb(palette), mode = modeToDb(mode), amoled = amoled, updatedAt = now)

fun formatPatch(prefs: FormatPreferences, now: String): SettingsFormatPatch {
    val normalized = prefs.normalized()
    return SettingsFormatPatch(
        defaultCurrency = normalized.defaultCurrency,
        timezone = normalized.timezone,
        numberLocale = normalized.numberLocale,
        dateFormat = normalized.dateFormat,
        weekStart = normalized.weekStart,
        updatedAt = now,
    )
}

/** Seam for JVM tests; the real source runs entirely under the signed-in RLS session. */
interface SettingsDbDataSource {
    suspend fun fetchSettings(userId: String): SettingsRow?
    suspend fun patchTheme(userId: String, patch: SettingsThemePatch): SettingsRow
    suspend fun patchFormat(userId: String, patch: SettingsFormatPatch): SettingsRow
    suspend fun patchNotifications(userId: String, patch: SettingsNotificationsPatch): SettingsRow
}

class SupabaseSettingsDbDataSource : SettingsDbDataSource {
    private val postgrest get() = SupabaseProvider.client.postgrest

    override suspend fun fetchSettings(userId: String): SettingsRow? =
        postgrest["settings"].select {
            filter { eq("user_id", userId) }
        }.decodeList<SettingsRow>().firstOrNull()

    override suspend fun patchTheme(userId: String, patch: SettingsThemePatch): SettingsRow =
        postgrest["settings"].update(patch) {
            filter { eq("user_id", userId) }
            select()
        }.decodeSingle<SettingsRow>()

    override suspend fun patchFormat(userId: String, patch: SettingsFormatPatch): SettingsRow =
        postgrest["settings"].update(patch) {
            filter { eq("user_id", userId) }
            select()
        }.decodeSingle<SettingsRow>()

    override suspend fun patchNotifications(userId: String, patch: SettingsNotificationsPatch): SettingsRow =
        postgrest["settings"].update(patch) {
            filter { eq("user_id", userId) }
            select()
        }.decodeSingle<SettingsRow>()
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
    private val db: SettingsDbDataSource = SupabaseSettingsDbDataSource(),
    private val userIdProvider: () -> String? = {
        SupabaseProvider.client.auth.currentUserOrNull()?.id
    },
    private val nowProvider: () -> String = { Instant.now().toString() },
) {
    val themePreferences: Flow<ThemePreferences> = themeStore.preferences

    val formatPreferences: Flow<FormatPreferences> =
        themeStore.preferences.map { formatPreferencesOf(it) }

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

    /** DB wins on sign-in: pull the shared row into the local stores (no write-back). */
    suspend fun syncFromDatabase(): Result<Unit> = runCatching {
        val userId = userIdProvider() ?: return@runCatching
        val row = db.fetchSettings(userId) ?: return@runCatching
        val synced = syncedLocalPrefs(row)
        themeStore.setPalette(synced.palette)
        themeStore.setMode(synced.mode)
        themeStore.setAmoled(synced.amoled)
        themeStore.setFormatPreferences(synced.format)
        setNotificationLocal("expenses", synced.notifications.expenses)
        setNotificationLocal("settlements", synced.notifications.settlements)
        setNotificationLocal("comments", synced.notifications.comments)
        setNotificationLocal("members", synced.notifications.members)
        setNotificationLocal("other", synced.notifications.other)
    }

    suspend fun setPalette(palette: Palette) {
        themeStore.setPalette(palette)
        patchThemeBestEffort()
    }

    suspend fun setMode(mode: ThemeMode) {
        themeStore.setMode(mode)
        patchThemeBestEffort()
    }

    suspend fun setAmoled(enabled: Boolean) {
        themeStore.setAmoled(enabled)
        patchThemeBestEffort()
    }

    private suspend fun patchThemeBestEffort() {
        val userId = userIdProvider() ?: return
        val theme = themeStore.preferences.first()
        runCatching {
            db.patchTheme(userId, themePatch(theme.palette, theme.mode, theme.amoled, nowProvider()))
        }
    }

    suspend fun setFormatPreferences(prefs: FormatPreferences) {
        val normalized = prefs.normalized()
        themeStore.setFormatPreferences(normalized)
        val userId = userIdProvider() ?: return
        runCatching { db.patchFormat(userId, formatPatch(normalized, nowProvider())) }
    }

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
    suspend fun setHapticsEnabled(enabled: Boolean) = themeStore.setHapticsEnabled(enabled)
    suspend fun setSoundsEnabled(enabled: Boolean) = themeStore.setSoundsEnabled(enabled)
    suspend fun setSoundSuccessEnabled(enabled: Boolean) = themeStore.setSoundSuccessEnabled(enabled)
    suspend fun setSoundErrorEnabled(enabled: Boolean) = themeStore.setSoundErrorEnabled(enabled)
    suspend fun setAutoUpdateEnabled(enabled: Boolean) = themeStore.setAutoUpdateEnabled(enabled)
    suspend fun recordUpdateCheckNow() = themeStore.setLastUpdateCheckEpochMs(System.currentTimeMillis())

    suspend fun setNotification(category: String, enabled: Boolean) {
        setNotificationLocal(category, enabled)
        val userId = userIdProvider() ?: return
        val prefs = notificationPreferences.first()
        runCatching {
            db.patchNotifications(userId, SettingsNotificationsPatch(notificationsJson(prefs), nowProvider()))
        }
    }

    private suspend fun setNotificationLocal(category: String, enabled: Boolean) {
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

    fun currentEmail(): String? = sessions.currentSession()?.email

    suspend fun sendPasswordReset(email: String): AuthOutcome<Unit> = sessions.sendPasswordReset(email)

    suspend fun signOut(): AuthOutcome<Unit> {
        // BYOK key never outlives the session (threat model §5.5).
        runCatching { com.ezfinance.app.data.munim.MunimStore(context).clearKey() }
        return sessions.signOut()
    }
}
