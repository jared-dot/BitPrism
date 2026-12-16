package com.prism.music

import com.prism.music.ui.components.ReferencePageLayout as Layout
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.roundToInt

class ReferencePageLayoutTest {
    @Test fun pushesUseOppositeFullWidthEndpoints() {
        for (width in listOf(240, 360, 412, 840, 1440)) for (direction in listOf(-1, 1)) {
            assertEquals(width * direction, Layout.enterX(width, direction))
            assertEquals(-width * direction, Layout.exitX(width, direction))
            for (frame in 0..320) {
                // With one shared easing fraction the two edges meet, including reversed pushes.
                val t = frame / 320f
                val incoming = (Layout.enterX(width, direction) * (1f - t)).roundToInt()
                val outgoing = (Layout.exitX(width, direction) * t).roundToInt()
                assertTrue(kotlin.math.abs(incoming - outgoing - width * direction) <= 1)
            }
        }
    }
    @Test fun measuredColumnsFitPhoneAndPaneWidths() {
        assertEquals(2, Layout.columns(328f))
        assertEquals(3, Layout.columns(500f))
        assertEquals(5, Layout.columns(1000f))
        assertEquals(1, Layout.columns(180f))
        for (width in listOf(180f, 240f, 328f, 500f, 1000f)) {
            val count = Layout.columns(width)
            val used = Layout.cardWidth(width, count) * count + (count - 1) * Layout.CARD_GAP
            assertEquals(width, used, .01f)
        }
    }
    @Test fun explicitShelfAndGridChoicesRemainAvailable() {
        assertEquals(4, Layout.columns(328f, 4))
        assertEquals(150f, Layout.shelfWidth(152f), 0f)
        assertEquals(112f, Layout.shelfWidth(112f), 0f)
        assertEquals(200f, Layout.shelfWidth(200f), 0f)
        assertEquals(150f, Layout.previewWidth(360f), 0f)
        assertEquals(88f, Layout.previewWidth(120f), 0f)
    }
}
