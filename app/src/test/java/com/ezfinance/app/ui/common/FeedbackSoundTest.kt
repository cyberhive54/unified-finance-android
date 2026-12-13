package com.ezfinance.app.ui.common

import com.ezfinance.app.ui.theme.ThemePreferences
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackSoundTest {

    @Test
    fun `fresh-install defaults have haptics and sounds on`() {
        val prefs = ThemePreferences()
        assertTrue(prefs.hapticsEnabled)
        assertTrue(prefs.soundsEnabled)
        assertTrue(prefs.soundSuccessEnabled)
        assertTrue(prefs.soundErrorEnabled)
    }

    @Test
    fun `master off silences every kind`() {
        FeedbackSound.entries.forEach { kind ->
            assertFalse(
                shouldPlayFeedbackSound(kind, soundsEnabled = false, soundSuccessEnabled = true, soundErrorEnabled = true),
            )
        }
    }

    @Test
    fun `tick needs only the master, success and error need their switches`() {
        assertTrue(shouldPlayFeedbackSound(FeedbackSound.Tick, true, soundSuccessEnabled = false, soundErrorEnabled = false))
        assertFalse(shouldPlayFeedbackSound(FeedbackSound.Success, true, soundSuccessEnabled = false, soundErrorEnabled = true))
        assertTrue(shouldPlayFeedbackSound(FeedbackSound.Success, true, soundSuccessEnabled = true, soundErrorEnabled = false))
        assertFalse(shouldPlayFeedbackSound(FeedbackSound.Error, true, soundSuccessEnabled = true, soundErrorEnabled = false))
        assertTrue(shouldPlayFeedbackSound(FeedbackSound.Error, true, soundSuccessEnabled = false, soundErrorEnabled = true))
    }
}
