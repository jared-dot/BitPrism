package com.prism.music.data.canvas

import com.prism.music.data.ArtistBioCheck
import com.prism.music.data.model.ArtistPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import java.io.IOException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.concurrent.TimeUnit

/** Artist artwork is separate from song matches, but shares the existing Canvas network and player. */
internal data class ArtistArtwork(val hero: String, val logo: String?, val logoAspect: Float,
                                  val video: String?, val background: Int?, val accent: Int?)

/** Require two distinct catalogue matches, and reject ambiguous same-name candidates. */
internal object ArtistArtworkIdentity {
    fun titles(values: Collection<String>): Set<String> = values.map {
        it.replace(Regex("\\s*[(\\[].*?[)\\]]"), "").normalizeForMatch()
    }.filter { it.length >= 3 }.toSet()

    fun matches(expected: Set<String>, candidate: Set<String>): Boolean =
        expected.intersect(candidate).size >= 2

    fun unique(ids: Collection<Long>): Long? = ids.distinct().singleOrNull()
}

/** Public artist catalogue and hydrated page. A schema change or uncertain identity leaves Prism's own artwork intact. */
internal class ArtistArtworkSource(http: OkHttpClient) {
    private val client = http.newBuilder().callTimeout(7, TimeUnit.SECONDS).build()
    private data class Entry(val value: ArtistArtwork?, val expires: Long)
    private val lock = Mutex()
    private val cache = object : LinkedHashMap<String, Entry>(64, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>) = size > 64
    }
    suspend fun find(page: ArtistPage): ArtistArtwork? = lock.withLock {
        val expected = ArtistArtworkIdentity.titles(ArtistBioCheck.titlesOf(page))
        if (page.id.isBlank() || page.name.isBlank() || expected.size < 2) return@withLock null
        val key = page.id + "|" + page.name.normalizeForMatch() + "|" + expected.sorted().joinToString("|")
        val now = System.currentTimeMillis()
        cache[key]?.takeIf { now < it.expires }?.let { return@withLock it.value }
        // Requests are serialized so simultaneous visits to one artist cannot start duplicate work.
        val found = try { withContext(Dispatchers.IO) { lookup(page.name, expected) } }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { return@withLock null }
        cache[key] = Entry(found, now + if (found != null) 24 * 60 * 60_000L else 15 * 60_000L)
        found
    }
    private suspend fun request(url: String): String = suspendCancellableCoroutine { continuation ->
        val request = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0 AppleWebKit/537.36 Chrome/124.0 Safari/537.36").build()
        val call = client.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { continuation.resumeWith(Result.failure(e)) }
            override fun onResponse(call: Call, response: Response) {
                val result = runCatching {
                    response.use {
                        check(it.isSuccessful) { "Artist artwork HTTP ${it.code}" }
                        val body = it.body
                        check(body.contentLength() <= 8_000_000L) { "Artist artwork response too large" }
                        val source = body.source()
                        check(!source.request(8_000_001L)) { "Artist artwork response too large" }
                        source.readUtf8()
                    }
                }
                continuation.resumeWith(result)
            }
        })
    }
    private suspend fun lookup(name: String, titles: Set<String>): ArtistArtwork? {
        val search = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("term", name).addQueryParameter("entity", "musicArtist")
            .addQueryParameter("limit", "5").build().toString()
        val candidates = JSONObject(request(search)).optJSONArray("results") ?: return null
        val matched = mutableListOf<Long>()
        val inspected = mutableSetOf<Long>()
        for (i in 0 until candidates.length()) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            val item = candidates.optJSONObject(i) ?: continue
            if (item.optString("artistName").normalizeForMatch() != name.normalizeForMatch()) continue
            val id = item.optLong("artistId")
            if (id <= 0 || !inspected.add(id)) continue
            val releases = mutableListOf<String>()
            for (entity in listOf("album", "song")) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                val url = "https://itunes.apple.com/lookup".toHttpUrl().newBuilder()
                    .addQueryParameter("id", id.toString()).addQueryParameter("entity", entity)
                    .addQueryParameter("limit", "100").build().toString()
                val items = JSONObject(request(url)).optJSONArray("results") ?: continue
                for (j in 0 until items.length()) {
                    val row = items.optJSONObject(j) ?: continue
                    if (row.optLong("artistId") != id) continue
                    if (row.optString("wrapperType") == "artist") continue
                    for (field in listOf("trackName", "collectionName")) {
                        row.optString(field).takeIf { it.isNotBlank() }?.let(releases::add)
                    }
                }
            }
            if (ArtistArtworkIdentity.matches(titles, ArtistArtworkIdentity.titles(releases))) matched += id
        }
        val id = ArtistArtworkIdentity.unique(matched) ?: return null
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        return ArtistArtworkParser.parse(request("https://music.apple.com/us/artist/$id"))
    }
}

