package com.carlospinan.tempest.atari.presentation.game

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import com.carlospinan.tempest.atari.domain.model.Enemy
import com.carlospinan.tempest.atari.domain.model.EnemyBullet
import com.carlospinan.tempest.atari.domain.model.Projectile
import com.carlospinan.tempest.atari.domain.model.PulsarPulseState
import com.carlospinan.tempest.atari.domain.model.WebShape
import com.carlospinan.tempest.atari.presentation.uikit.TempestColors

/**
 * Pseudo-3D tube projection, matching the arcade's own structure.
 *
 * Two things the arcade's own rendering makes unmistakable, and that this renderer now follows:
 *
 * 1. **The tube recedes to a small far ring near a vanishing point**, not to a single shared
 *    center point. Lane lines are the tube's *walls*, running far-ring vertex to near-rim vertex.
 * 2. **A lane is a wedge, not a spoke.** Lane `i` is the quad between vertex `i` and vertex `i+1`,
 *    and the player and every enemy *span that whole wedge* -- the claw straddles a full segment,
 *    a Flipper is an X drawn across one. Drawing entities as small marks centered on a single
 *    vertex is the main reason the old renderer read as a flat 2D pinwheel.
 *
 * Gameplay is untouched: the domain layer has been lane-*index* based since Chapter 4 and never
 * knew about vertex positions, so "lane index -> which wedge" is purely a rendering decision.
 * Depth convention is likewise unchanged: 0 = far end (enemies spawn), 1 = near rim (player).
 */
private const val Z_NEAR = 1f
private const val Z_FAR = 8f

/** Classic 1/z foreshortening: 1.0 at the near rim, 1/8 at the far end, non-linear in between so
 * travel visibly accelerates toward the player instead of reading as a flat linear zoom. */
private fun perspectiveScale(depth: Float): Float =
    Z_NEAR / (Z_NEAR + (1f - depth.coerceIn(0f, 1f)) * (Z_FAR - Z_NEAR))

private val FAR_SCALE = perspectiveScale(0f)

/** perspectiveScale renormalized to a plain 0..1 "how near is this", used to slide each ring's
 * center from the vanishing point down to the near rim's center. */
private fun nearness(depth: Float): Float =
    ((perspectiveScale(depth) - FAR_SCALE) / (1f - FAR_SCALE)).coerceIn(0f, 1f)

/**
 * Single source of truth for "where does this lane, at this depth, land on screen". Lanes, spikes,
 * projectiles, enemies and the player all project through this, so they can never disagree.
 */
private class TubeProjection(
    private val web: WebShape,
    private val vanishingPoint: Offset,
    private val nearCenter: Offset,
    private val baseRadius: Float,
) {
    fun projectVertex(vertex: Offset, depth: Float): Offset {
        val k = nearness(depth)
        val ringCenter = vanishingPoint + (nearCenter - vanishingPoint) * k
        return ringCenter + vertex * (baseRadius * perspectiveScale(depth))
    }

    /** The two normalized rim vertices bounding lane `i`'s wedge. A closed web wraps its last lane
     * back to vertex 0; an open one simply stops, because `WebShape.laneCount` already guarantees
     * there is a real vertex pair for every lane index it admits.
     *
     * This used to clamp an out-of-range open lane onto the last real segment, which silently drew
     * the extra lane that `vertices.size` invented on top of its neighbour -- two distinct
     * gameplay lanes rendered as the same wedge (Chapter 20). The clamp stays only as a bounds
     * guard; nothing should now reach it. */
    private fun laneCorners(lane: Int): Pair<Offset, Offset> {
        val n = web.vertices.size
        return if (web.closed) {
            web.vertices[lane.mod(n)] to web.vertices[(lane + 1).mod(n)]
        } else {
            val a = lane.coerceIn(0, n - 2)
            web.vertices[a] to web.vertices[a + 1]
        }
    }

    /** Screen positions of a lane wedge's two edges at a given depth. */
    fun laneEdges(lane: Int, depth: Float): Pair<Offset, Offset> {
        val (ca, cb) = laneCorners(lane)
        return projectVertex(ca, depth) to projectVertex(cb, depth)
    }

    /** Center of the lane wedge at a given depth -- where an entity riding that lane actually sits. */
    fun laneCenter(lane: Int, depth: Float): Offset {
        val (a, b) = laneEdges(lane, depth)
        return (a + b) / 2f
    }

    /** On-screen width of the lane wedge at a depth: how wide an entity there should be drawn. */
    fun laneWidth(lane: Int, depth: Float): Float {
        val (a, b) = laneEdges(lane, depth)
        return (b - a).getDistance()
    }

    /** Unit vector running along the lane from the far end toward the near rim, plus its
     * perpendicular (which points across the wedge). */
    fun laneAxis(lane: Int): Pair<Offset, Offset> {
        val far = laneCenter(lane, 0f)
        val near = laneCenter(lane, 1f)
        val delta = near - far
        val dist = delta.getDistance()
        val along = if (dist > 0f) delta / dist else Offset(0f, 1f)
        return along to Offset(-along.y, along.x)
    }
}

