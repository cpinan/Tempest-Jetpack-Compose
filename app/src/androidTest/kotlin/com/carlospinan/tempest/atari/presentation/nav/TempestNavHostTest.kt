package com.carlospinan.tempest.atari.presentation.nav

import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.NavDestination
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.testing.TestNavHostController
import androidx.navigation.toRoute
import com.carlospinan.tempest.atari.presentation.uikit.TempestTheme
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
        // The Game destination runs an endless withFrameNanos loop, so Compose is never idle once
        // it is on screen and any auto-advancing wait times out. The test owns the clock instead.
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            TempestTheme {
                TempestNavHost(navController = navController)
            }
        }
    }

    /** Splash auto-advances after a 1.2s delay(); with a manual clock that is exact, not a race. */
    private fun advanceToMenu() {
        composeTestRule.mainClock.advanceTimeBy(1_500L)
        composeTestRule.waitForIdle()
    }

    @Test
    fun splashAutoAdvancesToMenuAndPopsSplashOffTheBackStack() {
        advanceToMenu()

        assertTrue(navController.currentDestination.isRoute("Route.Menu"))
        assertTrue(
            "Splash must be popped off (inclusive), not just navigated past",
            navController.currentBackStack.value.none { it.destination.isRoute("Route.Splash") },
        )
    }

    @Test
    fun startTapNavigatesToGameWithTheSelectedStartLevel() {
        advanceToMenu()

        // Assert the *contract* -- Game receives whatever level the Menu was showing -- rather than
        // a hardcoded 1. The SkillStep level is persisted in DataStore and survives between runs,
        // so any fixed expectation here is really an assertion about leftover device state. (An
        // earlier attempt deleted the DataStore file in @Before; that is unreliable because
        // DataStore caches in memory and can simply rewrite it.)
        val shownLevel = composeTestRule.onNodeWithText("SKILLSTEP LEVEL:", substring = true)
            .fetchSemanticsNode()
            .config[SemanticsProperties.Text]
            .first().text
            .substringAfterLast(' ')
            .toInt()

        composeTestRule.onNodeWithText("START").performClick()
        composeTestRule.mainClock.advanceTimeBy(600L)

        val gameEntry = navController.currentBackStackEntry!!
        val route: Route.Game = gameEntry.toRoute()
        assertEquals(shownLevel, route.startLevel)
    }

    @Test
    fun exitToMenuAfterGameOverPopsGameOffAndLeavesExactlyOneMenuEntry() {
        advanceToMenu()
        composeTestRule.onNodeWithText("START").performClick()
        composeTestRule.mainClock.advanceTimeBy(600L)

        // No input at all: fresh defaults spawn Flippers on the player's own starting lane, so they
        // climb straight into it. Driving the clock makes this exact game time rather than a race.
        repeat(30_000 / 16) { composeTestRule.mainClock.advanceTimeBy(16L) }

        composeTestRule.onNodeWithText("MENU").performClick()
        composeTestRule.mainClock.advanceTimeBy(600L)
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
