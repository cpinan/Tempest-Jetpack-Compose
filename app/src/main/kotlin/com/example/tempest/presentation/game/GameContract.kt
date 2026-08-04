package com.example.tempest.presentation.game

import com.example.tempest.domain.model.WebShape

sealed interface GameIntent {
    data class StartGame(val startLevel: Int) : GameIntent
    data class Drag(val deltaAngleDeg: Float) : GameIntent
    data class Tick(val frameTimeNanos: Long) : GameIntent
}

data class GameState(
    val status: GameStatus = GameStatus.Playing,
    val frameCount: Long = 0,
    val web: WebShape = WebShape.EMPTY,
    val playerLane: Int = 0,
    val dragAccumulatorDeg: Float = 0f,
)

enum class GameStatus { Playing, Paused, Warping, GameOver }

sealed interface GameEffect
// empty for now — Chapter 6 adds PlaySound, this stays a marker interface until then
