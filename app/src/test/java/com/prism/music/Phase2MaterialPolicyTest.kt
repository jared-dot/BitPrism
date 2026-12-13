package com.prism.music

import com.prism.music.ui.components.MenuPlacement
import com.prism.music.ui.screens.ArtistHeroPresentation
import com.prism.music.ui.screens.ArtistTransitionGeometry
import com.prism.music.ui.theme.GlassMaterialPolicy
import com.prism.music.ui.theme.ScrollOpticsPolicy
import org.junit.Assert.*
import org.junit.Test

class Phase2MaterialPolicyTest {
    @Test fun samplingQualityFallsWithBlur() {
        assertEquals(.5f, GlassMaterialPolicy.samplingQuality(0f), .001f)
        assertEquals(.25f, GlassMaterialPolicy.samplingQuality(7f), .001f)
        assertEquals(0f, GlassMaterialPolicy.samplingQuality(15f), .001f)
        assertEquals(.5f, GlassMaterialPolicy.samplingQuality(Float.NaN), .001f)
    }
    @Test fun menuPlacementRespectsAnchorAndEdges() {
        assertEquals(88 to 138, MenuPlacement.position(100,100,150,150,400,800,200,200,12,false))
        assertEquals(0 to 512, MenuPlacement.position(10,700,50,750,400,800,200,200,12,false))
        assertEquals(112 to 138, MenuPlacement.position(250,100,300,150,400,800,200,200,12,true))
        assertEquals(0 to 0, MenuPlacement.position(0,0,40,40,100,100,200,200,12,false))
    }
    @Test fun motionRequiresOwnFrameAndPreservesHeroGeometry() {
        assertFalse(ArtistHeroPresentation.usesMotion(null, true))
        assertFalse(ArtistHeroPresentation.usesMotion("", true))
        assertFalse(ArtistHeroPresentation.usesMotion("https://example.test/hero", false))
        assertTrue(ArtistHeroPresentation.usesMotion("https://example.test/hero", true))
        assertEquals(1.08f, ArtistTransitionGeometry.ARTIST_HEIGHT_RATIO, .001f)
        assertEquals(88f, ArtistTransitionGeometry.titleCenter(100f), .001f)
        assertEquals(10f, ScrollOpticsPolicy.heroBlur(.5f), .001f)
        assertEquals(1f, ArtistTransitionGeometry.fadeOpacity(140f, 100f, 140f, 10f), .001f)
    }
}