internal object ArtistArtworkParser {
    fun parse(html: String): ArtistArtwork? = runCatching {
        val marker = html.indexOf("id=\"serialized-server-data\"")
        if (marker < 0) return null
        val start = html.indexOf('>', marker) + 1
        val end = html.indexOf("</script>", start)
        if (start <= 0 || end < start) return null
        val header = find(JSONObject("{\"data\":" + html.substring(start, end) + "}").get("data")) ?: return null
        val still = header.optJSONObject("artwork")?.optJSONObject("dictionary")
            ?: header.optJSONObject("colorBackdropArtwork")?.optJSONObject("dictionary") ?: return null
        val logo = header.optJSONObject("artistLogo")?.optJSONObject("dictionary")
        val hero = image(still, 1200, "jpg") ?: return null
        val logoUrl = logo?.let { image(it, 1000, "png") }
        val renditions = header.optJSONObject("videoArtwork")?.optJSONObject("dictionary")
        val motion = listOf("motionArtistTall3x4", "motionArtistSquare1x1", "motionArtistWide16x9")
            .firstNotNullOfOrNull { renditions?.optJSONObject(it)?.takeIf { clip -> safe(clip.optString("video")) != null } }
        val color = motion?.optJSONObject("previewFrame") ?: still
        ArtistArtwork(hero, logoUrl, if (logoUrl != null && logo != null) logo.optInt("width").toFloat() / logo.optInt("height") else 1f,
            motion?.optString("video")?.let(::safe), argb(color.optString("bgColor")) ?: argb(still.optString("bgColor")),
            argb(color.optString("textColor1")) ?: argb(still.optString("textColor1")))
    }.getOrNull()
    private fun find(node: Any?, depth: Int = 0): JSONObject? {
        if (depth > 40) return null
        when (node) {
            is JSONObject -> {
                if (node.has("artistLogo") && (node.has("artwork") || node.has("colorBackdropArtwork"))) return node
                val keys = node.keys()
                while (keys.hasNext()) find(node.opt(keys.next()), depth + 1)?.let { return it }
            }
            is JSONArray -> for (i in 0 until node.length()) find(node.opt(i), depth + 1)?.let { return it }
        }
        return null
    }
    private fun image(json: JSONObject, width: Int, format: String): String? {
        val w = json.optInt("width"); val h = json.optInt("height")
        if (w <= 0 || h <= 0) return null
        val height = (width.toLong() * h / w).coerceIn(1, 2400).toInt()
        return safe(json.optString("url").replace("{w}", width.toString()).replace("{h}", height.toString())
            .replace("{f}", format).replace("{c}", "bb"))
    }
    private fun safe(url: String): String? = runCatching {
        val uri = URI(url)
        val host = uri.host.orEmpty().lowercase()
        url.takeIf { uri.scheme == "https" && (host.endsWith(".mzstatic.com") || host.endsWith(".apple.com")) && uri.userInfo == null }
    }.getOrNull()
    private fun argb(hex: String): Int? = hex.takeIf { it.matches(Regex("[0-9a-fA-F]{6}")) }
        ?.toLong(16)?.let { (it or 0xFF000000L).toInt() }
}
