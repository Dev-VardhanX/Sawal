package com.devvardhan.sawal

import androidx.compose.ui.graphics.Color
import com.devvardhan.sawal.core.designsystem.DarkNeoTokens
import com.devvardhan.sawal.core.designsystem.DarkSemanticColors
import com.devvardhan.sawal.core.designsystem.LightNeoTokens
import com.devvardhan.sawal.core.designsystem.LightSemanticColors
import com.devvardhan.sawal.core.designsystem.NeoDarkBackground
import com.devvardhan.sawal.core.designsystem.NeoDarkInk
import com.devvardhan.sawal.core.designsystem.NeoDarkMutedInk
import com.devvardhan.sawal.core.designsystem.NeoDarkSurface
import com.devvardhan.sawal.core.designsystem.NeoDarkSurfaceVariant
import com.devvardhan.sawal.core.designsystem.NeoInk
import com.devvardhan.sawal.core.designsystem.NeoLightBackground
import com.devvardhan.sawal.core.designsystem.NeoLightMutedInk
import com.devvardhan.sawal.core.designsystem.NeoLightSurface
import com.devvardhan.sawal.core.designsystem.NeoLightSurfaceVariant
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class ContrastTest {

    @Test
    fun `all light and dark text-background pairs meet 4_5 to 1 contrast`() {
        val textPairs = listOf(
            "Light ink on background" to (NeoInk to NeoLightBackground),
            "Light ink on surface" to (NeoInk to NeoLightSurface),
            "Light muted ink on background" to (NeoLightMutedInk to NeoLightBackground),
            "Light muted ink on surface" to (NeoLightMutedInk to NeoLightSurface),
            "Light muted ink on surfaceVariant" to (NeoLightMutedInk to NeoLightSurfaceVariant),
            "Light primary button text on fill" to (LightNeoTokens.primaryButtonContent to LightNeoTokens.primaryButtonFill),
            "Light disabled text on disabled fill" to (LightNeoTokens.disabledContent to LightNeoTokens.disabledFill),
            "Light onLime on lime" to (LightNeoTokens.onLime to LightNeoTokens.lime),
            "Light onPurple on purple" to (LightNeoTokens.onPurple to LightNeoTokens.purple),
            "Light onCoral on coral" to (LightNeoTokens.onCoral to LightNeoTokens.coral),
            "Light onCoralSurface on coralSurface" to (LightNeoTokens.onCoralSurface to LightNeoTokens.coralSurface),
            "Light onAmber on amber" to (LightNeoTokens.onAmber to LightNeoTokens.amber),
            "Light coral text on white" to (LightNeoTokens.coral to NeoLightSurface),
            "Light errorContainer text" to (LightSemanticColors.onErrorContainer to LightSemanticColors.errorContainer),
            "Light warningContainer text" to (LightSemanticColors.onWarningContainer to LightSemanticColors.warningContainer),
            "Code text on codeBackground" to (LightNeoTokens.codeText to LightNeoTokens.codeBackground),
            "Dark ink on background" to (NeoDarkInk to NeoDarkBackground),
            "Dark ink on surface" to (NeoDarkInk to NeoDarkSurface),
            "Dark muted ink on background" to (NeoDarkMutedInk to NeoDarkBackground),
            "Dark muted ink on surface" to (NeoDarkMutedInk to NeoDarkSurface),
            "Dark muted ink on surfaceVariant" to (NeoDarkMutedInk to NeoDarkSurfaceVariant),
            "Dark primary button text on fill" to (DarkNeoTokens.primaryButtonContent to DarkNeoTokens.primaryButtonFill),
            "Dark disabled text on disabled fill" to (DarkNeoTokens.disabledContent to DarkNeoTokens.disabledFill),
            "Dark onLime on lime" to (DarkNeoTokens.onLime to DarkNeoTokens.lime),
            "Dark onPurple on purple" to (DarkNeoTokens.onPurple to DarkNeoTokens.purple),
            "Dark onCoral on coral" to (DarkNeoTokens.onCoral to DarkNeoTokens.coral),
            "Dark errorContainer text" to (DarkSemanticColors.onErrorContainer to DarkSemanticColors.errorContainer),
            "Dark warningContainer text" to (DarkSemanticColors.onWarningContainer to DarkSemanticColors.warningContainer),
        )

        textPairs.forEach { (name, pair) ->
            val ratio = contrastRatio(pair.first, pair.second)
            assertTrue(
                "$name contrast ratio is ${"%.2f".format(ratio)}:1, expected >= 4.5:1",
                ratio >= 4.5,
            )
        }
    }

    @Test
    fun `all light and dark border-background pairs meet 3_0 to 1 contrast`() {
        val borderPairs = listOf(
            "Light border on background" to (LightNeoTokens.border to NeoLightBackground),
            "Light border on surface" to (LightNeoTokens.border to NeoLightSurface),
            "Light border on lime" to (LightNeoTokens.border to LightNeoTokens.lime),
            "Light border on purple" to (LightNeoTokens.border to LightNeoTokens.purple),
            "Light coral border on surface" to (LightNeoTokens.coral to NeoLightSurface),
            "Light disabledBorder on background" to (LightNeoTokens.disabledBorder to NeoLightBackground),
            "Dark border on background" to (DarkNeoTokens.border to NeoDarkBackground),
            "Dark border on surface" to (DarkNeoTokens.border to NeoDarkSurface),
            "Dark hardShadow on background" to (DarkNeoTokens.hardShadow to NeoDarkBackground),
            "Dark disabledBorder on background" to (DarkNeoTokens.disabledBorder to NeoDarkBackground),
            "Dark disabledBorder on surface" to (DarkNeoTokens.disabledBorder to NeoDarkSurface),
        )

        borderPairs.forEach { (name, pair) ->
            val ratio = contrastRatio(pair.first, pair.second)
            assertTrue(
                "$name contrast ratio is ${"%.2f".format(ratio)}:1, expected >= 3.0:1",
                ratio >= 3.0,
            )
        }
    }

    private fun contrastRatio(fg: Color, bg: Color): Double {
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(bg)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun relativeLuminance(color: Color): Double {
        fun channel(v: Float): Double {
            val d = v.toDouble()
            return if (d <= 0.03928) d / 12.92 else ((d + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(color.red) +
            0.7152 * channel(color.green) +
            0.0722 * channel(color.blue)
    }
}
