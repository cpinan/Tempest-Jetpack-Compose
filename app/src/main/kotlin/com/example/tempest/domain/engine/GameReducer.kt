package com.example.tempest.domain.engine

import com.example.tempest.domain.model.Projectile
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

            is GameIntent.FireDown ->
                state.copy(isFiring = true) to emptyList()

            is GameIntent.FireUp ->
                state.copy(isFiring = false) to emptyList()

            is GameIntent.Tick -> {
                val dtSec = if (state.lastFrameTimeNanos == 0L) {
                    0f  // first-ever tick: no time has actually elapsed, don't apply a huge/bogus jump
                } else {
                    ((intent.frameTimeNanos - state.lastFrameTimeNanos) / 1_000_000_000f)
                        .coerceIn(0f, 0.1f)  // clamp so e.g. resuming from background doesn't cause a spiral
                }

                // Move existing projectiles toward the center, despawn ones that arrived
                val projectileSpeed = 3.33f  // depth units/sec -> full rim-to-center traverse in ~0.3s
                val movedProjectiles = state.projectiles
                    .map { it.copy(depth = it.depth - projectileSpeed * dtSec) }
                    .filter { it.depth > 0f }

                // Fire-rate-limited spawning
                val fireRateSec = 0.15f  // ~6.7 shots/sec while held
                var cooldown = (state.fireCooldownSec - dtSec).coerceAtLeast(0f)
                var projectiles = movedProjectiles
                var nextId = state.nextProjectileId
                if (state.isFiring && cooldown <= 0f && state.web.vertices.isNotEmpty()) {
                    projectiles = projectiles + Projectile(id = nextId, lane = state.playerLane, depth = 1f)
                    nextId += 1
                    cooldown = fireRateSec
                }

                state.copy(
                    frameCount = state.frameCount + 1,
                    lastFrameTimeNanos = intent.frameTimeNanos,
                    projectiles = projectiles,
                    fireCooldownSec = cooldown,
                    nextProjectileId = nextId,
                ) to emptyList()
            }
        }
    }
}
