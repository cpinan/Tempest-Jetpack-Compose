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
    /**
     * How many playable lanes this web has -- the number every lane index in the game is taken
     * modulo, and the only correct denominator for "degrees per lane".
     *
     * A lane is the **wedge between two adjacent vertices**, not a vertex. A closed web wraps, so
     * `n` vertices bound `n` wedges; an open one does not, so `n` vertices bound only `n - 1`.
     * Treating `vertices.size` as the lane count therefore invented one extra lane on every open
     * field -- and the renderer, having no wedge left to give it, drew it directly on top of its
     * neighbour, so two distinct gameplay lanes were visually the same place (Chapter 20).
     *
     * Computed rather than stored so it can never drift out of step with `vertices`, and so it
     * stays out of `equals`/`copy` for the many hand-built test fixtures.
     */
    val laneCount: Int
        get() = if (closed) vertices.size else (vertices.size - 1).coerceAtLeast(0)

    companion object {
        val EMPTY = WebShape(emptyList(), true)
    }
}
