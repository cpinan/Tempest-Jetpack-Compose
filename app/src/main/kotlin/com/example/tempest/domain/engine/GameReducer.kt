package com.example.tempest.domain.engine

import com.example.tempest.presentation.game.GameEffect
import com.example.tempest.presentation.game.GameIntent
import com.example.tempest.presentation.game.GameState
import com.example.tempest.presentation.game.GameStatus

object GameReducer {
    fun reduce(state: GameState, intent: GameIntent): Pair<GameState, List<GameEffect>> =
        when (intent) {
            is GameIntent.StartGame ->
                state.copy(status = GameStatus.Playing) to emptyList()

            is GameIntent.Tick ->
                state.copy(frameCount = state.frameCount + 1) to emptyList()
        }
}
