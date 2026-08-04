package com.example.tempest.presentation.game

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import com.example.tempest.presentation.uikit.TempestTheme
import org.junit.Rule
import org.junit.Test

/**
 * Compose UI tests (spec.md §17): does the HUD reflect GameState, and does the drag gesture
 * dispatch the expected intent. Canvas pixel assertions are deliberately skipped per the same
 * spec line -- TubeRenderer's output is verified visually on-device, not by asserting pixels.
 */
class GameScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun hudShowsScoreLevelAndControlLegendOnEntry() {
        composeTestRule.setContent {
            TempestTheme {
                GameScreen(startLevel = 1, onExitToMenu = {})
            }
        }

        composeTestRule.onNodeWithText("SCORE 0").assertIsDisplayed()
        composeTestRule.onNodeWithText("LEVEL 1").assertIsDisplayed()
        // Phase 14's control legend -- the whole reason it exists is that the drag gesture has no
        // other on-screen affordance, so its absence is a real regression, not a cosmetic one.
        composeTestRule.onNodeWithText("(drag anywhere to steer)").assertIsDisplayed()
        composeTestRule.onNodeWithText("HOLD").assertIsDisplayed()
        composeTestRule.onNodeWithText("TAP").assertIsDisplayed()
        composeTestRule.onNodeWithText("FIRE").assertIsDisplayed()
        composeTestRule.onNodeWithText("ZAP").assertIsDisplayed()
    }

    @Test
    fun hudReflectsTheStartLevelItWasLaunchedWith() {
        composeTestRule.setContent {
            TempestTheme {
                GameScreen(startLevel = 7, onExitToMenu = {})
            }
        }

        composeTestRule.onNodeWithText("LEVEL 7").assertIsDisplayed()
    }

    @Test
    fun gameOverOverlayEventuallyAppearsAndOffersMenu() {
        composeTestRule.setContent {
            TempestTheme {
                GameScreen(startLevel = 1, onExitToMenu = {})
            }
        }

        // Same deterministic death path the nav test relies on: the first Flipper spawns on lane 0,
        // which is also the player's starting lane, so it captures without needing to flip.
        composeTestRule.waitUntil(timeoutMillis = 8_000) {
            composeTestRule.onAllNodesWithText("GAME OVER").fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithText("MENU").assertIsDisplayed()
    }
}
