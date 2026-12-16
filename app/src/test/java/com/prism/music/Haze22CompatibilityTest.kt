package com.prism.music

import com.prism.music.ui.theme.GlassMaterialPolicy
import com.prism.music.ui.theme.glassInput
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeSourceRetention
import dev.chrisbanes.haze.HazeState
import org.junit.Assert.*
import org.junit.Test

class Haze22CompatibilityTest {
    @Test fun nullableStateUsesExplicitBackdropOverload() {
        val input = glassInput(null) as HazeInput.Backdrop
        assertNull(input.fallback)
    }
    @Test fun popupSourceUsesTheSameAppStateAndClearsStalePixels() {
        val state = HazeState()
        val input = glassInput(state) as HazeInput.Sources
        assertSame(state, input.state)
        assertEquals(HazeSourceRetention.ClearWhenUnavailable, input.retention)
    }
    @Test fun edgeWidthFollowsLensLiftWithoutChangingRestingGeometry() {
        assertEquals(20f, GlassMaterialPolicy.lensEdgeDp(0f, 0f, false), .001f)
        assertEquals(28f, GlassMaterialPolicy.lensEdgeDp(0f, 0f, true), .001f)
        assertEquals(28.8f, GlassMaterialPolicy.lensEdgeDp(1f, 1f, false), .001f)
        assertEquals(15f, GlassMaterialPolicy.menuBlur(Float.NaN), .001f)
        assertEquals(30f, GlassMaterialPolicy.menuBlur(100f), .001f)
    }
    @Test fun accelerationResponseStretchesAndBrakesAndResetsAfterGap() {
        val model = PrismaLensDeformation()
        assertEquals(0f, model.update(0f, 0L), .001f)
        assertTrue(model.update(.10f, 16_000_000L) > 0f)
        assertTrue(model.update(.30f, 32_000_000L) > 0f)
        var braking = 0f
        repeat(8) { braking = model.update(.30f, 48_000_000L + it * 16_000_000L) }
        assertTrue(braking <= 0f)
        assertEquals(0f, model.update(.50f, 1_000_000_000L), .001f)
        assertEquals(0f, model.update(Float.NaN, 1_016_000_000L), .001f)
    }
}
