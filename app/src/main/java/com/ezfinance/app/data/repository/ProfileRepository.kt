package com.ezfinance.app.data.repository

import com.ezfinance.app.data.SupabaseProvider
import com.ezfinance.app.data.model.ProfileRow
import com.ezfinance.app.data.model.ProfileUpdate
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import java.time.Instant

fun validateProfileName(name: String): String? = when {
    name.isBlank() -> "Name is required."
    name.trim().length > 60 -> "Use 60 characters or fewer."
    else -> null
}

/** Seam for JVM tests; the real source runs entirely under the signed-in RLS session. */
interface ProfileDataSource {
    suspend fun fetchProfile(userId: String): ProfileRow
    suspend fun updateProfile(userId: String, update: ProfileUpdate): ProfileRow
}

class SupabaseProfileDataSource : ProfileDataSource {
    private val postgrest get() = SupabaseProvider.client.postgrest

    override suspend fun fetchProfile(userId: String): ProfileRow =
        postgrest["profiles"].select {
            filter { eq("id", userId) }
        }.decodeList<ProfileRow>().firstOrNull() ?: error("Your profile could not be loaded.")

    override suspend fun updateProfile(userId: String, update: ProfileUpdate): ProfileRow =
        postgrest["profiles"].update(update) {
            filter { eq("id", userId) }
            select()
        }.decodeSingle<ProfileRow>()
}

class ProfileRepository(
    private val source: ProfileDataSource = SupabaseProfileDataSource(),
    /** Server-signed Cloudinary upload (module "profile"); null = not configured. */
    private val photoUploader: (suspend (bytes: ByteArray, mime: String) -> Result<String>)? = null,
    private val userIdProvider: () -> String = {
        SupabaseProvider.client.auth.currentUserOrNull()?.id ?: error("Sign in to edit your profile")
    },
    private val nowProvider: () -> String = { Instant.now().toString() },
) {
    suspend fun load(): Result<ProfileRow> = runCatching { source.fetchProfile(userIdProvider()) }

    /** Name only; timezone/locale/avatar are preserved from the stored row (web parity). */
    suspend fun saveName(name: String): Result<ProfileRow> = runCatching {
        validateProfileName(name)?.let { error(it) }
        val userId = userIdProvider()
        val current = source.fetchProfile(userId)
        source.updateProfile(
            userId,
            ProfileUpdate(
                fullName = name.trim(),
                timezone = current.timezone,
                locale = current.locale,
                avatarUrl = current.avatarUrl,
                updatedAt = nowProvider(),
            ),
        )
    }

    /** Clears the avatar, keeping name/timezone/locale from the stored row. */
    suspend fun removePhoto(): Result<ProfileRow> = runCatching {
        val userId = userIdProvider()
        val current = source.fetchProfile(userId)
        source.updateProfile(
            userId,
            ProfileUpdate(
                fullName = current.fullName,
                timezone = current.timezone,
                locale = current.locale,
                avatarUrl = null,
                updatedAt = nowProvider(),
            ),
        )
    }

    suspend fun uploadPhoto(bytes: ByteArray, mime: String): Result<ProfileRow> = runCatching {
        val uploader = photoUploader ?: error("Photo upload is not configured on this device yet.")
        val url = uploader(bytes, mime).getOrThrow()
        val userId = userIdProvider()
        val current = source.fetchProfile(userId)
        source.updateProfile(
            userId,
            ProfileUpdate(
                fullName = current.fullName,
                timezone = current.timezone,
                locale = current.locale,
                avatarUrl = url,
                updatedAt = nowProvider(),
            ),
        )
    }
}
