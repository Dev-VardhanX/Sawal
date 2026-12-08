package com.devvardhan.sawal.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Seed brand palette: deep academic indigo (#3949AB) + warm amber (#F9A825) for Live only.
val IndigoPrimary = Color(0xFF3949AB)
val OnIndigoPrimary = Color(0xFFFFFFFF)
val IndigoPrimaryContainer = Color(0xFFDDE1FF)
val OnIndigoPrimaryContainer = Color(0xFF0A1658)

val SlateSecondary = Color(0xFF475569)
val OnSlateSecondary = Color(0xFFFFFFFF)
val SlateSecondaryContainer = Color(0xFFE2E8F0)
val OnSlateSecondaryContainer = Color(0xFF0F172A)

val TealTertiary = Color(0xFF0F766E)
val OnTealTertiary = Color(0xFFFFFFFF)
val TealTertiaryContainer = Color(0xFFCCFBF1)
val OnTealTertiaryContainer = Color(0xFF042F2E)

val LightBackground = Color(0xFFF8F9FC)
val LightOnBackground = Color(0xFF161922)
val LightSurface = Color(0xFFFFFFFF)
val LightOnSurface = Color(0xFF161922)
val LightSurfaceVariant = Color(0xFFE8ECF5)
val LightOnSurfaceVariant = Color(0xFF44495A)
val LightOutline = Color(0xFF73798C)
val LightOutlineVariant = Color(0xFFD0D5E3)
val LightError = Color(0xFFB3261E)
val LightOnError = Color(0xFFFFFFFF)
val LightErrorContainer = Color(0xFFF9DEDC)
val LightOnErrorContainer = Color(0xFF410E0B)

// True-dark palette with >= 4.5:1 text contrast.
val DarkIndigoPrimary = Color(0xFFBAC3FF)
val DarkOnIndigoPrimary = Color(0xFF15247A)
val DarkIndigoPrimaryContainer = Color(0xFF23328E)
val DarkOnIndigoPrimaryContainer = Color(0xFFDDE1FF)

val DarkSlateSecondary = Color(0xFFCBD5E1)
val DarkOnSlateSecondary = Color(0xFF1E293B)
val DarkSlateSecondaryContainer = Color(0xFF2D3748)
val DarkOnSlateSecondaryContainer = Color(0xFFE2E8F0)

val DarkTealTertiary = Color(0xFF5EEAD4)
val DarkOnTealTertiary = Color(0xFF003733)
val DarkTealTertiaryContainer = Color(0xFF134E4A)
val DarkOnTealTertiaryContainer = Color(0xFFCCFBF1)

val DarkBackground = Color(0xFF0B0D12)
val DarkOnBackground = Color(0xFFECEEF5)
val DarkSurface = Color(0xFF141821)
val DarkOnSurface = Color(0xFFECEEF5)
val DarkSurfaceVariant = Color(0xFF232836)
val DarkOnSurfaceVariant = Color(0xFFC2C7D6)
val DarkOutline = Color(0xFF8B91A3)
val DarkOutlineVariant = Color(0xFF2E3446)
val DarkError = Color(0xFFFFB4AB)
val DarkOnError = Color(0xFF690005)
val DarkErrorContainer = Color(0xFF93000A)
val DarkOnErrorContainer = Color(0xFFFFDAD6)

@Immutable
data class SawalSemanticColors(
    val live: Color,
    val onLive: Color,
    val liveContainer: Color,
    val onLiveContainer: Color,
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val error: Color,
    val onError: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
)

val LightSemanticColors = SawalSemanticColors(
    live = Color(0xFFF9A825),
    onLive = Color(0xFF1F1600),
    liveContainer = Color(0xFFFFF3CC),
    onLiveContainer = Color(0xFF3E2900),
    success = Color(0xFF1B7A3D),
    onSuccess = Color(0xFFFFFFFF),
    successContainer = Color(0xFFD8F5E1),
    onSuccessContainer = Color(0xFF072B13),
    warning = Color(0xFFB45309),
    onWarning = Color(0xFFFFFFFF),
    warningContainer = Color(0xFFFEF3C7),
    onWarningContainer = Color(0xFF451A03),
    error = LightError,
    onError = LightOnError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer,
)

val DarkSemanticColors = SawalSemanticColors(
    live = Color(0xFFF9A825),
    onLive = Color(0xFF1F1600),
    liveContainer = Color(0xFF4D3400),
    onLiveContainer = Color(0xFFFFE082),
    success = Color(0xFF7AD896),
    onSuccess = Color(0xFF003919),
    successContainer = Color(0xFF0E5128),
    onSuccessContainer = Color(0xFFD8F5E1),
    warning = Color(0xFFFBBF24),
    onWarning = Color(0xFF3A2000),
    warningContainer = Color(0xFF5C3300),
    onWarningContainer = Color(0xFFFEF3C7),
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer,
)
