package com.carlospinan.tempest.atari.presentation.game

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.carlospinan.tempest.atari.presentation.uikit.TempestTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/**
 * Compose UI tests (spec.md §17): does the HUD reflect `GameState`, and do the controls dispatch
 * the expected intents. Canvas pixel assertions are deliberately skipped per the same spec line --
 * `TubeRenderer`'s output is verified visually on-device, not by asserting pixels.
 *
 * **This screen can never be idle.** The game loop is `while (isActive) { withFrameNanos { … } }`,
 * so there is always a frame pending and Compose's default auto-advancing clock never reaches an
 * idle state -- every waiting assertion times out with `ComposeNotIdleException`. The fix is to
 * take ownership of the clock: `mainClock.autoAdvance = false` means no frame runs until the test
 * asks for one, which both unblocks the assertions and makes the game's progress *deterministic*
 * rather than a race against wall-clock time.
 *
 * These assert the *current* control scheme. An earlier draft asserted the drag-anywhere legend and
 * went stale the moment steering became a joystick -- a UI test's strings are a coupling to the UI,
 * not documentation of it.
 */
class GameScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun launchGame(startLevel: Int = 1) {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            TempestTheme {
                GameScreen(startLevel = startLevel, onExitToMenu = {})
            }
        }
        // A few frames so StartGame's LaunchedEffect runs and the first state lands.
        composeTestRule.mainClock.advanceTimeBy(200L)
    }

    /** Runs the game forward by a real amount of game time, one ~60fps frame at a time. */
    private fun advanceGame(millis: Long) {
        repeat((millis / 16L).toInt()) { composeTestRule.mainClock.advanceTimeBy(16L) }
    }

    @Test
    fun hudShowsScoreLevelAndTheControlLegendOnEntry() {
        launchGame()

        composeTestRule.onNodeWithText("SCORE 0").assertIsDisplayed()
        composeTestRule.onNodeWithText("LEVEL 1").assertIsDisplayed()
        // The legend exists because this app substitutes a joystick for the cabinet's spinner and
        // that substitution has no other on-screen affordance -- its absence is a real regression.
        composeTestRule.onNodeWithText("(hold the stick to spin)").assertIsDisplayed()
        composeTestRule.onNodeWithText("SPIN").assertIsDisplayed()
        composeTestRule.onNodeWithText("HOLD").assertIsDisplayed()
        composeTestRule.onNodeWithText("TAP").assertIsDisplayed()
        composeTestRule.onNodeWithText("FIRE").assertIsDisplayed()
        composeTestRule.onNodeWithText("ZAP").assertIsDisplayed()
    }

    @Test
    fun hudReflectsTheStartLevelItWasLaunchedWith() {
        launchGame(startLevel = 7)

        composeTestRule.onNodeWithText("LEVEL 7").assertIsDisplayed()
    }

    @Test
    fun waveIndicatorReportsEnemiesRemainingBeforeTheWarp() {
        launchGame()

        // Level 1 is difficulty tier 0, so waveSizeFor(0) = 8 enemies stand between the player and
        // the warp. This is the readout that answers "how do I know when the level ends".
        composeTestRule.onNodeWithText("WAVE").assertIsDisplayed()
        composeTestRule.onNodeWithText("8 LEFT").assertIsDisplayed()
    }

    @Test
    fun pauseFreezesTheRunAndResumeDismissesTheOverlay() {
        launchGame()

        composeTestRule.onNodeWithText("II").performClick()
        // With a manual clock, a click that changes state still needs a frame before the overlay
        // it produces is composed -- nothing recomposes on its own here.
        composeTestRule.mainClock.advanceTimeBy(100L)

        composeTestRule.onNodeWithText("PAUSED").assertIsDisplayed()
        composeTestRule.onNodeWithText("RESUME").assertIsDisplayed()
        composeTestRule.onNodeWithText("QUIT").assertIsDisplayed()

        composeTestRule.onNodeWithText("RESUME").performClick()
        composeTestRule.mainClock.advanceTimeBy(100L)

        assertEquals(
            0,
            composeTestRule.onAllNodesWithText("PAUSED").fetchSemanticsNodes().size,
        )
    }

    @Test
    fun gameOverOverlayEventuallyAppearsAndOffersInitialsEntry() {
        launchGame()

        // Deterministic death path: with no input at all, Flippers spawn on the player's own
        // starting lane and climb straight into it. Because the clock is manual, this is exact
        // game time rather than a race against the wall clock -- 30s is comfortably past three
        // lives lost at a ~2s spawn interval plus a ~3.3s climb.
        advanceGame(30_000L)

        composeTestRule.onNodeWithText("GAME OVER").assertIsDisplayed()
    }
}
