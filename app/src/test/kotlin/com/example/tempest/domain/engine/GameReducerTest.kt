package com.example.tempest.domain.engine

import com.example.tempest.presentation.game.GameIntent
import com.example.tempest.presentation.game.GameState
import com.example.tempest.presentation.game.GameStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class GameReducerTest {
    @Test
    fun `StartGame sets status to Playing`() {
        val initial = GameState(status = GameStatus.GameOver)

        val (result, effects) = GameReducer.reduce(initial, GameIntent.StartGame)

        assertEquals(GameStatus.Playing, result.status)
        assertEquals(emptyList<Any>(), effects)
    }

    @Test
    fun `Tick increments frameCount`() {
        val initial = GameState(frameCount = 5)

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 0))

        assertEquals(6, result.frameCount)
    }
}
