package com.prism.music

import com.prism.music.data.prefs.PrismGlassDefaults
import com.prism.music.ui.components.MenuPlacement
import com.prism.music.ui.theme.GlassMaterialPolicy
import org.junit.Assert.*
import org.junit.Test

class Phase23CompletionTest {
    @Test fun chromeCalibrationRetainsExistingPreferenceRange() {
        assertEquals(3f, GlassMaterialPolicy.chromeBlurDp(PrismGlassDefaults.BLUR, false), .001f)
        assertEquals(.15f, GlassMaterialPolicy.chromeWash(PrismGlassDefaults.WASH, 1f), .001f)
        assertEquals(.40f, GlassMaterialPolicy.chromeWash(PrismGlassDefaults.WASH, 0f), .001f)
        assertTrue(GlassMaterialPolicy.chromeWhitePoint(1f, PrismGlassDefaults.TINT) > 0f)
        assertTrue(GlassMaterialPolicy.chromeChroma(1f, .5f) > GlassMaterialPolicy.chromeChroma(0f, .5f))
        assertEquals(0f, GlassMaterialPolicy.chromeWash(0f, 1f), .001f)
    }
    @Test fun hiddenUnsupportedOrPausedConsumersDoNotRecord() {
        assertTrue(GlassMaterialPolicy.samplesVisibleSource(35, true, false, false, false))
        assertTrue(GlassMaterialPolicy.samplesVisibleSource(35, false, true, false, false))
        assertFalse(GlassMaterialPolicy.samplesVisibleSource(30, true, true, false, false))
        assertFalse(GlassMaterialPolicy.samplesVisibleSource(35, true, true, true, false))
        assertFalse(GlassMaterialPolicy.samplesVisibleSource(35, true, true, false, true))
        assertFalse(GlassMaterialPolicy.samplesVisibleSource(35, false, false, false, false))
    }
    @Test fun lensHasSmoothBoundedHandoff() {
        assertEquals(0f, GlassMaterialPolicy.lensMaterial(-1f), .001f)
        assertEquals(.5f, GlassMaterialPolicy.lensMaterial(.5f), .001f)
        assertEquals(1f, GlassMaterialPolicy.lensMaterial(2f), .001f)
        assertEquals(0f, GlassMaterialPolicy.lensMaterial(Float.NaN), .001f)
    }
    @Test fun popupPivotsAtTheAnchorFacingEdge() {
        val below = MenuPlacement.pivot(100, 100, 150, 150, 88, 138, 200, 200, 12)
        assertEquals(.185f, below.first, .001f)
        assertEquals(.06f, below.second, .001f)
        val above = MenuPlacement.pivot(10, 700, 50, 750, 0, 512, 200, 200, 12)
        assertEquals(.15f, above.first, .001f)
        assertEquals(.94f, above.second, .001f)
    }
}
