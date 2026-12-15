package com.prism.music

import com.prism.music.ui.components.TrackMenuPlacement
import org.junit.Assert.*
import org.junit.Test

class BitPrismCompletionTest {
    @Test fun nextArrowConveyorMatchesReferenceTimingAndRestingSlots() {
        val c = com.prism.music.ui.player.SkipConveyor
        assertEquals(600, c.DURATION_MS)
        assertEquals(com.prism.music.ui.player.SkipConveyor.Pose(1f,1f,0f,0f),c.pose(0f))
        assertEquals(com.prism.music.ui.player.SkipConveyor.Pose(0f,0f,1f,1f),c.pose(.90f))
        val middle = c.pose(.35f)
        assertEquals(0f,middle.frontScale,0f)
        assertTrue(middle.newScale in 0f..0.05f)
        var prior = c.pose(0f)
        for (step in 1..1000) {
            val next = c.pose(step/1000f)
            assertTrue(next.frontScale <= prior.frontScale + .00001f && next.frontScale >= 0f)
            assertTrue(next.travel >= prior.travel - .00001f && next.travel <= 1.00001f)
            assertTrue(next.newScale >= prior.newScale - .00001f && next.newScale <= 1.00001f)
            prior = next
        }
        var target = c.target(0f,0f)
        repeat(1000) { target = c.target(.4f,target); assertEquals(2f,target,0f) }
    }

    @Test fun menuOpensBelowWhenThereIsSpaceAndAboveNearBottom() {
        val below = TrackMenuPlacement.place(300, 120, 340, 160, 390, 840, 250, 300, 12, false)
        assertEquals(90, below.x)
        assertEquals(172, below.y)
        assertEquals(0f, below.pivotY, .001f)
        val above = TrackMenuPlacement.place(300, 730, 340, 770, 390, 840, 250, 300, 12, false)
        assertEquals(418, above.y)
        assertEquals(1f, above.pivotY, .001f)
    }
    @Test fun menuPlacementStaysInsideAvailableViewportAndHandlesRtl() {
        for (w in listOf(280, 360, 412, 840)) for (h in listOf(360, 640, 900)) {
            val pw = (w * .64f).toInt()
            val ph = h - 48
            for (x in 0..w step 20) for (y in 0..h step 20) for (rtl in listOf(false,true)) {
                val p = TrackMenuPlacement.place(x-20,y-20,x+20,y+20,w,h,pw,ph,12,rtl)
                assertTrue(p.x >= 12 && p.x+pw <= w-12)
                assertTrue(p.y >= 12 && p.y+ph <= h-12)
                assertTrue(p.pivotX in 0f..1f && p.pivotY in 0f..1f)
            }
        }
        assertEquals(50, TrackMenuPlacement.place(50,100,90,140,390,840,250,300,12,true).x)
    }
    @Test fun measuredAnchorRejectsViewportAndOffscreenButAcceptsActualControl() {
        val policy = TrackMenuPlacement
        assertTrue(policy.isParentAnchor(300, 700, 340, 740, 390, 840))
        assertFalse(policy.isParentAnchor(0, 0, 390, 840, 390, 840))
        assertFalse(policy.isParentAnchor(20, 20, 20, 60, 390, 840))
        assertFalse(policy.isParentAnchor(20, 900, 60, 940, 390, 840))
        // An explicitly captured full-width row is valid, unlike an implicit viewport.
        assertTrue(policy.isAnchorVisible(0, 200, 390, 250, 390, 840))
        assertTrue(policy.isAnchorVisible(300, -10, 340, 30, 390, 840))
        assertFalse(policy.isAnchorVisible(300, -40, 340, 0, 390, 840))
    }
    @Test fun fiveTabGeometryUsesTheSameFoldAndSearchPolicy() {
        for (width in listOf(240f, 360f, 412f, 840f)) {
            val expanded = PrismChromeGeometry.bounds(width,0f,0f,1f,tabsCount=5)
            assertEquals(58f, expanded.rowHeight, .001f)
            assertEquals(width, expanded.navWidth, .001f)
            val folded = PrismChromeGeometry.bounds(width,1f,0f,1f,tabsCount=5)
            assertEquals(48f, folded.height, .001f)
            assertEquals(width-112f, folded.miniWidth, .001f)
            for (f in 0..20) for (s in 0..20) for (m in 0..4) for (k in 0..2) {
                val g = PrismChromeGeometry.bounds(width,f/20f,s/20f,m/4f,k/2f,5)
                assertTrue(g.miniX>=0f && g.miniX+g.miniWidth<=width+.001f)
                assertTrue(g.navWidth<=g.searchX+.001f && g.searchX+g.searchWidth<=width+.001f)
                assertTrue(g.height>=g.rowHeight)
            }
        }
    }
}