/**
 * Entity silhouettes, each spanning its lane wedge the way the arcade's did. `halfW` is half the
 * lane's on-screen width at that depth, so every shape automatically narrows with distance and
 * with lane count -- a 16-lane circle and a 4-lane square both get correctly-proportioned enemies
 * with no per-shape tuning.
 */

/** Player: a claw straddling the full width of its lane, two prongs reaching back into the tube
 * with a shallow notch between them -- the arcade's claw spans one wedge, it is not a point sprite.
 *
 * Built in screen space from the rim corners and sized off the lane's own width, deliberately NOT
 * by projecting a second, shallower depth: 1/z foreshortening is so aggressive near the rim that
 * even depth 0.88 lands roughly halfway to the vanishing point, which drew the claw as a huge
 * spike lancing up the tube instead of a ship sitting on the rim. */
private fun DrawScope.drawClaw(edgeA: Offset, edgeB: Offset, along: Offset, maxProng: Float, color: Color) {
    val laneW = (edgeB - edgeA).getDistance()
    // Prong length is capped in absolute screen terms as well as relative to the lane: on a web
    // with few, very wide lanes a purely proportional claw grows until it dominates the tube.
    val prong = (laneW * 0.42f).coerceAtMost(maxProng)
    val mid = (edgeA + edgeB) / 2f
    val innerA = edgeA - along * prong
    val innerB = edgeB - along * prong
    // Shallow inward V between the prongs, and an explicit base along the rim (close()) so the
    // silhouette reads as a bracket seated ON the rim rather than a free-floating zigzag.
    val notch = mid - along * (prong * 0.30f)
    val path = Path().apply {
        moveTo(edgeA.x, edgeA.y)
        lineTo(innerA.x, innerA.y)
        lineTo(notch.x, notch.y)
        lineTo(innerB.x, innerB.y)
        lineTo(edgeB.x, edgeB.y)
        close()
    }
    // Layered strokes: the player is the brightest thing on screen in every reference shot.
    drawPath(path, color = color.copy(alpha = 0.25f), style = Stroke(width = 7f))
    drawPath(path, color = color, style = Stroke(width = 2.5f))
}

/** Flipper: an X/bowtie drawn across the full lane, the arcade's most recognizable enemy glyph. */
private fun DrawScope.drawFlipper(center: Offset, along: Offset, across: Offset, halfW: Float, color: Color) {
    val d = halfW * 0.7f
    val a1 = center - across * halfW - along * d
    val a2 = center - across * halfW + along * d
    val b1 = center + across * halfW - along * d
    val b2 = center + across * halfW + along * d
    drawLine(color, a1, b2, strokeWidth = 2.5f)
    drawLine(color, a2, b1, strokeWidth = 2.5f)
    drawLine(color, a1, a2, strokeWidth = 2.5f)
    drawLine(color, b1, b2, strokeWidth = 2.5f)
}

/** Pulsar: a wave stretched across the lane, pulsing between its charge states by color. */
private fun DrawScope.drawPulsar(center: Offset, along: Offset, across: Offset, halfW: Float, color: Color) {
    val amp = halfW * 0.5f
    val steps = 8
    val pts = (0..steps).map { i ->
        val t = (i.toFloat() / steps) * 2f - 1f
        center + across * (halfW * t) + along * (amp * sin(t * PI * 1.5).toFloat())
    }
    val path = Path().apply {
        moveTo(pts[0].x, pts[0].y)
        for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
    }
    drawPath(path, color = color, style = Stroke(width = 2.5f))
}

