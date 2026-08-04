package com.example.tempest.domain.engine

import androidx.compose.ui.geometry.Offset
import com.example.tempest.domain.model.WebShape
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object LevelFactory {
    /**
     * Builds a regular polygon inscribed in a unit circle, in normalized (-1f..1f) space.
     * Vertices are arranged counter-clockwise, starting at angle 0 (rightmost point).
     */
    fun circleWeb(sides: Int): WebShape {
        val vertices = mutableListOf<Offset>()
        for (i in 0 until sides) {
            val angle = 2 * PI * i / sides
            val x = cos(angle).toFloat()
            val y = sin(angle).toFloat()
            vertices.add(Offset(x, y))
        }
        return WebShape(vertices, closed = true)
    }

    /**
     * Returns the web shape for a given level.
     * Currently a placeholder using circleWeb(16) for all levels;
     * the real modulo-cycle across many shapes is Phase 8+'s job.
     */
    fun webFor(level: Int): WebShape = circleWeb(sides = 16)
}
