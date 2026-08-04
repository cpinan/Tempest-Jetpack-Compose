package com.example.tempest.domain.engine

import org.junit.Assert.assertEquals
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
    fun `webFor produces 7 distinct shapes across levels 1 through 7, each with a distinguishable closed-vertexCount signature`() {
        val signatures = (1..7).map { level ->
            val web = LevelFactory.webFor(level)
            web.closed to web.vertices.size
        }

        assertEquals(true to 16, signatures[0])
        assertEquals(false to 10, signatures[1])
        assertEquals(true to 4, signatures[2])
        assertEquals(true to 3, signatures[3])
        assertEquals(true to 10, signatures[4])
        assertEquals(true to 8, signatures[5])
        assertEquals(false to 8, signatures[6])
        // all 7 signatures are pairwise distinct -- confirms webFor is actually cycling through 7
        // real, different shapes rather than accidentally repeating one
        assertEquals(7, signatures.toSet().size)
    }

    @Test
    fun `webFor wraps back to the first shape at level 8`() {
        val level1 = LevelFactory.webFor(1)
        val level8 = LevelFactory.webFor(8)

        assertEquals(level1.closed, level8.closed)
        assertEquals(level1.vertices.size, level8.vertices.size)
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
