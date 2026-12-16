package com.prism.music.data.podcast

import com.prism.music.data.model.*
import com.prism.music.data.innertube.SearchRank

/** Locally supported personalization, using actual provider items, not fabricated recommendations. */
internal object PodcastDiscovery {
    fun rank(candidates: List<BrowseItem>, resumed: List<Song>, subscribed: List<PodcastItem>, saved: List<Song>): List<BrowseItem> {
        val ids = mutableMapOf<String, Int>()
        val hosts = mutableMapOf<String, Int>()
        fun add(id: String?, name: String, weight: Int) {
            if (!id.isNullOrBlank()) ids[id] = (ids[id] ?: 0) + weight
            val n = SearchRank.norm(name)
            if (n.isNotBlank()) hosts[n] = (hosts[n] ?: 0) + weight
        }
        subscribed.forEach { add(it.id, it.subtitle, 3) }
        resumed.forEachIndexed { i, song -> add(song.podcastId, song.artistText, if (i < 5) 4 else 2) }
        saved.forEach { add(it.podcastId, it.artistText, 2) }
        val already = (resumed + saved).mapTo(HashSet()) { it.id }
        return candidates.distinctBy { it.id }.mapNotNull { item ->
            val score = when (item) {
                is PodcastItem -> (ids[item.id] ?: 0) + (hosts[SearchRank.norm(item.subtitle)] ?: 0)
                is SongItem -> if (!item.song.isEpisode || item.id in already) 0 else (item.song.podcastId?.let { ids[it] } ?: 0) + (hosts[SearchRank.norm(item.song.artistText)] ?: 0)
                else -> 0
            }
            item.takeIf { score > 0 }?.let { it to score }
        }.sortedByDescending { it.second }.map { it.first }
    }
}
