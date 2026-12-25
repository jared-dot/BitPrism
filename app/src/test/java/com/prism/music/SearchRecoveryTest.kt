package com.prism.music

import com.prism.music.data.innertube.InnerTube
import com.prism.music.data.innertube.InnerTubeException
import com.prism.music.data.innertube.SearchFilter
import com.prism.music.data.innertube.YouTubeMusic
import com.prism.music.data.prefs.AppSettings
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Search gets over a visitor id or client version YouTube no longer takes, without Prism being restarted. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class SearchRecoveryTest {
    private val found = """{"contents":{"musicShelfRenderer":{"contents":[{"musicResponsiveListItemRenderer":{"flexColumns":[
        {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Beat It"}]}}},
        {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Michael Jackson"}]}}}],
        "playlistItemData":{"videoId":"oRdxUFDoQe0"}}}]}}}"""
    private val page = """<script>{"INNERTUBE_CLIENT_VERSION":"1.20261220.01.00","VISITOR_DATA":"new"}</script>"""

    private class Asked(val visitor: String?, val account: Boolean)
    private val asked = java.util.Collections.synchronizedList(mutableListOf<Asked>())
    private var pages = 0
    private var saved: String? = null

    private fun ytm(signedIn: Boolean = false, answer: (visitor: String?, account: Boolean) -> Pair<Int, String>): YouTubeMusic {
        val http = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            val req = chain.request()
            val (code, text) = if (!req.url.encodedPath.contains("/youtubei/v1/")) { pages++; 200 to page } else {
                val a = Asked(req.header("X-Goog-Visitor-Id"), req.header("Cookie") != null)
                asked += a
                answer(a.visitor, a.account)
            }
            Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(code).message("fake")
                .body(text.toResponseBody("application/json".toMediaType())).build()
        }).build()
        val settings = AppSettings(cookie = if (signedIn) "SAPISID=abc; __Secure-3PAPISID=abc" else "", visitorData = "old")
        return YouTubeMusic(InnerTube(http, { settings }, { saved = it }))
    }

    private suspend fun YouTubeMusic.finds() = search("beat it", SearchFilter.SONGS).items.map { it.id }

    @Test fun aRefusedVisitorIdIsReplacedAndTheSearchAskedAgain() = runBlocking {
        for (code in listOf(401, 403)) {
            asked.clear(); saved = null
            val ytm = ytm { visitor, _ -> if (visitor == "new") 200 to found else code to "{}" }
            assertEquals(listOf("oRdxUFDoQe0"), ytm.finds())
            assertEquals(listOf("old", "new"), asked.map { it.visitor })
            assertEquals("kept for next time", "new", saved)
            asked.clear()
            assertEquals(listOf("oRdxUFDoQe0"), ytm.finds())
            assertEquals("straight with the new one", listOf("new"), asked.map { it.visitor })
        }
    }

    @Test fun anInvalidVisitorIdIsLeftOut() = runBlocking {
        val ytm = ytm { visitor, _ -> if (visitor == null) 200 to found else 400 to "{}" }
        assertEquals(listOf("oRdxUFDoQe0"), ytm.finds())
        assertEquals(listOf("old", null), asked.map { it.visitor })
    }

    @Test fun nothingFoundIsAskedOnceMoreWithANewVisitorId() = runBlocking {
        val ytm = ytm { visitor, _ -> 200 to if (visitor == "new") found else "{}" }
        assertEquals(listOf("oRdxUFDoQe0"), ytm.finds())
    }

    @Test fun nothingToFindDoesNotKeepReadingThePage() = runBlocking {
        val ytm = ytm { _, _ -> 200 to "{}" }
        repeat(5) { assertEquals(emptyList<String>(), ytm.finds()) }
        assertEquals("at start-up, and once for the first empty search", 2, pages)
    }

    @Test fun theAccountAsksWhenEverythingElseIsRefused() = runBlocking {
        val ytm = ytm(signedIn = true) { _, account -> if (account) 200 to found else 403 to "{}" }
        assertEquals(listOf("oRdxUFDoQe0"), ytm.finds())
        assertEquals("not asked anonymously again", listOf(false, true), asked.map { it.account })
        asked.clear()
        assertEquals(listOf("oRdxUFDoQe0"), ytm.finds())
        assertEquals("the account from then on", listOf(true), asked.map { it.account })
        asked.clear()
        assertEquals("oRdxUFDoQe0", ytm.searchTop("beat it").top?.id)
        assertEquals("two requests for Top results", 2, asked.size)
    }

    @Test fun playbackGetsANewVisitorIdWhenItsOwnIsRefused() {
        var ids = 0
        val visitors = mutableListOf<String?>()
        val http = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            val req = chain.request()
            val (code, text) = if (req.url.encodedPath.endsWith("visitor_id")) 200 to """{"responseContext":{"visitorData":"v${++ids}"}}""" else {
                val v = req.header("X-Goog-Visitor-Id").also { visitors += it }
                if (v == "v1") 403 to "{}" else 200 to """{"playabilityStatus":{"status":"OK"}}"""
            }
            Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(code).message("fake")
                .body(text.toResponseBody("application/json".toMediaType())).build()
        }).build()
        val api = InnerTube(http, { AppSettings() })
        api.visionOsPlayer("oRdxUFDoQe0")
        assertEquals(listOf("v1", "v2"), visitors)
        // A refused link: the next lookup doesn't use that id again.
        api.forgetVisionVisitor()
        api.visionOsPlayer("oRdxUFDoQe0")
        assertEquals("v3", visitors.last())
    }

    @Test fun aSearchLeftHangingIsAskedAnotherWay() = runBlocking {
        // The usual request never comes back; one without the visitor id does.
        val ytm = ytm { visitor, _ -> if (visitor != null) { runCatching { Thread.sleep(15_000) }; 504 to "{}" } else 200 to found }
        val started = System.nanoTime()
        assertEquals(listOf("oRdxUFDoQe0"), ytm.finds())
        org.junit.Assert.assertTrue((System.nanoTime() - started) / 1_000_000 < 8_000)
        asked.clear()
        assertEquals(listOf("oRdxUFDoQe0"), ytm.finds())
        assertEquals("the way that answered goes first now", listOf<String?>(null), asked.map { it.visitor })
    }

    @Test fun aKindThatHangsDoesNotHoldTheResults() = runBlocking {
        val http = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            val req = chain.request()
            // youtube.com's own search (Live) never answers in time; YouTube Music's do.
            if (req.url.host == "www.youtube.com") Thread.sleep(9_000)
            val text = if (req.url.encodedPath.contains("/youtubei/v1/")) found else page
            Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(200).message("fake")
                .body(text.toResponseBody("application/json".toMediaType())).build()
        }).build()
        val started = System.nanoTime()
        val results = YouTubeMusic(InnerTube(http, { AppSettings(visitorData = "old") })).searchTop("beat it")
        assertEquals("oRdxUFDoQe0", results.top?.id)
        org.junit.Assert.assertTrue((System.nanoTime() - started) / 1_000_000 < 8_000)
    }

    @Test fun theCursorComesBackAtTheEndOfAKeptSearch() {
        val session = PrismSearchSession().apply { query.value = "Earrings" }
        val field = SearchFieldText(session)
        assertEquals(androidx.compose.ui.text.TextRange(8), field.value.selection)
        field.change(androidx.compose.ui.text.input.TextFieldValue("Ear", androidx.compose.ui.text.TextRange(1)))
        assertEquals("Ear", session.query.value)
        assertEquals(androidx.compose.ui.text.TextRange(1), field.value.selection)
        session.query.value = "earrings malcolm todd"
        assertEquals(androidx.compose.ui.text.TextRange(21), field.value.selection)
    }

    @Test fun signedOutAndRefusedSaysSo(): Unit = runBlocking {
        val ytm = ytm { _, _ -> 403 to "{}" }
        try { ytm.finds(); fail("refused") } catch (e: InnerTubeException) { assertEquals(403, e.code) }
    }
}
