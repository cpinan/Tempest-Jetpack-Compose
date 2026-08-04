package com.carlospinan.tempest.atari.domain.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LevelFactoryTest {
    @Test
    fun `starWeb with 5 points produces 10 vertices and is closed`() {
        val web = LevelFactory.starWeb(points = 5)

        assertEquals(10, web.vertices.size)
        assertEquals(true, web.closed)
    }

    @Test
    fun `starWeb alternates outer radius 1f and the default inner radius 0f4 by vertex index`() {
        val web = LevelFactory.starWeb(points = 5)

        for (i in web.vertices.indices) {
            val vertex = web.vertices[i]
            val magnitude = kotlin.math.sqrt(vertex.x * vertex.x + vertex.y * vertex.y)
            val expected = if (i % 2 == 0) 1f else 0.4f
            assertEquals(expected, magnitude, 0.001f)
        }
    }

    @Test
    fun `starWeb respects a custom innerRadius parameter`() {
        val web = LevelFactory.starWeb(points = 4, innerRadius = 0.5f)

        assertEquals(8, web.vertices.size)
        // odd indices are the inner corners
        val innerVertex = web.vertices[1]
        val magnitude = kotlin.math.sqrt(innerVertex.x * innerVertex.x + innerVertex.y * innerVertex.y)
        assertEquals(0.5f, magnitude, 0.001f)
    }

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
                "level $level has only ${web.vertices.size} lanes",
                web.vertices.size >= 14,
            )
        }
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
}
