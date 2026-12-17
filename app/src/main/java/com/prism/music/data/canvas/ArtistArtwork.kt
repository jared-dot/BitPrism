package com.prism.music.data.canvas

import com.prism.music.data.ArtistBioCheck
import com.prism.music.data.model.ArtistPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import java.io.IOException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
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
internal class ArtistArtworkSource(http: OkHttpClient, private val metadataFile: java.io.File? = null) {
    private val client = http.newBuilder().callTimeout(7, TimeUnit.SECONDS).build()
    private data class Entry(val value: ArtistArtwork?, val expires: Long)
    private val lock = Mutex()
    private class LookupGuard(val mutex: Mutex = Mutex(), var users: Int = 0)
    private val guards = mutableMapOf<String, LookupGuard>()
    private val requests = Semaphore(2)
    private val albumLock = Mutex()
    private val albums = LinkedHashMap<String, Pair<Long, String?>>()

    suspend fun album(page: com.prism.music.data.model.CollectionPage): String? {
        val artist = page.artists.singleOrNull()?.name?.trim()?.takeIf { it.isNotBlank() } ?: return null
        if (page.songs.isEmpty() || page.songs.any { it.isLocal || it.isUpload } ||
            artist.equals("Various Artists", true)) return null
        val tracks = page.songs.map { it.title }
        val key = listOf(page.id, artist, page.title, tracks).toString()
        return withContext(Dispatchers.IO) {
            albumLock.withLock {
                val now = System.currentTimeMillis()
                albums[key]?.let { if (it.first > now) return@withLock it.second }
                val result = try {
                    withTimeoutOrNull(6500) {
                        val url = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
                            .addQueryParameter("term", "$artist ${page.title}")
                            .addQueryParameter("entity", "album").addQueryParameter("limit", "12").build()
                        val rows = JSONObject(request(url.toString())).getJSONArray("results")
                        val id = (0 until rows.length()).map { rows.getJSONObject(it) }
                            .filter { it.optString("artistName").equals(artist, true) &&
                                it.optString("collectionName").equals(page.title, true) &&
                                it.optInt("trackCount") == tracks.size }
                            .map { it.optLong("collectionId") }.distinct().singleOrNull()?.takeIf { it > 0 }
                            ?: return@withTimeoutOrNull null
                        AlbumMotion.parse(request("https://music.apple.com/us/album/$id"), id, page.title, artist, tracks)
                    }
                } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
                if (albums.size >= 64) albums.remove(albums.keys.first())
                albums[key] = (now + if (result == null) 600_000 else 3_600_000) to result
                result
            }
        }
    }

