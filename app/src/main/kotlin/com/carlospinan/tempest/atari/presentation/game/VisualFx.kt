package com.carlospinan.tempest.atari.presentation.game

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.carlospinan.tempest.atari.presentation.uikit.TempestColors
import kotlin.math.cos
import kotlin.math.sin

/**
 * Purely decorative feedback -- particle bursts and camera shake -- driven entirely by
 * [GameEffect.Burst] and [GameEffect.Shake].
 *
 * The split is the same one sound has had since Chapter 13: the reducer says *what happened and
 * where*, in its own lane/depth coordinates, and this layer decides what that looks like. Nothing
 * here feeds back into gameplay, so a dropped or throttled particle can never change the outcome of
 * a run -- which is exactly why it is safe to keep it out of `GameState` entirely.
 */

/** How long each kind of burst lives, in seconds. */
private const val ENEMY_BURST_LIFE = 0.45f
private const val PLAYER_BURST_LIFE = 0.9f
private const val SPIKE_BURST_LIFE = 0.28f

/** Shards per burst. A player death is the loudest event in the game and looks it. */
private const val ENEMY_SHARDS = 10
private const val PLAYER_SHARDS = 18
private const val SPIKE_SHARDS = 6

/** Seconds a shake takes to decay to nothing. */
private const val SHAKE_DURATION = 0.42f

/** Peak displacement at intensity 1.0, as a fraction of the screen's smaller dimension. */
private const val SHAKE_MAX_FRACTION = 0.022f

/** How fast the shake oscillates, in radians/sec. High enough to read as an impact, not a wobble. */
private const val SHAKE_FREQUENCY = 58f

/**
 * One in-flight burst. Advanced by age only -- shard directions are *derived* from [id], not stored
 * and not random, so a burst renders identically on every frame it survives and nothing has to be
 * carried between frames beyond a float.
 */
data class BurstFx(
    val id: Long,
    val lane: Int,
    val depth: Float,
    val kind: BurstKind,
    val ageSec: Float = 0f,
) {
    val lifeSec: Float
        get() = when (kind) {
            BurstKind.Enemy -> ENEMY_BURST_LIFE
            BurstKind.Player -> PLAYER_BURST_LIFE
            BurstKind.Spike -> SPIKE_BURST_LIFE
        }

    val shardCount: Int
        get() = when (kind) {
            BurstKind.Enemy -> ENEMY_SHARDS
            BurstKind.Player -> PLAYER_SHARDS
            BurstKind.Spike -> SPIKE_SHARDS
        }

    val color: Color
        get() = when (kind) {
            BurstKind.Enemy -> TempestColors.Amber
            BurstKind.Player -> TempestColors.Magenta
            BurstKind.Spike -> TempestColors.CyanDim
        }

    /** 0 at spawn, 1 when it should be dropped. */
    val progress: Float get() = (ageSec / lifeSec).coerceIn(0f, 1f)

    val isExpired: Boolean get() = ageSec >= lifeSec

    /**
     * Direction and relative speed of shard [index], derived deterministically from [id] so the
     * renderer stays a pure function of state. Shards are spread evenly and then jittered, which
     * looks scattered without ever leaving a visible gap the way pure randomness does.
     */
    fun shard(index: Int): Pair<Offset, Float> {
        val jitter = hashUnit(id * 31 + index)
        val angle = ((index + 0.5f) / shardCount + 0.12f * (jitter - 0.5f)) * TWO_PI
        val speed = 0.65f + 0.35f * hashUnit(id * 17 + index * 7)
        return Offset(cos(angle), sin(angle)) to speed
    }
}

private const val TWO_PI = 6.2831855f

/** Cheap deterministic 0..1 hash. Not statistically good; it only has to look unpatterned. */
private fun hashUnit(seed: Long): Float {
    var x = seed * -7046029254386353131L
    x = x xor (x ushr 32)
    return ((x and 0xFFFF).toFloat() / 65535f)
}

/**
 * Mutable holder for everything decorative on screen. Lives in the composition, never in
 * [GameState] -- it is frame-rate-dependent, non-deterministic in lifetime, and irrelevant to
 * replay or test.
 */
class VisualFxState {
    private val _bursts = mutableStateListOf<BurstFx>()
    val bursts: List<BurstFx> get() = _bursts

    private var nextBurstId = 0L

    /** Remaining shake time, counting down. */
    var shakeRemainingSec by mutableFloatStateOf(0f)
        private set

    /** Severity of the shake currently running, 0..1. */
    var shakeIntensity by mutableFloatStateOf(0f)
        private set

    /**
     * Hard ceiling on simultaneous bursts. A superzapper full-clear emits one per enemy in a single
     * tick, so this is a real case, not a theoretical one. Oldest are dropped first.
     */
    private val maxBursts = 24

    fun addBurst(lane: Int, depth: Float, kind: BurstKind) {
        if (_bursts.size >= maxBursts) _bursts.removeAt(0)
        _bursts += BurstFx(id = nextBurstId++, lane = lane, depth = depth, kind = kind)
    }

    /** A stronger shake replaces a weaker one in progress; a weaker one never interrupts. */
    fun addShake(intensity: Float) {
        if (intensity >= shakeIntensity || shakeRemainingSec <= 0f) {
            shakeIntensity = intensity.coerceIn(0f, 1f)
            shakeRemainingSec = SHAKE_DURATION
        }
    }

    /** Advance every effect by one frame and drop what has finished. */
    fun advance(dtSec: Float) {
        if (dtSec <= 0f) return
        if (_bursts.isNotEmpty()) {
            for (i in _bursts.indices.reversed()) {
                val next = _bursts[i].copy(ageSec = _bursts[i].ageSec + dtSec)
                if (next.isExpired) _bursts.removeAt(i) else _bursts[i] = next
            }
        }
        if (shakeRemainingSec > 0f) {
            shakeRemainingSec = (shakeRemainingSec - dtSec).coerceAtLeast(0f)
            if (shakeRemainingSec == 0f) shakeIntensity = 0f
        }
    }

    /** Wipe everything -- used on a new run so a death's debris doesn't survive into the next game. */
    fun clear() {
        _bursts.clear()
        shakeRemainingSec = 0f
        shakeIntensity = 0f
    }

    /**
     * Current camera displacement in pixels. Decays with the remaining time and oscillates on two
     * different frequencies per axis, so it reads as a jolt rather than a circular wobble.
     *
     * [elapsedSec] is wall time since the screen appeared -- only its *phase* matters.
     */
    fun shakeOffset(elapsedSec: Float, minDimensionPx: Float): Offset {
        if (shakeRemainingSec <= 0f || shakeIntensity <= 0f) return Offset.Zero
        val decay = shakeRemainingSec / SHAKE_DURATION
        val amplitude = minDimensionPx * SHAKE_MAX_FRACTION * shakeIntensity * decay * decay
        return Offset(
            cos(elapsedSec * SHAKE_FREQUENCY) * amplitude,
            sin(elapsedSec * SHAKE_FREQUENCY * 1.37f) * amplitude,
        )
    }
}
