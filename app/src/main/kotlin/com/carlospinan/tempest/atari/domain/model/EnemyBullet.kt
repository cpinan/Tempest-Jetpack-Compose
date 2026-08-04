package com.carlospinan.tempest.atari.domain.model

/**
 * A shot fired *by* an enemy, travelling outward toward the player.
 *
 * Depth convention (see WebShape.kt for the project-wide note): enemy bullets use the same sense as
 * enemies -- 0f=center..1f=rim, INCREASING as they travel toward the player -- which is the exact
 * opposite of the player's own `Projectile`. That opposition is the whole point: a player shot and
 * an enemy shot on the same lane close on each other, and either can destroy the other.
 */
data class EnemyBullet(val id: Long, val lane: Int, val depth: Float)
