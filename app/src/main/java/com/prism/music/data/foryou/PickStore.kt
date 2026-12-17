package com.prism.music.data.foryou

import com.prism.music.data.model.Song
import com.prism.music.data.prefs.AppSettings
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import kotlin.math.pow
import kotlin.random.Random

internal fun AppSettings.pickOwner(): String {
    if (!isLoggedIn) return "guest"
    val identity = dataSyncId.ifBlank { accountEmail.ifBlank { cookie } }
    return MessageDigest.getInstance("SHA-256").digest("$authUser:$identity".toByteArray())
        .joinToString("") { "%02x".format(it) }
}

@Serializable
internal data class PickHistory(
    val owner: String,
    val day: Long = -1,
    val published: Long = 0,
    val taste: Int = 0,
    val affinity: Map<String, Double> = emptyMap(),
    val artists: List<String> = emptyList(),
    val picks: List<String> = emptyList(),
    val feed: TopPicks.Feed? = null,
    val online: Boolean = true,
) {
    fun due(now: Long, today: Long, signal: Int, connected: Boolean, manual: Boolean): Boolean =
        manual || feed == null || day != today || online != connected ||
            now - published >= 30 * 60_000 || (signal != taste && now - published >= 90_000)

    // History queries are snapshots, not deltas. Never add the same plays again on redraw.
    fun learn(today: Long, counts: Map<String, Int>, recent: List<Song>): Map<String, Double> {
        val next = affinity.mapValues { it.value * .6.pow((today-day).coerceAtLeast(0).toDouble()) }.toMutableMap()
        val evidence = counts.mapValues { it.value.coerceIn(0,50) * .2 }.toMutableMap()
        recent.take(50).forEachIndexed { i, song ->
            val id = song.artists.firstOrNull()?.id?.takeIf { it.isNotBlank() } ?: return@forEachIndexed
            evidence[id] = (evidence[id] ?: 0.0) + 1 + .75 * (1 - i / 50.0)
        }
        evidence.forEach { (id, score) -> next[id] = maxOf(score, next[id] ?: 0.0) }
        return next.entries.filter { it.value > .01 }.sortedByDescending { it.value }.take(200).associate { it.toPair() }
    }

    fun select(weights: Map<String, Double>, random: Random): List<String> {
        val pool = weights.entries.filter { it.key.isNotBlank() && it.value > 0 }
            .sortedByDescending { it.value }.take(10)
        val fresh = pool.filter { it.key !in artists.take(6) }
        val rest = pool - fresh.toSet()
        return (fresh.shuffledByWeight(random) + rest.shuffledByWeight(random)).take(3).map { it.key }
    }

    private fun List<Map.Entry<String, Double>>.shuffledByWeight(random: Random) =
        sortedByDescending { random.nextDouble().pow(1.0 / it.value) }
}

/** A single account at a time, just like HomeCache. A clear invalidates even in-flight writes. */
internal class PickStore(private val file: File) {
    private var generation = 0L
    private var saved: PickHistory? = null
    private var temporary: PickHistory? = null

    // Offline and degraded draws are shared between Home and Show all, without recording
    // impressions or replacing the connected feed on disk.
    @Synchronized fun fallback(ticket: Long, value: PickHistory): Boolean {
        if (ticket != generation || value.feed?.items.isNullOrEmpty()) return false
        temporary = value
        generation++
        return true
    }

    @Synchronized fun visible(owner: String, online: Boolean): PickHistory? =
        temporary?.takeIf { it.owner == owner && it.online == online }
            ?: saved?.takeIf { it.owner == owner }
    @Synchronized fun begin() = ++generation
    @Synchronized fun read(owner: String): PickHistory {
        val value = saved ?: runCatching { Json.decodeFromString(PickHistory.serializer(), file.readText()) }.getOrNull()
        return (value?.takeIf { it.owner == owner } ?: PickHistory(owner)).also { saved = it }
    }
    @Synchronized fun publish(ticket: Long, value: PickHistory): Boolean {
        if (ticket != generation || value.feed?.items.isNullOrEmpty()) return false
        generation++
        temporary = null
        saved = value
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.path + ".new")
            tmp.writeText(Json.encodeToString(PickHistory.serializer(), value))
            check(tmp.renameTo(file))
        }
        return true
    }
    @Synchronized fun clear() {
        generation++
        saved = null
        temporary = null
        file.delete()
        File(file.path + ".new").delete()
    }
}
