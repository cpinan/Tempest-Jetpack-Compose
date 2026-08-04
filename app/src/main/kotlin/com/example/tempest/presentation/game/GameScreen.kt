package com.example.tempest.presentation.game

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun GameScreen(
    startLevel: Int,
    viewModel: GameViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsState()

    LaunchedEffect(startLevel) {
        viewModel.onIntent(GameIntent.StartGame(startLevel))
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
            modifier = Modifier.fillMaxSize(),
        )

        // Debug UI overlay (foreground)
        Column(Modifier.padding(24.dp)) {
            Text("status: ${state.status}")
            Text("frameCount: ${state.frameCount}")
            Text("playerLane: ${state.playerLane}")
            Button(onClick = { viewModel.onIntent(GameIntent.StartGame(startLevel)) }) {
                Text("Start")
            }
        }
    }
}
