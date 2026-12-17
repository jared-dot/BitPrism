package com.prism.music.data.foryou

import com.prism.music.data.model.AlbumItem
import com.prism.music.data.model.ArtistItem
import com.prism.music.data.model.BrowseItem
import com.prism.music.data.model.MoodItem
import com.prism.music.data.model.PlaylistItem
import com.prism.music.data.model.SongItem
import com.prism.music.data.model.Song
import com.prism.music.data.model.PodcastItem

/** Stable identity includes kind and browse parameters, not just the visible title. */
internal fun topPickKey(item: BrowseItem): String = when (item) {
    is SongItem -> "song:${item.id}"
    is AlbumItem -> "album:${item.id}"
    is ArtistItem -> "artist:${item.id}"
    is PlaylistItem -> "playlist:${item.id.removePrefix("VL")}"
    is MoodItem -> "mood:${item.id}:${item.params.orEmpty()}"
    is PodcastItem -> "podcast:${item.id}"
}

/** A bounded, deterministic ranking pass over real provider and library items. */
internal object TopPicks {
    data class Candidate(val item: BrowseItem, val affinity: Double, val providerWeight: Double = 0.0,
                         val freshness: Double = 0.0, val artist: String = "", val release: Boolean = false)
    @kotlinx.serialization.Serializable
    data class Feed(val items: List<BrowseItem>, val personalized: Boolean, val releases: Set<String> = emptySet())

    fun station(core: List<Song>, extra: List<Song>, heard: Set<String>, discovery: Boolean,
                random: kotlin.random.Random = kotlin.random.Random.Default, allowed: (Song) -> Boolean): List<Song> {
        fun eligible(s: Song) = s.id.isNotBlank() && !s.isEpisode && !s.isVideo && !s.isLive && allowed(s)
        val mix = core.filter(::eligible).distinctBy { it.id }.shuffled(random)
        val more = extra.filter(::eligible).distinctBy { it.id }.shuffled(random)
        val pool = (mix.take(35) + more + mix.drop(35)).distinctBy { it.id }
        val ordered = if (discovery) pool.sortedBy { it.id in heard } else pool
        return ordered.take(60).shuffled(random).let { if (discovery) it.sortedBy { song -> song.id in heard } else it }
    }

    private fun kind(item: BrowseItem) = topPickKey(item).substringBefore(':')

    fun rank(candidates: List<Candidate>, hasTaste: Boolean, online: Boolean, playableOffline: Set<String> = emptySet(),
             excluded: Set<String> = emptySet(), draw: Int = 0, limit: Int = 36, recent: List<String> = emptyList()): Feed {
        val random = kotlin.random.Random(draw)
        fun score(c: Candidate) = c.affinity * 3.0 + c.providerWeight + c.freshness
        val ages = recent.withIndex().associate { it.value to it.index }
        fun age(c: Candidate) = ages[topPickKey(c.item)] ?: Int.MAX_VALUE
        val remaining = candidates.asSequence().filter { c ->
            val item = c.item
            item.id.isNotBlank() && topPickKey(item) !in excluded && item !is PodcastItem && item !is MoodItem &&
                (item !is SongItem || (!item.song.isEpisode && !item.song.isLive && !item.song.isVideo)) &&
                (online || (item is SongItem && item.id in playableOffline))
        }.groupBy { topPickKey(it.item) }.values.map { group -> group.maxBy(::score) }.toMutableList()
        val result = mutableListOf<Candidate>()
        val artistCounts = mutableMapOf<String, Int>()
        val kindCounts = mutableMapOf<String, Int>()
        while (result.size < limit && remaining.isNotEmpty()) {
            // Interleave available types, and avoid a wall of songs by the same artist. A
            // category may appear only if the source supplied it; never manufacture a collection.
            val wanted = when (result.size) { 1 -> "album"; 2 -> "song"; 3 -> "playlist"; else -> null }
            val releases = if (result.isEmpty() && hasTaste && online)
                remaining.filter { it.release && it.item is AlbumItem && it.affinity > 0 } else emptyList()
            // Reserve other releases for future leads if the visible shelf can be filled without them.
            val eligible = when {
                releases.isNotEmpty() -> releases
                result.firstOrNull()?.release == true && result.size < 12 ->
                    remaining.filterNot { it.release }.ifEmpty { remaining }
                else -> remaining
            }
            val unseen = eligible.filter { age(it) == Int.MAX_VALUE }
            val fresh = unseen.ifEmpty { eligible.sortedByDescending(::age).take(if (releases.isEmpty()) 8 else 1) }
            val distinct = fresh.filter { it.artist.isBlank() || it.artist !in artistCounts }.ifEmpty {
                val lowest = fresh.minOf { artistCounts[it.artist] ?: 0 }
                fresh.filter { (artistCounts[it.artist] ?: 0) == lowest }
            }
            val pool = distinct.filter { kind(it.item) == wanted }.ifEmpty { distinct }
            val best = if (result.isEmpty() && recent.isEmpty()) pool.maxBy(::score)
            else pool.maxBy { c ->
                val weight = (1.0 + score(c)).coerceAtLeast(.05) /
                    (1 + (artistCounts[c.artist] ?: 0) + .3 * (kindCounts[kind(c.item)] ?: 0))
                kotlin.math.ln(random.nextDouble()) / weight
            }
            remaining.remove(best)
            result += best
            if (best.artist.isNotBlank()) artistCounts[best.artist] = (artistCounts[best.artist] ?: 0) + 1
            kindCounts[kind(best.item)] = (kindCounts[kind(best.item)] ?: 0) + 1
        }
        return Feed(result.map { it.item }, hasTaste && result.any { it.affinity > 0 }, result.filter { it.release }.mapTo(HashSet()) { topPickKey(it.item) })
    }
}
