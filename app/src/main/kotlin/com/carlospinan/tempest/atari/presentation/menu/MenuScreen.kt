package com.carlospinan.tempest.atari.presentation.menu

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carlospinan.tempest.atari.data.datastore.HighScoreDataStoreImpl
import com.carlospinan.tempest.atari.presentation.uikit.TempestColors
import com.carlospinan.tempest.atari.presentation.uikit.VectorButton
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val DEGREES_PER_LEVEL_STEP = 15f
private const val MIN_SKILLSTEP_LEVEL = 1
private const val MAX_SKILLSTEP_LEVEL = 99

/**
 * SkillStep starting-level picker (spec.md §2/§8.6): reuses the same drag-rotation gesture as
 * in-game lane movement (Chapter 4), but steps a plain Int up/down instead of snapping to a
 * WebShape's lanes -- no lane count or wraparound here, just a clamped 1..99 range.
 */
@Composable
fun MenuScreen(
    onStartGame: (startLevel: Int) -> Unit,
    onOpenHighScores: () -> Unit = {},
    onOpenHowToPlay: () -> Unit = {},
    onOpenCodex: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenCredits: () -> Unit = {},
) {
    val context = LocalContext.current
    val repository = remember { HighScoreDataStoreImpl(context.applicationContext) }
    val scope = rememberCoroutineScope()

    val highScore by repository.highScore.collectAsState(initial = 0)

    var selectedLevel by remember { mutableIntStateOf(MIN_SKILLSTEP_LEVEL) }
    LaunchedEffect(Unit) {
        selectedLevel = repository.lastSkillStepLevel.first()
    }
    // Specialized primitive state, not mutableStateOf: both of these are written on every
    // frame of a drag, and the generic form boxes on each write.
    var dragAccumulatorDeg by remember { mutableFloatStateOf(0f) }

    // Scrolls, rather than centring a fixed-height column in whatever space happens to exist. The
    // hub was the one screen that never did -- every spoke has scrolled via ScreenScaffold all
    // along -- and it dropped SETTINGS and CREDITS off the bottom on a short viewport. A large
    // accessibility font scale does the same thing on an ordinary portrait phone.
    //
    // The gesture is now explicitly horizontal-only. detectDragGestures fires on any direction and
    // this handler then read only `dragAmount.x`, which was harmless while nothing else wanted
    // vertical drags; adding a scroll to the same subtree would have made the two fight over every
    // gesture.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 24.dp)
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, dragAmount ->
                    change.consume()
                    dragAccumulatorDeg += -dragAmount * 0.5f
                    while (dragAccumulatorDeg >= DEGREES_PER_LEVEL_STEP) {
                        dragAccumulatorDeg -= DEGREES_PER_LEVEL_STEP
                        selectedLevel = (selectedLevel + 1).coerceAtMost(MAX_SKILLSTEP_LEVEL)
                    }
                    while (dragAccumulatorDeg <= -DEGREES_PER_LEVEL_STEP) {
                        dragAccumulatorDeg += DEGREES_PER_LEVEL_STEP
                        selectedLevel = (selectedLevel - 1).coerceAtLeast(MIN_SKILLSTEP_LEVEL)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(32.dp),
        ) {
            BasicText(
                text = "TEMPEST",
                style = TextStyle(
                    color = TempestColors.Cyan,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 28.sp,
                    letterSpacing = 6.sp,
                ),
            )
            BasicText(
                text = "HIGH SCORE: $highScore",
                style = TextStyle(
                    color = TempestColors.InkDim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    letterSpacing = 2.sp,
                ),
            )
            BasicText(
                text = "SKILLSTEP LEVEL: $selectedLevel",
                style = TextStyle(
                    color = TempestColors.Ink,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 15.sp,
                    letterSpacing = 2.sp,
                ),
            )
            BasicText(
                text = "(drag anywhere to change)",
                style = TextStyle(
                    color = TempestColors.InkFaint,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                ),
            )
            VectorButton(
                text = "START",
                onClick = {
                    scope.launch { repository.saveLastSkillStepLevel(selectedLevel) }
                    onStartGame(selectedLevel)
                },
            )

            // Menu spokes. Every one is a leaf that comes straight back here, so the hub stays the
            // only place the player ever has to navigate from (spec.md §8.1's small graph).
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MenuLink("HIGH SCORES", onOpenHighScores)
                MenuLink("HOW TO PLAY", onOpenHowToPlay)
                MenuLink("ENEMY CODEX", onOpenCodex)
                MenuLink("SETTINGS", onOpenSettings)
                MenuLink("CREDITS", onOpenCredits)
            }
        }
    }
}

/** Secondary menu entry: deliberately quieter than START, which stays the one primary action. */
@Composable
private fun MenuLink(text: String, onClick: () -> Unit) {
    BasicText(
        text = text,
        modifier = Modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(vertical = 6.dp, horizontal = 12.dp),
        style = TextStyle(
            color = TempestColors.InkDim,
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp,
            letterSpacing = 3.sp,
        ),
    )
}
