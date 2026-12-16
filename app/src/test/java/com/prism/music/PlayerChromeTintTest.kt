package com.prism.music

import com.prism.music.ui.player.PlayerChromeTint as Chrome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerChromeTintTest {
    private fun r(c: Int) = c ushr 16 and 255
    private fun g(c: Int) = c ushr 8 and 255
    private fun b(c: Int) = c and 255
    private val cool = listOf(0xff1a2559.toInt(), 0xff265459.toInt(), 0xff342052.toInt())
    private val warm = listOf(0xff542316.toInt(), 0xff681c12.toInt(), 0xff52451a.toInt())

    @Test fun sameSliderPreservesDistinctCoolAndWarmRegions() {
        for (row in listOf(cool, warm)) {
            val result = row.map { Chrome.composite(it, Chrome.SLIDER_INK) }
            assertEquals(3, result.distinct().size)
            result.zip(row).forEach { (lit, raw) -> assertTrue(Chrome.luminance(lit) > Chrome.luminance(raw)) }
        }
        val c = cool.map { Chrome.composite(it, Chrome.SLIDER_INK) }
        assertTrue(b(c[0]) > r(c[0])); assertTrue(g(c[1]) > r(c[1])); assertTrue(r(c[2]) > g(c[2]))
        val w = warm.map { Chrome.composite(it, Chrome.SLIDER_INK) }
        assertTrue(r(w[0]) > b(w[0])); assertTrue(r(w[1]) > g(w[1])); assertTrue(g(w[2]) > b(w[2]))
    }
    @Test fun inactiveTrackIsDimmerAndRetainsSpatialVariation() {
        for (row in listOf(cool, warm)) {
            val inactive = row.map { Chrome.composite(it, Chrome.SLIDER_INK, Chrome.TRACK_ALPHA.toDouble()) }
            assertEquals(3, inactive.distinct().size)
            row.zip(inactive).forEach { (raw, dim) ->
                assertTrue(Chrome.luminance(Chrome.composite(raw, Chrome.SLIDER_INK)) > Chrome.luminance(dim))
                assertTrue(Chrome.luminance(dim) > Chrome.luminance(raw))
            }
        }
    }
    @Test fun sameGlyphMaskFollowsBackgroundAsItMoves() {
        val first = cool.map { Chrome.composite(it, Chrome.GLYPH_INK) }
        val shifted = (cool.drop(1) + cool.first()).map { Chrome.composite(it, Chrome.GLYPH_INK) }
        assertEquals(first.drop(1) + first.first(), shifted)
        assertEquals(3, shifted.distinct().size)
    }
    @Test fun neutralMaskLeavesOutsidePixelsUntouchedAndLiftsBlack() {
        for (raw in cool + warm) assertEquals(raw, Chrome.composite(raw, Chrome.GLYPH_INK, 0.0))
        val black = Chrome.composite(0xff000000.toInt(), Chrome.GLYPH_INK)
        assertTrue((Chrome.luminance(black) + .05) / .05 >= 4.5)
        assertEquals(r(black), g(black)); assertEquals(g(black), b(black))
    }
    @Test fun oldAndroidAdditiveFallbackStillSpatialAndOpaque() {
        val result = cool.map { Chrome.composite(it, Chrome.GLYPH_INK, dodge = false) }
        assertEquals(3, result.distinct().size)
        for (c in result) assertEquals(255, c ushr 24)
    }
    @Test fun softerMeshInkLimitsClipping() {
        assertTrue(Chrome.ink(true,true) < Chrome.ink(true,false))
        assertTrue(Chrome.ink(false,true) < Chrome.ink(false,false))
    }
}
