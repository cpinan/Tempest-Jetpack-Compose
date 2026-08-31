package com.carlospinan.tempest.atari.domain.engine

import com.carlospinan.tempest.atari.domain.model.Enemy
import com.carlospinan.tempest.atari.domain.model.EnemyBullet
import com.carlospinan.tempest.atari.domain.model.Projectile
import com.carlospinan.tempest.atari.domain.model.PulsarPulseState
import com.carlospinan.tempest.atari.domain.model.TankerCargo
import com.carlospinan.tempest.atari.presentation.game.BurstKind
import com.carlospinan.tempest.atari.presentation.game.GameEffect
import com.carlospinan.tempest.atari.presentation.game.GameIntent
import com.carlospinan.tempest.atari.presentation.game.GameState
import com.carlospinan.tempest.atari.presentation.game.GameStatus
import com.carlospinan.tempest.atari.presentation.game.HapticPattern
import com.carlospinan.tempest.atari.presentation.game.SoundId
import com.carlospinan.tempest.atari.presentation.game.ENEMY_FIRE_INTERVAL_SEC
import com.carlospinan.tempest.atari.presentation.game.WARP_DURATION_SEC

private const val FLIPPER_SPEED = 0.3f          // depth/sec -> ~3.3s center-to-rim climb
private const val FLIP_THRESHOLD_DEPTH = 0.85f  // "near the rim" -- eligible to flip lanes
private const val FLIP_COOLDOWN_SEC = 0.6f
private const val SPAWN_INTERVAL_SEC = 2.0f
private const val COLLISION_TOLERANCE = 0.08f
private const val FLIPPER_SCORE = 150
private const val SPIKE_DEATH_THRESHOLD = 0.95f
private const val SPIKE_GROWTH_RATE = 0.05f      // depth/sec -> ~20s to fully grow
private const val SPIKE_SEGMENT_LENGTH = 0.15f   // shrink per shot
private const val SPIKE_SHOOT_SCORE = 10
private const val SPIKER_SPEED = 0.25f           // depth/sec climb/retreat rate
private const val SPIKER_SPAWN_INTERVAL_SEC = 3.5f
private const val SPIKER_SCORE = 50
private const val FUSEBALL_SPEED = 0.35f          // depth/sec climb rate
private const val FUSEBALL_JUMP_COOLDOWN_SEC = 0.8f
private const val FUSEBALL_SPAWN_INTERVAL_SEC = 4f
private const val FUSEBALL_SCORE = 50
private const val PULSAR_SPAWN_DEPTH = 0.6f       // fixed position, never changes after spawn
private const val PULSAR_IDLE_SEC = 2f
private const val PULSAR_CHARGE_SEC = 1f          // readable telegraph before discharge
private const val PULSAR_DISCHARGE_SEC = 0.5f
private const val PULSAR_SPAWN_INTERVAL_SEC = 5f
private const val PULSAR_SCORE = 200
private const val TANKER_SPEED = 0.15f            // depth/sec -- "slowly advances"
private const val TANKER_SPAWN_INTERVAL_SEC = 6f
private const val TANKER_SCORE = 100
private const val LEVEL_CLEAR_SCORE_PER_LEVEL = 1000
private const val SUPERZAPPER_FULL_CLEAR_SCORE_PER_ENEMY = 50
private const val SUPERZAPPER_RANDOM_KILL_SCORE = 100
private const val EXTRA_LIFE_SCORE_THRESHOLD = 10_000
private const val MAX_LIVES = 6

// Enemy fire (reference: Tempest 2000's `alienfire`). Deliberately constrained rather than
// "every enemy shoots whenever it likes":
//  - one shared timer for the whole enemy side, so shot volume doesn't scale with enemy count
//  - only Flippers and Spikers fire at all
//  - only from the far part of the tube, never right on top of the player
//  - slower than the player's own shots, and destructible by them
private const val ENEMY_BULLET_SPEED = 1.4f          // ~43% of the player's 3.33
private const val ENEMY_FIRE_MAX_DEPTH = 0.62f       // can't fire close to the rim
private const val ENEMY_BULLET_COLLISION_TOLERANCE = 0.10f
/** Enemies hold their fire for the first couple of levels. The reference lets them shoot from
 * level 1, but this project introduces every other threat by level, and an unarmed opening level
 * is what makes the controls learnable before the tube starts shooting back. */
private const val ENEMY_FIRE_INTRO_LEVEL = 3
/** How long a Flipper spends crossing between lanes, invulnerable throughout. */
private const val FLIP_DURATION_SEC = 0.22f
/** How long a Fuseball spends crossing between lane rails. */
private const val FUSEBALL_CROSS_DURATION_SEC = 0.45f
/** Fuseballs can only be shot during the middle 60% of a crossing. */
private const val FUSEBALL_VULNERABLE_FROM = 0.2f
private const val FUSEBALL_VULNERABLE_TO = 0.8f
/** Pulsars climb rather than sitting at a fixed depth. */
private const val PULSAR_SPEED = 0.09f
/**
 * The opening levels run the whole cast slower than nominal. The arcade introduces enemy *types*
 * gradually (see the intro-level constants below) but every type it has introduced already moves at
 * full speed from level 1, which leaves no room to learn the steering before the tube is on top of
 * you. Level 1 climbs at [OPENING_SPEED_SCALE]; the ramp reaches full speed at [FULL_SPEED_LEVEL].
 *
 * This scales *movement only* -- spawn intervals, fire rates and wave size are untouched, so the
 * opening is slower without being emptier.
 */
private const val OPENING_SPEED_SCALE = 0.55f
private const val FULL_SPEED_LEVEL = 9

private fun openingSpeedScaleFor(level: Int): Float = when {
    level <= 1 -> OPENING_SPEED_SCALE
    level >= FULL_SPEED_LEVEL -> 1f
    else -> OPENING_SPEED_SCALE +
        (1f - OPENING_SPEED_SCALE) * (level - 1) / (FULL_SPEED_LEVEL - 1).toFloat()
}

/**
 * Severity of the camera shake on losing a life, on [GameEffect.Shake]'s 0..1 scale. A near-maximum
 * value because this is the only event that uses it -- every other impact is a burst and a sound.
 * Shake used for anything smaller stops meaning "you were hit".
 */
private const val PLAYER_DEATH_SHAKE = 0.85f

/** Enemy speeds ease in over the opening levels, then ramp with difficulty tier from there. */
private fun speedScaleFor(level: Int): Float =
    openingSpeedScaleFor(level) * (1f + 0.15f * LevelFactory.difficultyTierFor(level).coerceAtMost(4))

/** True while a Flipper is mid-flip or a Fuseball is riding a rail -- both are untouchable then. */
private fun isInvulnerable(enemy: Enemy): Boolean = when (enemy) {
    is Enemy.Flipper -> enemy.flipRemaining > 0f
    is Enemy.Fuseball ->
        enemy.crossProgress < FUSEBALL_VULNERABLE_FROM || enemy.crossProgress > FUSEBALL_VULNERABLE_TO
    else -> false
}

