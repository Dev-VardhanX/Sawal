package com.devvardhan.sawal.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Sampled from docs/design-reference/quiz-style.png + permanent cream grid from res/splash/splash.gif.
val NeoLightBackground = Color(0xFFFFF8E7)
val NeoGridLine = Color(0xFFE7DEC7)
val NeoLightSurface = Color(0xFFFFFFFF)
val NeoLightSurfaceVariant = Color(0xFFF5EEDB)
val NeoInk = Color(0xFF0A0A0C)
val NeoLightMutedInk = Color(0xFF424752)
val NeoLightBorder = Color(0xFF0A0A0C)
val NeoLightShadow = Color(0xFF0A0A0C)
val NeoLightDisabledFill = Color(0xFFE5E7EB)
val NeoLightDisabledContent = Color(0xFF525866)
val NeoLightDisabledBorder = Color(0xFF6B7280)

val NeoDarkBackground = Color(0xFF0E0F13)
val NeoDarkSurface = Color(0xFF1A1C23)
val NeoDarkSurfaceVariant = Color(0xFF252833)
val NeoDarkInk = Color(0xFFF4F5F7)
val NeoDarkMutedInk = Color(0xFFC4C9D4)
val NeoDarkBorder = Color(0xFFE6E8EE)
val NeoDarkShadow = Color(0xFFD0D5E0)
val NeoDarkDisabledFill = Color(0xFF232630)
val NeoDarkDisabledContent = Color(0xFFA0A6B4)
val NeoDarkDisabledBorder = Color(0xFF7E8699)

// Core brand accents
val NeoLime = Color(0xFFA3E635)
val NeoOnLime = Color(0xFF0A0A0C)

// Sampled purple (#A656F5) tuned to #8A3FFC so both white text (>=4.5:1) and black border (>=3.0:1) pass.
val NeoPurple = Color(0xFF8A3FFC)
val NeoOnPurple = Color(0xFFFFFFFF)
val NeoPurpleSoft = Color(0xFFEADCF8)
val NeoOnPurpleSoft = Color(0xFF240046)

// Coral red for danger / wrong / urgent timer / LIVE badge.
val NeoCoral = Color(0xFFD92D20)
val NeoOnCoral = Color(0xFFFFFFFF)
val NeoCoralSurface = Color(0xFFFF6B6B)
val NeoOnCoralSurface = Color(0xFF0A0A0C)
val NeoCoralContainerLight = Color(0xFFFEE4E2)
val NeoOnCoralContainerLight = Color(0xFF55110B)
val NeoCoralContainerDark = Color(0xFF5C1510)
val NeoOnCoralContainerDark = Color(0xFFFFDAD6)

val NeoAmber = Color(0xFFFBBF24)
val NeoOnAmber = Color(0xFF0A0A0C)
val NeoAmberContainerLight = Color(0xFFFEF3C7)
val NeoOnAmberContainerLight = Color(0xFF451A03)
val NeoAmberContainerDark = Color(0xFF523200)
val NeoOnAmberContainerDark = Color(0xFFFEF3C7)

val NeoCodeBackground = Color(0xFF0B0B0D)
val NeoCodeText = Color(0xFFF8FAFC)
val NeoCodeKeyword = Color(0xFFA3E635)
val NeoCodeString = Color(0xFFFBBF24)
val NeoCodeType = Color(0xFFC084FC)
val NeoCodeComment = Color(0xFF94A3B8)

@Immutable
data class SawalNeoTokens(
    val border: Color,
    val hardShadow: Color,
    val disabledBorder: Color,
    val disabledFill: Color,
    val disabledContent: Color,
    val lime: Color,
    val onLime: Color,
    val purple: Color,
    val onPurple: Color,
    val coral: Color,
    val onCoral: Color,
    val coralSurface: Color,
    val onCoralSurface: Color,
    val amber: Color,
    val onAmber: Color,
    val primaryButtonFill: Color,
    val primaryButtonContent: Color,
    val codeBackground: Color,
    val codeText: Color,
    val gridLine: Color = NeoGridLine,
    val borderWidth: Dp = 2.5.dp,
    val shadowOffset: Dp = 4.dp,
)

val LightNeoTokens = SawalNeoTokens(
    border = NeoLightBorder,
    hardShadow = NeoLightShadow,
    disabledBorder = NeoLightDisabledBorder,
    disabledFill = NeoLightDisabledFill,
    disabledContent = NeoLightDisabledContent,
    lime = NeoLime,
    onLime = NeoOnLime,
    purple = NeoPurple,
    onPurple = NeoOnPurple,
    coral = NeoCoral,
    onCoral = NeoOnCoral,
    coralSurface = NeoCoralSurface,
    onCoralSurface = NeoOnCoralSurface,
    amber = NeoAmber,
    onAmber = NeoOnAmber,
    primaryButtonFill = NeoInk,
    primaryButtonContent = Color.White,
    codeBackground = NeoCodeBackground,
    codeText = NeoCodeText,
)

val DarkNeoTokens = SawalNeoTokens(
    border = NeoDarkBorder,
    hardShadow = NeoDarkShadow,
    disabledBorder = NeoDarkDisabledBorder,
    disabledFill = NeoDarkDisabledFill,
    disabledContent = NeoDarkDisabledContent,
    lime = NeoLime,
    onLime = NeoOnLime,
    purple = NeoPurple,
    onPurple = NeoOnPurple,
    coral = NeoCoral,
    onCoral = NeoOnCoral,
    coralSurface = NeoCoralSurface,
    onCoralSurface = NeoOnCoralSurface,
    amber = NeoAmber,
    onAmber = NeoOnAmber,
    primaryButtonFill = NeoInk,
    primaryButtonContent = Color.White,
    codeBackground = NeoCodeBackground,
    codeText = NeoCodeText,
)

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
    live = NeoCoral,
    onLive = NeoOnCoral,
    liveContainer = NeoCoralContainerLight,
    onLiveContainer = NeoOnCoralContainerLight,
    success = NeoLime,
    onSuccess = NeoOnLime,
    successContainer = NeoLime,
    onSuccessContainer = NeoOnLime,
    warning = NeoAmber,
    onWarning = NeoOnAmber,
    warningContainer = NeoAmberContainerLight,
    onWarningContainer = NeoOnAmberContainerLight,
    error = NeoCoral,
    onError = NeoOnCoral,
    errorContainer = NeoCoralContainerLight,
    onErrorContainer = NeoOnCoralContainerLight,
)

val DarkSemanticColors = SawalSemanticColors(
    live = NeoCoral,
    onLive = NeoOnCoral,
    liveContainer = NeoCoralContainerDark,
    onLiveContainer = NeoOnCoralContainerDark,
    success = NeoLime,
    onSuccess = NeoOnLime,
    successContainer = NeoLime,
    onSuccessContainer = NeoOnLime,
    warning = NeoAmber,
    onWarning = NeoOnAmber,
    warningContainer = NeoAmberContainerDark,
    onWarningContainer = NeoOnAmberContainerDark,
    error = NeoCoral,
    onError = NeoOnCoral,
    errorContainer = NeoCoralContainerDark,
    onErrorContainer = NeoOnCoralContainerDark,
)
