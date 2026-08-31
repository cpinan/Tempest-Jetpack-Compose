package com.carlospinan.tempest.atari.domain.engine

import androidx.compose.ui.geometry.Offset
import com.carlospinan.tempest.atari.domain.model.Enemy
import com.carlospinan.tempest.atari.domain.model.EnemyBullet
import com.carlospinan.tempest.atari.domain.model.Projectile
import com.carlospinan.tempest.atari.domain.model.PulsarPulseState
import com.carlospinan.tempest.atari.domain.model.TankerCargo
import com.carlospinan.tempest.atari.domain.model.WebShape
import com.carlospinan.tempest.atari.presentation.game.BurstKind
import com.carlospinan.tempest.atari.presentation.game.GameEffect
import com.carlospinan.tempest.atari.presentation.game.GameIntent
import com.carlospinan.tempest.atari.presentation.game.GameState
import com.carlospinan.tempest.atari.presentation.game.GameStatus
import com.carlospinan.tempest.atari.presentation.game.HapticPattern
import com.carlospinan.tempest.atari.presentation.game.SoundId
import com.carlospinan.tempest.atari.presentation.game.WARP_DURATION_SEC
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The level at which `GameReducer`'s opening speed ramp reaches full nominal speed.
 *
 * Movement tests pin their state to this level so they assert the per-type speed constant itself
 * rather than the ramp that scales it -- the ramp is covered by its own tests. Levels 1..8 climb
 * deliberately slower than the constants say.
 */
private const val FULL_SPEED_LEVEL = 9

/** What the opening ramp multiplies enemy movement by on level 1. */
private const val OPENING_SPEED_SCALE = 0.55f

class GameReducerTest {
    @Test
    fun `StartGame sets status to Playing and loads the web`() {
        val initial = GameState(status = GameStatus.GameOver)

        val (result, effects) = GameReducer.reduce(initial, GameIntent.StartGame(startLevel = 1))

        assertEquals(GameStatus.Playing, result.status)
        assertEquals(16, result.web.vertices.size)  // circleWeb has 16 sides
        assertEquals(0, result.playerLane)
        assertEquals(0f, result.dragAccumulatorDeg)
        assertEquals(emptyList<Any>(), effects)
    }

    @Test
    fun `StartGame sets waveEnemiesRemaining to the tier-0 wave size (8) at level 1`() {
        val (result, _) = GameReducer.reduce(GameState(), GameIntent.StartGame(startLevel = 1))

        assertEquals(8, result.waveEnemiesRemaining)
    }

    @Test
    fun `StartGame sets waveEnemiesRemaining to the tier-1 wave size (11) at level 17`() {
        val (result, _) = GameReducer.reduce(GameState(), GameIntent.StartGame(startLevel = 17))

        assertEquals(11, result.waveEnemiesRemaining)
    }

    @Test
    fun `StartGame caps waveEnemiesRemaining at 30 for high difficulty tiers`() {
        // level 129 -> tier (129-1)/16 = 8 -> uncapped formula would give 8 + 8*3 = 32
        val (result, _) = GameReducer.reduce(GameState(), GameIntent.StartGame(startLevel = 129))

        assertEquals(30, result.waveEnemiesRemaining)
    }

