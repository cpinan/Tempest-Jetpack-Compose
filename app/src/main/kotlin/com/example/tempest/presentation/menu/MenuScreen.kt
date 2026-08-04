package com.example.tempest.presentation.menu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.tempest.presentation.uikit.TempestColors
import com.example.tempest.presentation.uikit.VectorButton

/**
 * Placeholder content only — the real SkillStep starting-level picker (reusing the in-game
 * drag-rotation gesture, spec.md §8.6) lands in Phase 9 alongside high-score persistence. For now
 * Start always launches at level 1, which is enough to prove Menu -> Game navigation (Phase 2's
 * actual scope) end to end.
 */
@Composable
fun MenuScreen(onStartGame: (startLevel: Int) -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(32.dp),
        ) {
            BasicText(
                text = "TEMPEST",
                style = TextStyle(
                    color = TempestColors.Cyan,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 28.sp,
                    letterSpacing = 6.sp,
                ),
            )
            BasicText(
                text = "HIGH SCORE: —", // wired to DataStore in Phase 9
                style = TextStyle(
                    color = TempestColors.InkDim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    letterSpacing = 2.sp,
                ),
            )
            VectorButton(text = "START", onClick = { onStartGame(1) })
        }
    }
}
