package com.example.tempest.presentation.game

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.tempest.domain.engine.LevelFactory

@Composable
fun GameScreen(
    startLevel: Int,
    viewModel: GameViewModel = viewModel(),
) {
    // startLevel is threaded through navigation (spec.md §8.1) but not yet consumed by the
    // reducer — GameState gains a `level` field and LevelFactory wiring in later phases (3/8),
    // and the real SkillStep picker that produces this value lands in Phase 9.
    val state by viewModel.state.collectAsState()

    Box(Modifier.fillMaxSize()) {
        // Tube renderer (background)
        TubeRenderer(
            web = LevelFactory.webFor(startLevel),
            modifier = Modifier.fillMaxSize(),
        )

        // Debug UI overlay (foreground)
        Column(Modifier.padding(24.dp)) {
            Text("status: ${state.status}")
            Text("frameCount: ${state.frameCount}")
            Button(onClick = { viewModel.onIntent(GameIntent.StartGame) }) {
                Text("Start")
            }
        }
    }
}
