package com.carlospinan.tempest.atari.domain.model

import androidx.compose.ui.geometry.Offset

/**
 * Depth convention for the whole project (locked here before Enemy/Projectile exist):
 * enemies use 0f=center..1f=rim (increasing = climbing toward danger); projectiles use the
 * inverse, 1f=rim..0f=center (decreasing = traveling toward enemies). Keep these opposite
 * conventions consistent when Enemy/Projectile are added in later phases.
 */
data class WebShape(
    val vertices: List<Offset>,
    val closed: Boolean,
) {
    companion object {
        val EMPTY = WebShape(emptyList(), true)
    }
}
