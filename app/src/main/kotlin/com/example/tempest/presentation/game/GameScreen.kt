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

@Composable
fun GameScreen(viewModel: GameViewModel = viewModel()) {
    val state by viewModel.state.collectAsState()

    Column(Modifier.fillMaxSize().padding(24.dp)) {
        Text("status: ${state.status}")
        Text("frameCount: ${state.frameCount}")
        Button(onClick = { viewModel.onIntent(GameIntent.StartGame) }) {
            Text("Start")
        }
    }
}
