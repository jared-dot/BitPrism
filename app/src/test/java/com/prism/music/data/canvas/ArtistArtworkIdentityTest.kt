package com.prism.music.data.canvas

import org.junit.Assert.*
import org.junit.Test

class ArtistArtworkIdentityTest {
    @Test fun requiresTwoDistinctCatalogueTitles() {
        val want = ArtistArtworkIdentity.titles(listOf("Song One", "Song Two", "Song One (Live)"))
        assertEquals(setOf("song one", "song two"), want)
        assertFalse(ArtistArtworkIdentity.matches(want, setOf("song one", "another song")))
        assertTrue(ArtistArtworkIdentity.matches(want, setOf("song one", "song two")))
    }
    @Test fun refusesSameNamedArtistsWhenBothCataloguesMatch() {
        assertNull(ArtistArtworkIdentity.unique(listOf(1L, 2L)))
        assertEquals(1L, ArtistArtworkIdentity.unique(listOf(1L, 1L)))
        assertNull(ArtistArtworkIdentity.unique(emptyList()))
    }
}
