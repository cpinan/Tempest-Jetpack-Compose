package com.carlospinan.tempest.atari.presentation.uikit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.isActive

/**
 * Degrees of rotation per **second** at full deflection.
 *
 * This used to be a per-*frame* constant applied on every `withFrameNanos` callback, which made
 * steering speed a function of the display's refresh rate: the same 4.5f meant 270 deg/sec on a
 * 60Hz panel and 540 deg/sec on a 120Hz one. On a 120Hz phone that is roughly 24 lanes per second
 * on a 16-lane web -- far too fast to place the claw, which is what "the joystick is hard to use"
 * turned out to be. Rotation is now integrated against real frame time, exactly like the game
 * loop's own `dt` (spec.md §11).
 */
internal const val MAX_DEG_PER_SEC = 240f

/** A frame longer than this (app resumed, GC pause) is clamped rather than applied as one big
 * jump, same guard the game loop's `dt` uses. */
private const val MAX_FRAME_SEC = 0.05f

/** Below this the stick is treated as centered, so resting a thumb near the middle doesn't cause
 * a slow unintended drift. */
private const val DEAD_ZONE = 0.08f

/**
 * How far from the touch anchor counts as full deflection, as a fraction of the pad's width.
 * Smaller than 0.5 so full speed is reachable without dragging the thumb clean off the pad.
 */
private const val TRAVEL_FRACTION = 0.38f

/** The touch anchor is clamped to the pad's middle band so a jab at the very edge starts at a
 * partial deflection rather than one direction being unreachable for that whole gesture. */
private const val ANCHOR_MIN_FRACTION = 0.20f
private const val ANCHOR_MAX_FRACTION = 0.80f

/**
 * Shapes deflection into speed. A straight linear mapping gives the same sensitivity everywhere,
 * so nudging one lane over and swinging across the tube feel identical; this keeps small pushes
 * genuinely slow while leaving full deflection at full speed.
 */
private fun responseCurve(scaled: Float): Float = scaled * (0.35f + 0.65f * scaled)

/**
 * Horizontal spinner substitute for the cabinet's rotary knob (spec.md §7).
 *
 * The knob is a *velocity* control -- spin it and the claw keeps moving -- so this holds a
 * deflection rather than translating finger travel 1:1: push left, the claw keeps rotating left
 * until you let go, faster the further you push.
 *
 * Deflection tracks the finger's position **relative to where the gesture started**, not its
 * absolute position in the pad. An accumulating version felt wrong for a real reason -- the knob
 * stopped corresponding to the thumb, so small corrections did nothing until the accumulator caught
 * up -- but the absolute version that replaced it had its own: touching down near the pad's edge
 * snapped to near-maximum rotation on the very first frame, before the finger had moved at all.
 * Anchoring per gesture keeps a position control (no drift) while guaranteeing every touch starts
 * from a standstill. The anchor is clamped to the pad's middle band so both directions stay
 * reachable within one gesture.
 *
 * Emits one delta per frame via `onSteer`, scaled by real frame time, which the caller forwards as
 * the existing `Drag` intent -- no gameplay/reducer change.
 */
