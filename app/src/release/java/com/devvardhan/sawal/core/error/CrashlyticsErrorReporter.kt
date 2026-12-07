package com.devvardhan.sawal.core.error

import android.content.Context
import com.devvardhan.sawal.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Release-only Crashlytics implementation of [ErrorReporter].
 * Never records PII, emails, roll numbers, or quiz contents.
 */
@Singleton
class CrashlyticsErrorReporter @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : ErrorReporter {

    override fun setUserContext(userId: String?, role: String?, appVersion: String) {
        if (BuildConfig.DEBUG || FirebaseApp.getApps(context).isEmpty()) return
        val crashlytics = FirebaseCrashlytics.getInstance()
        crashlytics.setUserId(userId.orEmpty())
        crashlytics.setCustomKey("role", role?.ifBlank { "none" } ?: "none")
        crashlytics.setCustomKey("app_version", appVersion)
    }

    override fun recordUnexpected(area: String, throwable: Throwable) {
        if (BuildConfig.DEBUG || FirebaseApp.getApps(context).isEmpty()) return
        if (!ErrorReportingFilter.shouldReport(throwable)) return
        val crashlytics = FirebaseCrashlytics.getInstance()
        crashlytics.setCustomKey("area", area)
        crashlytics.recordException(throwable)
    }
}
