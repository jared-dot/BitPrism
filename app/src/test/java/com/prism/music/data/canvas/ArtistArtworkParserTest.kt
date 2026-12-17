package com.prism.music.data.canvas

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Hydrated artist fixtures, not live requests. Android's real JSONObject via Robolectric. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ArtistArtworkParserTest {
    @Test fun albumUsesOnlyMatchedDetailMotion() {
        val url = "https://mvod.itunes.apple.com/clip.m3u8"
        val fixture = """<script id="serialized-server-data">{"data":[{"data":{"sections":[{"items":[{
            "contentDescriptor":{"kind":"album","identifiers":{"storeAdamID":"42"}},
            "title":"Album","subtitleLinks":[{"title":"Artist"}],"trackCount":1,
            "videoArtwork":{"dictionary":{"motionDetailSquare":{"video":"$url"}}}
        }]},{"items":[{"title":"Song"}]}]}}]}</script>"""
        fun parse(html: String) = AlbumMotion.parse(html, 42, "Album", "Artist", listOf("Song"))
        assertEquals(url, parse(fixture))
        assertEquals(url, parse(fixture.replace("videoArtwork", "tallVideoArtwork").replace("motionDetailSquare", "motionDetailTall")))
        for (field in listOf("42", "Album", "Artist", "Song", "motionDetailSquare", "apple.com")) {
            assertNull(field, parse(fixture.replace(field, "other")))
        }
    }
    private val still = """{"dictionary":{"url":"https://is1-ssl.mzstatic.com/image/{w}x{h}.{f}","width":1000,"height":1000,"bgColor":"334455"}}"""
    private val motion = """{"dictionary":{"motionArtistSquare1x1":{"video":"https://video.apple.com/clip.m3u8"}}}"""
    private fun html(header: String) = "<script id='serialized-server-data'>[{\"header\":$header}]</script>"

    @Test fun motionDoesNotRequireWordmark() {
        val art = requireNotNull(ArtistArtworkParser.parse(html("""{"artwork":$still,"videoArtwork":$motion}""")))
        assertEquals("https://video.apple.com/clip.m3u8", art.video)
        assertNull(art.logo)
        assertEquals(1f, art.logoAspect, .001f)
    }
    @Test fun explicitNullLogoAndStaticArtistRemainSupported() {
        val art = requireNotNull(ArtistArtworkParser.parse(html("""{"artistLogo":null,"artwork":$still}""")))
        assertNull(art.video)
        assertNull(art.logo)
        assertTrue(art.hero.endsWith("1200x1200.jpg"))
    }
    @Test fun invalidStillFallsBackToBackdropAndUnsafeVideoIsRejected() {
        val unsafe = motion.replace("video.apple.com", "example.org")
        val art = requireNotNull(ArtistArtworkParser.parse(html("""{"artwork":{"dictionary":{}},"colorBackdropArtwork":$still,"videoArtwork":$unsafe}""")))
        assertNull(art.video)
        assertNotNull(art.hero)
    }
    @Test fun cachedMetadataRoundTripsAndRejectsUnexpectedHosts() {
        val art = requireNotNull(ArtistArtworkParser.parse(html("""{"artwork":$still,"videoArtwork":$motion}""")))
        val row = ArtistArtworkParser.encode(art)
        assertEquals(art, ArtistArtworkParser.cached(row))
        row.put("hero", "https://example.org/art.jpg")
        assertNull(ArtistArtworkParser.cached(row))
    }
    @Test fun unrelatedAlbumArtworkIsNotAnArtistHeader() {
        assertNull(ArtistArtworkParser.parse(html("""{"artwork":$still,"videoArtwork":{"dictionary":{"motionSquareVideo1x1":{"video":"https://video.apple.com/clip.m3u8"}}}}""")))
        assertNull(ArtistArtworkParser.parse("invalid html"))
    }
}