/** Fuseball: a ball of energy with radiating tendrils, sized to the lane it's rolling along. */
private fun DrawScope.drawFuseball(center: Offset, halfW: Float, color: Color) {
    val r = halfW * 0.45f
    drawCircle(color = color, radius = r, center = center, style = Stroke(width = 2f))
    val tendrils = 8
    for (k in 0 until tendrils) {
        val angle = (2.0 * PI * k / tendrils).toFloat()
        val dir = Offset(cos(angle), sin(angle))
        drawLine(color, center + dir * r, center + dir * (r + halfW * 0.45f), strokeWidth = 2f)
    }
}

/** Spiker: a spiral coiling up the lane -- the only curved, multi-turn silhouette in the cast. */
private fun DrawScope.drawSpiker(center: Offset, along: Offset, across: Offset, halfW: Float, color: Color) {
    val turns = 1.75f
    val steps = 20
    val pts = (0..steps).map { i ->
        val t = i.toFloat() / steps
        val angle = t * turns * 2f * PI.toFloat()
        val r = t * halfW * 0.9f
        center + along * (r * cos(angle)) + across * (r * sin(angle))
    }
    val path = Path().apply {
        moveTo(pts[0].x, pts[0].y)
        for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
    }
    drawPath(path, color = color, style = Stroke(width = 2f))
}

/** Tanker: a broad rhomboid filling its lane -- deliberately the bulkiest shape, matching its role
 * as the enemy that splits into two more when destroyed. */
private fun DrawScope.drawTanker(center: Offset, along: Offset, across: Offset, halfW: Float, color: Color) {
    val a = halfW * 0.85f
    val p1 = center + along * a
    val p2 = center + across * halfW
    val p3 = center - along * a
    val p4 = center - across * halfW
    val path = Path().apply {
        moveTo(p1.x, p1.y)
        lineTo(p2.x, p2.y)
        lineTo(p3.x, p3.y)
        lineTo(p4.x, p4.y)
        close()
    }
    drawPath(path, color = color, style = Stroke(width = 2.5f))
}

/**
 * Renderer for the Tempest tube, entities and player, in pseudo-3D perspective.
 */
