package com.devvardhan.sawal.feature.settings

import com.devvardhan.sawal.core.di.BackendConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsAndFeedbackTest {

    @Test
    fun `feedback is disabled when support email is blank and enabled when present`() {
        val hiddenConfig = BackendConfig(
            supabaseUrl = "https://example.supabase.co",
            supabaseAnonKey = "anon",
            supportEmail = "",
            appVersionName = "1.2",
            appVersionCode = 5,
        )
        assertFalse(hiddenConfig.isFeedbackEnabled)
        assertFalse(
            SettingsAppInfo(
                versionName = hiddenConfig.appVersionName,
                versionCode = hiddenConfig.appVersionCode,
                supportEmail = hiddenConfig.supportEmail,
            ).isFeedbackEnabled,
        )

        val shownConfig = hiddenConfig.copy(supportEmail = "support@example.edu")
        assertTrue(shownConfig.isFeedbackEnabled)
        assertTrue(
            SettingsAppInfo(
                versionName = shownConfig.appVersionName,
                versionCode = shownConfig.appVersionCode,
                supportEmail = shownConfig.supportEmail,
            ).isFeedbackEnabled,
        )
    }

    @Test
    fun `buildMailtoUriString encodes app and android version only`() {
        val uri = FeedbackIntentBuilder.buildMailtoUriString(
            supportEmail = "sawal-help@example.edu",
            appVersionName = "1.0",
            appVersionCode = 3,
            androidRelease = "15",
            androidSdkInt = 35,
        )

        assertTrue(uri.startsWith("mailto:sawal-help%40example.edu?subject="))
        assertTrue(uri.contains("Sawal%20Android%20Feedback%20%281.0%29") || uri.contains("Sawal%20Android%20Feedback"))
        assertTrue(uri.contains("App%20version%3A%201.0%20%283%29") || uri.contains("1.0"))
        assertTrue(uri.contains("Android%20version%3A%2015") || uri.contains("35"))
        assertFalse(uri.contains("roll", ignoreCase = true))
        assertEquals("mailto:", uri.substring(0, 7))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `buildMailtoUriString rejects blank support email`() {
        FeedbackIntentBuilder.buildMailtoUriString(
            supportEmail = "   ",
            appVersionName = "1.0",
            appVersionCode = 1,
            androidRelease = "15",
            androidSdkInt = 35,
        )
    }
}
