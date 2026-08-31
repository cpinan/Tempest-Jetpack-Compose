package com.carlospinan.tempest.atari.domain.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LevelFactoryTest {
    // The three `starWeb` tests that used to open this file are gone with the function itself.
    // `starWeb` and `openArcWeb` were superseded by `outlineWeb` in Chapter 12 and unreferenced by
    // any shape in the roster from then on -- but they still had tests, so they still compiled,
    // and a green suite reported coverage of code the game never ran (Chapter 20). Star geometry is
    // now covered where it is actually used: `starCorners` feeding `outlineWeb` as level 13.

    @Test
    fun `webFor produces 16 geometrically distinct shapes across levels 1 through 16`() {
        // Vertex COUNT can no longer identify a shape -- that's the point of the roster rework:
        // the arcade keeps a high, near-constant lane count on every silhouette and varies only the
        // outline. So distinctness is asserted on actual vertex geometry instead.
        val webs = (1..16).map { LevelFactory.webFor(it) }
        val signatures = webs.map { web ->
            web.closed to web.vertices.map { "%.3f,%.3f".format(it.x, it.y) }
        }

        assertEquals(16, signatures.toSet().size)
    }

    @Test
    fun `every level's web carries a playable lane count, never a 3-or-4-lane web`() {
        // Regression guard for the "some levels look bad / the player looks huge" report: a web
        // with only 3-4 lanes gives enormous wedges and, since entities scale with lane width, an
        // oversized player. Every shape is sampled to a real lane count instead.
        (1..16).forEach { level ->
            val web = LevelFactory.webFor(level)
            assertTrue(
                "level $level has only ${web.laneCount} lanes",
                web.laneCount >= 14,
            )
        }
    }

    @Test
    fun `every lane on every roster shape has a wedge of its own to be drawn in`() {
        // The renderer draws lane i as the wedge between vertex i and vertex i+1. A closed loop
        // supplies n wedges from n vertices; an open run supplies only n-1. Before Chapter 20 both
        // were sampled at `lanes` vertices, so every open field carried one lane with no wedge --
        // the renderer clamped it onto its neighbour and two distinct lanes became one place on
        // screen. This asserts the invariant directly, on every shape the game can produce.
        (1..16).forEach { level ->
            val web = LevelFactory.webFor(level)
            val wedges = if (web.closed) web.vertices.size else web.vertices.size - 1
            assertEquals("level $level", wedges, web.laneCount)
        }
    }

    @Test
    fun `an open field is sampled at one more vertex than it has lanes`() {
        val flatLine = LevelFactory.outlineWeb(LevelFactory.flatLineCorners(), lanes = 15, closed = false)

        assertEquals(15, flatLine.laneCount)
        assertEquals(16, flatLine.vertices.size)
        // Both endpoints of the outline are reached: the extra sample lands on the far end rather
        // than stopping a lane short of it.
        assertEquals(-1f, flatLine.vertices.first().x, 0.001f)
        assertEquals(1f, flatLine.vertices.last().x, 0.001f)
    }

    @Test
    fun `the roster mixes closed tubes and open fields the way the arcade's 16 shapes do`() {
        val closedCount = (1..16).count { LevelFactory.webFor(it).closed }
        val openCount = 16 - closedCount

        // 9 closed tubes (circle, square, plus, bow-tie, cross, triangle, clover, heart, star,
        // figure-8) vs 6 open fields (V, steps, U, flat line, W, fan) -- both categories must be
        // genuinely represented, since open fields are the ones that can corner the player.
        assertTrue("expected several closed tubes, got $closedCount", closedCount >= 8)
        assertTrue("expected several open fields, got $openCount", openCount >= 5)
    }

    @Test
    fun `webFor wraps back to the first shape at level 17`() {
        val level1 = LevelFactory.webFor(1)
        val level17 = LevelFactory.webFor(17)

        assertEquals(level1.closed, level17.closed)
        assertEquals(level1.vertices.size, level17.vertices.size)
        assertEquals(level1.vertices, level17.vertices)
    }

    @Test
    fun `paletteIndexFor stays 0 for the first 16 levels and increments every 16 levels after, independent of shapes size`() {
        assertEquals(0, LevelFactory.paletteIndexFor(1))
        assertEquals(0, LevelFactory.paletteIndexFor(16))
        assertEquals(1, LevelFactory.paletteIndexFor(17))
        assertEquals(1, LevelFactory.paletteIndexFor(32))
        assertEquals(2, LevelFactory.paletteIndexFor(33))
    }

    // === Generated shapes past the authored roster (spec.md §19) ===

    @Test
    fun `webFor keeps using the authored cycle up to LAST_AUTHORED_LEVEL`() {
        // Level 99 is (99-1) % 16 == 2, i.e. the third authored shape -- not a generated one.
        assertEquals(
            LevelFactory.webFor(3).vertices,
            LevelFactory.webFor(LevelFactory.LAST_AUTHORED_LEVEL).vertices,
        )
    }

    @Test
    fun `webFor generates a shape past LAST_AUTHORED_LEVEL instead of repeating the cycle`() {
        val generated = LevelFactory.webFor(LevelFactory.LAST_AUTHORED_LEVEL + 1)
        // (100-1) % 16 == 3, the fourth authored shape. If the cycle were still running, these
        // would be identical -- that they are not is the whole point of this phase.
        val wouldHaveBeen = LevelFactory.webFor(4)
        assertTrue(
            "level 100 should not simply repeat the authored cycle",
            generated.vertices != wouldHaveBeen.vertices,
        )
    }

    @Test
    fun `generated shapes are a pure function of the level, not of call order`() {
        // The project's rule is that randomness is an *input*, never a call. If randomWeb reached
        // for Random, calling it twice would disagree and this would fail.
        repeat(3) {
            assertEquals(LevelFactory.webFor(137).vertices, LevelFactory.webFor(137).vertices)
        }
        assertEquals(LevelFactory.randomWeb(250).vertices, LevelFactory.randomWeb(250).vertices)
    }

    @Test
    fun `generated shapes keep the standard lane count and stay inside a usable radius`() {
        for (level in 100..160) {
            val web = LevelFactory.webFor(level)
            // laneCount, not vertices.size: a generated open field carries 17 vertices to bound
            // its 16 lanes, and asserting on the vertex count would have quietly demanded the
            // off-by-one this chapter removed.
            assertEquals("level $level lane count", 16, web.laneCount)
            web.vertices.forEach { v ->
                val r = kotlin.math.hypot(v.x, v.y)
                // The radius clamp in randomWeb guarantees a minimum tube width; without it a deep
                // enough lobe would pinch the tube shut and lanes would land on top of each other.
                assertTrue("level $level vertex radius $r too small", r > 0.30f)
                assertTrue("level $level vertex radius $r too large", r <= 1.01f)
            }
        }
    }

    @Test
    fun `generated levels include both closed tubes and open fields`() {
        val webs = (100..160).map { LevelFactory.webFor(it) }
        assertTrue("expected some closed generated tubes", webs.any { it.closed })
        assertTrue("expected some open generated fields", webs.any { !it.closed })
    }

    @Test
    fun `consecutive generated levels differ from each other`() {
        // A seed that collapsed to the same coefficients for every level would technically satisfy
        // every other test here while producing one shape forever.
        val distinct = (100..130).map { LevelFactory.webFor(it).vertices }.distinct()
        assertTrue("expected varied generated shapes, got ${distinct.size}", distinct.size >= 20)
    }
}
