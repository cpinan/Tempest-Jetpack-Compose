package com.carlospinan.tempest.atari.presentation.uikit

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/**
 * Palette mirrors tutorial.html's CRT/vector-arcade tokens so the course and the app read as one
 * system. Vector* components (spec.md §8.6) reference these constants directly rather than
 * MaterialTheme.colorScheme, for full control over the glow-line look; MaterialTheme is kept
 * underneath only so any incidental Material3 primitive still renders dark, not light-on-white.
 */
object TempestColors {
    val Background = Color(0xFF07080B)
    val Panel = Color(0xFF0D1117)
    val Inset = Color(0xFF05070A)
    val Line = Color(0xFF1C2530)
    val Ink = Color(0xFFD8E6E6)
    val InkDim = Color(0xFF7E93A0)
    val InkFaint = Color(0xFF4A5A66)
    val Cyan = Color(0xFF4DD9EA)
    val CyanDim = Color(0xFF2A7F8C)
    val Magenta = Color(0xFFFF4FC0)
    val Amber = Color(0xFFFFB545)
    val Green = Color(0xFF5BFFA0)
    val Violet = Color(0xFFB57BFF)
    val Orange = Color(0xFFFF8A3D)
    val TealBright = Color(0xFF4DFFD1)

    val Blue = Color(0xFF4C7BFF)
    val Red = Color(0xFFFF4B4B)
    val Yellow = Color(0xFFFFE14D)

    /**
     * Tube color per completed 16-level set, following the arcade's documented progression:
     * levels 1-16 blue, 17-32 red, 33-48 yellow, 49-64 cyan, 65-80 *invisible* (handled separately
     * in TubeRenderer -- the web isn't drawn at all), 81+ green, after which it repeats.
     *
     * Only the tube's own lines/rim take this color. Spikes, shots, enemies and the player keep
     * their fixed per-type colors at every level, so the cast stays readable when the walls change
     * hue -- or disappear entirely.
     */
    val TubePalette: List<Color> = listOf(Blue, Red, Yellow, Cyan, Cyan, Green)
}

private val TempestDarkColorScheme = darkColorScheme(
    background = TempestColors.Background,
    surface = TempestColors.Panel,
    primary = TempestColors.Cyan,
    secondary = TempestColors.Magenta,
    onBackground = TempestColors.Ink,
    onSurface = TempestColors.Ink,
)

@Composable
fun TempestTheme(content: @Composable () -> Unit) {
    // Deliberately single-theme (dark only) — a committed CRT/arcade look, not a
    // light/dark-adaptive app, so there's no system-theme branching here.
    MaterialTheme(colorScheme = TempestDarkColorScheme) {
        // Root Surface establishes LocalContentColor (onBackground = Ink) for every plain Text
        // in the tree. Without it, Text outside a Surface/Button falls back to Material3's
        // black-on-black default content color — invisible against this app's near-black ground.
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = TempestColors.Background,
        ) {
            content()
        }
    }
}
