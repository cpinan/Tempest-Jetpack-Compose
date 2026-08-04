package com.example.tempest.presentation.game

import com.example.tempest.domain.model.Enemy
import com.example.tempest.domain.model.Projectile
import com.example.tempest.domain.model.WebShape

sealed interface GameIntent {
    data class StartGame(val startLevel: Int) : GameIntent
    data class Drag(val deltaAngleDeg: Float) : GameIntent
    data object FireDown : GameIntent
    data object FireUp : GameIntent
    data class Tick(val frameTimeNanos: Long) : GameIntent
}

data class GameState(
    val status: GameStatus = GameStatus.Playing,
    val frameCount: Long = 0,
    val web: WebShape = WebShape.EMPTY,
    val playerLane: Int = 0,
    val dragAccumulatorDeg: Float = 0f,
    val isFiring: Boolean = false,
    val projectiles: List<Projectile> = emptyList(),
    val fireCooldownSec: Float = 0f,
    val lastFrameTimeNanos: Long = 0L,
    val nextProjectileId: Long = 0L,
    val enemies: List<Enemy> = emptyList(),
    val lives: Int = 3,
    val score: Int = 0,
    val enemySpawnTimerSec: Float = 1f,
    val nextEnemyId: Long = 0L,
    val nextSpawnLane: Int = 0,
    val spikes: Map<Int, Float> = emptyMap(),  // laneIndex -> length 0f..1f, grown from center
)

enum class GameStatus { Playing, Paused, Warping, GameOver }

sealed interface GameEffect
// empty for now — Chapter 6 adds PlaySound, this stays a marker interface until then
