package com.example.tempest.presentation.game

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
import com.example.tempest.domain.model.Enemy
import com.example.tempest.domain.model.Projectile
import com.example.tempest.domain.model.PulsarPulseState
import com.example.tempest.domain.model.WebShape
import com.example.tempest.presentation.uikit.TempestColors

/**
 * Vector silhouettes for the player and each enemy type (development_plan.md Phase 14c), each
 * drawn in the entity's own outward/perpendicular basis -- laneDir is the unit vector pointing
 * from the tube center toward this lane's rim, perp is laneDir rotated 90 degrees -- so every
 * shape stays correctly oriented no matter which lane it's on. Silhouettes follow the real
 * arcade's vector sprites as described in Wikipedia's Tempest article: a claw for the player,
 * a linked chevron pair for Flipper, a wavy line for Pulsar, a sphere with tendrils for Fuseball,
 * a spiral for Spiker, and a rhomboid for Tanker.
 */
private fun DrawScope.drawClaw(point: Offset, laneDir: Offset, perp: Offset, color: Color) {
    val w = 13f
    val p1 = point + perp * w
    val p2 = point + perp * (w * 0.5f) - laneDir * 16f
    val p3 = point - laneDir * 6f
    val p4 = point - perp * (w * 0.5f) - laneDir * 16f
    val p5 = point - perp * w
    val path = Path().apply {
        moveTo(p1.x, p1.y)
        lineTo(p2.x, p2.y)
        lineTo(p3.x, p3.y)
        lineTo(p4.x, p4.y)
        lineTo(p5.x, p5.y)
        close()
    }
    drawPath(path, color = color, style = Stroke(width = 2.5f))
}

private fun DrawScope.drawFlipper(point: Offset, laneDir: Offset, perp: Offset, color: Color) {
    val w = 10f
    val d = 8f
    val pts = listOf(-1f, -0.5f, 0f, 0.5f, 1f).mapIndexed { i, t ->
        val depthOffset = if (i % 2 == 1) -d else 0f
        point + perp * (w * t) + laneDir * depthOffset
    }
    val path = Path().apply {
        moveTo(pts[0].x, pts[0].y)
        for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
    }
    drawPath(path, color = color, style = Stroke(width = 2.5f))
}

private fun DrawScope.drawPulsar(point: Offset, laneDir: Offset, perp: Offset, color: Color) {
    val w = 11f
    val amp = 5f
    val steps = 6
    val pts = (0..steps).map { i ->
        val t = (i.toFloat() / steps) * 2f - 1f  // -1..1
        val depthOffset = amp * sin(t * PI).toFloat()
        point + perp * (w * t) + laneDir * depthOffset
    }
    val path = Path().apply {
        moveTo(pts[0].x, pts[0].y)
        for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
    }
    drawPath(path, color = color, style = Stroke(width = 2.5f))
}

private fun DrawScope.drawFuseball(point: Offset, color: Color) {
    // Radially symmetric -- no lane orientation needed, unlike the other shapes.
    val r = 6f
    drawCircle(color = color, radius = r, center = point, style = Stroke(width = 2f))
    val tendrilCount = 6
    val tendrilLen = 5f
    for (k in 0 until tendrilCount) {
        val angle = (2.0 * PI * k / tendrilCount).toFloat()
        val dir = Offset(cos(angle), sin(angle))
        drawLine(color = color, start = point + dir * r, end = point + dir * (r + tendrilLen), strokeWidth = 2f)
    }
}

private fun DrawScope.drawSpiker(point: Offset, laneDir: Offset, perp: Offset, color: Color) {
    val turns = 1.5f
    val maxR = 9f
    val steps = 16
    val pts = (0..steps).map { i ->
        val t = i.toFloat() / steps
        val angle = t * turns * 2f * PI.toFloat()
        val r = t * maxR
        point + laneDir * (r * cos(angle)) + perp * (r * sin(angle))
    }
    val path = Path().apply {
        moveTo(pts[0].x, pts[0].y)
        for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
    }
    drawPath(path, color = color, style = Stroke(width = 2f))
}

private fun DrawScope.drawTanker(point: Offset, laneDir: Offset, perp: Offset, color: Color) {
    val a = 12f  // half-length along laneDir
    val b = 8f   // half-width along perp
    val p1 = point + laneDir * a
    val p2 = point + perp * b
    val p3 = point - laneDir * a
    val p4 = point - perp * b
    val path = Path().apply {
        moveTo(p1.x, p1.y)
        lineTo(p2.x, p2.y)
        lineTo(p3.x, p3.y)
        lineTo(p4.x, p4.y)
        close()
    }
    drawPath(path, color = color, style = Stroke(width = 2.5f))
}

/** laneDir is the unit vector from tube center toward this lane's rim; web.vertices[lane] already
 * points the right way but isn't unit length for starWeb's shorter inner spokes (magnitude there
 * intentionally matches the spoke's rim distance for positioning), so shape orientation needs its
 * own normalized copy to keep every silhouette a consistent on-screen size. */
private fun laneBasis(web: WebShape, lane: Int): Pair<Offset, Offset> {
    val raw = web.vertices[lane]
    val dist = raw.getDistance()
    val laneDir = if (dist > 0f) raw / dist else Offset(0f, -1f)
    val perp = Offset(-laneDir.y, laneDir.x)
    return laneDir to perp
}

/**
 * Renderer for the Tempest tube web and player position.
 * Projects normalized vertices (-1f..1f) to screen space and draws lanes with a glowing effect.
 */
