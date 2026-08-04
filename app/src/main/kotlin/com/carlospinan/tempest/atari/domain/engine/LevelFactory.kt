package com.carlospinan.tempest.atari.domain.engine

import androidx.compose.ui.geometry.Offset
import com.carlospinan.tempest.atari.domain.model.WebShape
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object LevelFactory {
    /**
     * The arcade's levels all keep a high, roughly constant lane count -- only the *outline*
     * changes between a circle, a square, a plus and a flat line. Building the square from
     * `circleWeb(sides = 4)` gave a literal 4-lane web instead: four enormous wedges, nothing like
     * the arcade's square, and (because entity size scales with lane width) a comically oversized
     * player. Every shape below is therefore an outline *sampled* into ~16 lanes via
     * `outlineWeb`, not a polygon whose corner count doubles as its lane count.
     */
    private const val STANDARD_LANES = 16

    /**
     * The arcade's 16 base geometries, in their documented order. Closed tubes let the claw orbit
     * forever; open fields have hard endpoints that can corner you -- a real tactical distinction,
     * and the reason `WebShape.closed` has always driven both wraparound movement and rim rendering.
     */
    private val shapes: List<() -> WebShape> = listOf(
        { circleWeb(sides = STANDARD_LANES) },                                   // 1  Circle       closed
        { outlineWeb(regularPolygonCorners(4), STANDARD_LANES) },                // 2  Square       closed
        { outlineWeb(plusCorners(0.36f), STANDARD_LANES) },                      // 3  Plus         closed
        { outlineWeb(bowTieCorners(), STANDARD_LANES) },                         // 4  Bow-tie      closed
        { outlineWeb(plusCorners(0.20f), STANDARD_LANES) },                      // 5  Cross        closed
        { outlineWeb(regularPolygonCorners(3), 15) },                            // 6  Triangle     closed
        { outlineWeb(cloverCorners(), STANDARD_LANES) },                         // 7  Clover       closed
        { outlineWeb(vCorners(), 15, closed = false) },                          // 8  V            open
        { outlineWeb(stepsCorners(), 15, closed = false) },                      // 9  Steps        open
        { outlineWeb(uCorners(), 15, closed = false) },                          // 10 U            open
        { outlineWeb(flatLineCorners(), 15, closed = false) },                   // 11 Flat line    open
        { outlineWeb(heartCorners(), STANDARD_LANES) },                          // 12 Heart        closed
        { outlineWeb(starCorners(5, 0.42f), STANDARD_LANES) },                   // 13 Star         closed
        { outlineWeb(wCorners(), 15, closed = false) },                          // 14 W            open
        { outlineWeb(fanCorners(), 15, closed = false) },                        // 15 Fan          open
        { outlineWeb(infinityCorners(), STANDARD_LANES) },                       // 16 Figure-8     closed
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

    /**
     * Walks the outline described by `corners` and drops `lanes` vertices along it at equal arc
     * length, so lane density is a property of the *level*, not of how many corners its silhouette
     * happens to have. This is what lets a square and a 16-gon both play with 16 lanes.
     *
     * Results are normalized so the furthest vertex sits at radius 1f, keeping every shape the same
     * on-screen size regardless of its geometry.
     */
    fun outlineWeb(corners: List<Offset>, lanes: Int, closed: Boolean = true): WebShape {
        require(corners.size >= 2) { "an outline needs at least 2 corners" }
        require(lanes >= 2) { "a web needs at least 2 lanes" }

        // Edge list: closed outlines wrap back to the first corner, open ones stop at the last.
        val edges = buildList {
            val last = if (closed) corners.size else corners.size - 1
            for (i in 0 until last) add(corners[i] to corners[(i + 1) % corners.size])
        }
        val lengths = edges.map { (a, b) -> (b - a).getDistance() }
        val perimeter = lengths.sum()

        // A closed outline's last sample must not land back on the first, so it gets `lanes`
        // steps around the loop; an open one spans corner-to-corner in `lanes - 1` steps.
        val step = perimeter / if (closed) lanes else (lanes - 1)

        val vertices = mutableListOf<Offset>()
        var edgeIndex = 0
        var distanceIntoEdge = 0f
        repeat(lanes) { i ->
            var remaining = step * i - (0 until edgeIndex).sumOf { lengths[it].toDouble() }.toFloat()
            // Advance across whole edges until the remainder fits inside the current one.
            while (edgeIndex < edges.size - 1 && remaining > lengths[edgeIndex]) {
                remaining -= lengths[edgeIndex]
                edgeIndex += 1
            }
            distanceIntoEdge = remaining
            val (a, b) = edges[edgeIndex]
            val t = if (lengths[edgeIndex] > 0f) (distanceIntoEdge / lengths[edgeIndex]).coerceIn(0f, 1f) else 0f
            vertices.add(a + (b - a) * t)
        }

        val maxRadius = vertices.maxOf { it.getDistance() }.takeIf { it > 0f } ?: 1f
        return WebShape(vertices.map { it / maxRadius }, closed = closed)
    }

    /** Corners of a regular `sides`-gon inscribed in the unit circle, rotated so a flat edge sits
     * at the bottom -- the orientation every reference screenshot shows. */
    fun regularPolygonCorners(sides: Int): List<Offset> {
        val rotation = PI / 2 + PI / sides
        return (0 until sides).map { i ->
            val angle = 2 * PI * i / sides + rotation
            Offset(cos(angle).toFloat(), sin(angle).toFloat())
        }
    }

    /** Corners of a `points`-pointed star: outer tips at radius 1f alternating with inner corners. */
    fun starCorners(points: Int, innerRadius: Float): List<Offset> =
        (0 until points * 2).map { i ->
            val angle = 2 * PI * i / (points * 2) + PI / 2
            val r = if (i % 2 == 0) 1f else innerRadius
            Offset((r * cos(angle)).toFloat(), (r * sin(angle)).toFloat())
        }

    /** The 12 corners of a plus/cross silhouette; `arm` is the half-width of each arm. */
    fun plusCorners(arm: Float): List<Offset> = listOf(
        Offset(arm, 1f), Offset(-arm, 1f),
        Offset(-arm, arm), Offset(-1f, arm),
        Offset(-1f, -arm), Offset(-arm, -arm),
        Offset(-arm, -1f), Offset(arm, -1f),
        Offset(arm, -arm), Offset(1f, -arm),
        Offset(1f, arm), Offset(arm, arm),
    )

    /** An open "U" / pan silhouette: down one side, across the flat bottom, back up the other. */
    fun uCorners(): List<Offset> = listOf(
        Offset(-1f, -1f), Offset(-1f, 0.55f), Offset(1f, 0.55f), Offset(1f, -1f),
    )

    /** Two triangles meeting at a pinched waist. */
    fun bowTieCorners(): List<Offset> = listOf(
        Offset(-1f, -0.72f), Offset(-0.10f, -0.10f), Offset(1f, -0.72f),
        Offset(1f, 0.72f), Offset(0.10f, 0.10f), Offset(-1f, 0.72f),
    )

    /** Open "V": down into the point and back out. */
    fun vCorners(): List<Offset> = listOf(
        Offset(-1f, -0.85f), Offset(0f, 0.85f), Offset(1f, -0.85f),
    )

    /** Open "W": two valleys. */
    fun wCorners(): List<Offset> = listOf(
        Offset(-1f, -0.8f), Offset(-0.5f, 0.75f), Offset(0f, -0.3f),
        Offset(0.5f, 0.75f), Offset(1f, -0.8f),
    )

    /** Open staircase descending left to right. */
    fun stepsCorners(): List<Offset> = listOf(
        Offset(-1f, 0.7f), Offset(-0.5f, 0.7f), Offset(-0.5f, 0.2f), Offset(0f, 0.2f),
        Offset(0f, -0.3f), Offset(0.5f, -0.3f), Offset(0.5f, -0.8f), Offset(1f, -0.8f),
    )

    /** A perfectly flat open field -- no corners to hide behind at all. */
    fun flatLineCorners(): List<Offset> = listOf(Offset(-1f, 0f), Offset(1f, 0f))

    /** Open fan: a wide shallow arc, endpoints splayed outward. */
    fun fanCorners(): List<Offset> = (0..8).map { i ->
        val a = PI * (0.15 + 0.70 * i / 8.0)
        Offset(cos(a).toFloat(), (sin(a) * 0.75f).toFloat())
    }

    /**
     * Samples a closed polar curve `r(theta)` into `steps` corners. Curved silhouettes (clover,
     * heart, figure-8) are far easier to state as an equation than as a hand-typed corner list, and
     * `outlineWeb` resamples whatever comes out to the level's real lane count anyway.
     */
    private fun polarCorners(steps: Int, r: (Double) -> Double): List<Offset> =
        (0 until steps).map { i ->
            val theta = 2 * PI * i / steps
            val radius = r(theta)
            Offset((radius * cos(theta)).toFloat(), (radius * sin(theta)).toFloat())
        }

    /** Four-lobed clover. */
    fun cloverCorners(): List<Offset> = polarCorners(64) { t -> 0.45 + 0.55 * kotlin.math.abs(cos(2 * t)) }

    /** Heart curve, flattened enough to stay readable as a tube rim. */
    fun heartCorners(): List<Offset> = polarCorners(64) { t ->
        val s = sin(t)
        val c = cos(t)
        0.62 + 0.38 * (s * kotlin.math.sqrt(kotlin.math.abs(c)) / (s + 1.6) - 2 * s + 2)
    }

    /** Lemniscate (figure-8). Uses |cos| under the root so both lobes are produced. */
    fun infinityCorners(): List<Offset> = polarCorners(64) { t ->
        0.25 + 0.75 * kotlin.math.sqrt(kotlin.math.abs(cos(2 * t)))
    }

    /**
     * The last level with a hand-authored arcade geometry. Past this, shapes are generated
     * (spec.md §19) rather than repeating the 16-shape cycle for the rest of time.
     */
    const val LAST_AUTHORED_LEVEL = 99

    /**
     * Level n uses shapes[(n-1) % shapes.size] up to [LAST_AUTHORED_LEVEL] -- spec.md §4/§9.2
     * repeat cycle -- and a generated shape after that.
     */
    fun webFor(level: Int): WebShape =
        if (level > LAST_AUTHORED_LEVEL) randomWeb(level)
        else shapes[(level - 1).mod(shapes.size)]()

    /**
     * A generated tube for levels past [LAST_AUTHORED_LEVEL] (spec.md §19).
     *
     * Seeded **by the level number alone**, so it is a pure function of its input like every other
     * shape here: level 137 draws the same tube on every device, every run and every replay of a
     * test. Nothing calls `Random` -- the project's rule that randomness is an *input* rather than a
     * call (see `Tick(randomSeed)`) would otherwise be broken by the level geometry of all things.
     *
     * The curve is a small sum of sine harmonics over the radius. That is deliberately a narrow
     * family: it can produce lobed, pinched and wavy rims that read as new shapes, but it cannot
     * produce a self-intersecting or degenerate outline that `outlineWeb` would sample into
     * nonsense. A clamp on the radius guarantees a minimum tube width no matter the coefficients.
     */
    fun randomWeb(level: Int): WebShape {
        val seed = level.toLong() * 2654435761L
        fun coefficient(index: Int, spread: Float): Float {
            // Deterministic, uniform-ish in -spread..spread.
            var x = seed + index * 0x9E3779B97F4A7C15uL.toLong()
            x = x xor (x ushr 29)
            x *= -0x7EE3623A03A5C00DL
            x = x xor (x ushr 32)
            val unit = ((x and 0xFFFFFF).toFloat() / 0xFFFFFF.toFloat())
            return (unit * 2f - 1f) * spread
        }

        // Three harmonics: how many lobes, and how deep each one cuts.
        val harmonicA = 2 + ((seed ushr 7) and 0x3L).toInt()   // 2..5 lobes
        val harmonicB = harmonicA + 1 + ((seed ushr 11) and 0x3L).toInt()
        val ampA = coefficient(1, 0.30f)
        val ampB = coefficient(2, 0.16f)
        val phase = coefficient(3, PI.toFloat())

        val corners = polarCorners(72) { theta ->
            val r = 1.0 +
                ampA * sin(harmonicA * theta + phase) +
                ampB * sin(harmonicB * theta)
            // Never let a lobe pinch the tube shut or balloon past the play area.
            r.coerceIn(0.42, 1.0)
        }

        // A quarter of generated levels are open fields, matching the authored roster's own mix of
        // closed tubes to open ones rather than making every late level orbitable.
        val closed = (seed ushr 17) and 0x3L != 0L
        return outlineWeb(corners, STANDARD_LANES, closed = closed)
    }

    /**
     * Levels 65-80 are the arcade's invisible set: the geometric web isn't drawn at all, so the
     * shape has to be held in memory while the player still steers, shoots and dies by exactly the
     * same rules. Deliberately a *rendering* predicate only -- no gameplay branch anywhere depends
     * on it, which is why it can be this simple.
     */
    fun isInvisibleLevel(level: Int): Boolean = paletteIndexFor(level) == 4

    /** Every full pass through 16 levels bumps the palette index (spec.md §4/§9.2) -- fixed at 16
     * regardless of how many shapes currently exist in `shapes`, per spec: the two cycles are
     * independent. Consumed by TubeRenderer via TempestColors.TubePalette as of this phase. */
    fun paletteIndexFor(level: Int): Int = (level - 1) / 16

    /** Drives spawner/Tanker-cargo difficulty weighting; consumed by Tanker's cargo weighting. */
    fun difficultyTierFor(level: Int): Int = (level - 1) / 16
}
