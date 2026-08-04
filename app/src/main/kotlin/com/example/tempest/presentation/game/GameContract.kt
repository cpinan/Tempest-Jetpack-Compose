package com.example.tempest.presentation.game

import com.example.tempest.domain.model.Enemy
import com.example.tempest.domain.model.Projectile
import com.example.tempest.domain.model.WebShape

/** Duration in seconds of the warp transition between levels (spec.md §8.6/§12). Public so both
 * GameReducer (countdown) and GameScreen/TubeRenderer (zoom-progress rendering) share one value. */
const val WARP_DURATION_SEC = 1.2f

sealed interface GameIntent {
    data class StartGame(val startLevel: Int, val highScoreAtStart: Int = 0) : GameIntent
    data class Drag(val deltaAngleDeg: Float) : GameIntent
    data object FireDown : GameIntent
    data object FireUp : GameIntent
    data class Tick(val frameTimeNanos: Long, val randomSeed: Int = 0) : GameIntent
    data class SubmitInitials(val initials: String) : GameIntent
    data object ExitToMenu : GameIntent
    data class ZapperPressed(val randomSeed: Int) : GameIntent
}

data class GameState(
    val status: GameStatus = GameStatus.Playing,
    val frameCount: Long = 0,
    val web: WebShape = WebShape.EMPTY,
    val level: Int = 1,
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
    val spikerSpawnTimerSec: Float = 2f,
    val nextSpikerSpawnLane: Int = 0,
    val fuseballSpawnTimerSec: Float = 3f,
    val nextFuseballSpawnLane: Int = 0,
    val pulsarSpawnTimerSec: Float = 4f,
    val nextPulsarSpawnLane: Int = 0,
    val tankerSpawnTimerSec: Float = 5f,
    val nextTankerSpawnLane: Int = 0,
    val spikes: Map<Int, Float> = emptyMap(),
    val enemiesSpawnedThisLevel: Int = 0,
    val warpTimerSec: Float = 0f,
    val highScoreAtStart: Int = 0,
    val isNewHighScore: Boolean = false,
    val zapperCharges: Int = 2,
)

enum class GameStatus { Playing, Paused, Warping, GameOver }

sealed interface GameEffect {
    data class SaveHighScore(val score: Int, val initials: String) : GameEffect
    data object RequestExitToMenu : GameEffect
    data object ZapperFiredAll : GameEffect
    data object ZapperFiredRandom : GameEffect
}
