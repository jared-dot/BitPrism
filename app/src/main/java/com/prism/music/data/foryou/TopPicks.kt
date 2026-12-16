package com.prism.music.data.foryou

import com.prism.music.data.model.AlbumItem
import com.prism.music.data.model.ArtistItem
import com.prism.music.data.model.BrowseItem
import com.prism.music.data.model.MoodItem
import com.prism.music.data.model.PlaylistItem
import com.prism.music.data.model.SongItem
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
    data class Feed(val items: List<BrowseItem>, val personalized: Boolean, val releases: Set<String> = emptySet())

    private fun kind(item: BrowseItem) = topPickKey(item).substringBefore(':')

    fun rank(candidates: List<Candidate>, hasTaste: Boolean, online: Boolean, playableOffline: Set<String> = emptySet(),
             excluded: Set<String> = emptySet(), draw: Int = 0, limit: Int = 36): Feed {
        fun score(c: Candidate): Double {
            // Daily/refresh jitter is intentionally smaller than a real affinity signal.
            val jitter = (("${topPickKey(c.item)}:$draw".hashCode().toLong() and 0xffff) / 65535.0) * .12
            return c.affinity * 3.0 + c.providerWeight + c.freshness + jitter
        }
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
            val preferred = remaining.filter { wanted != null && kind(it.item) == wanted && (!hasTaste || it.affinity > 0 || it.providerWeight > 0) }
            val leading = if (result.isEmpty() && hasTaste && online) remaining.filter { it.release && it.item is AlbumItem && it.affinity > 0 } else emptyList()
            val pool = leading.ifEmpty { preferred.ifEmpty { remaining } }
            val best = pool.maxBy { c -> score(c) - (artistCounts[c.artist] ?: 0) * .7 - (kindCounts[kind(c.item)] ?: 0) * .19 }
            remaining.remove(best)
            result += best
            if (best.artist.isNotBlank()) artistCounts[best.artist] = (artistCounts[best.artist] ?: 0) + 1
            kindCounts[kind(best.item)] = (kindCounts[kind(best.item)] ?: 0) + 1
        }
        return Feed(result.map { it.item }, hasTaste && result.any { it.affinity > 0 }, result.filter { it.release }.mapTo(HashSet()) { topPickKey(it.item) })
    }
}
