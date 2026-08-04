package com.example.tempest.presentation.nav

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.tempest.presentation.game.GameScreen
import com.example.tempest.presentation.menu.MenuScreen
import com.example.tempest.presentation.splash.SplashScreen

private const val TRANSITION_MS = 220

/** Fast radial "zoom into the tube" — spec.md §8.5. */
private fun zoomIntoTube(): EnterTransition =
    scaleIn(initialScale = 0.85f, animationSpec = tween(TRANSITION_MS)) +
        fadeIn(animationSpec = tween(TRANSITION_MS))

private fun zoomOutOfTube(): ExitTransition =
    scaleOut(targetScale = 1.1f, animationSpec = tween(TRANSITION_MS)) +
        fadeOut(animationSpec = tween(TRANSITION_MS))

/** Cross-fade between two black-background screens reads as "fade through black" — spec.md §8.5. */
private fun fadeThroughBlackIn(): EnterTransition = fadeIn(animationSpec = tween(TRANSITION_MS))
private fun fadeThroughBlackOut(): ExitTransition = fadeOut(animationSpec = tween(TRANSITION_MS))

/**
 * Sole owner of NavController (spec.md §8.2) — no composable below this one ever receives a
 * NavController reference. Screens expose event callbacks (onStartGame, onSplashDone,
 * onExitToMenu); this host is the only place that calls navigate()/popBackStack().
 */
@Composable
fun TempestNavHost(navController: NavHostController = rememberNavController()) {
    NavHost(navController = navController, startDestination = Route.Splash) {
        composable<Route.Splash> {
            SplashScreen(
                onSplashDone = {
                    navController.navigate(Route.Menu) {
                        popUpTo(Route.Splash) { inclusive = true }
                    }
                },
            )
        }

        composable<Route.Menu>(
            enterTransition = { fadeThroughBlackIn() },
            popEnterTransition = { fadeThroughBlackIn() },
        ) {
            MenuScreen(
                onStartGame = { startLevel ->
                    navController.navigate(Route.Game(startLevel)) {
                        launchSingleTop = true
                    }
                },
            )
        }

        composable<Route.Game>(
            enterTransition = { zoomIntoTube() },
            exitTransition = { zoomOutOfTube() },
            popExitTransition = { fadeThroughBlackOut() },
        ) { backStackEntry ->
            val route: Route.Game = backStackEntry.toRoute()
            GameScreen(
                startLevel = route.startLevel,
                onExitToMenu = {
                    navController.navigate(Route.Menu) {
                        popUpTo(Route.Menu) { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }
    }
}
