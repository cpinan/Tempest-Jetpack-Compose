package com.carlospinan.tempest.atari.domain.model

/**
 * Depth convention (see WebShape.kt for the full project-wide note): projectiles use
 * 1f=rim..0f=center, DECREASING as they travel toward the center (opposite of enemies).
 */
data class Projectile(val id: Long, val lane: Int, val depth: Float)
