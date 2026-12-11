package com.ezfinance.app.data.repository

import com.ezfinance.app.data.model.ProfileRow
import com.ezfinance.app.data.model.ProfileUpdate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileRepositoryTest {

    private class FakeProfileSource(var profile: ProfileRow) : ProfileDataSource {
        var lastUpdate: ProfileUpdate? = null
        override suspend fun fetchProfile(userId: String): ProfileRow = profile
        override suspend fun updateProfile(userId: String, update: ProfileUpdate): ProfileRow {
            lastUpdate = update
            profile = profile.copy(
                fullName = update.fullName,
                timezone = update.timezone,
                locale = update.locale,
                avatarUrl = update.avatarUrl,
            )
            return profile
        }
    }

    private fun repository(source: FakeProfileSource, uploader: ((ByteArray, String) -> Result<String>)? = null) =
        ProfileRepository(
            source = source,
            photoUploader = uploader?.let { upload -> { bytes, mime -> upload(bytes, mime) } },
            userIdProvider = { "user-1" },
            nowProvider = { "2026-12-11T00:00:00Z" },
        )

    @Test
    fun `name validation matches the web messages`() {
        assertEquals("Name is required.", validateProfileName("  "))
        assertEquals("Use 60 characters or fewer.", validateProfileName("x".repeat(61)))
        assertNull(validateProfileName("Aarav Rathore"))
    }

    @Test
    fun `saveName preserves timezone locale and avatar`() = runBlocking {
        val source = FakeProfileSource(
            ProfileRow(id = "user-1", fullName = "Old", avatarUrl = "https://img", timezone = "Asia/Kolkata", locale = "en-IN"),
        )
        val saved = repository(source).saveName("  Aarav Rathore  ").getOrThrow()
        assertEquals("Aarav Rathore", saved.fullName)
        assertEquals("Asia/Kolkata", saved.timezone)
        assertEquals("en-IN", saved.locale)
        assertEquals("https://img", saved.avatarUrl)
        assertEquals("2026-12-11T00:00:00Z", source.lastUpdate?.updatedAt)
    }

    @Test
    fun `blank name fails without touching the source`() = runBlocking {
        val source = FakeProfileSource(ProfileRow(id = "user-1", fullName = "Old"))
        val result = repository(source).saveName("")
        assertTrue(result.isFailure)
        assertNull(source.lastUpdate)
    }

    @Test
    fun `photo upload stores the returned url`() = runBlocking {
        val source = FakeProfileSource(ProfileRow(id = "user-1", fullName = "Aarav", timezone = "UTC", locale = "en-US"))
        val repo = repository(source) { _, _ -> Result.success("https://res.cloudinary.com/x/img.png") }
        val saved = repo.uploadPhoto(byteArrayOf(1, 2, 3), "image/png").getOrThrow()
        assertEquals("https://res.cloudinary.com/x/img.png", saved.avatarUrl)
        assertEquals("Aarav", saved.fullName)
    }

    @Test
    fun `photo upload without a configured uploader fails cleanly`() = runBlocking {
        val source = FakeProfileSource(ProfileRow(id = "user-1", fullName = "Aarav"))
        val result = repository(source).uploadPhoto(byteArrayOf(1), "image/png")
        assertTrue(result.isFailure)
    }
}
