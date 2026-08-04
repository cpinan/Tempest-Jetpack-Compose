package com.example.tempest.domain.engine

import androidx.compose.ui.geometry.Offset
import com.example.tempest.domain.model.WebShape
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object LevelFactory {
    private val shapes: List<() -> WebShape> = listOf(
        { circleWeb(sides = 16) },
        { openArcWeb(sides = 10, spanDegrees = 270f) },
        // append more shapes here as they're built -- see spec.md §4 v1 build order
    )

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
     * Open (non-wrapping) web: `sides` vertices spread evenly across `spanDegrees` of arc,
     * centered on angle 0, as unit-length direction vectors from the origin (same convention as
     * circleWeb -- each lane still runs from its vertex to the shared center). closed = false, so
     * lanes 0 and sides-1 are dead ends with no wraparound (spec.md §4).
     */
    fun openArcWeb(sides: Int, spanDegrees: Float): WebShape {
        val vertices = mutableListOf<Offset>()
        val spanRad = spanDegrees * PI / 180.0
        val startRad = -spanRad / 2.0
        val stepRad = if (sides > 1) spanRad / (sides - 1) else 0.0
        for (i in 0 until sides) {
            val angle = startRad + stepRad * i
            vertices.add(Offset(cos(angle).toFloat(), sin(angle).toFloat()))
        }
        return WebShape(vertices, closed = false)
    }

    /** Level n uses shapes[(n-1) % shapes.size] -- spec.md §4/§9.2 repeat cycle. */
    fun webFor(level: Int): WebShape = shapes[(level - 1).mod(shapes.size)]()

    /** Every full pass through 16 levels bumps the palette index (spec.md §4/§9.2). Not yet
     * consumed by rendering -- wiring is a later phase's job, this just establishes the formula. */
    fun paletteIndexFor(level: Int): Int = (level - 1) / 16

    /** Drives spawner/Tanker-cargo difficulty weighting in a later phase; not yet consumed. */
    fun difficultyTierFor(level: Int): Int = (level - 1) / 16
}
