package com.prism.music

import com.prism.music.ui.theme.GlassMaterialPolicy
import com.prism.music.ui.theme.GlassPath
import com.prism.music.ui.theme.glassPath
import org.junit.Assert.*
import org.junit.Test

class Phase23MaterialTest {
    @Test fun clearAndMovingLensKeepOpticalDetail() {
        assertEquals(1f, GlassMaterialPolicy.opticalQuality(0f, true), .001f)
        assertEquals(.75f, GlassMaterialPolicy.opticalQuality(4f, true), .001f)
        assertEquals(.5f, GlassMaterialPolicy.opticalQuality(20f, true), .001f)
        assertEquals(0f, GlassMaterialPolicy.opticalQuality(20f, false), .001f)
        assertEquals(.5f, GlassMaterialPolicy.opticalQuality(Float.NaN, true), .001f)
    }
    @Test fun materialPathHandlesLegacyAndUnavailableSources() {
        assertEquals(GlassPath.LIQUID, glassPath(36, true, true, true))
        assertEquals(GlassPath.FROSTED, glassPath(36, false, true, true))
        assertEquals(GlassPath.SOLID, glassPath(36, true, false, false))
        assertEquals(GlassPath.SOLID, glassPath(30, true, false, true))
    }
    @Test fun luminanceLiftIsBoundedAndRaisesDarkMaterial() {
        assertTrue(GlassMaterialPolicy.luminanceLift(-.22f, 1f, .5f) > 0f)
        assertEquals(.2f, GlassMaterialPolicy.luminanceLift(.4f, 0f, .5f), .001f)
        assertEquals(.95f, GlassMaterialPolicy.luminanceLift(4f, 1f, 1f), .001f)
    }
    @Test fun liftPersistsThroughTravelAndStopsAtRest() {
        assertTrue(PrismaLens.shouldLift(true, false, true, 1f, 1))
        assertTrue(PrismaLens.shouldLift(true, false, false, 1.4f, 2))
        assertFalse(PrismaLens.shouldLift(true, false, false, 1.99f, 2))
        assertFalse(PrismaLens.shouldLift(true, true, true, 1f, 2))
        assertFalse(PrismaLens.shouldLift(false, false, true, 1f, 2))
    }
}
