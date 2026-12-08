package com.devvardhan.sawal.core.designsystem.motion

import android.content.Context
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

@Immutable
data class MotionPolicy(
    val userAnimationsEnabled: Boolean = true,
    val systemAnimatorScale: Float = 1f,
) {
    val animationsEnabled: Boolean
        get() = userAnimationsEnabled && systemAnimatorScale > 0f

    val hapticsEnabled: Boolean
        get() = userAnimationsEnabled && systemAnimatorScale > 0f
}

val LocalMotionPolicy = staticCompositionLocalOf { MotionPolicy() }

object MotionPreferences {
    private const val PREFS_NAME = "sawal_motion_prefs"
    private const val KEY_ANIMATIONS_HAPTICS = "animations_and_haptics"

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ANIMATIONS_HAPTICS, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ANIMATIONS_HAPTICS, enabled)
            .apply()
    }

    fun readSystemAnimatorScale(context: Context): Float = runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        )
    }.getOrDefault(1f)
}

object SawalHaptics {
    fun tick(view: View, policy: MotionPolicy) {
        if (!policy.hapticsEnabled) return
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    fun reject(view: View, policy: MotionPolicy) {
        if (!policy.hapticsEnabled) return
        view.performHapticFeedback(HapticFeedbackConstants.REJECT)
    }
}

@Composable
@ReadOnlyComposable
fun currentMotionPolicy(): MotionPolicy = LocalMotionPolicy.current
