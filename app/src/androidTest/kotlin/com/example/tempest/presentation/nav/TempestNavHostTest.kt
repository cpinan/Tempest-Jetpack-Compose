package com.example.tempest.presentation.nav

import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.NavDestination
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.testing.TestNavHostController
import androidx.navigation.toRoute
import com.example.tempest.presentation.uikit.TempestTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Type-safe `composable<Route.X>` destinations get their generated route string from the route
 * class's fully-qualified name (plus `/{arg}` placeholders for any arguments), so a suffix match on
 * the simple nested name identifies a destination without depending on the exact shape of
 * navigation's reified `hasRoute` overloads, which differ between 2.8.x point releases.
 */
private fun NavDestination?.isRoute(simpleName: String): Boolean =
    this?.route?.substringBefore('/')?.endsWith(simpleName) == true

/**
 * Nav-side smoke tests (spec.md §17/§8.3): does each transition in the stack-shaping table
 * actually happen, not full gameplay coverage -- "the nav host itself is thin glue, not
 * logic-heavy." One test per row of §8.3's table.
 */
class TempestNavHostTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var navController: TestNavHostController

    @Before
    fun setUp() {
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            TempestTheme {
                TempestNavHost(navController = navController)
            }
        }
    }

    @Test
    fun splashAutoAdvancesToMenuAndPopsSplashOffTheBackStack() {
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            navController.currentDestination.isRoute("Route.Menu")
        }

        assertTrue(navController.currentDestination.isRoute("Route.Menu"))
        assertTrue(
            "Splash must be popped off (inclusive), not just navigated past",
            navController.currentBackStack.value.none { it.destination.isRoute("Route.Splash") },
        )
    }

    @Test
    fun startTapNavigatesToGameWithTheSelectedStartLevel() {
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            navController.currentDestination.isRoute("Route.Menu")
        }

        composeTestRule.onNodeWithText("START").performClick()

        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            navController.currentDestination.isRoute("Route.Game")
        }

        val gameEntry = navController.currentBackStackEntry!!
        val route: Route.Game = gameEntry.toRoute()
        assertEquals(1, route.startLevel)  // fresh app data -> default SkillStep level 1
    }

    @Test
    fun exitToMenuAfterGameOverPopsGameOffAndLeavesExactlyOneMenuEntry() {
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            navController.currentDestination.isRoute("Route.Menu")
        }
        composeTestRule.onNodeWithText("START").performClick()
        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            navController.currentDestination.isRoute("Route.Game")
        }

        // No input at all: GameState's fresh defaults spawn the first Flipper on lane 0 (the
        // player's own starting lane), so it climbs straight up and captures without needing to
        // flip lanes -- a deterministic, fast path to GameOver (~1s spawn delay + ~3.3s climb),
        // not a "hope something kills the player eventually" wait.
        composeTestRule.waitUntil(timeoutMillis = 8_000) {
            composeTestRule.onAllNodesWithText("GAME OVER").fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithText("MENU").performClick()

        composeTestRule.waitUntil(timeoutMillis = 3_000) {
            navController.currentDestination.isRoute("Route.Menu")
        }
        val backStack = navController.currentBackStack.value
        assertTrue(
            "Game must be popped off entirely, not just left below Menu",
            backStack.none { it.destination.isRoute("Route.Game") },
        )
        assertEquals(
            "popUpTo(Menu){inclusive=true} must leave exactly one Menu entry, not stack a second one",
            1,
            backStack.count { it.destination.isRoute("Route.Menu") },
        )
    }
}
