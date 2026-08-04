package com.carlospinan.tempest.atari.presentation.nav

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
import com.carlospinan.tempest.atari.presentation.game.GameScreen
import com.carlospinan.tempest.atari.presentation.menu.CodexScreen
import com.carlospinan.tempest.atari.presentation.menu.CreditsScreen
import com.carlospinan.tempest.atari.presentation.menu.HighScoresScreen
import com.carlospinan.tempest.atari.presentation.menu.HowToPlayScreen
import com.carlospinan.tempest.atari.presentation.menu.MenuScreen
import com.carlospinan.tempest.atari.presentation.menu.SettingsScreen
import com.carlospinan.tempest.atari.presentation.splash.SplashScreen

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
                // Spokes are plain pushes: back from any of them returns to this hub, which is
                // what a player expects and needs no popUpTo shaping at all.
                onOpenHighScores = { navController.navigate(Route.HighScores) },
                onOpenHowToPlay = { navController.navigate(Route.HowToPlay) },
                onOpenCodex = { navController.navigate(Route.Codex) },
                onOpenSettings = { navController.navigate(Route.Settings) },
                onOpenCredits = { navController.navigate(Route.Credits) },
            )
        }

        // Each spoke gets the same fade, and each is handed a single onBack that pops one entry --
        // none of them ever sees the NavController itself (spec.md §8.2).
        composable<Route.HighScores>(
            enterTransition = { fadeThroughBlackIn() },
            popExitTransition = { fadeThroughBlackOut() },
        ) { HighScoresScreen(onBack = { navController.popBackStack() }) }

        composable<Route.HowToPlay>(
            enterTransition = { fadeThroughBlackIn() },
            popExitTransition = { fadeThroughBlackOut() },
        ) { HowToPlayScreen(onBack = { navController.popBackStack() }) }

        composable<Route.Codex>(
            enterTransition = { fadeThroughBlackIn() },
            popExitTransition = { fadeThroughBlackOut() },
        ) { CodexScreen(onBack = { navController.popBackStack() }) }

        composable<Route.Settings>(
            enterTransition = { fadeThroughBlackIn() },
            popExitTransition = { fadeThroughBlackOut() },
        ) { SettingsScreen(onBack = { navController.popBackStack() }) }

        composable<Route.Credits>(
            enterTransition = { fadeThroughBlackIn() },
            popExitTransition = { fadeThroughBlackOut() },
        ) { CreditsScreen(onBack = { navController.popBackStack() }) }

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