    private val cache = object : LinkedHashMap<String, Entry>(64, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>) = size > 64
    }
    private var loaded = false
    private fun load(now: Long) {
        if (loaded) return
        loaded = true
        val file = metadataFile ?: return
        runCatching {
            val atomic = android.util.AtomicFile(file)
            val bytes = atomic.openRead().use { stream ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    check(out.size() + count <= 512_000)
                    out.write(buffer, 0, count)
                }
                out.toByteArray()
            }
            val root = JSONArray(String(bytes, Charsets.UTF_8))
            for (i in 0 until root.length().coerceAtMost(64)) {
                val row = root.optJSONObject(i) ?: continue
                val key = row.optString("key")
                val expires = row.optLong("expires")
                if (key.isBlank() || expires <= now || expires > now + 24 * 60 * 60_000L) continue
                val value = row.optJSONObject("art")?.let(ArtistArtworkParser::cached)
                if (row.has("art") && !row.isNull("art") && value == null) continue
                cache[key] = Entry(value, expires)
            }
        }
    }
    private fun persist(now: Long) {
        val file = metadataFile ?: return
        runCatching {
            val rows = JSONArray()
            for ((key, entry) in cache) if (entry.expires > now) {
                rows.put(JSONObject().put("key", key).put("expires", entry.expires)
                    .put("art", entry.value?.let(ArtistArtworkParser::encode) ?: JSONObject.NULL))
            }
            val bytes = rows.toString().toByteArray(Charsets.UTF_8)
            if (bytes.size > 512_000) return
            val atomic = android.util.AtomicFile(file)
            val stream = atomic.startWrite()
            try { stream.write(bytes); atomic.finishWrite(stream) }
            catch (e: Exception) { atomic.failWrite(stream); throw e }
        }
    }
    suspend fun find(page: ArtistPage): ArtistArtwork? {
        val expected = ArtistArtworkIdentity.titles(ArtistBioCheck.titlesOf(page))
        if (page.id.isBlank() || page.name.isBlank() || expected.size < 2) return null
        val key = page.id + "|" + page.name.normalizeForMatch() + "|" + expected.sorted().joinToString("|")
        val guard = lock.withLock { guards.getOrPut(key) { LookupGuard() }.also { it.users++ } }
        try {
            return guard.mutex.withLock {
                val cached = lock.withLock {
                    val now = System.currentTimeMillis()
                    withContext(Dispatchers.IO) { load(now) }
                    cache[key]?.takeIf { now < it.expires }
                }
                if (cached != null) return@withLock cached.value
                // Deduplicate the same artist, without blocking an unrelated page behind its network requests.
                val found = try {
                    withTimeoutOrNull(24_000L) {
                        requests.withPermit { withContext(Dispatchers.IO) { Entry(lookup(page.name, expected), 0L) } }
                    } ?: return@withLock null
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { return@withLock null }
                lock.withLock {
                    val now = System.currentTimeMillis()
                    cache[key] = Entry(found.value, now + if (found.value != null) 24 * 60 * 60_000L else 15 * 60_000L)
                    withContext(Dispatchers.IO) { persist(now) }
                }
                found.value
            }
        } finally {
            withContext(NonCancellable) {
                lock.withLock { if (--guard.users == 0) guards.remove(key) }
            }
        }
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
                // Enough independent title evidence from albums; do not fetch another catalogue page.
                if (ArtistArtworkIdentity.matches(titles, ArtistArtworkIdentity.titles(releases))) break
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
        val marker = Regex("""\bid\s*=\s*["']serialized-server-data["']""").find(html)?.range?.last ?: return null
        val start = html.indexOf('>', marker) + 1
        val end = html.indexOf("</script>", start, ignoreCase = true)
        if (start <= 0 || end < start) return null
        val header = find(JSONObject("{\"data\":" + html.substring(start, end) + "}").get("data")) ?: return null
        val still = listOf("artwork", "colorBackdropArtwork").firstNotNullOfOrNull {
            header.optJSONObject(it)?.optJSONObject("dictionary")?.takeIf { art -> image(art, 1200, "jpg") != null }
        } ?: return null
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
                val hasStill = listOf("artwork", "colorBackdropArtwork").any { field ->
                    node.optJSONObject(field)?.optJSONObject("dictionary")?.let { image(it, 1200, "jpg") != null } == true
                }
                val video = node.optJSONObject("videoArtwork")?.optJSONObject("dictionary")
                val artistMotion = listOf("motionArtistTall3x4", "motionArtistSquare1x1", "motionArtistWide16x9").any { video?.has(it) == true }
                // The artist logo may be null OR absent. Do not pick album video objects or unrelated covers.
                val artistHeader = node.has("artistLogo") || artistMotion || node.has("colorBackdropArtwork")
                if (hasStill && artistHeader) return node
                val keys = node.keys()
                while (keys.hasNext()) find(node.opt(keys.next()), depth + 1)?.let { return it }
            }
            is JSONArray -> for (i in 0 until node.length()) find(node.opt(i), depth + 1)?.let { return it }
        }
        return null
    }
    internal fun encode(art: ArtistArtwork): JSONObject = JSONObject()
        .put("hero", art.hero).put("logo", art.logo ?: JSONObject.NULL).put("aspect", art.logoAspect.toDouble())
        .put("video", art.video ?: JSONObject.NULL).put("background", art.background ?: JSONObject.NULL)
        .put("accent", art.accent ?: JSONObject.NULL)
    internal fun cached(row: JSONObject): ArtistArtwork? {
        val hero = safe(row.optString("hero")) ?: return null
        val logo = safe(row.optString("logo"))
        val aspect = row.optDouble("aspect", 1.0).toFloat().takeIf { it.isFinite() && it > 0f } ?: 1f
        return ArtistArtwork(hero, logo, if (logo == null) 1f else aspect, safe(row.optString("video")),
            row.optInt("background").takeIf { !row.isNull("background") }, row.optInt("accent").takeIf { !row.isNull("accent") })
    }
    private fun image(json: JSONObject, width: Int, format: String): String? {
        val w = json.optInt("width"); val h = json.optInt("height")
        if (w <= 0 || h <= 0) return null
        val height = (width.toLong() * h / w).coerceIn(1, 2400).toInt()
        return safe(json.optString("url").replace("{w}", width.toString()).replace("{h}", height.toString())
            .replace("{f}", format).replace("{c}", "bb"))
    }
    internal fun safe(url: String): String? = runCatching {
        val uri = URI(url)
        val host = uri.host.orEmpty().lowercase()
        url.takeIf { uri.scheme == "https" && (host.endsWith(".mzstatic.com") || host.endsWith(".apple.com")) && uri.userInfo == null }
    }.getOrNull()
    private fun argb(hex: String): Int? = hex.takeIf { it.matches(Regex("[0-9a-fA-F]{6}")) }
        ?.toLong(16)?.let { (it or 0xFF000000L).toInt() }
}

internal object AlbumMotion {
    fun parse(html: String, id: Long, title: String, artist: String, tracks: List<String>): String? = runCatching {
        val marker = html.indexOf("id=\"serialized-server-data\"")
        if (marker < 0) return null
        val start = html.indexOf('>', marker) + 1
        val sections = JSONObject(html.substring(start, html.indexOf("</script>", start)))
            .getJSONArray("data").getJSONObject(0).getJSONObject("data").getJSONArray("sections")
        val header = sections.getJSONObject(0).getJSONArray("items").getJSONObject(0)
        val descriptor = header.getJSONObject("contentDescriptor")
        if (descriptor.getString("kind") != "album" ||
            descriptor.getJSONObject("identifiers").getString("storeAdamID") != id.toString() ||
            !title.equals(header.getString("title"), true) ||
            !artist.equals(header.getJSONArray("subtitleLinks").getJSONObject(0).getString("title"), true) ||
            tracks.isEmpty() || header.getInt("trackCount") != tracks.size) return null
        val listing = sections.getJSONObject(1).getJSONArray("items")
        if (listing.length() != tracks.size || tracks.indices.any {
                !tracks[it].trim().equals(listing.getJSONObject(it).getString("title").trim(), true)
            }) return null
        listOf("videoArtwork" to "motionDetailSquare", "tallVideoArtwork" to "motionDetailTall")
            .firstNotNullOfOrNull { (field, variant) ->
                header.optJSONObject(field)?.optJSONObject("dictionary")?.optJSONObject(variant)
                    ?.optString("video")?.let(ArtistArtworkParser::safe)
            }
    }.getOrNull()
}
