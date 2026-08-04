package com.example.tempest.domain.engine

import androidx.compose.ui.geometry.Offset
import com.example.tempest.domain.model.WebShape
import com.example.tempest.presentation.game.GameIntent
import com.example.tempest.presentation.game.GameState
import com.example.tempest.presentation.game.GameStatus
import org.junit.Assert.assertEquals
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
}