@Composable
fun TubeRenderer(
    web: WebShape,
    playerLane: Int = 0,
    projectiles: List<Projectile> = emptyList(),
    enemies: List<Enemy> = emptyList(),
    spikes: Map<Int, Float> = emptyMap(),
    warpProgress: Float = 0f,
    paletteIndex: Int = 0,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        if (web.vertices.isEmpty()) return@Canvas

        val screenCenter = Offset(size.width / 2f, size.height / 2f)
        val scale = min(size.width, size.height) / 2f * 0.8f * (1f - warpProgress)
        val tubeColor = TempestColors.TubePalette[paletteIndex.mod(TempestColors.TubePalette.size)]

        // Project vertices from normalized space to screen space
        val projectedVertices = web.vertices.map { normalizedPoint ->
            screenCenter + normalizedPoint * scale
        }

        // Glow effect: layered strokes with decreasing alpha (same technique as VectorButton)
        val glowPasses = listOf(
            6f to 0.08f,      // widest, faintest
            3.5f to 0.16f,    // medium
            1.5f to 0.35f,    // narrowest, brightest
        )

        // Draw lane lines (from rim vertex to center)
        for (vertex in projectedVertices) {
            glowPasses.forEach { (width, alpha) ->
                drawLine(
                    color = tubeColor.copy(alpha = alpha),
                    start = vertex,
                    end = screenCenter,
                    strokeWidth = width,
                )
            }
        }

        // Draw the solid outer border if the web is closed, for visual cohesion
        if (web.closed && projectedVertices.size > 1) {
            for (i in projectedVertices.indices) {
                val current = projectedVertices[i]
                val next = projectedVertices[(i + 1) % projectedVertices.size]
                glowPasses.forEach { (width, alpha) ->
                    drawLine(
                        color = tubeColor.copy(alpha = alpha),
                        start = current,
                        end = next,
                        strokeWidth = width,
                    )
                }
            }
        }

        // Draw the center point with a glow
        glowPasses.forEach { (width, alpha) ->
            drawCircle(
                color = tubeColor.copy(alpha = alpha),
                radius = width / 2f,
                center = screenCenter,
            )
        }
        // Solid center dot
        drawCircle(
            color = tubeColor,
            radius = 2f,
            center = screenCenter,
        )

        // Draw spikes as jagged lines from center outward
        for ((laneIndex, spikeLength) in spikes) {
            if (spikeLength > 0f && laneIndex in web.vertices.indices) {
                val laneDirNorm = web.vertices[laneIndex]  // normalized direction vector for this lane
                val perpendicular = Offset(-laneDirNorm.y, laneDirNorm.x)  // perpendicular vector (rotated 90°)

                // Generate 4-5 points along the spike from center to spikeLength
                val pointCount = 5
                val spikePoints = mutableListOf<Offset>()
                for (i in 0..pointCount) {
                    val depth = (i.toFloat() / pointCount) * spikeLength
                    val basePoint = screenCenter + laneDirNorm * scale * depth
                    // Alternate perpendicular offset: ±6f screen pixels
                    val offset = if (i % 2 == 0) 6f else -6f
                    val jaggedPoint = basePoint + perpendicular * offset
                    spikePoints.add(jaggedPoint)
                }

                // Draw line segments connecting the jagged points
                for (i in 0 until spikePoints.size - 1) {
                    drawLine(
                        color = TempestColors.CyanDim,
                        start = spikePoints[i],
                        end = spikePoints[i + 1],
                        strokeWidth = 2f,
                    )
                }
            }
        }

        // Draw projectiles
        for (projectile in projectiles) {
            if (projectile.lane in web.vertices.indices) {
                val point = screenCenter + web.vertices[projectile.lane] * scale * projectile.depth
                drawCircle(
                    color = TempestColors.Green,
                    radius = 6f,
                    center = point,
                )
            }
        }

        // Draw enemies -- distinct vector silhouette per type (Phase 14c) so Flipper/Spiker/
        // Fuseball/Pulsar/Tanker read as different creatures, not same-shape/different-color dots.
        for (enemy in enemies) {
            if (enemy.lane in web.vertices.indices) {
                val point = screenCenter + web.vertices[enemy.lane] * scale * enemy.depth
                val (laneDir, perp) = laneBasis(web, enemy.lane)
                when (enemy) {
                    is Enemy.Flipper -> drawFlipper(point, laneDir, perp, TempestColors.Amber)
                    is Enemy.Spiker -> drawSpiker(point, laneDir, perp, TempestColors.CyanDim)
                    is Enemy.Fuseball -> drawFuseball(point, TempestColors.Ink)
                    is Enemy.Pulsar -> {
                        val color = when (enemy.pulseState) {
                            PulsarPulseState.Idle -> TempestColors.InkDim
                            PulsarPulseState.Charging -> TempestColors.Amber
                            PulsarPulseState.Discharging -> TempestColors.Cyan
                        }
                        drawPulsar(point, laneDir, perp, color)
                    }
                    is Enemy.Tanker -> drawTanker(point, laneDir, perp, TempestColors.InkFaint)
                }
            }
        }

        // Draw player marker (claw) at the current lane's rim vertex
        if (projectedVertices.isNotEmpty() && playerLane in projectedVertices.indices) {
            val playerPosition = projectedVertices[playerLane]
            val (laneDir, perp) = laneBasis(web, playerLane)
            drawClaw(playerPosition, laneDir, perp, TempestColors.Magenta)
        }
    }
}
