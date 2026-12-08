package com.devvardhan.sawal

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.devvardhan.sawal.core.designsystem.SawalAnimatedSplashOverlay
import com.devvardhan.sawal.core.designsystem.SawalTheme
import com.devvardhan.sawal.navigation.SawalNavHost
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        splashScreen.setOnExitAnimationListener { it.remove() }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                AndroidColor.TRANSPARENT,
                AndroidColor.TRANSPARENT,
            ),
            navigationBarStyle = SystemBarStyle.light(
                AndroidColor.TRANSPARENT,
                AndroidColor.TRANSPARENT,
            ),
        )
        val shouldPlaySplashOnStart = savedInstanceState == null
        setContent {
            SawalTheme {
                var showSplash by rememberSaveable { mutableStateOf(shouldPlaySplashOnStart) }
                val animationsEnabled = SawalTheme.motionPolicy.animationsEnabled

                LaunchedEffect(showSplash, animationsEnabled) {
                    if (showSplash) {
                        delay(if (animationsEnabled) 2880L else 500L)
                        showSplash = false
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    SawalNavHost()
                    AnimatedVisibility(
                        visible = showSplash,
                        exit = fadeOut(animationSpec = tween(durationMillis = 250)),
                    ) {
                        SawalAnimatedSplashOverlay()
                    }
                }
            }
        }
    }
}