    @Test
    fun `Tick increments frameCount`() {
        val initial = GameState(frameCount = 5)

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 0))

        assertEquals(6, result.frameCount)
    }

    @Test
    fun `Small drag less than one lane does not change playerLane, only accumulator`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(web = web, playerLane = 0, dragAccumulatorDeg = 0f)

        val (result, _) = GameReducer.reduce(initial, GameIntent.Drag(deltaAngleDeg = 10f))

        assertEquals(0, result.playerLane)  // hasn't crossed a lane boundary yet
        assertEquals(10f, result.dragAccumulatorDeg)  // accumulator increased
    }

    @Test
    fun `Drag of exactly one lane-step on closed web increments playerLane by 1`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val degreesPerLane = 360f / 16f  // 22.5f
        val initial = GameState(web = web, playerLane = 0, dragAccumulatorDeg = 0f)

        val (result, _) = GameReducer.reduce(initial, GameIntent.Drag(deltaAngleDeg = degreesPerLane))

        assertEquals(1, result.playerLane)
        assertEquals(0f, result.dragAccumulatorDeg)  // reset near zero after snap
    }

    @Test
    fun `Wraparound from last lane to first lane on closed web`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val degreesPerLane = 360f / 16f
        val initial = GameState(web = web, playerLane = 15, dragAccumulatorDeg = 0f)

        val (result, _) = GameReducer.reduce(initial, GameIntent.Drag(deltaAngleDeg = degreesPerLane))

        assertEquals(0, result.playerLane)  // wrapped around
        assertEquals(0f, result.dragAccumulatorDeg)
    }

    @Test
    fun `Open web clamps at boundary lanes without wrapping`() {
        // 4 vertices, open: 3 lanes, because a lane is the wedge BETWEEN two vertices and an open
        // run of 4 has only 3 gaps. This used to read as 4 lanes, which is the off-by-one
        // Chapter 20 removed -- the fourth lane had no wedge and rendered on top of the third.
        val openWeb = WebShape(
            vertices = listOf(
                Offset(1f, 0f),
                Offset(0f, 1f),
                Offset(-1f, 0f),
                Offset(0f, -1f),
            ),
            closed = false
        )
        assertEquals(3, openWeb.laneCount)
        val degreesPerLane = 360f / 3f
        val initial = GameState(web = openWeb, playerLane = 2, dragAccumulatorDeg = 0f)

        // Try to drag forward past the boundary
        val (result, _) = GameReducer.reduce(initial, GameIntent.Drag(deltaAngleDeg = degreesPerLane))

        assertEquals(2, result.playerLane)  // stays at boundary
        assertEquals(0f, result.dragAccumulatorDeg)  // accumulator resets to avoid lag
    }

    @Test
    fun `Open web allows reverse movement immediately after boundary clamp`() {
        val openWeb = WebShape(
            vertices = listOf(
                Offset(1f, 0f),
                Offset(0f, 1f),
                Offset(-1f, 0f),
                Offset(0f, -1f),
            ),
            closed = false
        )
        val degreesPerLane = 360f / 3f
        val initial = GameState(web = openWeb, playerLane = 2, dragAccumulatorDeg = 0f)

        // First drag tries to go past boundary
        val (afterBoundary, _) = GameReducer.reduce(initial, GameIntent.Drag(deltaAngleDeg = degreesPerLane))
        assertEquals(2, afterBoundary.playerLane)

        // Second drag goes in reverse direction
        val (result, _) = GameReducer.reduce(afterBoundary, GameIntent.Drag(deltaAngleDeg = -degreesPerLane))

        assertEquals(1, result.playerLane)  // moves back without pent-up lag
    }

    // === Phase 5 Projectile Tests ===

    @Test
    fun `FireDown sets isFiring to true`() {
        val initial = GameState(isFiring = false)

        val (result, _) = GameReducer.reduce(initial, GameIntent.FireDown)

        assertEquals(true, result.isFiring)
    }

    @Test
    fun `FireUp sets isFiring to false`() {
        val initial = GameState(isFiring = true)

        val (result, _) = GameReducer.reduce(initial, GameIntent.FireUp)

        assertEquals(false, result.isFiring)
    }

    @Test
    fun `Tick while firing and cooldown at zero spawns exactly one projectile at playerLane with depth 1f`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            playerLane = 5,
            isFiring = true,
            fireCooldownSec = 0f,
            lastFrameTimeNanos = 1_000_000_000L,  // 1 second
            nextProjectileId = 10L,
            projectiles = emptyList(),
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))  // 1/60th second later

        assertEquals(1, result.projectiles.size)
        val projectile = result.projectiles[0]
        assertEquals(10L, projectile.id)
        assertEquals(5, projectile.lane)
        assertEquals(1f, projectile.depth)
        assertEquals(0.15f, result.fireCooldownSec, 0.001f)
        assertEquals(11L, result.nextProjectileId)
    }

    @Test
    fun `Tick while firing but cooldown still positive does NOT spawn a projectile`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            playerLane = 3,
            isFiring = true,
            fireCooldownSec = 0.05f,  // still cooling
            lastFrameTimeNanos = 1_000_000_000L,
            projectiles = emptyList(),
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(0, result.projectiles.size)  // no new projectile
        assertTrue(result.fireCooldownSec >= 0f)  // cooldown decreased but still > 0
    }

    @Test
    fun `Projectile moves by exactly projectileSpeed times dt each Tick`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val projectileSpeed = 3.33f  // from the reducer
        val dtSec = 0.016666667f  // ~1/60th second
        val expectedDepthChange = projectileSpeed * dtSec  // approx 0.0555f

        val initial = GameState(
            web = web,
            projectiles = listOf(Projectile(id = 1, lane = 0, depth = 0.5f)),
            lastFrameTimeNanos = 1_000_000_000L,
        )

        val frameTimeNanos = (1_000_000_000L + (dtSec * 1_000_000_000).toLong())
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = frameTimeNanos))

        assertEquals(1, result.projectiles.size)
        val expectedDepth = 0.5f - expectedDepthChange
        assertEquals(expectedDepth, result.projectiles[0].depth, 0.001f)
    }

    @Test
    fun `Projectile at very small depth is removed after Tick that pushes it below zero`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            projectiles = listOf(Projectile(id = 1, lane = 0, depth = 0.01f)),
            lastFrameTimeNanos = 1_000_000_000L,
        )

        // A large enough dt will push depth below zero
        val frameTimeNanos = (1_000_000_000L + 100_000_000L)  // 0.1 second
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = frameTimeNanos))

        assertEquals(0, result.projectiles.size)  // projectile despawned
    }

    @Test
    fun `First-ever Tick with lastFrameTimeNanos at zero does NOT apply a huge dt`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 0L,  // first-ever tick
            projectiles = listOf(Projectile(id = 1, lane = 0, depth = 0.5f)),
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_000_000_000L))

        // With dt = 0, projectile should not move at all
        assertEquals(1, result.projectiles.size)
        assertEquals(0.5f, result.projectiles[0].depth)  // unchanged
    }

    // === Phase 6 Enemy/Flipper Tests ===

    @Test
    fun `A Flipper spawns after enemySpawnTimerSec counts down to zero, nextSpawnLane cycles by one, timer resets to 2f`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemySpawnTimerSec = 0.01f,  // very close to zero
            nextEnemyId = 0L,
            nextSpawnLane = 0,
            enemies = emptyList(),
            waveEnemiesRemaining = 1,
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))  // 1/60th second

        assertEquals(1, result.enemies.size)
        val enemy = result.enemies[0]
        assertEquals(0L, enemy.id)
        assertEquals(0, enemy.lane)
        assertEquals(0f, enemy.depth)
        assertEquals(1, result.nextSpawnLane)  // cycled
        assertEquals(1L, result.nextEnemyId)
        assertEquals(2.0f, result.enemySpawnTimerSec, 0.001f)  // reset to SPAWN_INTERVAL_SEC
    }

    @Test
    fun `Flipper spawn is blocked once waveEnemiesRemaining hits zero even though its own timer expired`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemySpawnTimerSec = 0.01f,
            nextEnemyId = 0L,
            nextSpawnLane = 0,
            enemies = emptyList(),
            waveEnemiesRemaining = 0,  // wave budget already exhausted
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(0, result.enemies.size)
        assertEquals(0L, result.nextEnemyId)
        assertEquals(0, result.nextSpawnLane)
        assertEquals(0, result.waveEnemiesRemaining)
    }

    @Test
    fun `An existing Flipper's depth increases by exactly FLIPPER_SPEED times dt on a Tick`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val flipperSpeed = 0.3f
        val dtSec = 0.016666667f  // ~1/60th second
        val expectedDepthChange = flipperSpeed * dtSec

        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Flipper(id = 1, lane = 0, depth = 0.5f, flipCooldown = 1f)),
            level = FULL_SPEED_LEVEL,
        )

        val frameTimeNanos = (1_000_000_000L + (dtSec * 1_000_000_000).toLong())
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = frameTimeNanos))

        assertEquals(1, result.enemies.size)
        val expectedDepth = 0.5f + expectedDepthChange
        assertEquals(expectedDepth, (result.enemies[0] as Enemy.Flipper).depth, 0.001f)
    }

    // === Visual effect emissions (Burst / Shake) ===
    // These are decorative, but they are still part of the reducer's effect contract: the reducer
    // names what happened and where, and the UI decides what it looks like. Asserting the emission
    // here is what keeps a future refactor from silently dropping the feedback.

    @Test
    fun `Destroying an enemy emits a Burst at that enemy's own lane and depth`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            playerLane = 8,  // away from the kill, so no player Burst muddies the assertion
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Flipper(id = 1, lane = 3, depth = 0.5f, flipCooldown = 1f)),
            projectiles = listOf(Projectile(id = 1, lane = 3, depth = 0.5f)),
            level = FULL_SPEED_LEVEL,
        )
        val (_, effects) = GameReducer.reduce(
            initial,
            GameIntent.Tick(frameTimeNanos = 1_000_000_000L + 16_666_667L),
        )

        val burst = effects.filterIsInstance<GameEffect.Burst>().single()
        assertEquals(BurstKind.Enemy, burst.kind)
        assertEquals(3, burst.lane)
        assertEquals(0.5f, burst.depth, 0.02f)
    }

    @Test
    fun `Losing a life emits a Player Burst at the rim and a Shake`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            playerLane = 4,
            lastFrameTimeNanos = 1_000_000_000L,
            // A Flipper already at the rim on the player's lane captures on this tick.
            enemies = listOf(Enemy.Flipper(id = 1, lane = 4, depth = 1f, flipCooldown = 1f)),
            lives = 3,
            level = FULL_SPEED_LEVEL,
        )
        val (result, effects) = GameReducer.reduce(
            initial,
            GameIntent.Tick(frameTimeNanos = 1_000_000_000L + 16_666_667L),
        )

        assertEquals(2, result.lives)
        val burst = effects.filterIsInstance<GameEffect.Burst>().single()
        assertEquals(BurstKind.Player, burst.kind)
        assertEquals(4, burst.lane)
        assertEquals(1f, burst.depth, 0.001f)

        val shake = effects.filterIsInstance<GameEffect.Shake>().single()
        assertTrue("shake intensity should be a 0..1 severity", shake.intensity in 0f..1f)
        assertTrue("a death should shake hard", shake.intensity > 0.5f)
    }

    @Test
    fun `Shooting a spike emits a Spike Burst but never a Shake`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            playerLane = 9,
            lastFrameTimeNanos = 1_000_000_000L,
            projectiles = listOf(Projectile(id = 1, lane = 2, depth = 0.3f)),
            spikes = mapOf(2 to 0.5f),
            level = FULL_SPEED_LEVEL,
        )
        val (_, effects) = GameReducer.reduce(
            initial,
            GameIntent.Tick(frameTimeNanos = 1_000_000_000L + 16_666_667L),
        )

        val burst = effects.filterIsInstance<GameEffect.Burst>().single()
        assertEquals(BurstKind.Spike, burst.kind)
        assertEquals(2, burst.lane)
        // Shake is reserved for losing a life; a spike hit is routine and must not jolt the camera.
        assertTrue(effects.filterIsInstance<GameEffect.Shake>().isEmpty())
    }

    @Test
    fun `An ordinary tick with nothing happening emits no Burst or Shake`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            playerLane = 0,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Flipper(id = 1, lane = 8, depth = 0.2f, flipCooldown = 1f)),
            level = FULL_SPEED_LEVEL,
        )
        val (_, effects) = GameReducer.reduce(
            initial,
            GameIntent.Tick(frameTimeNanos = 1_000_000_000L + 16_666_667L),
        )

        assertTrue(effects.filterIsInstance<GameEffect.Burst>().isEmpty())
        assertTrue(effects.filterIsInstance<GameEffect.Shake>().isEmpty())
    }

    // === Opening speed ramp ===
    // Levels 1..8 run the cast slower than the per-type speed constants say, so the steering is
    // learnable before the tube moves at full speed. Movement tests above pin to FULL_SPEED_LEVEL
    // precisely so this ramp is asserted here and nowhere else.

    /** Climbs a lone Flipper for one 1/60s tick at [level] and returns how far it moved. */
    private fun flipperClimbPerTick(level: Int): Float {
        val dtSec = 0.016666667f
        val initial = GameState(
            web = LevelFactory.circleWeb(sides = 16),
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Flipper(id = 1, lane = 0, depth = 0.5f, flipCooldown = 1f)),
            level = level,
        )
        val frameTimeNanos = 1_000_000_000L + (dtSec * 1_000_000_000).toLong()
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = frameTimeNanos))
        return (result.enemies[0] as Enemy.Flipper).depth - 0.5f
    }

    @Test
    fun `Level 1 enemies climb at the opening speed scale, not the full per-type speed`() {
        val dtSec = 0.016666667f
        val nominal = 0.3f * dtSec  // FLIPPER_SPEED * dt, what levels 9+ get
        assertEquals(nominal * OPENING_SPEED_SCALE, flipperClimbPerTick(level = 1), 0.0001f)
    }

    @Test
    fun `The opening speed ramp rises with level and reaches full speed at FULL_SPEED_LEVEL`() {
        val level1 = flipperClimbPerTick(level = 1)
        val level5 = flipperClimbPerTick(level = 5)
        val level9 = flipperClimbPerTick(level = FULL_SPEED_LEVEL)

        assertTrue("level 5 should be faster than level 1", level5 > level1)
        assertTrue("level 9 should be faster than level 5", level9 > level5)
        assertEquals(0.3f * 0.016666667f, level9, 0.0001f)  // exactly nominal, ramp spent
    }

    @Test
    fun `Past FULL_SPEED_LEVEL the tier scale takes over and keeps raising speed`() {
        val fullSpeed = flipperClimbPerTick(level = FULL_SPEED_LEVEL)
        // Level 17 is difficulty tier 1 -- the ramp is finished, so this is the +15%/tier scale
        // alone, proving the two multipliers compose rather than the opening ramp clobbering it.
        assertEquals(fullSpeed * 1.15f, flipperClimbPerTick(level = 17), 0.0001f)
    }

    @Test
    fun `A Flipper's depth clamps at 1f and does not exceed it even with large dt`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            playerLane = 0,  // player at lane 0
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Flipper(id = 1, lane = 1, depth = 0.99f, flipCooldown = 1f)),  // enemy on different lane
        )

        // Use a dt that would push over 1.0 if not clamped (but will be dt-clamped to 0.1)
        val frameTimeNanos = (1_000_000_000L + 500_000_000L)  // 0.5 seconds, but clamped to 0.1 by reducer
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = frameTimeNanos))

        assertEquals(1, result.enemies.size)
        // With dt clamped to 0.1, depth = 0.99 + 0.3 * 0.1 = 0.99 + 0.03 = 1.02, then clamped to 1.0
        assertEquals(1f, (result.enemies[0] as Enemy.Flipper).depth, 0.001f)  // clamped at 1f
    }

    @Test
    fun `A Flipper below FLIP_THRESHOLD_DEPTH does NOT change lanes even if flipCooldown is expired`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            playerLane = 5,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Flipper(id = 1, lane = 0, depth = 0.8f, flipCooldown = 0f)),  // below 0.85f, cooldown expired
        )

        val frameTimeNanos = (1_000_000_000L + 16_666_667L)  // 1/60th second
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = frameTimeNanos))

        assertEquals(1, result.enemies.size)
        assertEquals(0, (result.enemies[0] as Enemy.Flipper).lane)  // lane unchanged
    }

    @Test
    fun `A Flipper at threshold, cooldown expired, NOT aligned with player flips exactly one lane toward player - forward shorter`() {
        val web = LevelFactory.circleWeb(sides = 16)
        // Flipper at the RIM on lane 0, player at lane 2: forward distance 2, backward 14 -> steps forward.
        // Flips only happen at the rim now; a climbing Flipper holds its lane.
        val initial = GameState(
            web = web,
            playerLane = 2,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Flipper(id = 1, lane = 0, depth = 1f, flipCooldown = 0f)),
        )

        val frameTimeNanos = (1_000_000_000L + 16_666_667L)
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = frameTimeNanos))

        assertEquals(1, result.enemies.size)
        assertEquals(1, (result.enemies[0] as Enemy.Flipper).lane)  // stepped forward (0 -> 1)
    }

    @Test
    fun `A Flipper at threshold, cooldown expired, NOT aligned with player flips toward player - backward shorter`() {
        val web = LevelFactory.circleWeb(sides = 16)
        // Flipper at lane 0, player at lane 14: forward distance is 14, backward is 2, so should step backward
        val initial = GameState(
            web = web,
            playerLane = 14,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Flipper(id = 1, lane = 0, depth = 1f, flipCooldown = 0f)),
        )

        val frameTimeNanos = (1_000_000_000L + 16_666_667L)
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = frameTimeNanos))

        assertEquals(1, result.enemies.size)
        assertEquals(15, (result.enemies[0] as Enemy.Flipper).lane)  // stepped backward (0 -> 15)
    }

    @Test
    fun `A Flipper already on player's lane does NOT flip even past threshold with cooldown expired`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            playerLane = 5,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Flipper(id = 1, lane = 5, depth = 0.85f, flipCooldown = 0f)),
        )

        val frameTimeNanos = (1_000_000_000L + 16_666_667L)
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = frameTimeNanos))

        assertEquals(1, result.enemies.size)
        assertEquals(5, (result.enemies[0] as Enemy.Flipper).lane)  // stays on player's lane
    }

    @Test
    fun `Collision - projectile and enemy same lane within tolerance are both removed, score increases by 150`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Flipper(id = 1, lane = 3, depth = 0.5f, flipCooldown = 1f)),
            projectiles = listOf(Projectile(id = 10, lane = 3, depth = 0.505f)),
            score = 100,
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(0, result.enemies.size)  // enemy destroyed
        assertEquals(0, result.projectiles.size)  // projectile destroyed
        assertEquals(250, result.score)  // 100 + 150
    }

    @Test
    fun `Collision - same lane but depths further than tolerance neither is removed, score unchanged`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Flipper(id = 1, lane = 3, depth = 0.5f, flipCooldown = 1f)),
            projectiles = listOf(Projectile(id = 10, lane = 3, depth = 0.7f)),  // distance > 0.08
            score = 100,
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(1, result.enemies.size)  // enemy survives
        assertEquals(1, result.projectiles.size)  // projectile survives
        assertEquals(100, result.score)  // unchanged
    }

    @Test
    fun `Capture enemy at rim on player lane removes enemy and decrements lives by 1`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            playerLane = 5,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Flipper(id = 1, lane = 5, depth = 1f, flipCooldown = 1f)),
            lives = 3,
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(0, result.enemies.size)  // enemy captured and removed
        assertEquals(2, result.lives)  // 3 - 1
        assertEquals(GameStatus.Playing, result.status)  // still playing
    }

    @Test
    fun `Capture that brings lives to 0 sets status to GameOver`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            playerLane = 5,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Flipper(id = 1, lane = 5, depth = 1f, flipCooldown = 1f)),
            lives = 1,
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(0, result.lives)  // 1 - 1 = 0
        assertEquals(GameStatus.GameOver, result.status)  // game over
    }

    // === Phase 7 Spike Tests ===

    @Test
    fun `StartGame initializes spikes with an entry for every lane, all at 0f`() {
        val initial = GameState(status = GameStatus.GameOver)

        val (result, _) = GameReducer.reduce(initial, GameIntent.StartGame(startLevel = 1))

        assertEquals(16, result.spikes.size)  // one entry per lane (circleWeb has 16 sides)
        for (i in 0 until 16) {
            assertEquals(0f, result.spikes[i])
        }
    }

    @Test
    fun `A Tick grows every lane's spike by exactly SPIKE_GROWTH_RATE times dt`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val spikeGrowthRate = 0.05f
        val dtSec = 0.016666667f  // ~1/60th second
        val expectedGrowth = spikeGrowthRate * dtSec  // approx 0.000833f

        val initial = GameState(
            web = web,
            spikes = (0..15).associateWith { 0f },
            lastFrameTimeNanos = 1_000_000_000L,
        )

        val frameTimeNanos = (1_000_000_000L + (dtSec * 1_000_000_000).toLong())
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = frameTimeNanos))

        for (i in 0 until 16) {
            assertEquals(expectedGrowth, result.spikes[i] ?: 0f, 0.00001f)
        }
    }

    @Test
    fun `Spike growth clamps at 1f and does not exceed it with a large dt`() {
        val web = LevelFactory.circleWeb(sides = 16)

        val initial = GameState(
            web = web,
            spikes = (0..15).associateWith { 0.98f },  // very close to max
            lastFrameTimeNanos = 1_000_000_000L,
        )

        // dt will be (2_000_000_000 - 1_000_000_000) / 1e9 = 1.0 seconds, clamped to 0.1
        // growth = 0.05 * 0.1 = 0.005, so 0.98 + 0.005 = 0.985
        // But also test with even larger apparent dt that should still clamp properly
        val frameTimeNanos = (1_000_000_000L + 500_000_000L)  // 0.5s, but clamped to 0.1
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = frameTimeNanos))

        for (i in 0 until 16) {
            // After clamping dt to 0.1, growth = 0.05 * 0.1 = 0.005, so 0.98 + 0.005 = 0.985
            // Still less than 1.0, so verify it doesn't exceed the max
            assertTrue(result.spikes[i] ?: 0f <= 1.0f)
            assertEquals(0.985f, result.spikes[i] ?: 0f, 0.001f)
        }
    }

    @Test
    fun `Drag onto a lane whose spike is below SPIKE_DEATH_THRESHOLD does NOT cost a life`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val degreesPerLane = 360f / 16f
        val initial = GameState(
            web = web,
            playerLane = 0,
            dragAccumulatorDeg = 0f,
            spikes = (0..15).associateWith { 0.5f },  // all below 0.95f threshold
            lives = 3,
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Drag(deltaAngleDeg = degreesPerLane))

        assertEquals(1, result.playerLane)  // changed lane
        assertEquals(3, result.lives)  // no damage
        assertEquals(GameStatus.Playing, result.status)
    }

    @Test
    fun `Drag onto a lane whose spike is at or above SPIKE_DEATH_THRESHOLD costs exactly one life`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val degreesPerLane = 360f / 16f
        val initial = GameState(
            web = web,
            playerLane = 0,
            dragAccumulatorDeg = 0f,
            spikes = (0..15).associateWith { 0f }
                .toMutableMap()
                .apply { set(1, 0.95f) },  // lane 1 has lethal spike
            lives = 3,
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Drag(deltaAngleDeg = degreesPerLane))

        assertEquals(1, result.playerLane)  // moved to lethal lane
        assertEquals(2, result.lives)  // 3 - 1
        assertEquals(GameStatus.Playing, result.status)
    }

    @Test
    fun `Spike death that brings lives to 0 sets status to GameOver`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val degreesPerLane = 360f / 16f
        val initial = GameState(
            web = web,
            playerLane = 0,
            dragAccumulatorDeg = 0f,
            spikes = (0..15).associateWith { 0f }
                .toMutableMap()
                .apply { set(1, 0.95f) },  // lane 1 has lethal spike
            lives = 1,
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Drag(deltaAngleDeg = degreesPerLane))

        assertEquals(0, result.lives)  // 1 - 1 = 0
        assertEquals(GameStatus.GameOver, result.status)
    }

    @Test
    fun `Shooting a spike reduces that lane's length by exactly SPIKE_SEGMENT_LENGTH, destroys projectile, adds 10 to score`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val spikeSegmentLength = 0.15f
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            projectiles = listOf(Projectile(id = 1, lane = 3, depth = 0.3f)),  // in range of spike
            spikes = (0..15).associateWith { 0f }
                .toMutableMap()
                .apply { set(3, 0.5f) },  // lane 3 has grown spike
            score = 100,
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(0, result.projectiles.size)  // projectile destroyed
        assertEquals(0.5f - spikeSegmentLength, result.spikes[3] ?: 0f, 0.001f)  // spike shrunk by segment length
        assertEquals(110, result.score)  // 100 + 10
    }

    @Test
    fun `Projectile is consumed by enemy collision, NOT also by spike on same lane same tick`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Flipper(id = 1, lane = 3, depth = 0.5f, flipCooldown = 1f)),
            projectiles = listOf(Projectile(id = 10, lane = 3, depth = 0.505f)),  // will collide with enemy
            spikes = (0..15).associateWith { 0f }
                .toMutableMap()
                .apply { set(3, 0.5f) },  // also has spike at same lane
            score = 0,
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        // Projectile should be consumed by enemy collision, not spike
        assertEquals(0, result.projectiles.size)
        assertEquals(0, result.enemies.size)
        assertEquals(150, result.score)  // only enemy collision score, not spike + enemy
        assertEquals(0.5f, result.spikes[3] ?: 0f, 0.001f)  // spike unchanged (projectile didn't hit it)
    }

    // === Phase 8 Warp Tests ===

    @Test
    fun `A real open-field web clamps at both boundary lanes without wrapping`() {
        // 10 lanes from a real roster shape (the flat line, level 11), not from a helper that only
        // the tests used.
        val web = LevelFactory.outlineWeb(LevelFactory.flatLineCorners(), lanes = 10, closed = false)
        assertEquals(10, web.laneCount)
        val degreesPerLane = 360f / 10f  // 36f, same convention as existing open-web tests

        // Try to drag past the last lane (index 9)
        val atEnd = GameState(web = web, playerLane = 9, dragAccumulatorDeg = 0f)
        val (afterForward, _) = GameReducer.reduce(atEnd, GameIntent.Drag(deltaAngleDeg = degreesPerLane))
        assertEquals(9, afterForward.playerLane)
        assertEquals(0f, afterForward.dragAccumulatorDeg)

        // Try to drag past the first lane (index 0)
        val atStart = GameState(web = web, playerLane = 0, dragAccumulatorDeg = 0f)
        val (afterBackward, _) = GameReducer.reduce(atStart, GameIntent.Drag(deltaAngleDeg = -degreesPerLane))
        assertEquals(0, afterBackward.playerLane)
        assertEquals(0f, afterBackward.dragAccumulatorDeg)
    }

    @Test
    fun `All enemies cleared after at least one spawned this level triggers Warping with a full warp timer`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = emptyList(),
            enemiesSpawnedThisLevel = 1,
            enemySpawnTimerSec = 5f,      // far from spawning another one this tick
            status = GameStatus.Playing,
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(GameStatus.Warping, result.status)
        assertEquals(WARP_DURATION_SEC, result.warpTimerSec, 0.001f)
    }

    @Test
    fun `Empty enemies list before any enemy has spawned this level does NOT trigger Warping`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = emptyList(),
            enemiesSpawnedThisLevel = 0,
            enemySpawnTimerSec = 5f,
            status = GameStatus.Playing,
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(GameStatus.Playing, result.status)
        assertEquals(0f, result.warpTimerSec)
    }

    @Test
    fun `Empty enemies field does NOT trigger Warping while waveEnemiesRemaining is still positive`() {
        // Phase 14 wave-cap fix: the field can go momentarily empty between one enemy's
        // destruction and the next spawner firing. Warp must wait for the whole tier-scaled
        // wave budget to be exhausted, not just for a momentarily-empty field.
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = emptyList(),
            enemiesSpawnedThisLevel = 1,
            enemySpawnTimerSec = 5f,       // far from spawning another one this tick
            waveEnemiesRemaining = 3,      // budget not yet exhausted
            status = GameStatus.Playing,
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(GameStatus.Playing, result.status)
        assertEquals(0f, result.warpTimerSec)
        assertEquals(3, result.waveEnemiesRemaining)
    }

    @Test
    fun `A Tick while Warping decrements warpTimerSec by dt and does not touch enemies or spikes`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            status = GameStatus.Warping,
            warpTimerSec = 1.0f,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Flipper(id = 1, lane = 0, depth = 0.5f, flipCooldown = 1f)),
            spikes = mapOf(0 to 0.3f),
        )

        val dtSec = 0.016666667f
        val frameTimeNanos = 1_000_000_000L + (dtSec * 1_000_000_000).toLong()
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = frameTimeNanos))

        assertEquals(GameStatus.Warping, result.status)
        assertEquals(1.0f - dtSec, result.warpTimerSec, 0.001f)
        assertEquals(1, result.enemies.size)  // untouched, no movement/collision processing
        assertEquals(0.3f, result.spikes[0])  // untouched, no growth
    }

    @Test
    fun `A Tick while Warping whose timer reaches zero advances the level, loads the next web, and resets per-level state`() {
        val initial = GameState(
            status = GameStatus.Warping,
            level = 1,
            warpTimerSec = 0.01f,  // about to expire
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Flipper(id = 1, lane = 0, depth = 0.5f, flipCooldown = 1f)),
            spikes = mapOf(0 to 0.9f),
            score = 500,
            lives = 2,
            playerLane = 7,
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(GameStatus.Playing, result.status)
        assertEquals(2, result.level)
        assertEquals(true, result.web.closed)    // level 2 is the Square, a closed tube
        assertEquals(16, result.web.vertices.size)
        assertEquals(emptyList<Any>(), result.enemies)
        assertEquals(emptyList<Any>(), result.projectiles)
        assertEquals(0, result.playerLane)
        assertEquals(16, result.spikes.size)     // one entry per lane of the new web
        assertEquals(0f, result.spikes[0])
        assertEquals(0, result.enemiesSpawnedThisLevel)
        assertEquals(0f, result.warpTimerSec)
        assertEquals(500, result.score)  // preserved across warp
        assertEquals(2, result.lives)    // preserved across warp
    }

    @Test
    fun `Warp completion sets the new level's tier-scaled waveEnemiesRemaining budget`() {
        val initial = GameState(
            status = GameStatus.Warping,
            level = 16,  // advancing to level 17 -> tier (17-1)/16 = 1 -> wave size 11
            warpTimerSec = 0.01f,
            lastFrameTimeNanos = 1_000_000_000L,
            waveEnemiesRemaining = 0,  // exhausted from the level just cleared
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(17, result.level)
        assertEquals(11, result.waveEnemiesRemaining)
    }

            @Test
    fun `StartGame sets highScoreAtStart from the intent and resets isNewHighScore to false`() {
        val initial = GameState(isNewHighScore = true, highScoreAtStart = 999)

        val (result, _) = GameReducer.reduce(initial, GameIntent.StartGame(startLevel = 1, highScoreAtStart = 5000))

        assertEquals(5000, result.highScoreAtStart)
        assertEquals(false, result.isNewHighScore)
    }

    @Test
    fun `A Tick while GameOver does not move enemies, spawn, or change score, but still advances frameCount`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            status = GameStatus.GameOver,
            frameCount = 10,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Flipper(id = 1, lane = 0, depth = 0.5f, flipCooldown = 1f)),
            enemySpawnTimerSec = 0.001f,  // would spawn immediately if this status weren't gated
            score = 250,
            spikes = mapOf(0 to 0.3f),
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(GameStatus.GameOver, result.status)
        assertEquals(11, result.frameCount)
        assertEquals(1, result.enemies.size)
        assertEquals(0.5f, (result.enemies[0] as Enemy.Flipper).depth)  // unchanged, no movement
        assertEquals(250, result.score)
        assertEquals(0.3f, result.spikes[0])  // unchanged, no growth
    }

    @Test
    fun `A Tick while Paused does not move enemies, spawn, or change score, but still advances frameCount`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            status = GameStatus.Paused,
            frameCount = 10,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Flipper(id = 1, lane = 0, depth = 0.5f, flipCooldown = 1f)),
            enemySpawnTimerSec = 0.001f,
            score = 250,
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(GameStatus.Paused, result.status)
        assertEquals(11, result.frameCount)
        assertEquals(1, result.enemies.size)
        assertEquals(250, result.score)
    }

    @Test
    fun `Lethal-spike Drag-death with score above highScoreAtStart sets isNewHighScore true`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val degreesPerLane = 360f / 16f
        val initial = GameState(
            web = web,
            playerLane = 0,
            dragAccumulatorDeg = 0f,
            spikes = (0..15).associateWith { 0f }.toMutableMap().apply { set(1, 0.95f) },
            lives = 1,
            score = 500,
            highScoreAtStart = 100,
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Drag(deltaAngleDeg = degreesPerLane))

        assertEquals(GameStatus.GameOver, result.status)
        assertEquals(true, result.isNewHighScore)
    }

    @Test
    fun `Lethal-spike Drag-death with score at or below highScoreAtStart leaves isNewHighScore false`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val degreesPerLane = 360f / 16f
        val initial = GameState(
            web = web,
            playerLane = 0,
            dragAccumulatorDeg = 0f,
            spikes = (0..15).associateWith { 0f }.toMutableMap().apply { set(1, 0.95f) },
            lives = 1,
            score = 100,
            highScoreAtStart = 500,
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Drag(deltaAngleDeg = degreesPerLane))

        assertEquals(GameStatus.GameOver, result.status)
        assertEquals(false, result.isNewHighScore)
    }

    @Test
    fun `Capture-death with score above highScoreAtStart sets isNewHighScore true`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            playerLane = 5,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Flipper(id = 1, lane = 5, depth = 1f, flipCooldown = 1f)),
            lives = 1,
            score = 500,
            highScoreAtStart = 100,
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(0, result.lives)
        assertEquals(GameStatus.GameOver, result.status)
        assertEquals(true, result.isNewHighScore)
    }

        @Test
    fun `SubmitInitials while GameOver with a new high score emits SaveHighScore and clears isNewHighScore`() {
        val initial = GameState(
            status = GameStatus.GameOver,
            isNewHighScore = true,
            score = 12345,
        )

        val (result, effects) = GameReducer.reduce(initial, GameIntent.SubmitInitials(initials = "ABC"))

        assertEquals(false, result.isNewHighScore)
        assertEquals(listOf(GameEffect.SaveHighScore(score = 12345, initials = "ABC")), effects)
    }

    @Test
    fun `SubmitInitials when isNewHighScore is false is a no-op`() {
        val initial = GameState(status = GameStatus.Playing, isNewHighScore = false, score = 999)

        val (result, effects) = GameReducer.reduce(initial, GameIntent.SubmitInitials(initials = "ABC"))

        assertEquals(initial, result)
        assertEquals(emptyList<GameEffect>(), effects)
    }

    @Test
    fun `ExitToMenu always emits RequestExitToMenu and leaves state unchanged`() {
        val initial = GameState(status = GameStatus.GameOver, score = 42)

        val (result, effects) = GameReducer.reduce(initial, GameIntent.ExitToMenu)

        assertEquals(initial, result)
        assertEquals(listOf(GameEffect.RequestExitToMenu), effects)
    }

    // === Phase 10 Superzapper Tests ===

    @Test
    fun `ZapperPressed at full charge clears all enemies, decrements to 1 charge, emits ZapperFiredAll`() {
        val initial = GameState(
            status = GameStatus.Playing,
            zapperCharges = 2,
            enemies = listOf(
                Enemy.Flipper(id = 1, lane = 0, depth = 0.5f, flipCooldown = 1f),
                Enemy.Flipper(id = 2, lane = 3, depth = 0.2f, flipCooldown = 1f),
            ),
        )

        val (result, effects) = GameReducer.reduce(initial, GameIntent.ZapperPressed(randomSeed = 0))

        assertEquals(emptyList<Enemy>(), result.enemies)
        assertEquals(1, result.zapperCharges)
        // Event, haptic, then one burst per enemy actually removed -- the zapper used to clear the
        // field with no visual at all (Chapter 20).
        assertEquals(
            listOf(
                GameEffect.ZapperFiredAll,
                GameEffect.Vibrate(HapticPattern.Zapper),
                GameEffect.Burst(0, 0.5f, BurstKind.Enemy),
                GameEffect.Burst(3, 0.2f, BurstKind.Enemy),
            ),
            effects,
        )
    }

    @Test
    fun `ZapperPressed at 1 charge kills exactly one enemy chosen deterministically by randomSeed, decrements to 0, emits ZapperFiredRandom`() {
        val initial = GameState(
            status = GameStatus.Playing,
            zapperCharges = 1,
            enemies = listOf(
                Enemy.Flipper(id = 1, lane = 0, depth = 0.5f, flipCooldown = 1f),
                Enemy.Flipper(id = 2, lane = 3, depth = 0.2f, flipCooldown = 1f),
                Enemy.Flipper(id = 3, lane = 7, depth = 0.9f, flipCooldown = 1f),
            ),
        )

        val (result, effects) = GameReducer.reduce(initial, GameIntent.ZapperPressed(randomSeed = 1))

        assertEquals(2, result.enemies.size)
        assertEquals(false, result.enemies.any { it.id == 2L })  // seed 1 % 3 enemies -> index 1 -> id 2 removed
        assertEquals(0, result.zapperCharges)
        assertEquals(
            listOf(
                GameEffect.ZapperFiredRandom,
                GameEffect.Vibrate(HapticPattern.Zapper),
                GameEffect.Burst(3, 0.2f, BurstKind.Enemy),  // the enemy it actually killed
            ),
            effects,
        )
    }

    @Test
    fun `ZapperPressed random-kill selection is safe for a negative randomSeed via Euclidean mod`() {
        val initial = GameState(
            status = GameStatus.Playing,
            zapperCharges = 1,
            enemies = listOf(
                Enemy.Flipper(id = 1, lane = 0, depth = 0.5f, flipCooldown = 1f),
                Enemy.Flipper(id = 2, lane = 3, depth = 0.2f, flipCooldown = 1f),
            ),
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.ZapperPressed(randomSeed = -1))

        assertEquals(1, result.enemies.size)  // exactly one removed, no crash
    }

    @Test
    fun `ZapperPressed at 1 charge with no enemies on field still consumes the charge without crashing`() {
        val initial = GameState(status = GameStatus.Playing, zapperCharges = 1, enemies = emptyList())

        val (result, effects) = GameReducer.reduce(initial, GameIntent.ZapperPressed(randomSeed = 42))

        assertEquals(emptyList<Enemy>(), result.enemies)
        assertEquals(0, result.zapperCharges)
        // No enemy, so no burst -- the charge is still spent, and still felt.
        assertEquals(
            listOf(GameEffect.ZapperFiredRandom, GameEffect.Vibrate(HapticPattern.Zapper)),
            effects,
        )
    }

    @Test
    fun `ZapperPressed at 0 charges is a no-op`() {
        val initial = GameState(
            status = GameStatus.Playing,
            zapperCharges = 0,
            enemies = listOf(Enemy.Flipper(id = 1, lane = 0, depth = 0.5f, flipCooldown = 1f)),
        )

        val (result, effects) = GameReducer.reduce(initial, GameIntent.ZapperPressed(randomSeed = 7))

        assertEquals(initial, result)
        assertEquals(emptyList<GameEffect>(), effects)
    }

    @Test
    fun `ZapperPressed while not Playing is a no-op regardless of charges`() {
        val initial = GameState(
            status = GameStatus.GameOver,
            zapperCharges = 2,
            enemies = listOf(Enemy.Flipper(id = 1, lane = 0, depth = 0.5f, flipCooldown = 1f)),
        )

        val (result, effects) = GameReducer.reduce(initial, GameIntent.ZapperPressed(randomSeed = 7))

        assertEquals(initial, result)
        assertEquals(emptyList<GameEffect>(), effects)
    }

    @Test
    fun `StartGame resets zapperCharges to 2`() {
        val initial = GameState(zapperCharges = 0)

        val (result, _) = GameReducer.reduce(initial, GameIntent.StartGame(startLevel = 1))

        assertEquals(2, result.zapperCharges)
    }

    // === Phase 15 scoring/lives feature tests (spec.md §13 rules that were never wired up) ===

    @Test
    fun `ZapperPressed full-clear awards 50 points per enemy actually cleared`() {
        val initial = GameState(
            status = GameStatus.Playing,
            zapperCharges = 2,
            score = 100,
            enemies = listOf(
                Enemy.Flipper(id = 1, lane = 0, depth = 0.5f, flipCooldown = 1f),
                Enemy.Flipper(id = 2, lane = 3, depth = 0.2f, flipCooldown = 1f),
                Enemy.Flipper(id = 3, lane = 7, depth = 0.9f, flipCooldown = 1f),
            ),
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.ZapperPressed(randomSeed = 0))

        assertEquals(100 + 3 * 50, result.score)
    }

    @Test
    fun `ZapperPressed full-clear with an empty field awards zero bonus, not a flat amount`() {
        val initial = GameState(status = GameStatus.Playing, zapperCharges = 2, score = 100, enemies = emptyList())

        val (result, _) = GameReducer.reduce(initial, GameIntent.ZapperPressed(randomSeed = 0))

        assertEquals(100, result.score)
    }

    @Test
    fun `ZapperPressed random-kill awards a flat 100 whether or not an enemy was actually removed`() {
        val withEnemy = GameState(
            status = GameStatus.Playing,
            zapperCharges = 1,
            score = 200,
            enemies = listOf(Enemy.Flipper(id = 1, lane = 0, depth = 0.5f, flipCooldown = 1f)),
        )
        val (resultWithEnemy, _) = GameReducer.reduce(withEnemy, GameIntent.ZapperPressed(randomSeed = 0))
        assertEquals(300, resultWithEnemy.score)

        val empty = GameState(status = GameStatus.Playing, zapperCharges = 1, score = 200, enemies = emptyList())
        val (resultEmpty, _) = GameReducer.reduce(empty, GameIntent.ZapperPressed(randomSeed = 0))
        assertEquals(300, resultEmpty.score)
    }

    @Test
    fun `A warp completion trigger awards 1000 times the level just cleared`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            status = GameStatus.Playing,
            level = 3,
            score = 500,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = emptyList(),
            enemiesSpawnedThisLevel = 1,
            waveEnemiesRemaining = 0,
            enemySpawnTimerSec = 5f,
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(GameStatus.Warping, result.status)
        assertEquals(500 + 1000 * 3, result.score)
    }

        @Test
    fun `Crossing a 10,000-point multiple within one Tick earns exactly one extra life`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            status = GameStatus.Playing,
            score = 9_900,  // + a 150-pt Flipper kill this tick -> 10,050, crossing one threshold
            lives = 3,
            enemiesSpawnedThisLevel = 0,  // keep the warp-clear bonus out of this test entirely
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Flipper(id = 1, lane = 0, depth = 0.5f, flipCooldown = 1f)),
            projectiles = listOf(Projectile(id = 1, lane = 0, depth = 0.5f)),
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(10_050, result.score)
        assertEquals(4, result.lives)
    }

    @Test
    fun `Extra lives earned are capped at 6 even when already at the cap`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            status = GameStatus.Playing,
            score = 9_900,
            lives = 6,
            enemiesSpawnedThisLevel = 0,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Flipper(id = 1, lane = 0, depth = 0.5f, flipCooldown = 1f)),
            projectiles = listOf(Projectile(id = 1, lane = 0, depth = 0.5f)),
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(6, result.lives)
    }

    @Test
    fun `No extra life is awarded on the exact Tick that also ends the game`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            status = GameStatus.Playing,
            score = 9_900,
            lives = 1,
            playerLane = 5,  // a different lane from the Flipper being shot, so both can happen this tick
            enemiesSpawnedThisLevel = 0,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(
                // shot by the projectile below -> +150 score, crossing the 10,000 threshold
                Enemy.Flipper(id = 1, lane = 0, depth = 0.5f, flipCooldown = 1f),
                // separately captures the player this same tick -> lives 1 -> 0 -> GameOver
                Enemy.Flipper(id = 2, lane = 5, depth = 1f, flipCooldown = 1f),
            ),
            projectiles = listOf(Projectile(id = 1, lane = 0, depth = 0.5f)),
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(GameStatus.GameOver, result.status)
        assertEquals(0, result.lives)
        assertEquals(10_050, result.score)  // score bonus still applies, just not the life
    }

    @Test
    fun `Warp completion resets zapperCharges to 2 even if it was fully drained before warping`() {
        val initial = GameState(
            status = GameStatus.Warping,
            level = 1,
            warpTimerSec = 0.01f,
            lastFrameTimeNanos = 1_000_000_000L,
            zapperCharges = 0,
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(2, result.zapperCharges)
    }

    // === Phase 11 Spiker Tests ===

    @Test
    fun `A climbing Spiker's depth increases by exactly SPIKER_SPEED times dt`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val spikerSpeed = 0.25f
        val dtSec = 0.016666667f
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Spiker(id = 1, lane = 0, depth = 0.5f, direction = 1)),
            level = FULL_SPEED_LEVEL,
        )
        val frameTimeNanos = 1_000_000_000L + (dtSec * 1_000_000_000).toLong()
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = frameTimeNanos))

        val spiker = result.enemies[0] as Enemy.Spiker
        assertEquals(0.5f + spikerSpeed * dtSec, spiker.depth, 0.001f)
        assertEquals(1, spiker.direction)
    }

    @Test
    fun `A retreating Spiker's depth decreases by exactly SPIKER_SPEED times dt`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val spikerSpeed = 0.25f
        val dtSec = 0.016666667f
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Spiker(id = 1, lane = 0, depth = 0.5f, direction = -1)),
            level = FULL_SPEED_LEVEL,
        )
        val frameTimeNanos = 1_000_000_000L + (dtSec * 1_000_000_000).toLong()
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = frameTimeNanos))

        val spiker = result.enemies[0] as Enemy.Spiker
        assertEquals(0.5f - spikerSpeed * dtSec, spiker.depth, 0.001f)
        assertEquals(-1, spiker.direction)
    }

    @Test
    fun `A Spiker reaching the rim clamps depth at 1f and flips direction to retreat`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Spiker(id = 1, lane = 0, depth = 0.99f, direction = 1)),
        )
        val frameTimeNanos = 1_000_000_000L + 500_000_000L  // 0.5s, clamped to 0.1s by the reducer
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = frameTimeNanos))

        val spiker = result.enemies[0] as Enemy.Spiker
        assertEquals(1f, spiker.depth, 0.001f)
        assertEquals(-1, spiker.direction)
    }

    @Test
    fun `A Spiker reaching the center clamps depth at 0f and flips direction to climb`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Spiker(id = 1, lane = 0, depth = 0.01f, direction = -1)),
        )
        val frameTimeNanos = 1_000_000_000L + 500_000_000L
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = frameTimeNanos))

        val spiker = result.enemies[0] as Enemy.Spiker
        assertEquals(0f, spiker.depth, 0.001f)
        assertEquals(1, spiker.direction)
    }

    @Test
    fun `A climbing Spiker extends its lane's spike to at least its own post-move depth`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Spiker(id = 1, lane = 3, depth = 0.5f, direction = 1)),
            spikes = mapOf(3 to 0.1f),  // passive spike far behind the Spiker's position
        )
        val frameTimeNanos = 1_000_000_000L + 16_666_667L
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = frameTimeNanos))

        val spiker = result.enemies[0] as Enemy.Spiker
        assertTrue((result.spikes[3] ?: 0f) >= spiker.depth - 0.0001f)
    }

    @Test
    fun `A Spiker does NOT shrink a lane's spike that is already longer than its own depth`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Spiker(id = 1, lane = 3, depth = 0.2f, direction = 1)),
            spikes = mapOf(3 to 0.8f),  // already-longer spike from earlier growth
        )
        val frameTimeNanos = 1_000_000_000L + 16_666_667L
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = frameTimeNanos))

        assertTrue((result.spikes[3] ?: 0f) >= 0.8f)
    }

    @Test
    fun `A Spiker at the rim on the player's lane does NOT capture -- only Flipper captures`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            playerLane = 5,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Spiker(id = 1, lane = 5, depth = 1f, direction = -1)),
            lives = 3,
        )
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(3, result.lives)
        assertEquals(1, result.enemies.size)
        assertEquals(GameStatus.Playing, result.status)
    }

    @Test
    fun `Destroying a Spiker via collision awards 50 points, not the Flipper's 150`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Spiker(id = 1, lane = 3, depth = 0.5f, direction = 1)),
            projectiles = listOf(Projectile(id = 10, lane = 3, depth = 0.505f)),
            score = 100,
        )
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(0, result.enemies.size)
        assertEquals(0, result.projectiles.size)
        assertEquals(150, result.score)  // 100 + 50
    }

    @Test
    fun `A Spiker spawns after spikerSpawnTimerSec counts down to zero, on its own independent timer from Flipper's`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            level = 4,                     // Spikers are introduced on level 4
            enemySpawnTimerSec = 5f,       // Flipper's timer far from firing
            spikerSpawnTimerSec = 0.01f,   // Spiker's timer about to fire
            nextEnemyId = 20L,
            nextSpikerSpawnLane = 3,
            enemies = emptyList(),
            enemiesSpawnedThisLevel = 0,
            waveEnemiesRemaining = 1,
        )
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(1, result.enemies.size)
        val spiker = result.enemies[0] as Enemy.Spiker
        assertEquals(20L, spiker.id)
        assertEquals(3, spiker.lane)
        assertEquals(0f, spiker.depth)
        assertEquals(1, spiker.direction)
        assertEquals(4, result.nextSpikerSpawnLane)
        assertEquals(21L, result.nextEnemyId)
        assertEquals(3.5f, result.spikerSpawnTimerSec, 0.001f)  // reset to SPIKER_SPAWN_INTERVAL_SEC
        assertEquals(1, result.enemiesSpawnedThisLevel)
    }

    // === Phase 11 Fuseball Tests ===

    @Test
    fun `A Fuseball's depth increases by exactly FUSEBALL_SPEED times dt while climbing`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val fuseballSpeed = 0.35f
        val dtSec = 0.016666667f
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Fuseball(id = 1, lane = 0, depth = 0.5f, jumpCooldown = 1f)),
            level = FULL_SPEED_LEVEL,
        )
        val frameTimeNanos = 1_000_000_000L + (dtSec * 1_000_000_000).toLong()
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = frameTimeNanos))

        val fuseball = result.enemies[0] as Enemy.Fuseball
        assertEquals(0.5f + fuseballSpeed * dtSec, fuseball.depth, 0.001f)
    }

    @Test
    fun `A Fuseball's depth clamps at 1f and does not exceed it with a large dt`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            playerLane = 0,  // player at lane 0
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Fuseball(id = 1, lane = 3, depth = 0.99f, jumpCooldown = 5f)),  // enemy far from player
        )
        val frameTimeNanos = 1_000_000_000L + 500_000_000L  // 0.5s, clamped to 0.1s by the reducer
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = frameTimeNanos))

        val fuseball = result.enemies[0] as Enemy.Fuseball
        assertEquals(1f, fuseball.depth, 0.001f)
    }

    @Test
    fun `A Fuseball off cooldown jumps to an adjacent lane, direction determined by (randomSeed plus id) mod 2`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Fuseball(id = 4, lane = 5, depth = 0.5f, jumpCooldown = 0f)),
        )
        // randomSeed=0, id=4 -> (0+4).mod(2) == 0 -> jumpForward == true -> lane 5 -> 6
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L, randomSeed = 0))

        val fuseball = result.enemies[0] as Enemy.Fuseball
        assertEquals(6, fuseball.lane)
        assertEquals(0.8f, fuseball.jumpCooldown, 0.001f)  // reset to FUSEBALL_JUMP_COOLDOWN_SEC
    }

    @Test
    fun `A Fuseball with a randomSeed plus id that is odd jumps backward instead`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Fuseball(id = 5, lane = 5, depth = 0.5f, jumpCooldown = 0f)),
        )
        // randomSeed=0, id=5 -> (0+5).mod(2) == 1 -> jumpForward == false -> lane 5 -> 4
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L, randomSeed = 0))

        val fuseball = result.enemies[0] as Enemy.Fuseball
        assertEquals(4, fuseball.lane)
    }

    @Test
    fun `A Fuseball still on cooldown does NOT jump even off Playing status is fine but timer positive`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Fuseball(id = 1, lane = 5, depth = 0.5f, jumpCooldown = 5f)),
        )
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L, randomSeed = 0))

        val fuseball = result.enemies[0] as Enemy.Fuseball
        assertEquals(5, fuseball.lane)  // unchanged, still cooling down
        assertTrue(fuseball.jumpCooldown < 5f)  // cooldown ticked down though
    }

    @Test
    fun `A Fuseball jump wraps around on a closed web (lane 15 forward becomes lane 0)`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Fuseball(id = 4, lane = 15, depth = 0.5f, jumpCooldown = 0f)),
        )
        // id=4, randomSeed=0 -> jumpForward == true -> lane 15 -> wraps to 0
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L, randomSeed = 0))

        val fuseball = result.enemies[0] as Enemy.Fuseball
        assertEquals(0, fuseball.lane)
    }

    @Test
    fun `A Fuseball jump clamps at the boundary on an open web instead of wrapping`() {
        val openWeb = WebShape(
            vertices = listOf(Offset(1f, 0f), Offset(0f, 1f), Offset(-1f, 0f), Offset(0f, -1f)),
            closed = false,
        )
        val initial = GameState(
            web = openWeb,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Fuseball(id = 5, lane = 0, depth = 0.5f, jumpCooldown = 0f)),
        )
        // id=5, randomSeed=0 -> jumpForward == false -> lane 0 backward -> clamps at 0, no wraparound
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L, randomSeed = 0))

        val fuseball = result.enemies[0] as Enemy.Fuseball
        assertEquals(0, fuseball.lane)
    }

    @Test
    fun `A Fuseball at the rim on the player's exact lane captures and costs a life`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            playerLane = 5,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Fuseball(id = 1, lane = 5, depth = 1f, jumpCooldown = 5f)),
            lives = 3,
        )
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(2, result.lives)
        assertEquals(0, result.enemies.size)
    }

    @Test
    fun `A Fuseball at the rim one lane away from the player also captures -- unsafe to be near`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            playerLane = 5,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Fuseball(id = 1, lane = 6, depth = 1f, jumpCooldown = 5f)),
            lives = 3,
        )
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(2, result.lives)
        assertEquals(0, result.enemies.size)
    }

    @Test
    fun `A Fuseball at the rim two lanes away from the player does NOT capture`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            playerLane = 5,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Fuseball(id = 1, lane = 7, depth = 1f, jumpCooldown = 5f)),
            lives = 3,
        )
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(3, result.lives)
        assertEquals(1, result.enemies.size)
    }

    @Test
    fun `Destroying a Fuseball via collision awards 50 points`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Fuseball(id = 1, lane = 3, depth = 0.5f, jumpCooldown = 5f, crossProgress = 0.5f)),
            projectiles = listOf(Projectile(id = 10, lane = 3, depth = 0.505f)),
            score = 100,
        )
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(0, result.enemies.size)
        assertEquals(0, result.projectiles.size)
        assertEquals(150, result.score)  // 100 + 50
    }

    // === Phase 11 Pulsar Tests ===

    @Test
    fun `A Pulsar's pulseTimer ticks down while Idle and does not change state until it reaches zero`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val dtSec = 0.016666667f
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Pulsar(id = 1, lane = 0, depth = 0.6f, pulseState = PulsarPulseState.Idle, pulseTimer = 2f)),
        )
        val frameTimeNanos = 1_000_000_000L + (dtSec * 1_000_000_000).toLong()
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = frameTimeNanos))

        val pulsar = result.enemies[0] as Enemy.Pulsar
        assertEquals(PulsarPulseState.Idle, pulsar.pulseState)
        assertEquals(2f - dtSec, pulsar.pulseTimer, 0.001f)
    }

                    @Test
    fun `A Pulsar discharging while the player is NOT in its lane costs no life`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            playerLane = 9,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Pulsar(id = 1, lane = 5, depth = 0.6f, pulseState = PulsarPulseState.Charging, pulseTimer = 0.01f)),
            lives = 3,
        )
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(3, result.lives)
    }

    @Test
    fun `A Pulsar is NOT removed from the field after discharging on the player, unlike Flipper or Fuseball capture`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            playerLane = 5,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Pulsar(id = 1, lane = 5, depth = 0.6f, pulseState = PulsarPulseState.Charging, pulseTimer = 0.01f)),
            lives = 3,
        )
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(1, result.enemies.size)  // still on the field
    }

        @Test
    fun `Destroying a Pulsar via collision awards 200 points`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Pulsar(id = 1, lane = 3, depth = 0.5f, pulseState = PulsarPulseState.Idle, pulseTimer = 2f)),
            projectiles = listOf(Projectile(id = 10, lane = 3, depth = 0.505f)),
            score = 100,
        )
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(0, result.enemies.size)
        assertEquals(300, result.score)  // 100 + 200
    }

    @Test
    fun `A Pulsar spawns after pulsarSpawnTimerSec counts down to zero, fixed at its spawn depth, starting Idle`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            level = 17,                    // Pulsars are introduced on level 17
            pulsarSpawnTimerSec = 0.01f,
            nextEnemyId = 30L,
            nextPulsarSpawnLane = 2,
            enemies = emptyList(),
            enemiesSpawnedThisLevel = 0,
            waveEnemiesRemaining = 1,
        )
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(1, result.enemies.size)
        val pulsar = result.enemies[0] as Enemy.Pulsar
        assertEquals(30L, pulsar.id)
        assertEquals(2, pulsar.lane)
        assertEquals(0.6f, pulsar.depth, 0.001f)
        assertEquals(PulsarPulseState.Idle, pulsar.pulseState)
        assertEquals(3, result.nextPulsarSpawnLane)
        assertEquals(31L, result.nextEnemyId)
        assertEquals(1, result.enemiesSpawnedThisLevel)
    }

    // === Phase 11 Tanker Tests ===

    @Test
    fun `A Tanker's depth increases by exactly TANKER_SPEED times dt and it never changes lane`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val tankerSpeed = 0.15f
        val dtSec = 0.016666667f
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Tanker(id = 1, lane = 7, depth = 0.3f, cargo = TankerCargo.FLIPPERS)),
            level = FULL_SPEED_LEVEL,
        )
        val frameTimeNanos = 1_000_000_000L + (dtSec * 1_000_000_000).toLong()
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = frameTimeNanos))

        val tanker = result.enemies[0] as Enemy.Tanker
        assertEquals(0.3f + tankerSpeed * dtSec, tanker.depth, 0.001f)
        assertEquals(7, tanker.lane)
    }

    @Test
    fun `A Tanker reaching the rim is removed and replaced by exactly 2 new enemies of its cargo type`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Tanker(id = 1, lane = 7, depth = 0.99f, cargo = TankerCargo.FLIPPERS)),
            nextEnemyId = 50L,
            level = FULL_SPEED_LEVEL,
        )
        val frameTimeNanos = 1_000_000_000L + 500_000_000L  // 0.5s, clamped to 0.1s -- enough to cross 1f
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = frameTimeNanos))

        assertEquals(2, result.enemies.size)
        assertTrue(result.enemies.all { it is Enemy.Flipper })
        assertTrue(result.enemies.all { it.lane == 7 })
        assertEquals(setOf(50L, 51L), result.enemies.map { it.id }.toSet())
        assertEquals(52L, result.nextEnemyId)
    }

    @Test
    fun `A Tanker cargo of FUSEBALLS splits into 2 Enemy Fuseball instances at the rim`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Tanker(id = 1, lane = 2, depth = 0.99f, cargo = TankerCargo.FUSEBALLS)),
            nextEnemyId = 10L,
            level = FULL_SPEED_LEVEL,
        )
        val frameTimeNanos = 1_000_000_000L + 500_000_000L
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = frameTimeNanos))

        assertEquals(2, result.enemies.size)
        assertTrue(result.enemies.all { it is Enemy.Fuseball })
    }

    @Test
    fun `A Tanker cargo of PULSARS splits into 2 Enemy Pulsar instances starting Idle at the rim`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Tanker(id = 1, lane = 2, depth = 0.99f, cargo = TankerCargo.PULSARS)),
            nextEnemyId = 10L,
            level = FULL_SPEED_LEVEL,
        )
        val frameTimeNanos = 1_000_000_000L + 500_000_000L
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = frameTimeNanos))

        assertEquals(2, result.enemies.size)
        assertTrue(result.enemies.all { it is Enemy.Pulsar && it.pulseState == PulsarPulseState.Idle })
    }

    @Test
    fun `A Tanker rim-split does NOT cost the player a life when the player is on a different lane`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            playerLane = 9,  // different lane -- isolates the split itself from the capture check below
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Tanker(id = 1, lane = 7, depth = 0.99f, cargo = TankerCargo.FLIPPERS)),
            lives = 3,
            nextEnemyId = 10L,
            level = FULL_SPEED_LEVEL,
        )
        val frameTimeNanos = 1_000_000_000L + 500_000_000L
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = frameTimeNanos))

        assertEquals(3, result.lives)  // the split itself never costs a life
        assertEquals(2, result.enemies.size)
        assertTrue(result.enemies.all { it is Enemy.Flipper })
    }

    @Test
    fun `A Tanker rim-split ON the player's exact lane immediately exposes both new Flippers to capture the same tick`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            playerLane = 7,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Tanker(id = 1, lane = 7, depth = 0.99f, cargo = TankerCargo.FLIPPERS)),
            lives = 3,
            nextEnemyId = 10L,
            level = FULL_SPEED_LEVEL,
        )
        val frameTimeNanos = 1_000_000_000L + 500_000_000L
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = frameTimeNanos))

        // Split children spawn at the Tanker's own depth (now clamped to 1f, the rim) on its lane.
        // Landing there on the player's exact lane means both independently satisfy the ordinary
        // Flipper capture check in the very same tick -- a real, intended consequence of letting a
        // Tanker reach the rim un-shot on your own lane, not a bug. Both are captured and removed.
        assertEquals(0, result.enemies.size)
        assertEquals(1, result.lives)  // 3 - 2 (one per captured Flipper)
    }

    @Test
    fun `Destroying a Tanker via collision awards 100 points AND splits it into 2 cargo enemies`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Tanker(id = 1, lane = 3, depth = 0.5f, cargo = TankerCargo.FLIPPERS)),
            projectiles = listOf(Projectile(id = 10, lane = 3, depth = 0.505f)),
            score = 100,
            nextEnemyId = 20L,
        )
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(200, result.score)  // 100 + TANKER_SCORE(100)
        assertEquals(0, result.projectiles.size)
        assertEquals(2, result.enemies.size)
        assertTrue(result.enemies.all { it is Enemy.Flipper && it.lane == 3 })
        assertEquals(22L, result.nextEnemyId)  // consumed 2 ids for the split
    }

    @Test
    fun `A Tanker below level 33 can only ever carry FLIPPERS, whatever the randomSeed`() {
        val web = LevelFactory.circleWeb(sides = 16)
        listOf(0, 1, 2, 3, 999, -7).forEach { seed ->
            val initial = GameState(
                web = web,
                level = 3,  // tankers exist, but Fuseball/Pulsar cargo is not unlocked yet
                lastFrameTimeNanos = 1_000_000_000L,
                tankerSpawnTimerSec = 0.01f,
                nextEnemyId = 5L,
                waveEnemiesRemaining = 1,
            )
            val (result, _) = GameReducer.reduce(
                initial,
                GameIntent.Tick(frameTimeNanos = 1_016_666_667L, randomSeed = seed),
            )
            val tanker = result.enemies.first { it is Enemy.Tanker } as Enemy.Tanker
            assertEquals(TankerCargo.FLIPPERS, tanker.cargo)
        }
    }

    @Test
    fun `From level 33 a Tanker's pool unlocks FUSEBALLS but still not PULSARS`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val cargos = (0 until 6).map { seed ->
            val initial = GameState(
                web = web,
                level = 33,
                lastFrameTimeNanos = 1_000_000_000L,
                tankerSpawnTimerSec = 0.01f,
                nextEnemyId = 0L,
                waveEnemiesRemaining = 1,
            )
            val (result, _) = GameReducer.reduce(
                initial,
                GameIntent.Tick(frameTimeNanos = 1_016_666_667L, randomSeed = seed),
            )
            (result.enemies.first { it is Enemy.Tanker } as Enemy.Tanker).cargo
        }.toSet()

        assertTrue("expected FUSEBALLS to be reachable at level 33", TankerCargo.FUSEBALLS in cargos)
        assertTrue("PULSARS must not appear before level 41", TankerCargo.PULSARS !in cargos)
    }

    @Test
    fun `From level 41 a Tanker's pool unlocks PULSARS too`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val cargos = (0 until 6).map { seed ->
            val initial = GameState(
                web = web,
                level = 41,
                lastFrameTimeNanos = 1_000_000_000L,
                tankerSpawnTimerSec = 0.01f,
                nextEnemyId = 0L,
                waveEnemiesRemaining = 1,
            )
            val (result, _) = GameReducer.reduce(
                initial,
                GameIntent.Tick(frameTimeNanos = 1_016_666_667L, randomSeed = seed),
            )
            (result.enemies.first { it is Enemy.Tanker } as Enemy.Tanker).cargo
        }.toSet()

        assertTrue("expected PULSARS to be reachable at level 41", TankerCargo.PULSARS in cargos)
    }

    @Test
    fun `Enemy types do not spawn before their introduction level`() {
        val web = LevelFactory.circleWeb(sides = 16)
        // Level 1: every non-Flipper timer is about to fire, and none of them may produce anything.
        val initial = GameState(
            web = web,
            level = 1,
            lastFrameTimeNanos = 1_000_000_000L,
            enemySpawnTimerSec = 5f,        // keep the Flipper out of it
            spikerSpawnTimerSec = 0.01f,
            fuseballSpawnTimerSec = 0.01f,
            pulsarSpawnTimerSec = 0.01f,
            tankerSpawnTimerSec = 0.01f,
            waveEnemiesRemaining = 10,
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(emptyList<Enemy>(), result.enemies)
        assertEquals(10, result.waveEnemiesRemaining)  // a blocked spawn must not spend the budget
    }

    @Test
    fun `A Tanker spawns after tankerSpawnTimerSec counts down to zero, on its own independent timer`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            level = 3,                     // Flipper tankers are introduced on level 3
            lastFrameTimeNanos = 1_000_000_000L,
            enemySpawnTimerSec = 5f,
            spikerSpawnTimerSec = 5f,
            fuseballSpawnTimerSec = 5f,
            pulsarSpawnTimerSec = 5f,
            tankerSpawnTimerSec = 0.01f,
            nextEnemyId = 40L,
            nextTankerSpawnLane = 6,
            enemies = emptyList(),
            enemiesSpawnedThisLevel = 0,
            waveEnemiesRemaining = 1,
        )
        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(1, result.enemies.size)
        val tanker = result.enemies[0] as Enemy.Tanker
        assertEquals(40L, tanker.id)
        assertEquals(6, tanker.lane)
        assertEquals(0f, tanker.depth)
        assertEquals(7, result.nextTankerSpawnLane)
        assertEquals(41L, result.nextEnemyId)
        assertEquals(1, result.enemiesSpawnedThisLevel)
    }

    @Test
    fun `StartGame resets all four sub-phase spawn timers and lanes, including Tanker's`() {
        val initial = GameState(
            tankerSpawnTimerSec = 0f,
            nextTankerSpawnLane = 9,
        )
        val (result, _) = GameReducer.reduce(initial, GameIntent.StartGame(startLevel = 1))

        assertEquals(5f, result.tankerSpawnTimerSec, 0.001f)
        assertEquals(0, result.nextTankerSpawnLane)
    }

    // === Phase 13 Audio/Haptics Tests ===

    @Test
    fun `Firing a shot emits PlaySound(Fire) among the tick's effects`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            playerLane = 5,
            isFiring = true,
            fireCooldownSec = 0f,
            lastFrameTimeNanos = 1_000_000_000L,
        )
        val (_, effects) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertTrue(effects.contains(GameEffect.PlaySound(SoundId.Fire)))
    }

    @Test
    fun `Destroying a Flipper via collision emits PlaySound(EnemyDestroyedFlipper)`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Flipper(id = 1, lane = 3, depth = 0.5f, flipCooldown = 1f)),
            projectiles = listOf(Projectile(id = 10, lane = 3, depth = 0.505f)),
        )
        val (_, effects) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertTrue(effects.contains(GameEffect.PlaySound(SoundId.EnemyDestroyedFlipper)))
    }

    @Test
    fun `Destroying a Pulsar via collision emits PlaySound(EnemyDestroyedPulsar)`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Pulsar(id = 1, lane = 3, depth = 0.5f, pulseState = PulsarPulseState.Idle, pulseTimer = 2f)),
            projectiles = listOf(Projectile(id = 10, lane = 3, depth = 0.505f)),
        )
        val (_, effects) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertTrue(effects.contains(GameEffect.PlaySound(SoundId.EnemyDestroyedPulsar)))
    }

    @Test
    fun `Shooting a spike emits PlaySound(SpikeHit)`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            projectiles = listOf(Projectile(id = 1, lane = 3, depth = 0.3f)),
            spikes = mapOf(3 to 0.5f),
        )
        val (_, effects) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertTrue(effects.contains(GameEffect.PlaySound(SoundId.SpikeHit)))
    }

    @Test
    fun `Warp completion emits exactly PlaySound(Warp)`() {
        val initial = GameState(
            status = GameStatus.Warping,
            level = 1,
            warpTimerSec = 0.01f,
            lastFrameTimeNanos = 1_000_000_000L,
        )
        val (_, effects) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(listOf(GameEffect.PlaySound(SoundId.Warp)), effects)
    }

    @Test
    fun `Warp trigger (field cleared) emits PlaySound(LevelClear)`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = emptyList(),
            enemiesSpawnedThisLevel = 1,
            enemySpawnTimerSec = 5f,
        )
        val (_, effects) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertTrue(effects.contains(GameEffect.PlaySound(SoundId.LevelClear)))
    }

    @Test
    fun `A fatal capture emits PlayerCapture sound, Capture haptic, and GameOver sound`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            playerLane = 5,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Flipper(id = 1, lane = 5, depth = 1f, flipCooldown = 1f)),
            lives = 1,
        )
        val (_, effects) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertTrue(effects.contains(GameEffect.PlaySound(SoundId.PlayerCapture)))
        assertTrue(effects.contains(GameEffect.Vibrate(HapticPattern.Capture)))
        assertTrue(effects.contains(GameEffect.PlaySound(SoundId.GameOver)))
    }

    @Test
    fun `A non-fatal capture emits PlayerCapture sound and Capture haptic but NOT GameOver`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            playerLane = 5,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Flipper(id = 1, lane = 5, depth = 1f, flipCooldown = 1f)),
            lives = 3,
        )
        val (_, effects) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertTrue(effects.contains(GameEffect.PlaySound(SoundId.PlayerCapture)))
        assertTrue(effects.contains(GameEffect.Vibrate(HapticPattern.Capture)))
        assertEquals(false, effects.contains(GameEffect.PlaySound(SoundId.GameOver)))
    }

    @Test
    fun `A lethal-spike Drag-death emits PlayerCapture sound and Capture haptic`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val degreesPerLane = 360f / 16f
        val initial = GameState(
            web = web,
            playerLane = 0,
            dragAccumulatorDeg = 0f,
            spikes = (0..15).associateWith { 0f }.toMutableMap().apply { set(1, 0.95f) },
            lives = 3,
        )
        val (_, effects) = GameReducer.reduce(initial, GameIntent.Drag(deltaAngleDeg = degreesPerLane))

        assertTrue(effects.contains(GameEffect.PlaySound(SoundId.PlayerCapture)))
        assertTrue(effects.contains(GameEffect.Vibrate(HapticPattern.Capture)))
    }

        @Test
    fun `A Fuseball jumping emits PlaySound(FuseballJump)`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Fuseball(id = 1, lane = 5, depth = 0.5f, jumpCooldown = 0f)),
        )
        val (_, effects) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L, randomSeed = 0))

        assertTrue(effects.contains(GameEffect.PlaySound(SoundId.FuseballJump)))
    }

    @Test
    fun `ZapperPressed on an empty field emits its event and haptic but no bursts`() {
        // Bursts are per enemy removed, so an empty field must not manufacture one.
        val fullCharge = GameState(status = GameStatus.Playing, zapperCharges = 2)
        val (_, effectsFull) = GameReducer.reduce(fullCharge, GameIntent.ZapperPressed(randomSeed = 0))
        assertEquals(
            listOf(GameEffect.ZapperFiredAll, GameEffect.Vibrate(HapticPattern.Zapper)),
            effectsFull,
        )

        val oneCharge = GameState(status = GameStatus.Playing, zapperCharges = 1, enemies = emptyList())
        val (_, effectsOne) = GameReducer.reduce(oneCharge, GameIntent.ZapperPressed(randomSeed = 0))
        assertEquals(
            listOf(GameEffect.ZapperFiredRandom, GameEffect.Vibrate(HapticPattern.Zapper)),
            effectsOne,
        )
    }

    // === Pulsar tests (one shared phase clock, and they climb) ===

    private fun pulsarState(phaseSec: Float, playerLane: Int = 0, lanes: List<Enemy> = listOf(
        Enemy.Pulsar(id = 1, lane = 0, depth = 0.6f, pulseState = PulsarPulseState.Idle, pulseTimer = 0f),
    )) = GameState(
        web = LevelFactory.circleWeb(sides = 16),
        level = 17,
        playerLane = playerLane,
        lastFrameTimeNanos = 1_000_000_000L,
        enemySpawnTimerSec = 5f,
        spikerSpawnTimerSec = 5f,
        fuseballSpawnTimerSec = 5f,
        pulsarSpawnTimerSec = 5f,
        tankerSpawnTimerSec = 5f,
        enemyFireTimerSec = 5f,
        pulsarPhaseSec = phaseSec,
        enemies = lanes,
    )

    @Test
    fun `Every Pulsar takes its state from one shared phase clock, so they flash in unison`() {
        // Two Pulsars spawned at different times would drift apart on per-enemy timers.
        val initial = pulsarState(
            phaseSec = 2.5f,  // mid-Charging
            lanes = listOf(
                Enemy.Pulsar(id = 1, lane = 0, depth = 0.6f, pulseState = PulsarPulseState.Idle, pulseTimer = 99f),
                Enemy.Pulsar(id = 2, lane = 7, depth = 0.2f, pulseState = PulsarPulseState.Discharging, pulseTimer = 0f),
            ),
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        val states = result.enemies.filterIsInstance<Enemy.Pulsar>().map { it.pulseState }.toSet()
        assertEquals(setOf(PulsarPulseState.Charging), states)
    }

    @Test
    fun `The shared clock walks Idle to Charging to Discharging and wraps`() {
        // Cycle is IDLE 2s + CHARGE 1s + DISCHARGE 0.5s.
        listOf(
            0.5f to PulsarPulseState.Idle,
            2.5f to PulsarPulseState.Charging,
            3.2f to PulsarPulseState.Discharging,
        ).forEach { (phase, expected) ->
            val (result, _) = GameReducer.reduce(
                pulsarState(phaseSec = phase),
                GameIntent.Tick(frameTimeNanos = 1_016_666_667L),
            )
            assertEquals(expected, (result.enemies[0] as Enemy.Pulsar).pulseState)
        }
    }

    @Test
    fun `A Pulsar discharging while the player is in its lane costs exactly one life, once`() {
        // 2.99 -> just over 3.0 crosses into Discharging on this tick.
        val initial = pulsarState(phaseSec = 2.99f, playerLane = 0)

        val (afterEdge, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))
        assertEquals(2, afterEdge.lives)

        // Staying in the lane for the rest of the discharge must not keep charging the player.
        val (afterMore, _) = GameReducer.reduce(afterEdge, GameIntent.Tick(frameTimeNanos = 1_033_333_334L))
        assertEquals(2, afterMore.lives)
    }

    @Test
    fun `A Pulsar in another lane never touches the player`() {
        val initial = pulsarState(phaseSec = 2.99f, playerLane = 9)

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(3, result.lives)
    }

    @Test
    fun `Entering Charging emits PlaySound(PulsarCharge) as the telegraph`() {
        val initial = pulsarState(phaseSec = 1.99f)

        val (_, effects) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertTrue(effects.contains(GameEffect.PlaySound(SoundId.PulsarCharge)))
    }

    @Test
    fun `A Pulsar climbs toward the rim instead of sitting at a fixed depth`() {
        val initial = pulsarState(phaseSec = 0.5f)

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertTrue((result.enemies[0] as Enemy.Pulsar).depth > 0.6f)
    }

    // === Invulnerability tests ===

    @Test
    fun `A Flipper mid-flip cannot be shot`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            enemySpawnTimerSec = 5f,
            enemyFireTimerSec = 5f,
            enemies = listOf(Enemy.Flipper(id = 1, lane = 0, depth = 0.5f, flipCooldown = 1f, flipRemaining = 0.2f)),
            projectiles = listOf(Projectile(id = 1, lane = 0, depth = 0.5f)),
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(1, result.enemies.size)
        assertEquals(0, result.score)
    }

    @Test
    fun `A Fuseball riding a rail cannot be shot, but one mid-crossing can`() {
        val web = LevelFactory.circleWeb(sides = 16)
        fun stateWith(cross: Float) = GameState(
            web = web,
            level = 11,
            lastFrameTimeNanos = 1_000_000_000L,
            enemySpawnTimerSec = 5f,
            spikerSpawnTimerSec = 5f,
            fuseballSpawnTimerSec = 5f,
            enemyFireTimerSec = 5f,
            enemies = listOf(Enemy.Fuseball(id = 1, lane = 0, depth = 0.5f, jumpCooldown = 5f, crossProgress = cross)),
            projectiles = listOf(Projectile(id = 1, lane = 0, depth = 0.5f)),
        )

        val (onRail, _) = GameReducer.reduce(stateWith(0f), GameIntent.Tick(frameTimeNanos = 1_016_666_667L))
        assertEquals(1, onRail.enemies.size)

        val (crossing, _) = GameReducer.reduce(stateWith(0.5f), GameIntent.Tick(frameTimeNanos = 1_016_666_667L))
        assertEquals(emptyList<Enemy>(), crossing.enemies)
    }

    @Test
    fun `Only one Spiker is ever on the field at a time`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            level = 4,
            lastFrameTimeNanos = 1_000_000_000L,
            enemySpawnTimerSec = 5f,
            spikerSpawnTimerSec = 0.01f,   // due to fire
            enemyFireTimerSec = 5f,
            waveEnemiesRemaining = 10,
            enemies = listOf(Enemy.Spiker(id = 1, lane = 2, depth = 0.3f, direction = 1)),
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(1, result.enemies.count { it is Enemy.Spiker })
    }

    // === Enemy fire tests ===

    @Test
    fun `A deep Flipper fires when the shared timer expires, and the bullet climbs toward the player`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            level = 3,
            enemySpawnTimerSec = 5f,
            enemies = listOf(Enemy.Flipper(id = 1, lane = 3, depth = 0.3f, flipCooldown = 1f)),
            enemyFireTimerSec = 0.01f,
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(1, result.enemyBullets.size)
        assertEquals(3, result.enemyBullets[0].lane)

        // Enemy bullets travel outward -- depth INCREASING toward the rim, opposite the player's.
        val next = GameReducer.reduce(
            result.copy(enemyFireTimerSec = 5f),
            GameIntent.Tick(frameTimeNanos = 1_033_333_334L),
        ).first
        assertTrue(next.enemyBullets[0].depth > result.enemyBullets[0].depth)
    }

    @Test
    fun `Enemies close to the rim never fire`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            lastFrameTimeNanos = 1_000_000_000L,
            level = 3,
            enemySpawnTimerSec = 5f,
            // Past ENEMY_FIRE_MAX_DEPTH: point-blank fire would be undodgeable.
            enemies = listOf(Enemy.Flipper(id = 1, lane = 3, depth = 0.9f, flipCooldown = 1f)),
            enemyFireTimerSec = 0.01f,
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(emptyList<Any>(), result.enemyBullets)
    }

    @Test
    fun `Only Flippers and Spikers shoot`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            level = 41,
            lastFrameTimeNanos = 1_000_000_000L,
            enemySpawnTimerSec = 5f,
            spikerSpawnTimerSec = 5f,
            fuseballSpawnTimerSec = 5f,
            pulsarSpawnTimerSec = 5f,
            tankerSpawnTimerSec = 5f,
            enemies = listOf(
                Enemy.Fuseball(id = 1, lane = 2, depth = 0.3f, jumpCooldown = 1f),
                Enemy.Tanker(id = 2, lane = 5, depth = 0.3f, cargo = TankerCargo.FLIPPERS),
            ),
            enemyFireTimerSec = 0.01f,
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(emptyList<Any>(), result.enemyBullets)
    }

    @Test
    fun `An enemy bullet reaching the rim on the player's lane costs a life, elsewhere it just expires`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val onPlayerLane = GameState(
            web = web,
            playerLane = 3,
            lives = 3,
            lastFrameTimeNanos = 1_000_000_000L,
            enemySpawnTimerSec = 5f,
            enemyFireTimerSec = 5f,
            enemyBullets = listOf(EnemyBullet(id = 1, lane = 3, depth = 0.999f)),
        )
        val (hit, _) = GameReducer.reduce(onPlayerLane, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))
        assertEquals(2, hit.lives)
        assertEquals(emptyList<Any>(), hit.enemyBullets)

        val elsewhere = onPlayerLane.copy(playerLane = 9)
        val (missed, _) = GameReducer.reduce(elsewhere, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))
        assertEquals(3, missed.lives)
        assertEquals(emptyList<Any>(), missed.enemyBullets)  // still expires at the rim
    }

    @Test
    fun `A player shot and an enemy shot meeting head-on destroy each other`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            playerLane = 3,
            lastFrameTimeNanos = 1_000_000_000L,
            enemySpawnTimerSec = 5f,
            enemyFireTimerSec = 5f,
            isFiring = false,
            projectiles = listOf(Projectile(id = 1, lane = 3, depth = 0.5f)),
            enemyBullets = listOf(EnemyBullet(id = 1, lane = 3, depth = 0.5f)),
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(emptyList<Any>(), result.enemyBullets)
        assertEquals(emptyList<Any>(), result.projectiles)
    }

    @Test
    fun `Enemies do not shoot at all before their introduction level`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            level = 1,
            lastFrameTimeNanos = 1_000_000_000L,
            enemySpawnTimerSec = 5f,
            enemies = listOf(Enemy.Flipper(id = 1, lane = 3, depth = 0.3f, flipCooldown = 1f)),
            enemyFireTimerSec = 0.01f,
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(emptyList<Any>(), result.enemyBullets)
    }

    // === Warp dive tests (the warp is played, not watched) ===

    @Test
    fun `Clearing the wave starts the dive without an instant spike penalty`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            level = 2,
            score = 0,
            lives = 3,
            playerLane = 0,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = emptyList(),
            enemiesSpawnedThisLevel = 1,
            waveEnemiesRemaining = 0,
            enemySpawnTimerSec = 5f,
            spikes = mapOf(0 to 1f),  // fully grown spike on the player's own lane
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        // The old rule killed the player the instant the field cleared. Now the spike is something
        // to steer away from during the dive, so clearing the wave costs nothing by itself.
        assertEquals(GameStatus.Warping, result.status)
        assertEquals(3, result.lives)
        assertEquals(1000 * 2, result.score)  // level-clear bonus still awarded
    }

    @Test
    fun `Diving into a spike on the player's lane costs a life`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            status = GameStatus.Warping,
            playerLane = 0,
            lives = 3,
            lastFrameTimeNanos = 1_000_000_000L,
            warpTimerSec = 1.1f,        // next tick descends to ~0.492
            warpPlayerDepth = 0.55f,    // currently still above the spike's tip
            spikes = mapOf(0 to 0.5f),
        )

        val (result, effects) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(2, result.lives)
        assertTrue(effects.contains(GameEffect.PlaySound(SoundId.PlayerCapture)))
    }

    @Test
    fun `Steering onto a clear lane during the dive avoids the spike entirely`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            status = GameStatus.Warping,
            playerLane = 4,             // steered off lane 0 before descending into it
            lives = 3,
            lastFrameTimeNanos = 1_000_000_000L,
            warpTimerSec = 1.1f,
            warpPlayerDepth = 0.55f,
            spikes = mapOf(0 to 0.5f),
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(3, result.lives)
        assertEquals(GameStatus.Warping, result.status)
    }

    @Test
    fun `Steering onto a spiked lane during the dive does NOT trigger the rim spike death`() {
        // The rim rule ("a spike >= 0.95 on the lane you steer into costs a life") describes a claw
        // sitting ON the rim. During a warp the claw is at warpPlayerDepth, descending, and the
        // Warping branch already owns spike resolution -- it strikes when the dive actually
        // descends into the spike's tip. Running both meant entering the lane was instantly fatal
        // at depth 0.99, above a spike the player might still have cleared, on a different
        // threshold than the dive used (Chapter 20).
        val web = LevelFactory.circleWeb(sides = 16)
        val degreesPerLane = 360f / 16f
        val initial = GameState(
            web = web,
            status = GameStatus.Warping,
            playerLane = 0,
            dragAccumulatorDeg = 0f,
            warpTimerSec = WARP_DURATION_SEC,
            warpPlayerDepth = 0.99f,       // barely off the rim, nowhere near the spike's tip
            spikes = (0..15).associateWith { 0f }.toMutableMap().apply { set(1, 0.97f) },
            lives = 3,
        )

        val (result, effects) = GameReducer.reduce(initial, GameIntent.Drag(deltaAngleDeg = degreesPerLane))

        assertEquals(1, result.playerLane)   // steering itself still works mid-dive
        assertEquals(3, result.lives)
        assertEquals(GameStatus.Warping, result.status)
        assertEquals(emptyList<GameEffect>(), effects)
    }

    @Test
    fun `The dive still kills on that same spiked lane once the descent reaches it`() {
        // The other half of the fix: the penalty was moved, not deleted. Same lane, same spike --
        // the dive's own descent test is what resolves it.
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            status = GameStatus.Warping,
            playerLane = 1,
            lives = 3,
            lastFrameTimeNanos = 1_000_000_000L,
            warpTimerSec = WARP_DURATION_SEC * 0.97f,  // next tick descends past 0.97
            warpPlayerDepth = 0.98f,
            spikes = mapOf(1 to 0.97f),
        )

        val (result, effects) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(2, result.lives)
        assertTrue(effects.contains(GameEffect.PlaySound(SoundId.PlayerCapture)))
    }

    @Test
    fun `A dive spike hit that takes the last life ends the game and records a new high score`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            status = GameStatus.Warping,
            playerLane = 0,
            lives = 1,
            score = 4_000,
            highScoreAtStart = 1_000,
            lastFrameTimeNanos = 1_000_000_000L,
            warpTimerSec = 1.1f,
            warpPlayerDepth = 0.55f,
            spikes = mapOf(0 to 0.5f),
        )

        val (result, effects) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(0, result.lives)
        assertEquals(GameStatus.GameOver, result.status)
        assertEquals(true, result.isNewHighScore)
        assertTrue(effects.contains(GameEffect.PlaySound(SoundId.GameOver)))
    }

    @Test
    fun `Drag still steers during a warp dive, but not once the game is over`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val diving = GameState(web = web, status = GameStatus.Warping, playerLane = 0)
        val degreesPerLane = 360f / 16

        val (steered, _) = GameReducer.reduce(diving, GameIntent.Drag(deltaAngleDeg = degreesPerLane))
        assertEquals(1, steered.playerLane)

        val over = GameState(web = web, status = GameStatus.GameOver, playerLane = 0)
        val (unchanged, _) = GameReducer.reduce(over, GameIntent.Drag(deltaAngleDeg = degreesPerLane))
        assertEquals(0, unchanged.playerLane)
    }

    // === Pause tests (the GameStatus.Paused gap the nav proposal flagged) ===

    @Test
    fun `TogglePause from Playing pauses, and from Paused resumes`() {
        val playing = GameState(status = GameStatus.Playing)

        val (paused, pausedEffects) = GameReducer.reduce(playing, GameIntent.TogglePause)
        assertEquals(GameStatus.Paused, paused.status)
        assertEquals(emptyList<GameEffect>(), pausedEffects)

        val (resumed, _) = GameReducer.reduce(paused, GameIntent.TogglePause)
        assertEquals(GameStatus.Playing, resumed.status)
    }

    @Test
    fun `Resuming clears lastFrameTimeNanos so the first tick back does not apply the paused duration`() {
        val paused = GameState(status = GameStatus.Paused, lastFrameTimeNanos = 5_000_000_000L)

        val (resumed, _) = GameReducer.reduce(paused, GameIntent.TogglePause)

        // Without this reset the next Tick would compute dt across the whole pause and teleport
        // every enemy forward at once.
        assertEquals(0L, resumed.lastFrameTimeNanos)
    }

    @Test
    fun `TogglePause is ignored while Warping or GameOver`() {
        listOf(GameStatus.Warping, GameStatus.GameOver).forEach { status ->
            val initial = GameState(status = status)

            val (result, effects) = GameReducer.reduce(initial, GameIntent.TogglePause)

            assertEquals(initial, result)
            assertEquals(emptyList<GameEffect>(), effects)
        }
    }

    @Test
    fun `A Tick while Paused does not advance enemies or frameCount past the status gate`() {
        val web = LevelFactory.circleWeb(sides = 16)
        val initial = GameState(
            web = web,
            status = GameStatus.Paused,
            lastFrameTimeNanos = 1_000_000_000L,
            enemies = listOf(Enemy.Flipper(id = 1, lane = 0, depth = 0.5f, flipCooldown = 1f)),
        )

        val (result, _) = GameReducer.reduce(initial, GameIntent.Tick(frameTimeNanos = 1_016_666_667L))

        assertEquals(0.5f, (result.enemies[0] as Enemy.Flipper).depth, 0.0001f)
        assertEquals(GameStatus.Paused, result.status)
    }
}
