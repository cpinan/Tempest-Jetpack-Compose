package com.carlospinan.tempest.atari.presentation.game

import com.carlospinan.tempest.atari.domain.model.Enemy
import com.carlospinan.tempest.atari.domain.model.EnemyBullet
import com.carlospinan.tempest.atari.domain.model.Projectile
import com.carlospinan.tempest.atari.domain.model.WebShape

/** Duration in seconds of the warp transition between levels (spec.md §8.6/§12). Public so both
 * GameReducer (countdown) and GameScreen/TubeRenderer (zoom-progress rendering) share one value. */
const val WARP_DURATION_SEC = 2.2f

/** Seconds between enemy shots, shared across every enemy on the field. */
const val ENEMY_FIRE_INTERVAL_SEC = 1.6f

sealed interface GameIntent {
    data class StartGame(val startLevel: Int, val highScoreAtStart: Int = 0) : GameIntent
    data class Drag(val deltaAngleDeg: Float) : GameIntent
    data object FireDown : GameIntent
    data object FireUp : GameIntent
    data class Tick(val frameTimeNanos: Long, val randomSeed: Int = 0) : GameIntent
    data class SubmitInitials(val initials: String) : GameIntent
    data object ExitToMenu : GameIntent
    data class ZapperPressed(val randomSeed: Int) : GameIntent

    /** Freeze/unfreeze a run. GameStatus.Paused has existed (and correctly short-circuited Tick)
     * since Phase 9a, but nothing could produce it until now -- on mobile a call or a notification
     * mid-run deserves a freeze, not a death. */
    data object TogglePause : GameIntent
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
    /** How many more enemies (of any type) may still spawn this level, tier-scaled at level start
     * (see GameReducer.waveSizeFor). All 5 per-type spawners share this one budget -- without it
     * they'd spawn forever in parallel and the field could never actually go empty, so a level
     * could never be cleared. Defaults to 0 (already exhausted) so hand-built GameState fixtures
     * in tests don't need to know about it unless they're specifically testing wave behavior. */
    val waveEnemiesRemaining: Int = 0,
    /** The wave's size at the start of this level -- the denominator the HUD's progress bar needs.
     * Kept alongside waveEnemiesRemaining rather than recomputed, so the readout stays correct even
     * though Tanker splits can add enemies the original budget never counted. */
    val waveTotalThisLevel: Int = 0,
    /** Shots currently in flight from enemies toward the player. Separate from `projectiles`
     * because they travel the opposite direction and are owned by the other side. */
    val enemyBullets: List<EnemyBullet> = emptyList(),
    val nextEnemyBulletId: Long = 0L,
    /** One shared countdown for the whole enemy side, not a per-enemy cooldown -- the arcade gates
     * enemy fire globally so the screen never fills with shots regardless of enemy count. */
    val enemyFireTimerSec: Float = ENEMY_FIRE_INTERVAL_SEC,
    /** How far down the tube the player has dived during a warp: 1f at the rim, 0f at the far end.
     * Only meaningful while `status == Warping`. */
    val warpPlayerDepth: Float = 1f,
    /** One clock driving every Pulsar on the field, so they flash in unison instead of drifting
     * apart by spawn time. The arcade syncs them globally; a lane full of independently-phased
     * Pulsars is unreadable. */
    val pulsarPhaseSec: Float = 0f,
    val warpTimerSec: Float = 0f,
    val highScoreAtStart: Int = 0,
    val isNewHighScore: Boolean = false,
    val zapperCharges: Int = 2,
)

enum class GameStatus { Playing, Paused, Warping, GameOver }

/** Every distinct sound cue in the game (spec.md §14). `SoundEngine` maps each of these to an
 * actual tone/sample; the reducer only ever names *which* event happened, never how it sounds. */
enum class SoundId {
    Fire,
    EnemyDestroyedFlipper,
    EnemyDestroyedSpiker,
    EnemyDestroyedFuseball,
    EnemyDestroyedPulsar,
    EnemyDestroyedTanker,
    SpikeHit,
    Warp,
    SuperzapperFull,
    SuperzapperRandom,
    PulsarCharge,
    FuseballJump,
    LevelClear,
    GameOver,
    PlayerCapture,
}

/** Haptics are scoped narrower than sound (development_plan.md Phase 13): capture/death and
 * zapper use only, not every sound event. */
enum class HapticPattern {
    Capture,
    Zapper,
}

sealed interface GameEffect {
    data class SaveHighScore(val score: Int, val initials: String) : GameEffect
    data object RequestExitToMenu : GameEffect
    data object ZapperFiredAll : GameEffect
    data object ZapperFiredRandom : GameEffect
    data class PlaySound(val id: SoundId) : GameEffect
    data class Vibrate(val pattern: HapticPattern) : GameEffect

    /**
     * Something blew up at a place in the tube. The reducer names *what happened and where*, in its
     * own lane/depth coordinates; the UI decides whether that is particles, a flash or nothing at
     * all -- the same division of labour [PlaySound] has had since Chapter 13.
     */
    data class Burst(val lane: Int, val depth: Float, val kind: BurstKind) : GameEffect

    /**
     * Ask the camera to shake. [intensity] is a 0..1 severity, deliberately not a pixel count:
     * pixels are a rendering decision and the reducer has no business knowing the screen size.
     */
    data class Shake(val intensity: Float) : GameEffect
}

/** What kind of burst happened, so the UI can pick a colour and a scale for it. */
enum class BurstKind { Enemy, Player, Spike }