@Composable
fun RotaryJoystick(
    onSteer: (deltaDegrees: Float) -> Unit,
    modifier: Modifier = Modifier,
    diameter: Dp = 148.dp,
) {
    // -1..1 fraction of travel, density-independent so feel doesn't vary by screen.
    var deflection by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        var lastFrameNanos = 0L
        while (isActive) {
            val now = withFrameNanos { it }
            val dtSec = if (lastFrameNanos == 0L) {
                0f
            } else {
                ((now - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, MAX_FRAME_SEC)
            }
            lastFrameNanos = now

            val d = deflection
            if (dtSec > 0f && abs(d) > DEAD_ZONE) {
                // Re-map past the dead zone so the very first responsive position is still slow,
                // rather than jumping straight to a noticeable speed.
                val scaled = (abs(d) - DEAD_ZONE) / (1f - DEAD_ZONE)
                onSteer(sign(d) * responseCurve(scaled) * MAX_DEG_PER_SEC * dtSec)
            }
        }
    }

    Canvas(
        modifier = modifier
            .size(diameter)
            .pointerInput(Unit) {
                val travel = size.width * TRAVEL_FRACTION
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val anchorX = down.position.x.coerceIn(
                        size.width * ANCHOR_MIN_FRACTION,
                        size.width * ANCHOR_MAX_FRACTION,
                    )
                    deflection = ((down.position.x - anchorX) / travel).coerceIn(-1f, 1f)
                    down.consume()
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        deflection = ((change.position.x - anchorX) / travel).coerceIn(-1f, 1f)
                        change.consume()
                    }
                    deflection = 0f  // spring back to center on release
                }
            },
    ) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val outerR = size.minDimension / 2f
        val knobR = outerR * 0.34f
        val active = abs(deflection) > DEAD_ZONE
        // Runs the same curve the steering does, so the arc and halo report actual rotation speed
        // rather than raw finger offset -- otherwise a half-pushed stick would look twice as fast
        // as it turns.
        val magnitude = if (active) responseCurve((abs(deflection) - DEAD_ZONE) / (1f - DEAD_ZONE)) else 0f

        // Track
        drawCircle(TempestColors.Line, radius = outerR, center = center, style = Stroke(width = 2f))

        // Dead-zone marker: shows there IS a neutral middle, so a centered thumb reading as "no
        // movement" looks deliberate rather than unresponsive.
        drawCircle(
            TempestColors.InkFaint.copy(alpha = 0.5f),
            radius = outerR * DEAD_ZONE,
            center = center,
            style = Stroke(width = 1f),
        )

        // Speed arc: sweeps out from center toward the direction being pushed, its length showing
        // how fast the tube is currently rotating. This is the "how hard am I pushing" feedback the
        // bare knob didn't give.
        if (active) {
            val sweep = 78f * magnitude
            val startAngle = if (deflection < 0) 180f else 0f
            drawArc(
                color = TempestColors.Cyan.copy(alpha = 0.30f + 0.5f * magnitude),
                startAngle = startAngle - sweep / 2f,
                sweepAngle = if (deflection < 0) -sweep else sweep,
                useCenter = false,
                topLeft = Offset(center.x - outerR * 0.82f, center.y - outerR * 0.82f),
                size = Size(outerR * 1.64f, outerR * 1.64f),
                style = Stroke(width = 5f, cap = StrokeCap.Round),
            )
        }

        // Direction chevrons: always visible as an affordance (this is a left/right control, not a
        // free 2D stick), and the one you're pushing toward lights up.
        listOf(-1f, 1f).forEach { side ->
            val lit = active && sign(deflection) == side
            val color = if (lit) TempestColors.Cyan else TempestColors.InkFaint.copy(alpha = 0.55f)
            val x = center.x + side * outerR * 0.80f
            val h = outerR * 0.17f
            val w = outerR * 0.10f
            val path = Path().apply {
                moveTo(x - side * w, center.y - h)
                lineTo(x + side * w, center.y)
                lineTo(x - side * w, center.y + h)
            }
            drawPath(path, color = color, style = Stroke(width = if (lit) 3.5f else 2f))
        }

        // Knob, brighter and haloed the harder it's pushed.
        val knobCenter = center + Offset(deflection * (outerR - knobR), 0f)
        drawCircle(TempestColors.Cyan.copy(alpha = 0.10f + 0.22f * magnitude), radius = knobR * 1.6f, center = knobCenter)
        drawCircle(TempestColors.Panel, radius = knobR, center = knobCenter)
        drawCircle(
            TempestColors.Cyan.copy(alpha = 0.55f + 0.45f * magnitude),
            radius = knobR,
            center = knobCenter,
            style = Stroke(width = 3f),
        )
        // Center pip on the knob so its own rotation/offset is legible at a glance.
        drawCircle(TempestColors.Cyan.copy(alpha = 0.8f), radius = knobR * 0.14f, center = knobCenter)
    }
}