/** Concurrent enemy shots allowed, rising with level and hard-capped. */
private fun maxEnemyBulletsFor(level: Int): Int = minOf(3, level / 8) + 1

// Arcade introduction levels: the cast arrives gradually rather than all five types from level 1.
// Gating spawns on these is what makes the opening levels teachable instead of overwhelming.
private const val TANKER_INTRO_LEVEL = 3            // Flipper tankers
private const val SPIKER_INTRO_LEVEL = 4
private const val FUSEBALL_INTRO_LEVEL = 11
private const val PULSAR_INTRO_LEVEL = 17
private const val FUSEBALL_TANKER_INTRO_LEVEL = 33
private const val PULSAR_TANKER_INTRO_LEVEL = 41

object GameReducer {
    private fun stepTowardPlayer(currentLane: Int, playerLane: Int, laneCount: Int): Int {
        if (currentLane == playerLane) return currentLane
        val forwardDist = (playerLane - currentLane).mod(laneCount)
        val backwardDist = (currentLane - playerLane).mod(laneCount)
        return if (forwardDist <= backwardDist) (currentLane + 1).mod(laneCount) else (currentLane - 1).mod(laneCount)
    }

    /** Shortest lane distance between two lanes, respecting the web's topology -- wraparound on a
     * closed web, plain difference on an open one. Same distance concept `stepTowardPlayer` uses. */
    private fun laneDistance(laneA: Int, laneB: Int, laneCount: Int, closed: Boolean): Int {
        return if (closed) {
            minOf((laneA - laneB).mod(laneCount), (laneB - laneA).mod(laneCount))
        } else {
            kotlin.math.abs(laneA - laneB)
        }
    }

    /** Score awarded for destroying an enemy (spec.md §13). Extend this with a new branch whenever
     * a new Enemy subtype is added -- the compiler will force it via exhaustiveness. */
    private fun scoreFor(enemy: Enemy): Int = when (enemy) {
        is Enemy.Flipper -> FLIPPER_SCORE
        is Enemy.Spiker -> SPIKER_SCORE
        is Enemy.Fuseball -> FUSEBALL_SCORE
        is Enemy.Pulsar -> PULSAR_SCORE
        is Enemy.Tanker -> TANKER_SCORE
    }

    /** How many extra lives score crossing EXTRA_LIFE_SCORE_THRESHOLD-pt multiples earns between
     * oldScore and newScore (spec.md §13) -- e.g. 9,900 -> 10,100 earns exactly 1, not one life per
     * point crossed, and 9,900 -> 20,100 earns 2 in one jump. Pure function of both scores so it
     * works identically whether the score changed via the Tick pipeline's enemy/spike/warp-clear
     * scoring or a superzapper bonus -- callers still need to cap the result themselves
     * (MAX_LIVES), since the right cap-or-not behavior differs by call site (Tick suppresses the
     * award entirely on the tick that ends the game). */
    private fun extraLivesEarned(oldScore: Int, newScore: Int): Int =
        (newScore / EXTRA_LIFE_SCORE_THRESHOLD) - (oldScore / EXTRA_LIFE_SCORE_THRESHOLD)

    /** Sound played when an enemy is destroyed (spec.md §14) -- same exhaustive per-type dispatch
     * pattern as scoreFor(), extend both together when a new Enemy subtype is added. */
    private fun soundFor(enemy: Enemy): SoundId = when (enemy) {
        is Enemy.Flipper -> SoundId.EnemyDestroyedFlipper
        is Enemy.Spiker -> SoundId.EnemyDestroyedSpiker
        is Enemy.Fuseball -> SoundId.EnemyDestroyedFuseball
        is Enemy.Pulsar -> SoundId.EnemyDestroyedPulsar
        is Enemy.Tanker -> SoundId.EnemyDestroyedTanker
    }

    /** Tanker's cargo weighting by difficulty tier (spec.md §3/§9.2): tier 0 is always FLIPPERS;
     * higher tiers draw from a pool increasingly weighted toward FUSEBALLS/PULSARS. rollValue is
     * caller-supplied (tick randomSeed + the new Tanker's id) so this stays a pure, deterministic
     * function of its inputs -- no Random call in here. */
    /** A Tanker's cargo can only be a type that has actually been introduced: Flipper tankers from
     * level 3, Fuseball tankers from 33, Pulsar tankers from 41. The pool is weighted toward the
     * newest unlock so a freshly introduced carrier is actually seen. rollValue is caller-supplied
     * (tick randomSeed + the new Tanker's id) so this stays pure -- no Random call in here. */
    private fun cargoFor(level: Int, rollValue: Int): TankerCargo {
        val pool = buildList {
            add(TankerCargo.FLIPPERS)
            if (level >= FUSEBALL_TANKER_INTRO_LEVEL) {
                add(TankerCargo.FUSEBALLS)
                add(TankerCargo.FUSEBALLS)
            }
            if (level >= PULSAR_TANKER_INTRO_LEVEL) {
                add(TankerCargo.PULSARS)
                add(TankerCargo.PULSARS)
            }
        }
        return pool[rollValue.mod(pool.size)]
    }

    /** How many enemies (total, across all 5 types) spawn this level before the wave is exhausted
     * and the field can actually go empty -- tier-scaled so it keeps pace with difficulty, capped
     * so it never becomes an unreasonable grind. Without a shared budget like this, the 5
     * independent per-type spawners run forever in parallel and the field can never truly clear,
     * which made "warp to the next level" nearly unreachable in practice (Phase 14 fix). */
    private fun waveSizeFor(tier: Int): Int = (8 + tier * 3).coerceAtMost(30)

    /** A Tanker splits into two enemies of its cargo type at its own lane/depth, whether it was
     * destroyed by a projectile or reached the rim un-shot (spec.md §3). Consumes 2 ids starting
     * at `nextId`. */
    private fun splitTankerCargo(tanker: Enemy.Tanker, nextId: Long): List<Enemy> {
        val makeChild: (Long) -> Enemy = when (tanker.cargo) {
            TankerCargo.FLIPPERS -> { id ->
                Enemy.Flipper(id = id, lane = tanker.lane, depth = tanker.depth, flipCooldown = FLIP_COOLDOWN_SEC)
            }
            TankerCargo.FUSEBALLS -> { id ->
                Enemy.Fuseball(id = id, lane = tanker.lane, depth = tanker.depth, jumpCooldown = FUSEBALL_JUMP_COOLDOWN_SEC)
            }
            TankerCargo.PULSARS -> { id ->
                Enemy.Pulsar(id = id, lane = tanker.lane, depth = tanker.depth, pulseState = PulsarPulseState.Idle, pulseTimer = PULSAR_IDLE_SEC)
            }
        }
        return listOf(makeChild(nextId), makeChild(nextId + 1))
    }

