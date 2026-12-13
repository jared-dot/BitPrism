package com.prism.music

import org.junit.Assert.*
import org.junit.Test

class PrismScrollAdaptiveTest {
    @Test fun slowFastAndInterruptedReversal() {
        val d = PrismScrollDirection(28f)
        repeat(13) { assertNull(d.consume(0f, -2f, true, true, false)) }
        assertEquals(true, d.consume(0f, -2f, true, true, false))
        assertNull(d.consume(0f, -100f, true, true, true))
        assertEquals(false, d.consume(0f, 30f, true, true, true))
        assertEquals(true, d.consume(0f, -80f, true, true, false))
    }
    @Test fun ignoreHorizontalSideEffectsAndSuspendedChrome() {
        val d = PrismScrollDirection(28f)
        assertNull(d.consume(100f, -30f, true, true, false))
        assertNull(d.consume(0f, -100f, false, true, false))
        assertNull(d.consume(0f, -100f, true, false, false))
        assertNull(d.consume(0f, 0f, true, true, false))
        assertNull(d.consume(0f, -20f, true, true, false))
        d.reset()
        assertNull(d.consume(0f, -10f, true, true, false))
        assertEquals(true, d.consume(0f, -18f, true, true, false))
    }
    @Test fun originalPreferenceAndLegacyFallback() {
        assertTrue(compactOnScrollPreference(null, null))
        assertFalse(compactOnScrollPreference(null, false))
        assertTrue(compactOnScrollPreference(true, false))
        assertFalse(compactOnScrollPreference(false, true))
    }
    @Test fun compactAndExpandedSearchHaveSameDestinationAndRestore() {
        for (width in listOf(240f, 280f, 360f, 412f, 840f)) {
            val expanded = PrismChromeGeometry.bounds(width, 0f, 0f, 1f)
            val compact = PrismChromeGeometry.bounds(width, 1f, 0f, 1f)
            val lifted = PrismChromeGeometry.bounds(width, 1f, .5f, 1f)
            val direct = PrismChromeGeometry.bounds(width, 1f, .25f, 0f)
            assertEquals(width, expanded.navWidth, .001f) // Search starts inside the tab capsule.
            assertEquals(0f, expanded.detachedAlpha, 0f)
            assertEquals(68f, expanded.rowHeight, .001f)
            assertEquals(56f, expanded.miniHeight, .001f)
            assertEquals(48f, compact.navWidth, .001f)
            assertEquals(48f, compact.rowHeight, .001f)
            assertEquals(48f, compact.height, .001f)
            assertEquals(48f, compact.searchWidth, .001f)
            assertEquals(1f, compact.detachedAlpha, 0f)
            assertEquals(56f, compact.miniX, .001f)
            assertEquals(width - 112f, compact.miniWidth, .001f)
            assertEquals(width, lifted.miniWidth, .001f)
            assertEquals(0f, lifted.searchFraction, .001f) // Player lifts before Search widens.
            assertTrue(direct.searchFraction > 0f)
            assertEquals(PrismChromeGeometry.bounds(width, 0f, 1f, 1f), PrismChromeGeometry.bounds(width, 1f, 1f, 1f))
            assertEquals(compact, PrismChromeGeometry.bounds(width, 1f, 0f, 1f))
            val keyboard = PrismChromeGeometry.bounds(width, 1f, 1f, 0f, 1f)
            assertEquals(0f, keyboard.navWidth, .001f)
            assertEquals(0f, keyboard.navAlpha, .001f)
            assertEquals(width, keyboard.searchWidth, .001f)
            assertEquals(0f, keyboard.searchX, .001f)
            assertEquals(48f, keyboard.height, .001f)
            val silent = PrismChromeGeometry.bounds(width, 1f, 0f, 0f)
            assertEquals(68f, silent.height, .001f)
        }
    }
    @Test fun foldSearchKeyboardAndPlayerVisibilityStayInBounds() {
        for (width in listOf(240f, 320f, 374f, 840f)) {
            for (foldStep in 0..20) for (searchStep in 0..20) for (miniStep in 0..4) for (keyboardStep in 0..2) {
                val fold = foldStep / 20f
                val search = searchStep / 20f
                val mini = miniStep / 4f
                val keyboard = keyboardStep / 2f
                val g = PrismChromeGeometry.bounds(width, fold, search, mini, keyboard)
                assertTrue(g.height >= g.rowHeight)
                assertTrue(g.navWidth in 0f..width)
                assertTrue(g.searchWidth in 0f..width)
                assertTrue(g.searchX >= -.001f && g.searchX + g.searchWidth <= width + .001f)
                assertTrue(g.miniX >= 0f && g.miniX + g.miniWidth <= width + .001f)
                assertTrue(g.searchX + .001f >= g.navWidth) // No duplicated overlapping optical plates.
                assertTrue(g.detachedAlpha in 0f..1f)
                assertTrue(g.navAlpha in 0f..1f)
                if (mini > 0f && search == 0f && keyboard == 0f && fold >= .72f) {
                    assertTrue(g.miniX + .001f >= g.navWidth + 8f)
                    assertTrue(g.miniX + g.miniWidth <= g.searchX - 8f + .001f)
                }
                // Reversed animations are deterministic functions of current progress, not previous composition.
                assertEquals(g, PrismChromeGeometry.bounds(width, fold, search, mini, keyboard))
            }
        }
    }
    @Test fun aurisThresholdRetainsDirectionAndDoesNotCountFling() {
        val d = PrismScrollDirection(50f)
        repeat(9) { assertNull(d.consume(0f, -5f, true, true, false)) }
        assertEquals(true, d.consume(0f, -5f, true, true, false))
        assertNull(d.consume(0f, 200f, false, true, true))
        assertNull(d.consume(0f, 25f, true, true, true))
        assertEquals(false, d.consume(0f, 25f, true, true, true))
    }
}
