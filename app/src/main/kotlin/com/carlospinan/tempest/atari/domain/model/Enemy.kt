package com.carlospinan.tempest.atari.domain.model

/**
 * Depth convention (see WebShape.kt / Projectile.kt): enemies use 0f=center..1f=rim,
 * INCREASING as they climb toward danger -- opposite of projectiles.
 */
sealed interface Enemy {
    val id: Long
    val lane: Int
    val depth: Float

    /** Climbs its lane without deviating and only starts flipping once it reaches the rim -- the
     * arcade's Flippers do not weave up the tube at you, they arrive and then come along the rim.
     * `flipRemaining > 0` means it is mid-flip between two lanes, during which it cannot be shot. */
    data class Flipper(
        override val id: Long,
        override val lane: Int,
        override val depth: Float,
        val flipCooldown: Float,
        val flipRemaining: Float = 0f,
    ) : Enemy

    /** Moves up and down its lane (direction: +1 climbing, -1 retreating), extending
     * spikes[lane] to at least its own depth while it travels (spec.md §3) -- distinct from
     * Chapter 7's passive per-lane baseline growth, which keeps running underneath it. Does NOT
     * capture the player on rim contact -- only Flipper does that. */
    data class Spiker(
        override val id: Long,
        override val lane: Int,
        override val depth: Float,
        val direction: Int,
    ) : Enemy

    /** Climbs steadily toward the rim like Flipper, but independently jumps to an adjacent lane
     * on its own cooldown throughout the climb (spec.md §3) -- the combination is what makes its
     * trajectory unpredictable even though the depth component alone isn't. Its capture radius is
     * wider than other enemies': unsafe within 1 lane of its position at the rim, not just an
     * exact-lane match. */
    /** Rides the *boundary* between lanes and is untouchable while it does -- it can only be shot
     * during the middle of a crossing, which is what makes it the enemy you dodge rather than
     * trade with. `crossProgress` is 0f while riding a rail and sweeps 0f..1f during a crossing. */
    data class Fuseball(
        override val id: Long,
        override val lane: Int,
        override val depth: Float,
        val jumpCooldown: Float,
        val crossProgress: Float = 0f,
    ) : Enemy

    /** Fixed in one lane, never moves (spec.md §3) -- no depth climb, no lane changes, ever, after
     * spawning. Cycles Idle -> Charging (1s telegraph) -> Discharging (kills anyone in its lane,
     * not just at its own depth -- "electrifies its lane") -> Idle, forever. Unlike Flipper/
     * Fuseball, is never removed from the field by discharging on the player -- only normal
     * projectile collision destroys it. */
    data class Pulsar(
        override val id: Long,
        override val lane: Int,
        override val depth: Float,
        val pulseState: PulsarPulseState,
        val pulseTimer: Float,
    ) : Enemy

    /** Slowly climbs, never changes lane, never flips toward the player -- "not dangerous itself
     * at range" (spec.md §3). On reaching the rim OR being destroyed, splits into two enemies of
     * `cargo`'s type at its own lane/depth -- the actual threat is what it releases, not the
     * Tanker itself. Cargo skews toward the more dangerous Fuseball/Pulsar as difficultyTier rises. */
    data class Tanker(
        override val id: Long,
        override val lane: Int,
        override val depth: Float,
        val cargo: TankerCargo,
    ) : Enemy
}

enum class PulsarPulseState { Idle, Charging, Discharging }

enum class TankerCargo { FLIPPERS, FUSEBALLS, PULSARS }
