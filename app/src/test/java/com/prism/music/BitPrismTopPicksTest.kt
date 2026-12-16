package com.prism.music

import com.prism.music.data.foryou.TopPicks
import com.prism.music.data.foryou.topPickKey
import com.prism.music.data.model.*
import org.junit.Assert.*
import org.junit.Test

class BitPrismTopPicksTest {
    private fun song(id: String, affinity: Double, artist: String = id) = TopPicks.Candidate(SongItem(Song(id, id, listOf(ArtistRef(artist)))), affinity, artist = artist)
    private val album = TopPicks.Candidate(AlbumItem("a", "Album", "Artist", null), .7)
    private val collection = TopPicks.Candidate(PlaylistItem("VLp", "Mix", "Collection", null), .6)

    @Test fun mixedRealTypesAndStableIdentity() {
        val candidates = listOf(song("x", 1.0), song("y", .9), album, collection,
            collection.copy(item = PlaylistItem("p", "Mix", "Collection", null)), song("x", .1))
        val feed = TopPicks.rank(candidates, true, true)
        assertTrue(feed.personalized)
        assertEquals(4, feed.items.size)
        assertEquals(4, feed.items.map(::topPickKey).distinct().size)
        assertTrue(feed.items.any { it is AlbumItem })
        assertTrue(feed.items.any { it is PlaylistItem })
        assertEquals(feed, TopPicks.rank(candidates, true, true))
    }

    @Test fun tasteChangesFirstRecommendation() {
        assertEquals("x", TopPicks.rank(listOf(song("x", 1.0), song("y", .1)), true, true).items.first().id)
        assertEquals("y", TopPicks.rank(listOf(song("x", .1), song("y", 1.0)), true, true).items.first().id)
        assertFalse(TopPicks.rank(listOf(song("x", 0.0), album), false, true).personalized)
    }

    @Test fun offlineAndMusicOnlyFiltersAreAppliedBeforeRanking() {
        val candidates = listOf(song("x", 1.0), song("y", .8), song("z", .7), album, collection,
            TopPicks.Candidate(SongItem(Song("episode", "Episode", isEpisode = true)), 10.0),
            TopPicks.Candidate(SongItem(Song("live", "Live", isLive = true)), 10.0),
            TopPicks.Candidate(SongItem(Song("video", "Video", isVideo = true)), 10.0),
            TopPicks.Candidate(PodcastItem("pod", "Podcast", "Host", null), 10.0))
        assertEquals(listOf("x"), TopPicks.rank(candidates, true, false, setOf("x", "episode", "live", "video", "z"), setOf("song:z")).items.map { it.id })
        assertEquals(setOf("x", "y", "z", "a", "VLp"), TopPicks.rank(candidates, true, true).items.map { it.id }.toSet())
        assertTrue(TopPicks.rank(emptyList(), true, true).items.isEmpty())
    }
    @Test fun actualFreshArtistReleaseLeadsAndMoodsRemainSeparate() {
        val release = album.copy(release = true, affinity = .4)
        val mood = TopPicks.Candidate(MoodItem("m", "Mood", null, 0L), 9.0)
        val feed = TopPicks.rank(listOf(song("favorite", 1.0), release, collection, mood), true, true)
        assertEquals("a", feed.items.first().id)
        assertEquals(setOf("album:a"), feed.releases)
        assertFalse(feed.items.any { it is MoodItem })
    }
}
