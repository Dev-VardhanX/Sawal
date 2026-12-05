package com.devvardhan.sawal.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.devvardhan.sawal.feature.auth.SignInRouteScreen
import com.devvardhan.sawal.feature.home.HomePlaceholderScreen

@Composable
fun SawalNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    NavHost(
        navController = navController,
        startDestination = SignInRoute,
        modifier = modifier,
    ) {
        composable<SignInRoute> {
            SignInRouteScreen()
        }
        composable<HomeRoute> {
            HomePlaceholderScreen()
        }
    }
}

