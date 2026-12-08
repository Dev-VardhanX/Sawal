package com.devvardhan.sawal.core.designsystem

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.devvardhan.sawal.core.designsystem.motion.LocalMotionPolicy
import com.devvardhan.sawal.core.designsystem.motion.MotionPolicy
import com.devvardhan.sawal.core.designsystem.motion.MotionPreferences

private val LightColorScheme = lightColorScheme(
    primary = NeoInk,
    onPrimary = NeoLightSurface,
    primaryContainer = NeoLime,
    onPrimaryContainer = NeoOnLime,
    secondary = NeoPurple,
    onSecondary = NeoOnPurple,
    secondaryContainer = NeoPurpleSoft,
    onSecondaryContainer = NeoOnPurpleSoft,
    tertiary = NeoAmber,
    onTertiary = NeoOnAmber,
    tertiaryContainer = NeoAmberContainerLight,
    onTertiaryContainer = NeoOnAmberContainerLight,
    background = NeoLightBackground,
    onBackground = NeoInk,
    surface = NeoLightSurface,
    onSurface = NeoInk,
    surfaceVariant = NeoLightSurfaceVariant,
    onSurfaceVariant = NeoLightMutedInk,
    outline = NeoLightBorder,
    outlineVariant = NeoLightBorder,
    error = NeoCoral,
    onError = NeoOnCoral,
    errorContainer = NeoCoralContainerLight,
    onErrorContainer = NeoOnCoralContainerLight,
)

private val DarkColorScheme = darkColorScheme(
    primary = NeoLime,
    onPrimary = NeoOnLime,
    primaryContainer = NeoLime,
    onPrimaryContainer = NeoOnLime,
    secondary = NeoPurple,
    onSecondary = NeoOnPurple,
    secondaryContainer = NeoPurple,
    onSecondaryContainer = NeoOnPurple,
    tertiary = NeoAmber,
    onTertiary = NeoOnAmber,
    tertiaryContainer = NeoAmberContainerDark,
    onTertiaryContainer = NeoOnAmberContainerDark,
    background = NeoDarkBackground,
    onBackground = NeoDarkInk,
    surface = NeoDarkSurface,
    onSurface = NeoDarkInk,
    surfaceVariant = NeoDarkSurfaceVariant,
    onSurfaceVariant = NeoDarkMutedInk,
    outline = NeoDarkBorder,
    outlineVariant = NeoDarkBorder,
    error = NeoCoral,
    onError = NeoOnCoral,
    errorContainer = NeoCoralContainerDark,
    onErrorContainer = NeoOnCoralContainerDark,
)

private val LocalSawalSemanticColors = staticCompositionLocalOf { LightSemanticColors }
private val LocalSawalNeoTokens = staticCompositionLocalOf { LightNeoTokens }

object SawalTheme {
    val semanticColors: SawalSemanticColors
        @Composable
        @ReadOnlyComposable
        get() = LocalSawalSemanticColors.current

    val neo: SawalNeoTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalSawalNeoTokens.current

    val motionPolicy: MotionPolicy
        @Composable
        @ReadOnlyComposable
        get() = LocalMotionPolicy.current
}

@Composable
fun SawalTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    @Suppress("UNUSED_PARAMETER") dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var userAnimationsEnabled by remember { mutableStateOf(MotionPreferences.isEnabled(context)) }
    var systemScale by remember { mutableFloatStateOf(MotionPreferences.readSystemAnimatorScale(context)) }

    DisposableEffect(context) {
        val prefs = context.getSharedPreferences("sawal_motion_prefs", Context.MODE_PRIVATE)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            userAnimationsEnabled = MotionPreferences.isEnabled(context)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                systemScale = MotionPreferences.readSystemAnimatorScale(context)
                userAnimationsEnabled = MotionPreferences.isEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Permanent unified cream-grid theme (light/dark system toggle does not invert surfaces).
    @Suppress("UNUSED_VARIABLE")
    val ignoredDark = darkTheme
    val colorScheme = LightColorScheme
    val semanticColors = LightSemanticColors
    val neoTokens = LightNeoTokens
    val motionPolicy = remember(userAnimationsEnabled, systemScale) {
        MotionPolicy(
            userAnimationsEnabled = userAnimationsEnabled,
            systemAnimatorScale = systemScale,
        )
    }

    CompositionLocalProvider(
        LocalSawalSemanticColors provides semanticColors,
        LocalSawalNeoTokens provides neoTokens,
        LocalMotionPolicy provides motionPolicy,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SawalTypography,
            shapes = SawalShapes,
            content = content,
        )
    }
}
