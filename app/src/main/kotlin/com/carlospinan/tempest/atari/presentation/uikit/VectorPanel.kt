package com.carlospinan.tempest.atari.presentation.uikit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Same glow-outline treatment as VectorButton, used as a container instead of a control — dialog
 * backgrounds (Game Over, initials entry, pause overlays land in later phases) and, here in
 * Phase 2, the menu's console-frame chrome. Kept as a thin outlined box rather than a filled
 * Material card for the same reason as VectorButton: no rounded-filled-card look breaking the
 * vector aesthetic.
 */
@Composable
fun VectorPanel(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .background(TempestColors.Panel)
            .border(1.dp, TempestColors.Line, RoundedCornerShape(4.dp))
            .padding(20.dp),
    ) {
        content()
    }
}
