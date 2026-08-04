package com.carlospinan.tempest.atari.presentation.splash

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carlospinan.tempest.atari.presentation.uikit.TempestColors
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

private const val SPLASH_DURATION_MS = 1200L
private const val LANE_COUNT = 8

@Composable
fun SplashScreen(onSplashDone: () -> Unit) {
    LaunchedEffect(Unit) {
        delay(SPLASH_DURATION_MS)
        onSplashDone()
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Canvas(modifier = Modifier.size(160.dp)) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = size.minDimension / 2f
                for (i in 0 until LANE_COUNT) {
                    val angle = (2 * Math.PI * i / LANE_COUNT).toFloat()
                    val rim = Offset(
                        x = center.x + radius * cos(angle),
                        y = center.y + radius * sin(angle),
                    )
                    drawLine(
                        color = TempestColors.Cyan,
                        start = center,
                        end = rim,
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
            BasicText(
                text = "TEMPEST",
                style = TextStyle(
                    color = TempestColors.Cyan,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    letterSpacing = 6.sp,
                ),
            )
        }
    }
}
