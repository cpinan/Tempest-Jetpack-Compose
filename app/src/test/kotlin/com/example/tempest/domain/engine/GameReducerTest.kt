package com.example.tempest.domain.engine

import androidx.compose.ui.geometry.Offset
import com.example.tempest.domain.model.Projectile
import com.example.tempest.domain.model.WebShape
import com.example.tempest.presentation.game.GameIntent
import com.example.tempest.presentation.game.GameState
import com.example.tempest.presentation.game.GameStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GameReducerTest {
    @Test
    fun `StartGame sets status to Playing and loads the web`() {
        val initial = GameState(status = GameStatus.GameOver)

        val (result, effects) = GameReducer.reduce(initial, GameIntent.StartGame(startLevel = 1))

        assertEquals(GameStatus.Playing, result.status)
        assertEquals(16, result.web.vertices.size)  // circleWeb has 16 sides
        assertEquals(0, result.playerLane)
        assertEquals(0f, result.dragAccumulatorDeg)
        assertEquals(emptyList<Any>(), effects)
    }

    @Test
    fun `Tick increments frameCount`() {
        val initial = GameState(frameCount = 5)

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 0))

        assertEquals(6, result.frameCount)
    }

    @Test
    fun `Small drag less than one lane does not change playerLane, only accumulator`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(web = web, playerLane = 0, dragAccumulatorDeg = 0f)

        val (result, _) = GameReducer.reduce(initial, GameIntent.Drag(deltaAngleDeg = 10f))

        assertEquals(0, result.playerLane)  // hasn't crossed a lane boundary yet
        assertEquals(10f, result.dragAccumulatorDeg)  // accumulator increased
    }

    @Test
    fun `Drag of exactly one lane-step on closed web increments playerLane by 1`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val degreesPerLane = 360f / 16f  // 22.5f
        val initial = GameState(web = web, playerLane = 0, dragAccumulatorDeg = 0f)

        val (result, _) = GameReducer.reduce(initial, GameIntent.Drag(deltaAngleDeg = degreesPerLane))

        assertEquals(1, result.playerLane)
        assertEquals(0f, result.dragAccumulatorDeg)  // reset near zero after snap
    }

    @Test
    fun `Wraparound from last lane to first lane on closed web`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val degreesPerLane = 360f / 16f
        val initial = GameState(web = web, playerLane = 15, dragAccumulatorDeg = 0f)

        val (result, _) = GameReducer.reduce(initial, GameIntent.Drag(deltaAngleDeg = degreesPerLane))

        assertEquals(0, result.playerLane)  // wrapped around
        assertEquals(0f, result.dragAccumulatorDeg)
    }

    @Test
    fun `Open web clamps at boundary lanes without wrapping`() {
        // Create an open web with 4 lanes
        val openWeb = WebShape(
            vertices = listOf(
                Offset(1f, 0f),
                Offset(0f, 1f),
                Offset(-1f, 0f),
                Offset(0f, -1f),
            ),
            closed = false
        )
        val degreesPerLane = 360f / 4f  // 90f
        val initial = GameState(web = openWeb, playerLane = 3, dragAccumulatorDeg = 0f)

        // Try to drag forward past the boundary
        val (result, _) = GameReducer.reduce(initial, GameIntent.Drag(deltaAngleDeg = degreesPerLane))

        assertEquals(3, result.playerLane)  // stays at boundary
        assertEquals(0f, result.dragAccumulatorDeg)  // accumulator resets to avoid lag
    }

    @Test
    fun `Open web allows reverse movement immediately after boundary clamp`() {
        val openWeb = WebShape(
            vertices = listOf(
                Offset(1f, 0f),
                Offset(0f, 1f),
                Offset(-1f, 0f),
                Offset(0f, -1f),
            ),
            closed = false
        )
        val degreesPerLane = 360f / 4f
        val initial = GameState(web = openWeb, playerLane = 3, dragAccumulatorDeg = 0f)

        // First drag tries to go past boundary
        val (afterBoundary, _) = GameReducer.reduce(initial, GameIntent.Drag(deltaAngleDeg = degreesPerLane))
        assertEquals(3, afterBoundary.playerLane)

        // Second drag goes in reverse direction
        val (result, _) = GameReducer.reduce(afterBoundary, GameIntent.Drag(deltaAngleDeg = -degreesPerLane))

        assertEquals(2, result.playerLane)  // moves back without pent-up lag
    }

    // === Phase 5 Projectile Tests ===

    @Test
    fun `FireDown sets isFiring to true`() {
        val initial = GameState(isFiring = false)

        val (result, _) = GameReducer.reduce(initial, GameIntent.FireDown)

        assertEquals(true, result.isFiring)
    }

    @Test
    fun `FireUp sets isFiring to false`() {
        val initial = GameState(isFiring = true)

        val (result, _) = GameReducer.reduce(initial, GameIntent.FireUp)

        assertEquals(false, result.isFiring)
    }

    @Test
    fun `Tick while firing and cooldown at zero spawns exactly one projectile at playerLane with depth 1f`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            playerLane = 5,
            isFiring = true,
            fireCooldownSec = 0f,
            lastFrameTimeNanos = 1_000_000_000L,  // 1 second
            nextProjectileId = 10L,
            projectiles = emptyList(),
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))  // 1/60th second later

        assertEquals(1, result.projectiles.size)
        val projectile = result.projectiles[0]
        assertEquals(10L, projectile.id)
        assertEquals(5, projectile.lane)
        assertEquals(1f, projectile.depth)
        assertEquals(0.15f, result.fireCooldownSec, 0.001f)
        assertEquals(11L, result.nextProjectileId)
    }

    @Test
    fun `Tick while firing but cooldown still positive does NOT spawn a projectile`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            playerLane = 3,
            isFiring = true,
            fireCooldownSec = 0.05f,  // still cooling
            lastFrameTimeNanos = 1_000_000_000L,
            projectiles = emptyList(),
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(0, result.projectiles.size)  // no new projectile
        assertTrue(result.fireCooldownSec >= 0f)  // cooldown decreased but still > 0
    }

    @Test
    fun `Projectile moves by exactly projectileSpeed times dt each Tick`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val projectileSpeed = 3.33f  // from the reducer
        val dtSec = 0.016666667f  // ~1/60th second
        val expectedDepthChange = projectileSpeed * dtSec  // approx 0.0555f

        val initial = GameState(
            web = web,
            projectiles = listOf(Projectile(id = 1, lane = 0, depth = 0.5f)),
            lastFrameTimeNanos = 1_000_000_000L,
        )

        val frameTimeNanos = (1_000_000_000L + (dtSec * 1_000_000_000).toLong())
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = frameTimeNanos))

        assertEquals(1, result.projectiles.size)
        val expectedDepth = 0.5f - expectedDepthChange
        assertEquals(expectedDepth, result.projectiles[0].depth, 0.001f)
    }

    @Test
    fun `Projectile at very small depth is removed after Tick that pushes it below zero`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            projectiles = listOf(Projectile(id = 1, lane = 0, depth = 0.01f)),
            lastFrameTimeNanos = 1_000_000_000L,
        )

        // A large enough dt will push depth below zero
        val frameTimeNanos = (1_000_000_000L + 100_000_000L)  // 0.1 second
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = frameTimeNanos))

        assertEquals(0, result.projectiles.size)  // projectile despawned
    }

    @Test
    fun `First-ever Tick with lastFrameTimeNanos at zero does NOT apply a huge dt`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 0L,  // first-ever tick
            projectiles = listOf(Projectile(id = 1, lane = 0, depth = 0.5f)),
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_000_000_000L))

        // With dt = 0, projectile should not move at all
        assertEquals(1, result.projectiles.size)
        assertEquals(0.5f, result.projectiles[0].depth)  // unchanged
    }
}
