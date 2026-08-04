package com.example.tempest.domain.engine

import com.example.tempest.presentation.game.GameEffect
import com.example.tempest.presentation.game.GameIntent
import com.example.tempest.presentation.game.GameState
import com.example.tempest.presentation.game.GameStatus

object GameReducer {
    fun reduce(state: GameState, intent: GameIntent): Pair<GameState, List<GameEffect>> {
        return when (intent) {
            is GameIntent.StartGame -> {
                val web = LevelFactory.webFor(intent.startLevel)
                state.copy(status = GameStatus.Playing, web = web, playerLane = 0, dragAccumulatorDeg = 0f) to emptyList()
            }

            is GameIntent.Drag -> {
                val laneCount = state.web.vertices.size
                if (laneCount == 0) state to emptyList()  // no web loaded yet, no-op
                else {
                    val degreesPerLane = 360f / laneCount
                    var accumulator = state.dragAccumulatorDeg + intent.deltaAngleDeg
                    var lane = state.playerLane

                    while (accumulator >= degreesPerLane) {
                        if (!state.web.closed && lane == laneCount - 1) { accumulator = 0f; break }
                        accumulator -= degreesPerLane
                        lane = if (state.web.closed) (lane + 1).mod(laneCount) else lane + 1
                    }
                    while (accumulator <= -degreesPerLane) {
                        if (!state.web.closed && lane == 0) { accumulator = 0f; break }
                        accumulator += degreesPerLane
                        lane = if (state.web.closed) (lane - 1).mod(laneCount) else lane - 1
                    }

                    state.copy(playerLane = lane, dragAccumulatorDeg = accumulator) to emptyList()
                }
            }

            is GameIntent.Tick ->
                state.copy(frameCount = state.frameCount + 1) to emptyList()
        }
    }
}
