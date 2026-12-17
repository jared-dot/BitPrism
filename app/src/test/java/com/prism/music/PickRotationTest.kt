package com.prism.music

import com.prism.music.data.foryou.*
import com.prism.music.data.model.*
import java.io.File
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class PickRotationTest {
    private val items = (1..55).map { SongItem(Song("s$it", "track", listOf(ArtistRef("same", "UC$it")))) }
    private val state = PickHistory("a", day = 12, published = 1000, taste = 1,
        feed = TopPicks.Feed(items.take(8), true), artists = listOf("UC1","UC2","UC3"))

    @Test fun drawRespectsWeightsAndRecentArtists() {
        val pool = (1..15).associate { "UC$it" to (16-it).toDouble() }
        val selected = state.select(pool, Random(7))
        assertEquals(3, selected.distinct().size)
        assertTrue(selected.all { it in pool.keys.take(10) && it !in state.artists })
        assertEquals(setOf("UC1","UC2"), state.select(pool.entries.take(2).associate { it.toPair() }, Random(1)).toSet())
        val weights = mapOf("high" to 100.0, "low" to .01)
        assertTrue((1..100).count { state.select(weights, Random(it)).first()=="high" } > 95)
    }

    @Test fun stableHistoryDoesNotMultiplyPlaysAndOldSignalsFade() {
        val counts = (1..300).associate { "UC$it" to 900 }
        val learned = state.learn(12, counts, emptyList())
        assertEquals(200, learned.size)
        assertEquals(10.0, learned.getValue("UC1"), .001)
        val again = state.copy(affinity = learned)
        assertEquals(learned, again.learn(12, counts, emptyList()))
        assertEquals(6.0, again.learn(13, emptyMap(), emptyList()).getValue("UC1"), .001)
        assertEquals(2, state.learn(12,emptyMap(),items.take(2).map { it.song }).size)
    }

    @Test fun rotationKeepsReleaseAndDiversifies() {
        val songs = items.map { TopPicks.Candidate(it, 1.0, artist = it.song.artists.first().id!!) }
        val albums = (1..2).map { TopPicks.Candidate(AlbumItem("a$it","new","",null),1.0,release=true) }
        val old = TopPicks.rank(songs+albums,true,true,limit=12)
        val keys = old.items.map(::topPickKey)
        val next = TopPicks.rank(songs+albums,true,true,limit=12,recent=keys,draw=5)
        assertTrue(next.items.first() is AlbumItem)
        assertTrue(next.items.none { topPickKey(it) in keys })
        assertEquals(1, TopPicks.rank(songs.take(1),true,true,recent=keys).items.size)
    }

    @Test fun lifecycle() {
        assertFalse(state.due(2000,12,1,true,false))
        assertTrue(state.due(2000,12,1,true,true))
        assertTrue(state.due(2000,13,1,true,false))
        assertTrue(state.due(1_801_000,12,1,true,false))
        assertTrue(state.due(91_000,12,2,true,false))
        assertFalse(state.due(90_000,12,2,true,false))
        assertTrue(state.due(2000,12,1,false,false))
    }

    @Test fun restartIsolationAndCancelledOrStaleDraws() {
        val file = File.createTempFile("rotation", ".json")
        try {
            val store = PickStore(file)
            val stale = store.begin()
            val ticket = store.begin()
            assertFalse(store.publish(stale, state))
            assertTrue(store.publish(ticket,state))
            assertFalse(store.publish(ticket,state))
            assertFalse(store.publish(store.begin(),state.copy(feed=null)))
            val offline = state.copy(online = false, feed = TopPicks.Feed(items.takeLast(3), true))
            assertTrue(store.fallback(store.begin(), offline))
            assertEquals(offline, store.visible("a", false))
            assertEquals(state, store.visible("a", true))
            assertNull(store.visible("b", false))
            assertEquals(state, PickStore(file).read("a"))
            assertNull(PickStore(file).read("b").feed)
            val pending = store.begin()
            store.clear()
            assertFalse(store.publish(pending,state))
            assertFalse(file.exists())
        } finally { file.delete() }
    }

    @Test fun discoveryQueueIsPlayableDistinctAndUnheardFirst() {
        val history = items.take(10).map { it.id }.toSet()
        val songs = items.map { it.song }
        val queue = TopPicks.station(songs, songs + Song("","") + Song("episode","",isEpisode=true),history,true,Random(7)) { it.id != "s1" }
        assertEquals(54, queue.distinctBy { it.id }.size)
        assertTrue(queue.take(45).none { it.id in history })
        assertTrue(queue.none { it.id == "s1" || it.isEpisode || it.id.isBlank() })
    }
}
