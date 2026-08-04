package com.example.tempest.domain.model

/**
 * Depth convention (see WebShape.kt / Projectile.kt): enemies use 0f=center..1f=rim,
 * INCREASING as they climb toward danger — opposite of projectiles.
 */
sealed interface Enemy {
    val id: Long
    val lane: Int
    val depth: Float

    data class Flipper(
        override val id: Long,
        override val lane: Int,
        override val depth: Float,
        val flipCooldown: Float,
    ) : Enemy
}
