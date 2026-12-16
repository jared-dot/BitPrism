package com.prism.music

import com.prism.music.ui.player.PlayPauseGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayPauseGeometryTest {
    private fun contours(f: Float): List<List<Pair<Float, Float>>> {
        val result = mutableListOf<List<Pair<Float, Float>>>()
        var active = mutableListOf<Pair<Float, Float>>()
        PlayPauseGeometry.emit(f, { x,y -> active = mutableListOf(x to y) }, { x,y -> active.add(x to y) }, { result.add(active.toList()) })
        return result
    }
    @Test fun settledPlayIsOneClosedOuterContourWithNoInteriorEdge() {
        val path = contours(0f).single()
        assertEquals(listOf(.28f to .12f, .53f to .27f, .86f to .50f, .53f to .73f, .28f to .88f), path)
        assertEquals(path.size, path.distinct().size)
        assertEquals(path, contours(-1f).single())
    }
    @Test fun pauseAndIntermediateMorphHaveTwoSeparatedContours() {
        for (step in 1..100) {
            val (left, right) = contours(step/100f)
            assertTrue(left.maxOf { it.first } < right.minOf { it.first })
        }
        val (left,right) = contours(1f)
        assertTrue(kotlin.math.abs(left.minOf { it.first }-.27f)<.00001f)
        assertTrue(kotlin.math.abs(right.maxOf { it.first }-.74f)<.00001f)
        assertEquals(contours(1f), contours(2f))
    }
}
