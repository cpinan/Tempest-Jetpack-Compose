package com.example.tempest.presentation.game

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.tempest.presentation.uikit.TempestColors
import kotlinx.coroutines.isActive

@Composable
fun GameScreen(
    startLevel: Int,
    viewModel: GameViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsState()

    LaunchedEffect(startLevel) {
        viewModel.onIntent(GameIntent.StartGame(startLevel))
    }

    // Game loop: one Tick per Compose frame, synced to the display's frame clock (spec.md §11) —
    // not a fixed delay(), so the reducer's dt computation reflects actual elapsed frame time.
    LaunchedEffect(Unit) {
        while (isActive) {
            withFrameNanos { frameTimeNanos ->
                viewModel.onIntent(GameIntent.Tick(frameTimeNanos))
            }
        }
    }

    val warpProgress = if (state.status == GameStatus.Warping) {
        1f - (state.warpTimerSec / WARP_DURATION_SEC).coerceIn(0f, 1f)
    } else {
        0f
    }

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    viewModel.onIntent(GameIntent.Drag(deltaAngleDeg = -dragAmount.x * 0.5f))
                }
            }
    ) {
        // Tube renderer (background)
        TubeRenderer(
            web = state.web,
            playerLane = state.playerLane,
            projectiles = state.projectiles,
            enemies = state.enemies,
            spikes = state.spikes,
            warpProgress = warpProgress,
            modifier = Modifier.fillMaxSize(),
        )

        // Debug UI overlay (foreground)
        Column(Modifier.padding(24.dp)) {
            Text("status: ${state.status}")
            Text("level: ${state.level}")
            Text("frameCount: ${state.frameCount}")
            Text("playerLane: ${state.playerLane}")
            Text("projectiles: ${state.projectiles.size}")
            Text("score: ${state.score}")
            Text("lives: ${state.lives}")
            Text("spikes: ${state.spikes.values.count { it > 0f }}")
            Button(onClick = { viewModel.onIntent(GameIntent.StartGame(startLevel)) }) {
                Text("Start")
            }
        }

        // Fire button (bottom-right corner) — real press-and-hold, not a tap-to-toggle:
        // fires while the finger is down, stops the instant it lifts, matching the arcade's
        // "hold to fire" behavior (spec.md §7/§10).
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(32.dp)
                .size(72.dp)
                .background(TempestColors.Green, shape = CircleShape)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitFirstDown()
                            viewModel.onIntent(GameIntent.FireDown)
                            waitForUpOrCancellation()
                            viewModel.onIntent(GameIntent.FireUp)
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Text("FIRE")
        }
    }
}
