package com.example.tempest.domain.engine

import androidx.compose.ui.geometry.Offset
import com.example.tempest.domain.model.WebShape
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object LevelFactory {
    private val shapes: List<() -> WebShape> = listOf(
        { circleWeb(sides = 16) },                          // Circle
        { openArcWeb(sides = 10, spanDegrees = 270f) },      // Horseshoe
        { circleWeb(sides = 4) },                            // Square
        { circleWeb(sides = 3) },                            // Triangle
        { starWeb(points = 5) },                             // Star
        { starWeb(points = 4, innerRadius = 0.5f) },         // Cross-like (wide 4-point star)
        { openArcWeb(sides = 8, spanDegrees = 40f) },        // Narrow open wedge / flat line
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

    /**
     * Closed star/cross silhouette: `points` outer tips at radius 1f alternating with `points`
     * inner corners at `innerRadius`, `2 * points` vertices total, arranged counter-clockwise
     * starting at angle 0. A wide `innerRadius` (e.g. 0.5f) with few points (4) reads more like a
     * cross/plus than a sharp star -- same generator, just different parameters (spec.md §4).
     */
    fun starWeb(points: Int, innerRadius: Float = 0.4f): WebShape {
        val vertices = mutableListOf<Offset>()
        val totalVertices = points * 2
        for (i in 0 until totalVertices) {
            val angle = 2 * PI * i / totalVertices
            val radius = if (i % 2 == 0) 1f else innerRadius
            vertices.add(Offset((radius * cos(angle)).toFloat(), (radius * sin(angle)).toFloat()))
        }
        return WebShape(vertices, closed = true)
    }

    /** Level n uses shapes[(n-1) % shapes.size] -- spec.md §4/§9.2 repeat cycle. */
    fun webFor(level: Int): WebShape = shapes[(level - 1).mod(shapes.size)]()

    /** Every full pass through 16 levels bumps the palette index (spec.md §4/§9.2) -- fixed at 16
     * regardless of how many shapes currently exist in `shapes`, per spec: the two cycles are
     * independent. Consumed by TubeRenderer via TempestColors.TubePalette as of this phase. */
    fun paletteIndexFor(level: Int): Int = (level - 1) / 16

    /** Drives spawner/Tanker-cargo difficulty weighting; consumed by Tanker's cargo weighting. */
    fun difficultyTierFor(level: Int): Int = (level - 1) / 16
}
