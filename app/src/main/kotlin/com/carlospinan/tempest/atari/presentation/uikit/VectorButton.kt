package com.carlospinan.tempest.atari.presentation.uikit

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Outlined glowing rectangle, no fill — the vector-CRT look from spec.md §8.6, deliberately not a
 * Material filled/rounded button. Glow is layered strokes of increasing width / decreasing alpha
 * (spec.md §8.3's documented cheap-glow fallback) — pure DrawScope, no framework-Paint bridging.
 */
@Composable
fun VectorButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BasicText(
        text = text,
        modifier = modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .drawBehind {
                val corner = CornerRadius(2.dp.toPx())
                val glowPasses = listOf(
                    8.dp.toPx() to 0.08f,
                    5.dp.toPx() to 0.16f,
                    2.5.dp.toPx() to 0.35f,
                )
                glowPasses.forEach { (width, alpha) ->
                    drawRoundRect(
                        color = TempestColors.Cyan.copy(alpha = alpha),
                        cornerRadius = corner,
                        style = Stroke(width = width),
                    )
                }
            }
            .border(
                width = 1.5.dp,
                color = TempestColors.Cyan,
                shape = RoundedCornerShape(2.dp),
            )
            .padding(horizontal = 28.dp, vertical = 14.dp),
        style = LocalTextStyle.current.merge(
            TextStyle(
                color = TempestColors.Cyan,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                letterSpacing = 3.sp,
                textAlign = TextAlign.Center,
            ),
        ),
    )
}