@Composable
fun TubeRenderer(
    web: WebShape,
    modifier: Modifier = Modifier,
    playerLane: Int = 0,
    projectiles: List<Projectile> = emptyList(),
    enemies: List<Enemy> = emptyList(),
    enemyBullets: List<EnemyBullet> = emptyList(),
    playerDepth: Float = 1f,
    spikes: Map<Int, Float> = emptyMap(),
    warpProgress: Float = 0f,
    paletteIndex: Int = 0,
    invisibleWeb: Boolean = false,
    /** Decorative only -- see VisualFx.kt. Never read by any gameplay rule. */
    bursts: List<BurstFx> = emptyList(),
) {
    Canvas(modifier) {
        if (web.vertices.isEmpty()) return@Canvas

        val minDim = min(size.width, size.height)
        val screenCenter = Offset(size.width / 2f, size.height / 2f)

        // Entities are indexed by *lane*, and a lane is a wedge between two vertices -- which on an
        // open web is one fewer than there are vertices. Bounds-checking against `vertices.indices`
        // admitted a lane the projection had no wedge for.
        val laneIndices = 0 until web.laneCount

        // The tube recedes upward: far ring near a vanishing point above center, near rim below it
        // -- the arrangement in every reference screenshot. Warping flies the camera into the tube.
        val vanishingPoint = screenCenter + Offset(0f, -0.16f * minDim)
        val nearCenter = screenCenter + Offset(0f, 0.10f * minDim + warpProgress * 0.55f * minDim)
        val baseRadius = minDim / 2f * 0.78f * (1f + warpProgress * 1.6f)
        val projection = TubeProjection(web, vanishingPoint, nearCenter, baseRadius)
        // Absolute ceiling on entity size, independent of lane width, so sparse webs don't produce
        // giant sprites (the "player looks too big" case on the old 3- and 4-lane shapes).
        val entityCap = minDim * 0.055f

        val tubeColor = TempestColors.TubePalette[paletteIndex.mod(TempestColors.TubePalette.size)]

        val glowPasses = listOf(
            6f to 0.08f,      // widest, faintest
            3.5f to 0.16f,    // medium
            1.5f to 0.35f,    // narrowest, brightest
        )

        val farRing = web.vertices.map { projection.projectVertex(it, 0f) }
        val nearRing = web.vertices.map { projection.projectVertex(it, 1f) }

        // Levels 65-80 hide the web entirely (LevelFactory.isInvisibleLevel): the tube's walls and
        // both rings simply aren't drawn, while spikes, enemies, shots and the player still render
        // and every gameplay rule is unchanged. The player has to remember the shape they're on.
        if (!invisibleWeb) {
        // Tube walls: far-ring vertex -> near-rim vertex.
        for (i in web.vertices.indices) {
            glowPasses.forEach { (width, alpha) ->
                drawLine(tubeColor.copy(alpha = alpha), farRing[i], nearRing[i], strokeWidth = width)
            }
        }

        // Both rings get a border. The near rim is brightest -- it's the ring the player rides.
        fun drawRing(ring: List<Offset>, alphaScale: Float) {
            if (ring.size < 2) return
            val segments = if (web.closed) ring.size else ring.size - 1
            for (i in 0 until segments) {
                glowPasses.forEach { (width, alpha) ->
                    drawLine(
                        tubeColor.copy(alpha = alpha * alphaScale),
                        ring[i],
                        ring[(i + 1) % ring.size],
                        strokeWidth = width,
                    )
                }
            }
        }
        drawRing(farRing, alphaScale = 0.5f)
        drawRing(nearRing, alphaScale = 1f)
        }

        // Spikes: a shaft up the middle of the lane with rungs, growing from the far end toward the
        // player -- so a long spike genuinely reaches down the tube at you.
        for ((laneIndex, spikeLength) in spikes) {
            if (spikeLength <= 0f || laneIndex !in laneIndices) continue
            val across = projection.laneAxis(laneIndex).second
            val steps = 6
            var prev = projection.laneCenter(laneIndex, 0f)
            for (i in 1..steps) {
                val depth = (i.toFloat() / steps) * spikeLength
                val point = projection.laneCenter(laneIndex, depth)
                drawLine(TempestColors.CyanDim, prev, point, strokeWidth = 2f)
                val rung = projection.laneWidth(laneIndex, depth) * 0.18f
                drawLine(TempestColors.CyanDim, point - across * rung, point + across * rung, strokeWidth = 1.5f)
                prev = point
            }
        }

        // Projectiles: a bright dash across the lane, not a dot -- reads as a shot filling the lane
        // as it travels, the way the arcade's did.
        for (projectile in projectiles) {
            if (projectile.lane !in laneIndices) continue
            val center = projection.laneCenter(projectile.lane, projectile.depth)
            val across = projection.laneAxis(projectile.lane).second
            val half = projection.laneWidth(projectile.lane, projectile.depth) * 0.3f
            drawLine(TempestColors.Green.copy(alpha = 0.3f), center - across * half, center + across * half, strokeWidth = 8f)
            drawLine(TempestColors.Green, center - across * half, center + across * half, strokeWidth = 3f)
        }

        // Enemy shots: amber dashes closing on the player, deliberately the same visual language
        // as the player's green ones so the head-on collision reads as two shots meeting.
        for (bullet in enemyBullets) {
            if (bullet.lane !in laneIndices) continue
            val center = projection.laneCenter(bullet.lane, bullet.depth)
            val across = projection.laneAxis(bullet.lane).second
            val half = projection.laneWidth(bullet.lane, bullet.depth) * 0.26f
            drawLine(TempestColors.Orange.copy(alpha = 0.3f), center - across * half, center + across * half, strokeWidth = 8f)
            drawLine(TempestColors.Orange, center - across * half, center + across * half, strokeWidth = 3f)
        }

        // Enemies: each spans its lane wedge, sized by that wedge's on-screen width at its depth.
        for (enemy in enemies) {
            if (enemy.lane !in laneIndices) continue
            val center = projection.laneCenter(enemy.lane, enemy.depth)
            val (along, across) = projection.laneAxis(enemy.lane)
            val halfW = (projection.laneWidth(enemy.lane, enemy.depth) * 0.42f)
                .coerceAtMost(entityCap * perspectiveScale(enemy.depth).coerceAtLeast(0.35f))
            when (enemy) {
                // Dimmed while mid-flip: shots pass straight through, and the player needs to see
                // that rather than discover it by missing.
                is Enemy.Flipper -> drawFlipper(
                    center, along, across, halfW,
                    if (enemy.flipRemaining > 0f) TempestColors.Amber.copy(alpha = 0.35f) else TempestColors.Amber,
                )
                is Enemy.Spiker -> drawSpiker(center, along, across, halfW, TempestColors.CyanDim)
                // A Fuseball is only vulnerable mid-crossing; it brightens exactly then.
                is Enemy.Fuseball -> drawFuseball(
                    center, halfW,
                    if (enemy.crossProgress > 0.2f && enemy.crossProgress < 0.8f) {
                        TempestColors.Ink
                    } else {
                        TempestColors.InkFaint.copy(alpha = 0.55f)
                    },
                )
                is Enemy.Pulsar -> {
                    val color = when (enemy.pulseState) {
                        PulsarPulseState.Idle -> TempestColors.InkDim
                        PulsarPulseState.Charging -> TempestColors.Amber
                        PulsarPulseState.Discharging -> TempestColors.Cyan
                    }
                    drawPulsar(center, along, across, halfW, color)
                }
                is Enemy.Tanker -> drawTanker(center, along, across, halfW, TempestColors.InkFaint)
            }
        }

        // Player claw: straddles its whole lane. Normally on the near rim, but during a warp it
        // rides `playerDepth` down the tube, shrinking with perspective as it dives.
        if (playerLane in laneIndices) {
            val (edgeA, edgeB) = projection.laneEdges(playerLane, playerDepth)
            val along = projection.laneAxis(playerLane).first
            drawClaw(edgeA, edgeB, along, entityCap, TempestColors.Magenta)
        }

        // Warp streaks: lanes stretching past the camera as it dives. Drawn from each near-rim
        // vertex outward, away from the vanishing point, so they read as the tube's own walls
        // smearing rather than as a separate particle effect bolted on top.
        if (warpProgress > 0.02f) {
            val streakAlpha = (warpProgress * 1.4f).coerceAtMost(0.75f)
            val streakLength = minDim * 0.5f * warpProgress
            for (vertex in nearRing) {
                val outward = vertex - vanishingPoint
                val dist = outward.getDistance()
                if (dist <= 0.001f) continue
                val dir = outward / dist
                drawLine(
                    tubeColor.copy(alpha = streakAlpha * 0.35f),
                    vertex,
                    vertex + dir * streakLength,
                    strokeWidth = 5f,
                )
                drawLine(
                    tubeColor.copy(alpha = streakAlpha),
                    vertex,
                    vertex + dir * streakLength * 0.7f,
                    strokeWidth = 2f,
                )
            }
        }

        // Particle bursts. Projected through the same TubeProjection as everything else, so debris
        // from a kill at the far end is correctly small and correctly placed up the tube.
        for (burst in bursts) {
            if (burst.lane !in laneIndices) continue
            val origin = projection.laneCenter(burst.lane, burst.depth)
            val t = burst.progress
            // Ease-out: shards leave fast and coast, which reads as an explosion. Linear reads as
            // a slow expanding ring.
            val travel = (1f - (1f - t) * (1f - t)) *
                (projection.laneWidth(burst.lane, burst.depth) * 1.6f + minDim * 0.02f)
            val alpha = (1f - t) * (1f - t)
            if (alpha <= 0.01f) continue
            repeat(burst.shardCount) { i ->
                val (dir, speed) = burst.shard(i)
                val far = origin + dir * (travel * speed)
                val near = origin + dir * (travel * speed * 0.72f)
                drawLine(burst.color.copy(alpha = alpha), near, far, strokeWidth = 2.5f)
            }
        }
    }
}