    fun reduce(state: GameState, intent: GameIntent): Pair<GameState, List<GameEffect>> {
        return when (intent) {
            is GameIntent.StartGame -> {
                val web = LevelFactory.webFor(intent.startLevel)
                state.copy(
                    status = GameStatus.Playing,
                    web = web,
                    level = intent.startLevel,
                    playerLane = 0,
                    dragAccumulatorDeg = 0f,
                    enemies = emptyList(),
                    projectiles = emptyList(),
                    score = 0,
                    lives = 3,
                    enemySpawnTimerSec = 1f,
                    nextEnemyId = 0L,
                    nextSpawnLane = 0,
                    spikerSpawnTimerSec = 2f,
                    nextSpikerSpawnLane = 0,
                    fuseballSpawnTimerSec = 3f,
                    nextFuseballSpawnLane = 0,
                    pulsarSpawnTimerSec = 4f,
                    nextPulsarSpawnLane = 0,
                    tankerSpawnTimerSec = 5f,
                    nextTankerSpawnLane = 0,
                    fireCooldownSec = 0f,
                    nextProjectileId = 0L,
                    spikes = (0 until web.laneCount).associateWith { 0f },
                    enemiesSpawnedThisLevel = 0,
                    waveEnemiesRemaining = waveSizeFor(LevelFactory.difficultyTierFor(intent.startLevel)),
                    waveTotalThisLevel = waveSizeFor(LevelFactory.difficultyTierFor(intent.startLevel)),
                    warpTimerSec = 0f,
                    warpPlayerDepth = 1f,
                    enemyBullets = emptyList(),
                    nextEnemyBulletId = 0L,
                    enemyFireTimerSec = ENEMY_FIRE_INTERVAL_SEC,
                    highScoreAtStart = intent.highScoreAtStart,
                    isNewHighScore = false,
                    zapperCharges = 2,
                ) to emptyList()
            }

            is GameIntent.Drag -> {
                // Steering stays live during a warp: the dive down the tube is played, not watched,
                // and dodging onto a spike-free lane is the entire skill of it.
                if (state.status == GameStatus.GameOver || state.status == GameStatus.Paused) {
                    state to emptyList()
                } else {
                    val laneCount = state.web.laneCount
                    if (laneCount == 0) state to emptyList()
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

                        var lives = state.lives
                        var status = state.status
                        var isNewHighScore = state.isNewHighScore
                        val effects = mutableListOf<GameEffect>()
                        // Only while riding the rim. During a warp the player is *above* the tube
                        // at `warpPlayerDepth`, diving toward the far end, and spikes are resolved
                        // by the dive's own descent test in the Warping branch -- steering onto a
                        // spiked lane at depth 0.99 is a line you might still clear, not a death.
                        // Running this rim test there as well killed on lane entry, before the claw
                        // had descended anywhere near the spike, and used a different rule
                        // (>= 0.95) than the dive did (any length at all).
                        if (lane != state.playerLane && state.status == GameStatus.Playing) {
                            val spikeLength = state.spikes[lane] ?: 0f
                            if (spikeLength >= SPIKE_DEATH_THRESHOLD) {
                                lives = (lives - 1).coerceAtLeast(0)
                                effects += GameEffect.PlaySound(SoundId.PlayerCapture)
                                effects += GameEffect.Vibrate(HapticPattern.Capture)
                                effects += GameEffect.Burst(lane, 1f, BurstKind.Player)
                                effects += GameEffect.Shake(PLAYER_DEATH_SHAKE)
                                if (lives <= 0) {
                                    status = GameStatus.GameOver
                                    isNewHighScore = state.score > state.highScoreAtStart
                                    effects += GameEffect.PlaySound(SoundId.GameOver)
                                }
                            }
                        }

                        state.copy(
                            playerLane = lane,
                            dragAccumulatorDeg = accumulator,
                            lives = lives,
                            status = status,
                            isNewHighScore = isNewHighScore,
                        ) to effects
                    }
                }
            }

            is GameIntent.FireDown ->
                state.copy(isFiring = true) to emptyList()

            is GameIntent.FireUp ->
                state.copy(isFiring = false) to emptyList()

            is GameIntent.SubmitInitials -> {
                if (state.status == GameStatus.GameOver && state.isNewHighScore) {
                    state.copy(isNewHighScore = false) to
                        listOf(GameEffect.SaveHighScore(state.score, intent.initials))
                } else {
                    state to emptyList()
                }
            }

            is GameIntent.TogglePause -> when (state.status) {
                // Only a live run can pause, and only a paused run can resume. Warping and
                // GameOver deliberately ignore this -- pausing mid-warp or after death would
                // strand the status machine in a state nothing resumes from.
                GameStatus.Playing -> state.copy(status = GameStatus.Paused) to emptyList()
                GameStatus.Paused -> state.copy(
                    status = GameStatus.Playing,
                    // Drop the stale timestamp: without this the first tick after resuming would
                    // compute dt from before the pause and jump every enemy forward at once.
                    lastFrameTimeNanos = 0L,
                ) to emptyList()
                GameStatus.Warping, GameStatus.GameOver -> state to emptyList()
            }

            is GameIntent.ExitToMenu ->
                state to listOf(GameEffect.RequestExitToMenu)

            is GameIntent.ZapperPressed -> {
                if (state.status != GameStatus.Playing) {
                    state to emptyList()
                } else when (state.zapperCharges) {
                    // Full-clear use: 50 pts per enemy actually cleared (spec.md §13) -- 0 if the
                    // field was already empty, never a flat bonus for just pressing the button.
                    2 -> {
                        val newScore = state.score + state.enemies.size * SUPERZAPPER_FULL_CLEAR_SCORE_PER_ENEMY
                        val newLives = (state.lives + extraLivesEarned(state.score, newScore)).coerceAtMost(MAX_LIVES)
                        // One burst per enemy actually removed, exactly as a projectile kill emits
                        // one. The zapper is the single loudest thing the player can do and was the
                        // only kill in the game with no visual at all -- enemies simply vanished
                        // between frames (Chapter 20).
                        val effects = buildList {
                            add(GameEffect.ZapperFiredAll)
                            add(GameEffect.Vibrate(HapticPattern.Zapper))
                            state.enemies.forEach { add(GameEffect.Burst(it.lane, it.depth, BurstKind.Enemy)) }
                        }
                        state.copy(enemies = emptyList(), zapperCharges = 1, score = newScore, lives = newLives) to
                            effects
                    }
                    // Random-kill use: flat 100 pts (spec.md §13) for using the charge, same amount
                    // whether or not there was an enemy on the field to actually remove.
                    1 -> {
                        val newScore = state.score + SUPERZAPPER_RANDOM_KILL_SCORE
                        val newLives = (state.lives + extraLivesEarned(state.score, newScore)).coerceAtMost(MAX_LIVES)
                        if (state.enemies.isEmpty()) {
                            state.copy(zapperCharges = 0, score = newScore, lives = newLives) to
                                listOf(GameEffect.ZapperFiredRandom, GameEffect.Vibrate(HapticPattern.Zapper))
                        } else {
                            val victimIndex = intent.randomSeed.mod(state.enemies.size)
                            val victim = state.enemies[victimIndex]
                            val remainingEnemies = state.enemies.filterIndexed { index, _ -> index != victimIndex }
                            state.copy(enemies = remainingEnemies, zapperCharges = 0, score = newScore, lives = newLives) to
                                listOf(
                                    GameEffect.ZapperFiredRandom,
                                    GameEffect.Vibrate(HapticPattern.Zapper),
                                    GameEffect.Burst(victim.lane, victim.depth, BurstKind.Enemy),
                                )
                        }
                    }
                    else -> state to emptyList()
                }
            }

            is GameIntent.Tick -> {
                val dtSec = if (state.lastFrameTimeNanos == 0L) {
                    0f  // first-ever tick: no time has actually elapsed, don't apply a huge/bogus jump
                } else {
                    ((intent.frameTimeNanos - state.lastFrameTimeNanos) / 1_000_000_000f)
                        .coerceIn(0f, 0.1f)  // clamp so e.g. resuming from background doesn't cause a spiral
                }

                when (state.status) {
                    GameStatus.GameOver, GameStatus.Paused -> {
                        // Nothing plays while dead or paused: no movement, spawning, or collisions.
                        // Only bookkeeping so dt stays sane if a future StartGame resumes Playing.
                        state.copy(
                            lastFrameTimeNanos = intent.frameTimeNanos,
                            frameCount = state.frameCount + 1,
                        ) to emptyList()
                    }

                    GameStatus.Warping -> {
                        // The warp is a playable dive down the tube, not a cutscene. The player keeps
                        // lane control the whole way and every hazard is disabled EXCEPT spikes --
                        // which is what makes "avoid the spikes" the instruction the arcade prints
                        // during this sequence.
                        val remaining = state.warpTimerSec - dtSec
                        val divedDepth = (remaining / WARP_DURATION_SEC).coerceIn(0f, 1f)

                        // A spike occupies depth 0..spikeLength on its lane. The diving player is
                        // struck the moment they descend into the top of the spike on their lane.
                        val spikeHere = state.spikes[state.playerLane] ?: 0f
                        val struck = spikeHere > 0f &&
                            divedDepth <= spikeHere && state.warpPlayerDepth > spikeHere

                        if (struck) {
                            val livesAfter = (state.lives - 1).coerceAtLeast(0)
                            val diveEffects = mutableListOf<GameEffect>(
                                GameEffect.PlaySound(SoundId.PlayerCapture),
                                GameEffect.Vibrate(HapticPattern.Capture),
                                GameEffect.Burst(state.playerLane, divedDepth, BurstKind.Player),
                                GameEffect.Shake(PLAYER_DEATH_SHAKE),
                            )
                            if (livesAfter <= 0) diveEffects += GameEffect.PlaySound(SoundId.GameOver)
                            return state.copy(
                                lives = livesAfter,
                                // Hitting a spike ends the dive: on death the run is over, otherwise
                                // the level still completes -- the life IS the cost of a bad line.
                                status = if (livesAfter <= 0) GameStatus.GameOver else GameStatus.Warping,
                                isNewHighScore = if (livesAfter <= 0) state.score > state.highScoreAtStart else state.isNewHighScore,
                                warpTimerSec = if (livesAfter <= 0) 0f else 0.0001f,
                                warpPlayerDepth = divedDepth,
                                lastFrameTimeNanos = intent.frameTimeNanos,
                                frameCount = state.frameCount + 1,
                            ) to diveEffects
                        }

                        if (remaining > 0f) {
                            state.copy(
                                warpTimerSec = remaining,
                                warpPlayerDepth = divedDepth,
                                lastFrameTimeNanos = intent.frameTimeNanos,
                                frameCount = state.frameCount + 1,
                            ) to emptyList()
                        } else {
                            val newLevel = state.level + 1
                            val newWeb = LevelFactory.webFor(newLevel)
                            state.copy(
                                status = GameStatus.Playing,
                                web = newWeb,
                                level = newLevel,
                                playerLane = 0,
                                dragAccumulatorDeg = 0f,
                                enemies = emptyList(),
                                projectiles = emptyList(),
                                enemySpawnTimerSec = 1f,
                                nextSpawnLane = 0,
                                spikerSpawnTimerSec = 2f,
                                nextSpikerSpawnLane = 0,
                                fuseballSpawnTimerSec = 3f,
                                nextFuseballSpawnLane = 0,
                                pulsarSpawnTimerSec = 4f,
                                nextPulsarSpawnLane = 0,
                                tankerSpawnTimerSec = 5f,
                                nextTankerSpawnLane = 0,
                                fireCooldownSec = 0f,
                                spikes = (0 until newWeb.laneCount).associateWith { 0f },
                                enemiesSpawnedThisLevel = 0,
                                waveEnemiesRemaining = waveSizeFor(LevelFactory.difficultyTierFor(newLevel)),
                                waveTotalThisLevel = waveSizeFor(LevelFactory.difficultyTierFor(newLevel)),
                                warpTimerSec = 0f,
                                warpPlayerDepth = 1f,
                                enemyBullets = emptyList(),
                                enemyFireTimerSec = ENEMY_FIRE_INTERVAL_SEC,
                                zapperCharges = 2,
                                lastFrameTimeNanos = intent.frameTimeNanos,
                                frameCount = state.frameCount + 1,
                            ) to listOf(GameEffect.PlaySound(SoundId.Warp))
                        }
                    }

                    GameStatus.Playing -> {

                    val laneCount = state.web.laneCount

                    // 1. Move existing projectiles toward the center, despawn ones that arrived
                    val projectileSpeed = 3.33f  // depth units/sec -> full rim-to-center traverse in ~0.3s
                    val movedProjectiles = state.projectiles
                        .map { it.copy(depth = it.depth - projectileSpeed * dtSec) }
                        .filter { it.depth > 0f }

                    // 1b. Enemy bullets travel outward (depth increasing). Anything that reaches
                    //     the rim on the player's lane is a hit; anything else that reaches the rim
                    //     simply expires.
                    var livesLostToBullets = 0
                    val movedEnemyBullets = state.enemyBullets
                        .map { it.copy(depth = it.depth + ENEMY_BULLET_SPEED * dtSec) }
                        .filter { bullet ->
                            if (bullet.depth < 1f) {
                                true
                            } else {
                                if (bullet.lane == state.playerLane) livesLostToBullets += 1
                                false
                            }
                        }

                    // Shared id counter -- declared here (before movement) rather than down in the
                    // spawn steps, because Tanker rim-splits (step 2b) need fresh ids too, and that
                    // happens before spawning. Every later step still just reads/increments this
                    // same variable exactly as before.
                    var nextEnemyId = state.nextEnemyId

                    // Shared per-level enemy budget (Phase 14) -- all 5 spawn steps below check
                    // and decrement this same counter, so the wave is finite and actually
                    // clearable instead of 5 independent spawners running forever in parallel.
                    var waveEnemiesRemaining = state.waveEnemiesRemaining

                    // Effects accumulated across the whole tick (spec.md §14) -- appended to at each
                    // decision point below, same mutable-accumulator-inside-a-transform style already
                    // used for scoreGain/destroyedProjectileIds elsewhere in this function.
                    val tickEffects = mutableListOf<GameEffect>()

                    // 2. Move existing enemies: Flipper climbs toward rim (clamped at 1f), flips toward
                    //    player's lane once near the rim and off-cooldown; Spiker oscillates up/down its
                    //    lane, flipping direction at each end; Fuseball climbs steadily like Flipper but
                    //    independently jumps to an adjacent lane on its own cooldown regardless of depth
                    //    (each jump plays a sound); Pulsar never moves, just cycles
                    //    Idle -> Charging (plays a sound) -> Discharging -> Idle, damaging the player
                    //    exactly once per discharge; Tanker climbs slowly, never changes lane (spec.md §3).
                    val speedScale = speedScaleFor(state.level)

                    // One shared pulse clock for every Pulsar. Advancing it here (rather than per
                    // enemy) is what keeps them synchronised, and makes "did the pulse just turn
                    // lethal this tick" a single edge to detect instead of one per enemy.
                    val pulseCycle = PULSAR_IDLE_SEC + PULSAR_CHARGE_SEC + PULSAR_DISCHARGE_SEC
                    val prevPhase = state.pulsarPhaseSec.mod(pulseCycle)
                    val pulsarPhase = (state.pulsarPhaseSec + dtSec).mod(pulseCycle)
                    fun phaseStateAt(t: Float): PulsarPulseState = when {
                        t < PULSAR_IDLE_SEC -> PulsarPulseState.Idle
                        t < PULSAR_IDLE_SEC + PULSAR_CHARGE_SEC -> PulsarPulseState.Charging
                        else -> PulsarPulseState.Discharging
                    }
                    val pulsarPhaseState = phaseStateAt(pulsarPhase)
                    val pulsarPhaseRemaining = when (pulsarPhaseState) {
                        PulsarPulseState.Idle -> PULSAR_IDLE_SEC - pulsarPhase
                        PulsarPulseState.Charging -> PULSAR_IDLE_SEC + PULSAR_CHARGE_SEC - pulsarPhase
                        PulsarPulseState.Discharging -> pulseCycle - pulsarPhase
                    }
                    val prevPhaseState = phaseStateAt(prevPhase)
                    // Edge-triggered: damage lands once, on the tick the discharge begins.
                    val pulsarBecameLethal = prevPhaseState != PulsarPulseState.Discharging &&
                        pulsarPhaseState == PulsarPulseState.Discharging
                    if (prevPhaseState != PulsarPulseState.Charging &&
                        pulsarPhaseState == PulsarPulseState.Charging &&
                        state.enemies.any { it is Enemy.Pulsar }
                    ) {
                        tickEffects += GameEffect.PlaySound(SoundId.PulsarCharge)
                    }

                    var pulsarDischargeHitsThisTick = 0
                    val movedEnemies = state.enemies.map { enemy ->
                        when (enemy) {
                            is Enemy.Flipper -> {
                                val newDepth = (enemy.depth + FLIPPER_SPEED * speedScale * dtSec).coerceAtMost(1f)
                                var newLane = enemy.lane
                                var newCooldown = enemy.flipCooldown - dtSec
                                var flipRemaining = (enemy.flipRemaining - dtSec).coerceAtLeast(0f)
                                // Flips happen AT the rim only: a Flipper climbs its lane without
                                // deviating, then works along the rim toward the player.
                                if (newDepth >= 1f && flipRemaining <= 0f && newCooldown <= 0f &&
                                    newLane != state.playerLane && laneCount > 0
                                ) {
                                    newLane = stepTowardPlayer(newLane, state.playerLane, laneCount)
                                    newCooldown = FLIP_COOLDOWN_SEC
                                    flipRemaining = FLIP_DURATION_SEC
                                }
                                enemy.copy(
                                    depth = newDepth, lane = newLane,
                                    flipCooldown = newCooldown, flipRemaining = flipRemaining,
                                )
                            }
                            is Enemy.Spiker -> {
                                var newDepth = enemy.depth + SPIKER_SPEED * speedScale * enemy.direction * dtSec
                                var newDirection = enemy.direction
                                if (newDepth >= 1f) { newDepth = 1f; newDirection = -1 }
                                if (newDepth <= 0f) { newDepth = 0f; newDirection = 1 }
                                enemy.copy(depth = newDepth, direction = newDirection)
                            }
                            is Enemy.Fuseball -> {
                                val newDepth = (enemy.depth + FUSEBALL_SPEED * speedScale * dtSec).coerceAtMost(1f)
                                var newLane = enemy.lane
                                var newCooldown = enemy.jumpCooldown - dtSec
                                var cross = enemy.crossProgress
                                if (cross > 0f) {
                                    // Mid-crossing: advance, and land back on a rail when done.
                                    cross += dtSec / FUSEBALL_CROSS_DURATION_SEC
                                    if (cross >= 1f) cross = 0f
                                } else if (newCooldown <= 0f && laneCount > 0) {
                                    val jumpForward = (intent.randomSeed + enemy.id.toInt()).mod(2) == 0
                                    newLane = if (state.web.closed) {
                                        if (jumpForward) (enemy.lane + 1).mod(laneCount) else (enemy.lane - 1).mod(laneCount)
                                    } else {
                                        if (jumpForward) (enemy.lane + 1).coerceAtMost(laneCount - 1) else (enemy.lane - 1).coerceAtLeast(0)
                                    }
                                    newCooldown = FUSEBALL_JUMP_COOLDOWN_SEC
                                    cross = 0.0001f  // begin a crossing; vulnerability opens mid-way
                                    tickEffects += GameEffect.PlaySound(SoundId.FuseballJump)
                                }
                                enemy.copy(
                                    depth = newDepth, lane = newLane,
                                    jumpCooldown = newCooldown, crossProgress = cross,
                                )
                            }
                            is Enemy.Pulsar -> {
                                // Climbs like everything else, and takes its pulse state from the
                                // single shared clock rather than its own timer, so every Pulsar on
                                // the field flashes together.
                                val newDepth = (enemy.depth + PULSAR_SPEED * speedScale * dtSec).coerceAtMost(1f)
                                if (pulsarBecameLethal && enemy.lane == state.playerLane) {
                                    pulsarDischargeHitsThisTick += 1
                                }
                                enemy.copy(
                                    depth = newDepth,
                                    pulseState = pulsarPhaseState,
                                    pulseTimer = pulsarPhaseRemaining,
                                )
                            }
                            is Enemy.Tanker -> {
                                val newDepth = (enemy.depth + TANKER_SPEED * speedScale * dtSec).coerceAtMost(1f)
                                enemy.copy(depth = newDepth)
                            }
                        }
                    }

                    // 2b. Tanker reaching the rim splits into its cargo instead of capturing the player
                    //     directly -- it's "not dangerous itself at range, dangerous for what it
                    //     releases" (spec.md §3). Consumes 2 fresh ids per split.
                    val enemiesAfterRimSplitMutable = mutableListOf<Enemy>()
                    for (enemy in movedEnemies) {
                        if (enemy is Enemy.Tanker && enemy.depth >= 1f) {
                            enemiesAfterRimSplitMutable += splitTankerCargo(enemy, nextEnemyId)
                            nextEnemyId += 2
                        } else {
                            enemiesAfterRimSplitMutable += enemy
                        }
                    }

                    // 3. Spike growth: every lane's spike grows independently (passive baseline, spec.md
                    //    §2), then any Spiker on a lane extends that lane's spike to at least its own
                    //    depth (spec.md §3) -- max(), never shrinks, so retreating doesn't undo the trail.
                    val passivelyGrownSpikes = state.spikes.mapValues { (_, length) ->
                        (length + SPIKE_GROWTH_RATE * dtSec).coerceAtMost(1f)
                    }
                    val grownSpikes = passivelyGrownSpikes.toMutableMap()
                    for (enemy in enemiesAfterRimSplitMutable) {
                        if (enemy is Enemy.Spiker) {
                            val current = grownSpikes[enemy.lane] ?: 0f
                            grownSpikes[enemy.lane] = maxOf(current, enemy.depth).coerceAtMost(1f)
                        }
                    }

                    // 4. Fire-rate-limited projectile spawn
                    val fireRateSec = 0.15f  // ~6.7 shots/sec while held
                    var cooldown = (state.fireCooldownSec - dtSec).coerceAtLeast(0f)
                    var projectilesAfterSpawn: List<Projectile> = movedProjectiles
                    var nextId = state.nextProjectileId
                    if (state.isFiring && cooldown <= 0f && laneCount > 0) {
                        projectilesAfterSpawn = projectilesAfterSpawn + Projectile(id = nextId, lane = state.playerLane, depth = 1f)
                        nextId += 1
                        cooldown = fireRateSec
                        tickEffects += GameEffect.PlaySound(SoundId.Fire)
                    }

                    // 5. Enemy spawn (timer-driven, cycles spawn lane deterministically)
                    var enemySpawnTimer = state.enemySpawnTimerSec - dtSec
                    var enemiesAfterSpawn: List<Enemy> = enemiesAfterRimSplitMutable
                    var nextSpawnLane = state.nextSpawnLane
                    var enemiesSpawnedThisLevel = state.enemiesSpawnedThisLevel
                    if (enemySpawnTimer <= 0f && laneCount > 0 && waveEnemiesRemaining > 0) {
                        enemiesAfterSpawn = enemiesAfterSpawn + Enemy.Flipper(
                            id = nextEnemyId, lane = nextSpawnLane, depth = 0f, flipCooldown = FLIP_COOLDOWN_SEC,
                        )
                        nextEnemyId += 1
                        nextSpawnLane = (nextSpawnLane + 1).mod(laneCount)
                        enemySpawnTimer = SPAWN_INTERVAL_SEC
                        enemiesSpawnedThisLevel += 1
                        waveEnemiesRemaining -= 1
                    }

                    // 5b. Spiker spawn -- independent timer from Flipper's (spec.md §11 sub-phase notes;
                    //     a later sub-phase consolidates all per-type timers into one weighted spawner).
                    var spikerSpawnTimer = state.spikerSpawnTimerSec - dtSec
                    var nextSpikerSpawnLane = state.nextSpikerSpawnLane
                    if (spikerSpawnTimer <= 0f && laneCount > 0 && waveEnemiesRemaining > 0 &&
                        state.level >= SPIKER_INTRO_LEVEL &&
                        enemiesAfterSpawn.none { it is Enemy.Spiker }) {
                        enemiesAfterSpawn = enemiesAfterSpawn + Enemy.Spiker(
                            id = nextEnemyId, lane = nextSpikerSpawnLane, depth = 0f, direction = 1,
                        )
                        nextEnemyId += 1
                        nextSpikerSpawnLane = (nextSpikerSpawnLane + 1).mod(laneCount)
                        spikerSpawnTimer = SPIKER_SPAWN_INTERVAL_SEC
                        enemiesSpawnedThisLevel += 1
                        waveEnemiesRemaining -= 1
                    }

                    // 5c. Fuseball spawn -- independent timer, same pattern as 5b.
                    var fuseballSpawnTimer = state.fuseballSpawnTimerSec - dtSec
                    var nextFuseballSpawnLane = state.nextFuseballSpawnLane
                    if (fuseballSpawnTimer <= 0f && laneCount > 0 && waveEnemiesRemaining > 0 &&
                        state.level >= FUSEBALL_INTRO_LEVEL) {
                        enemiesAfterSpawn = enemiesAfterSpawn + Enemy.Fuseball(
                            id = nextEnemyId, lane = nextFuseballSpawnLane, depth = 0f, jumpCooldown = FUSEBALL_JUMP_COOLDOWN_SEC,
                        )
                        nextEnemyId += 1
                        nextFuseballSpawnLane = (nextFuseballSpawnLane + 1).mod(laneCount)
                        fuseballSpawnTimer = FUSEBALL_SPAWN_INTERVAL_SEC
                        enemiesSpawnedThisLevel += 1
                        waveEnemiesRemaining -= 1
                    }

                    // 5d. Pulsar spawn -- independent timer, fixed depth, starts Idle.
                    var pulsarSpawnTimer = state.pulsarSpawnTimerSec - dtSec
                    var nextPulsarSpawnLane = state.nextPulsarSpawnLane
                    if (pulsarSpawnTimer <= 0f && laneCount > 0 && waveEnemiesRemaining > 0 &&
                        state.level >= PULSAR_INTRO_LEVEL) {
                        enemiesAfterSpawn = enemiesAfterSpawn + Enemy.Pulsar(
                            id = nextEnemyId, lane = nextPulsarSpawnLane, depth = PULSAR_SPAWN_DEPTH,
                            pulseState = PulsarPulseState.Idle, pulseTimer = PULSAR_IDLE_SEC,
                        )
                        nextEnemyId += 1
                        nextPulsarSpawnLane = (nextPulsarSpawnLane + 1).mod(laneCount)
                        pulsarSpawnTimer = PULSAR_SPAWN_INTERVAL_SEC
                        enemiesSpawnedThisLevel += 1
                        waveEnemiesRemaining -= 1
                    }

                    // 5e. Tanker spawn -- independent timer, cargo chosen by difficulty tier.
                    var tankerSpawnTimer = state.tankerSpawnTimerSec - dtSec
                    var nextTankerSpawnLane = state.nextTankerSpawnLane
                    if (tankerSpawnTimer <= 0f && laneCount > 0 && waveEnemiesRemaining > 0 &&
                        state.level >= TANKER_INTRO_LEVEL) {
                        val cargo = cargoFor(state.level, intent.randomSeed + nextEnemyId.toInt())
                        enemiesAfterSpawn = enemiesAfterSpawn + Enemy.Tanker(
                            id = nextEnemyId, lane = nextTankerSpawnLane, depth = 0f, cargo = cargo,
                        )
                        nextEnemyId += 1
                        nextTankerSpawnLane = (nextTankerSpawnLane + 1).mod(laneCount)
                        tankerSpawnTimer = TANKER_SPAWN_INTERVAL_SEC
                        enemiesSpawnedThisLevel += 1
                        waveEnemiesRemaining -= 1
                    }

                    // 5g. Enemy fire. One shared timer, only Flippers and Spikers, only from deep
                    //     in the tube, and only while under the level's concurrency cap.
                    var enemyFireTimer = state.enemyFireTimerSec - dtSec
                    var enemyBulletsAfterFiring = movedEnemyBullets
                    var nextBulletId = state.nextEnemyBulletId
                    if (enemyFireTimer <= 0f && state.level >= ENEMY_FIRE_INTRO_LEVEL) {
                        enemyFireTimer = ENEMY_FIRE_INTERVAL_SEC
                        if (enemyBulletsAfterFiring.size < maxEnemyBulletsFor(state.level)) {
                            val shooters = enemiesAfterSpawn.filter { enemy ->
                                (enemy is Enemy.Flipper || enemy is Enemy.Spiker) &&
                                    enemy.depth <= ENEMY_FIRE_MAX_DEPTH
                            }
                            if (shooters.isNotEmpty()) {
                                // Seeded pick, same externalize-the-randomness rule the rest of the
                                // reducer follows -- no Random call in here.
                                val shooter = shooters[intent.randomSeed.mod(shooters.size)]
                                enemyBulletsAfterFiring = enemyBulletsAfterFiring + EnemyBullet(
                                    id = nextBulletId, lane = shooter.lane, depth = shooter.depth,
                                )
                                nextBulletId += 1
                            }
                        }
                    }

                    // 5f. Player shots can destroy enemy shots head-on: same lane, closing depths
                    //     within tolerance. Both are consumed. This is what makes incoming fire a
                    //     thing to answer rather than something to only dodge.
                    val shotDownBulletIds = mutableSetOf<Long>()
                    val bulletKilledProjectileIds = mutableSetOf<Long>()
                    for (bullet in enemyBulletsAfterFiring) {
                        val hit = projectilesAfterSpawn.firstOrNull { p ->
                            p.id !in bulletKilledProjectileIds && p.lane == bullet.lane &&
                                kotlin.math.abs(p.depth - bullet.depth) < ENEMY_BULLET_COLLISION_TOLERANCE
                        }
                        if (hit != null) {
                            shotDownBulletIds += bullet.id
                            bulletKilledProjectileIds += hit.id
                        }
                    }
                    val survivingEnemyBullets = enemyBulletsAfterFiring.filter { it.id !in shotDownBulletIds }
                    projectilesAfterSpawn = projectilesAfterSpawn.filter { it.id !in bulletKilledProjectileIds }

                    // 6. Collisions: projectile vs enemy, same lane, depth within tolerance -> both
                    //    removed, +score (type-dependent, see scoreFor()), +sound (soundFor()). Each
                    //    projectile can only destroy one enemy (track consumed projectile ids). A
                    //    destroyed Tanker splits into 2 cargo enemies instead of just vanishing
                    //    (spec.md §3) -- this is why this step is a plain loop instead of a
                    //    `.filter { }`: filter can only remove elements, and a Tanker's destruction
                    //    needs to remove it and add two others. Every other enemy type's removal
                    //    behavior is byte-identical to before.
                    val destroyedProjectileIds = mutableSetOf<Long>()
                    var scoreGain = 0
                    val survivingEnemies = mutableListOf<Enemy>()
                    for (enemy in enemiesAfterSpawn) {
                        val hit = if (isInvulnerable(enemy)) null else projectilesAfterSpawn.firstOrNull { p ->
                            p.id !in destroyedProjectileIds && p.lane == enemy.lane &&
                                kotlin.math.abs(p.depth - enemy.depth) < COLLISION_TOLERANCE
                        }
                        if (hit != null) {
                            destroyedProjectileIds += hit.id
                            scoreGain += scoreFor(enemy)
                            tickEffects += GameEffect.PlaySound(soundFor(enemy))
                            tickEffects += GameEffect.Burst(enemy.lane, enemy.depth, BurstKind.Enemy)
                            if (enemy is Enemy.Tanker) {
                                survivingEnemies += splitTankerCargo(enemy, nextEnemyId)
                                nextEnemyId += 2
                            }
                            // enemy itself is not re-added -- it was destroyed
                        } else {
                            survivingEnemies += enemy
                        }
                    }
                    val survivingProjectiles = projectilesAfterSpawn.filter { it.id !in destroyedProjectileIds }

                    // 7. Spike-shooting: projectiles that survived enemy collision can hit spikes
                    //    A projectile whose depth <= spikeLength on a lane with spikeLength > 0 destroys the projectile
                    //    and damages the spike
                    val destroyedBySpikeIds = mutableSetOf<Long>()
                    var spikeScoreGain = 0
                    val spikesAfterShooting = grownSpikes.toMutableMap()
                    for (projectile in survivingProjectiles) {
                        val spikeLength = spikesAfterShooting[projectile.lane] ?: 0f
                        if (spikeLength > 0f && projectile.depth <= spikeLength) {
                            spikesAfterShooting[projectile.lane] = (spikeLength - SPIKE_SEGMENT_LENGTH).coerceAtLeast(0f)
                            spikeScoreGain += SPIKE_SHOOT_SCORE
                            destroyedBySpikeIds += projectile.id
                            tickEffects += GameEffect.PlaySound(SoundId.SpikeHit)
                            tickEffects += GameEffect.Burst(projectile.lane, projectile.depth, BurstKind.Spike)
                        }
                    }
                    val finalProjectiles = survivingProjectiles.filter { it.id !in destroyedBySpikeIds }

                    var finalScore = state.score + scoreGain + spikeScoreGain

                    // 8. Capture: Flipper captures on an exact-lane rim contact; Fuseball is "unsafe to
                    //    be near even off your exact lane" (spec.md §3), so its capture radius is wider
                    //    -- rim contact within 1 lane, not just an exact match; Spiker and Tanker never
                    //    capture directly; Pulsar's discharge damage was already tallied above
                    //    (pulsarDischargeHitsThisTick) and is folded into `lives` here, but Pulsar
                    //    itself is never removed by it. Every life lost plays PlayerCapture + a Capture
                    //    haptic; a fatal hit additionally plays GameOver.
                    var lives = state.lives - pulsarDischargeHitsThisTick - livesLostToBullets
                    repeat(livesLostToBullets) {
                        tickEffects += GameEffect.PlaySound(SoundId.PlayerCapture)
                        tickEffects += GameEffect.Vibrate(HapticPattern.Capture)
                        tickEffects += GameEffect.Burst(state.playerLane, 1f, BurstKind.Player)
                        tickEffects += GameEffect.Shake(PLAYER_DEATH_SHAKE)
                    }
                    repeat(pulsarDischargeHitsThisTick) {
                        tickEffects += GameEffect.PlaySound(SoundId.PlayerCapture)
                        tickEffects += GameEffect.Vibrate(HapticPattern.Capture)
                        tickEffects += GameEffect.Burst(state.playerLane, 1f, BurstKind.Player)
                        tickEffects += GameEffect.Shake(PLAYER_DEATH_SHAKE)
                    }
                    val enemiesAfterCapture = survivingEnemies.filter { enemy ->
                        val captured = when (enemy) {
                            is Enemy.Flipper -> enemy.depth >= 1f && enemy.lane == state.playerLane
                            is Enemy.Spiker -> false
                            is Enemy.Fuseball -> enemy.depth >= 1f &&
                                laneDistance(enemy.lane, state.playerLane, laneCount, state.web.closed) <= 1
                            is Enemy.Pulsar -> false
                            is Enemy.Tanker -> false
                        }
                        if (captured) {
                            lives -= 1
                            tickEffects += GameEffect.PlaySound(SoundId.PlayerCapture)
                            tickEffects += GameEffect.Vibrate(HapticPattern.Capture)
                            tickEffects += GameEffect.Burst(state.playerLane, 1f, BurstKind.Player)
                            tickEffects += GameEffect.Shake(PLAYER_DEATH_SHAKE)
                        }
                        !captured
                    }
                    lives = lives.coerceAtLeast(0)  // clamp to 0
                    val newStatus = if (lives <= 0) GameStatus.GameOver else state.status
                    var isNewHighScore = if (lives <= 0) finalScore > state.highScoreAtStart else state.isNewHighScore
                    if (lives <= 0) {
                        tickEffects += GameEffect.PlaySound(SoundId.GameOver)
                    }

                    // 9. Warp trigger: once the level's whole enemy wave has both spawned AND been
                    //    cleared (waveEnemiesRemaining <= 0, not just "nothing on screen right
                    //    now" -- that guard alone would trigger between spawns even mid-level,
                    //    Phase 14 fix), begin the warp.
                    //
                    //    There is deliberately NO instant spike penalty here. It existed until
                    //    Chapter 16 and took a life the moment the field cleared, with nothing the
                    //    player could do about it. Spikes are now resolved during the dive itself
                    //    (see the Warping branch), where steering off one is the skill being asked
                    //    for. Clearing the field plays LevelClear; the Warp sound plays later, when
                    //    the warp actually completes.
                    var finalStatus = newStatus
                    var finalLives = lives
                    var warpTimer = 0f
                    if (finalStatus == GameStatus.Playing && enemiesAfterCapture.isEmpty() &&
                        enemiesSpawnedThisLevel > 0 && waveEnemiesRemaining <= 0) {
                        // Level (warp) cleared: 1000 x the level just cleared (spec.md §13). Awarded
                        // for the field-clear event itself, so it still applies even if the
                        // spike-on-warp check below then costs a life or ends the game -- those are
                        // a separate penalty for a hazard active at the moment of transition, not a
                        // reversal of having cleared the level.
                        finalScore += LEVEL_CLEAR_SCORE_PER_LEVEL * state.level
                        // No instant spike check here any more: a lethal spike on the player's lane
                        // is resolved during the dive itself (see the Warping branch), where the
                        // player still has the chance to steer off it.
                        finalStatus = GameStatus.Warping
                        warpTimer = WARP_DURATION_SEC
                        tickEffects += GameEffect.PlaySound(SoundId.LevelClear)
                    }

                    // Extra life every EXTRA_LIFE_SCORE_THRESHOLD pts, capped at MAX_LIVES held
                    // (spec.md §13). Skipped entirely on a tick that ends the game -- earning a life
                    // on the exact tick that also brings lives to 0 would leave a contradictory
                    // "GameOver with a freshly-awarded life" state.
                    if (finalStatus != GameStatus.GameOver) {
                        val earned = extraLivesEarned(state.score, finalScore)
                        if (earned > 0) {
                            finalLives = (finalLives + earned).coerceAtMost(MAX_LIVES)
                        }
                    }

                    state.copy(
                        frameCount = state.frameCount + 1,
                        lastFrameTimeNanos = intent.frameTimeNanos,
                        projectiles = finalProjectiles,
                        fireCooldownSec = cooldown,
                        nextProjectileId = nextId,
                        enemies = enemiesAfterCapture,
                        enemySpawnTimerSec = enemySpawnTimer,
                        nextEnemyId = nextEnemyId,
                        nextSpawnLane = nextSpawnLane,
                        spikerSpawnTimerSec = spikerSpawnTimer,
                        nextSpikerSpawnLane = nextSpikerSpawnLane,
                        fuseballSpawnTimerSec = fuseballSpawnTimer,
                        nextFuseballSpawnLane = nextFuseballSpawnLane,
                        pulsarSpawnTimerSec = pulsarSpawnTimer,
                        nextPulsarSpawnLane = nextPulsarSpawnLane,
                        tankerSpawnTimerSec = tankerSpawnTimer,
                        nextTankerSpawnLane = nextTankerSpawnLane,
                        score = finalScore,
                        lives = finalLives,
                        status = finalStatus,
                        isNewHighScore = isNewHighScore,
                        spikes = spikesAfterShooting.toMap(),
                        enemiesSpawnedThisLevel = enemiesSpawnedThisLevel,
                        waveEnemiesRemaining = waveEnemiesRemaining,
                        enemyBullets = survivingEnemyBullets,
                        nextEnemyBulletId = nextBulletId,
                        enemyFireTimerSec = enemyFireTimer,
                        pulsarPhaseSec = pulsarPhase,
                        warpTimerSec = warpTimer,
                    ) to tickEffects.toList()
                    }
                }
            }
        }
    }
}
