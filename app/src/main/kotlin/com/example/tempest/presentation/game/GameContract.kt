package com.example.tempest.presentation.game

sealed interface GameIntent {
    data object StartGame : GameIntent
    data class Tick(val frameTimeNanos: Long) : GameIntent
}

data class GameState(
    val status: GameStatus = GameStatus.Playing,
    val frameCount: Long = 0,
)

enum class GameStatus { Playing, Paused, Warping, GameOver }

sealed interface GameEffect
// empty for now — Chapter 6 adds PlaySound, this stays a marker interface until then
