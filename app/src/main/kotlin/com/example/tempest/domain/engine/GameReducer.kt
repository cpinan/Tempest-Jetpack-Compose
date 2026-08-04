package com.example.tempest.domain.engine

import com.example.tempest.domain.model.Enemy
import com.example.tempest.domain.model.Projectile
import com.example.tempest.presentation.game.GameEffect
import com.example.tempest.presentation.game.GameIntent
import com.example.tempest.presentation.game.GameState
import com.example.tempest.presentation.game.GameStatus
import com.example.tempest.presentation.game.WARP_DURATION_SEC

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

object GameReducer {
    private fun stepTowardPlayer(currentLane: Int, playerLane: Int, laneCount: Int): Int {
        if (currentLane == playerLane) return currentLane
        val forwardDist = (playerLane - currentLane).mod(laneCount)
        val backwardDist = (currentLane - playerLane).mod(laneCount)
        return if (forwardDist <= backwardDist) (currentLane + 1).mod(laneCount) else (currentLane - 1).mod(laneCount)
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
                    fireCooldownSec = 0f,
                    nextProjectileId = 0L,
                    spikes = (0 until web.vertices.size).associateWith { 0f },
                    enemiesSpawnedThisLevel = 0,
                    warpTimerSec = 0f,
                    highScoreAtStart = intent.highScoreAtStart,
                    isNewHighScore = false,
                    zapperCharges = 2,
                ) to emptyList()
            }

            is GameIntent.Drag -> {
                if (state.status == GameStatus.Warping) {
                    state to emptyList()
                } else {
                    val laneCount = state.web.vertices.size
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
                        if (lane != state.playerLane) {
                            val spikeLength = state.spikes[lane] ?: 0f
                            if (spikeLength >= SPIKE_DEATH_THRESHOLD) {
                                lives = (lives - 1).coerceAtLeast(0)
                                if (lives <= 0) {
                                    status = GameStatus.GameOver
                                    isNewHighScore = state.score > state.highScoreAtStart
                                }
                            }
                        }

                        state.copy(
                            playerLane = lane,
                            dragAccumulatorDeg = accumulator,
                            lives = lives,
                            status = status,
                            isNewHighScore = isNewHighScore,
                        ) to emptyList()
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

            is GameIntent.ExitToMenu ->
                state to listOf(GameEffect.RequestExitToMenu)

            is GameIntent.ZapperPressed -> {
                if (state.status != GameStatus.Playing) {
                    state to emptyList()
                } else when (state.zapperCharges) {
                    2 -> state.copy(enemies = emptyList(), zapperCharges = 1) to listOf(GameEffect.ZapperFiredAll)
                    1 -> {
                        if (state.enemies.isEmpty()) {
                            state.copy(zapperCharges = 0) to listOf(GameEffect.ZapperFiredRandom)
                        } else {
                            val victimIndex = intent.randomSeed.mod(state.enemies.size)
                            val remainingEnemies = state.enemies.filterIndexed { index, _ -> index != victimIndex }
                            state.copy(enemies = remainingEnemies, zapperCharges = 0) to listOf(GameEffect.ZapperFiredRandom)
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
                        // Warp transition in progress: no movement/spawning/collisions while warping,
                        // just count the timer down, then complete the level transition.
                        val remaining = state.warpTimerSec - dtSec
                        if (remaining > 0f) {
                            state.copy(
                                warpTimerSec = remaining,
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
                                fireCooldownSec = 0f,
                                spikes = (0 until newWeb.vertices.size).associateWith { 0f },
                                enemiesSpawnedThisLevel = 0,
                                warpTimerSec = 0f,
                                zapperCharges = 2,
                                lastFrameTimeNanos = intent.frameTimeNanos,
                                frameCount = state.frameCount + 1,
                            ) to emptyList()
                        }
                    }

                    GameStatus.Playing -> {

                    val laneCount = state.web.vertices.size

                    // 1. Move existing projectiles toward the center, despawn ones that arrived
                    val projectileSpeed = 3.33f  // depth units/sec -> full rim-to-center traverse in ~0.3s
                    val movedProjectiles = state.projectiles
                        .map { it.copy(depth = it.depth - projectileSpeed * dtSec) }
                        .filter { it.depth > 0f }

                    // 2. Move existing enemies: climb toward rim (clamped at 1f), flip toward player's lane
                    //    once near the rim and off-cooldown
                    val movedEnemies = state.enemies.map { enemy ->
                        when (enemy) {
                            is Enemy.Flipper -> {
                                val newDepth = (enemy.depth + FLIPPER_SPEED * dtSec).coerceAtMost(1f)
                                var newLane = enemy.lane
                                var newCooldown = enemy.flipCooldown - dtSec
                                if (newDepth >= FLIP_THRESHOLD_DEPTH && newCooldown <= 0f &&
                                    newLane != state.playerLane && laneCount > 0) {
                                    newLane = stepTowardPlayer(newLane, state.playerLane, laneCount)
                                    newCooldown = FLIP_COOLDOWN_SEC
                                }
                                enemy.copy(depth = newDepth, lane = newLane, flipCooldown = newCooldown)
                            }
                        }
                    }

                    // 3. Spike growth: every lane's spike grows independently
                    val grownSpikes = state.spikes.mapValues { (_, length) ->
                        (length + SPIKE_GROWTH_RATE * dtSec).coerceAtMost(1f)
                    }

                    // 4. Fire-rate-limited projectile spawn
                    val fireRateSec = 0.15f  // ~6.7 shots/sec while held
                    var cooldown = (state.fireCooldownSec - dtSec).coerceAtLeast(0f)
                    var projectilesAfterSpawn = movedProjectiles
                    var nextId = state.nextProjectileId
                    if (state.isFiring && cooldown <= 0f && state.web.vertices.isNotEmpty()) {
                        projectilesAfterSpawn = projectilesAfterSpawn + Projectile(id = nextId, lane = state.playerLane, depth = 1f)
                        nextId += 1
                        cooldown = fireRateSec
                    }

                    // 5. Enemy spawn (timer-driven, cycles spawn lane deterministically)
                    var enemySpawnTimer = state.enemySpawnTimerSec - dtSec
                    var enemiesAfterSpawn = movedEnemies
                    var nextEnemyId = state.nextEnemyId
                    var nextSpawnLane = state.nextSpawnLane
                    var enemiesSpawnedThisLevel = state.enemiesSpawnedThisLevel
                    if (enemySpawnTimer <= 0f && laneCount > 0) {
                        enemiesAfterSpawn = enemiesAfterSpawn + Enemy.Flipper(
                            id = nextEnemyId, lane = nextSpawnLane, depth = 0f, flipCooldown = FLIP_COOLDOWN_SEC,
                        )
                        nextEnemyId += 1
                        nextSpawnLane = (nextSpawnLane + 1).mod(laneCount)
                        enemySpawnTimer = SPAWN_INTERVAL_SEC
                        enemiesSpawnedThisLevel += 1
                    }

                    // 6. Collisions: projectile vs enemy, same lane, depth within tolerance -> both removed, +score.
                    //    Each projectile can only destroy one enemy (track consumed projectile ids).
                    val destroyedProjectileIds = mutableSetOf<Long>()
                    var scoreGain = 0
                    val survivingEnemies = enemiesAfterSpawn.filter { enemy ->
                        val hit = projectilesAfterSpawn.firstOrNull { p ->
                            p.id !in destroyedProjectileIds && p.lane == enemy.lane &&
                                kotlin.math.abs(p.depth - enemy.depth) < COLLISION_TOLERANCE
                        }
                        if (hit != null) {
                            destroyedProjectileIds += hit.id
                            scoreGain += FLIPPER_SCORE
                            false  // enemy destroyed, don't keep it
                        } else {
                            true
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
                        }
                    }
                    val finalProjectiles = survivingProjectiles.filter { it.id !in destroyedBySpikeIds }

                    val finalScore = state.score + scoreGain + spikeScoreGain

                    // 8. Capture: any surviving enemy at the rim (depth >= 1f) on the player's exact lane costs a life
                    var lives = state.lives
                    val enemiesAfterCapture = survivingEnemies.filter { enemy ->
                        val captured = enemy.depth >= 1f && enemy.lane == state.playerLane
                        if (captured) lives -= 1
                        !captured
                    }
                    lives = lives.coerceAtLeast(0)  // clamp to 0
                    val newStatus = if (lives <= 0) GameStatus.GameOver else state.status
                    var isNewHighScore = if (lives <= 0) finalScore > state.highScoreAtStart else state.isNewHighScore

                    // 9. Warp trigger: once at least one enemy has spawned this level and the field is
                    //    empty, begin the warp. Spike-on-warp check (spec.md §12 step 3): if the
                    //    player's current lane's spike is lethal at the exact moment warp triggers,
                    //    apply the same one-life penalty as a lethal Drag transition (GameOver takes
                    //    precedence over Warping if this brings lives to 0). The level still warps in
                    //    the surviving-lives case -- our simplified single-timer model has no separate
                    //    "retry", the life cost IS the retry cost.
                    var finalStatus = newStatus
                    var finalLives = lives
                    var warpTimer = 0f
                    if (finalStatus == GameStatus.Playing && enemiesAfterCapture.isEmpty() && enemiesSpawnedThisLevel > 0) {
                        val currentLaneSpike = spikesAfterShooting[state.playerLane] ?: 0f
                        if (currentLaneSpike >= SPIKE_DEATH_THRESHOLD) {
                            finalLives = (finalLives - 1).coerceAtLeast(0)
                        }
                        if (finalLives <= 0) {
                            finalStatus = GameStatus.GameOver
                            isNewHighScore = finalScore > state.highScoreAtStart
                        } else {
                            finalStatus = GameStatus.Warping
                            warpTimer = WARP_DURATION_SEC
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
                        score = finalScore,
                        lives = finalLives,
                        status = finalStatus,
                        isNewHighScore = isNewHighScore,
                        spikes = spikesAfterShooting.toMap(),
                        enemiesSpawnedThisLevel = enemiesSpawnedThisLevel,
                        warpTimerSec = warpTimer,
                    ) to emptyList()
                    }
                }
            }
        }
    }
}
