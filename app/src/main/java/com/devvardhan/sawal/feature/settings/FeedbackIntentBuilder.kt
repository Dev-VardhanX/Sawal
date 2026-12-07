package com.devvardhan.sawal.feature.settings

import android.os.Build
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Pure URI builder for feedback emails. Includes ONLY support address, app version,
 * and Android version — never student PII or quiz data.
 */
object FeedbackIntentBuilder {

    fun buildMailtoUriString(
        supportEmail: String,
        appVersionName: String,
        appVersionCode: Int,
        androidRelease: String = Build.VERSION.RELEASE.orEmpty().ifBlank { "unknown" },
        androidSdkInt: Int = Build.VERSION.SDK_INT,
    ): String {
        val trimmedEmail = supportEmail.trim()
        require(trimmedEmail.isNotEmpty()) { "Support email must not be blank" }
        val subject = "Sawal Android Feedback ($appVersionName)"
        val body = buildString {
            appendLine("App version: $appVersionName ($appVersionCode)")
            appendLine("Android version: $androidRelease (API $androidSdkInt)")
            appendLine()
            append("Feedback:")
        }
        return "mailto:${encodeComponent(trimmedEmail)}" +
            "?subject=${encodeComponent(subject)}" +
            "&body=${encodeComponent(body)}"
    }

    private fun encodeComponent(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")
}
