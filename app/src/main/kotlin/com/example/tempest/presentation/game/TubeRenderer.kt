package com.example.tempest.presentation.game

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.min
import com.example.tempest.domain.model.Enemy
import com.example.tempest.domain.model.Projectile
import com.example.tempest.domain.model.PulsarPulseState
import com.example.tempest.domain.model.WebShape
import com.example.tempest.presentation.uikit.TempestColors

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

        // Draw enemies -- color keyed by type so Spiker is visually distinct from Flipper
        for (enemy in enemies) {
            if (enemy.lane in web.vertices.indices) {
                val point = screenCenter + web.vertices[enemy.lane] * scale * enemy.depth
                val color = when (enemy) {
                    is Enemy.Flipper -> TempestColors.Amber
                    is Enemy.Spiker -> TempestColors.CyanDim
                    is Enemy.Fuseball -> TempestColors.Ink
                    is Enemy.Pulsar -> when (enemy.pulseState) {
                        PulsarPulseState.Idle -> TempestColors.InkDim
                        PulsarPulseState.Charging -> TempestColors.Amber
                        PulsarPulseState.Discharging -> TempestColors.Cyan
                    }
                    is Enemy.Tanker -> TempestColors.InkFaint
                }
                drawCircle(
                    color = color,
                    radius = 9f,
                    center = point,
                )
            }
        }

        // Draw player marker at the current lane's rim vertex
        if (projectedVertices.isNotEmpty() && playerLane in projectedVertices.indices) {
            val playerPosition = projectedVertices[playerLane]
            drawCircle(
                color = TempestColors.Magenta,
                radius = 10f,
                center = playerPosition,
            )
        }
    }
}
