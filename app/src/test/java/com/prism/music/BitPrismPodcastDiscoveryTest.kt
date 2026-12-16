package com.prism.music

import com.prism.music.data.model.*
import com.prism.music.data.podcast.PodcastDiscovery
import org.junit.Assert.*
import org.junit.Test

class BitPrismPodcastDiscoveryTest {
    private val show = PodcastItem("MPSPone", "Show", "Host", null)
    private fun ep(id: String, showId: String = show.id, host: String = "Host") = Song(id, id, listOf(ArtistRef(host)), isEpisode = true, podcastId = showId)

    @Test fun selectsRealRelatedEpisodesAndShowsOnly() {
        val heard = ep("heard")
        val fresh = SongItem(ep("fresh"))
        val other = SongItem(ep("other", "MPSPtwo", "Other"))
        val music = SongItem(Song("music", "Music", listOf(ArtistRef("Host"))))
        val result = PodcastDiscovery.rank(listOf(other, music, fresh, SongItem(heard), show, fresh), listOf(heard), listOf(show), emptyList())
        assertEquals(setOf("fresh", show.id), result.map { it.id }.toSet())
        assertEquals(2, result.size)
    }

    @Test fun noListeningTasteDoesNotLabelTrendingAsPersonalized() {
        assertTrue(PodcastDiscovery.rank(listOf(show, SongItem(ep("fresh"))), emptyList(), emptyList(), emptyList()).isEmpty())
    }
}
