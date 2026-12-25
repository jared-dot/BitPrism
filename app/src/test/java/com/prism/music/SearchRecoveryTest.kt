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

    @Test fun signedInWhatsTypedGoesAsTheAccountOnly() = runBlocking {
        val ytm = ytm(signedIn = true) { _, account -> if (account) 200 to found else 403 to "{}" }
        suspend fun typed(q: String) = ytm.search(q, SearchFilter.SONGS, typed = true).items.map { it.id }
        assertEquals(listOf("oRdxUFDoQe0"), typed("beat it"))
        assertEquals(listOf(true), asked.map { it.account })
        typed(" Beat it")
        assertEquals("found a moment ago: not asked again", 1, asked.size)
        asked.clear()
        assertEquals("oRdxUFDoQe0", ytm.searchTop("thriller").top?.id)
        assertEquals("two requests for Top results", listOf(true, true), asked.map { it.account })
    }

    @Test fun lookupsStayAnonymousAndPauseOnceRefused() = runBlocking {
        val ytm = ytm(signedIn = true) { _, account -> if (account) 200 to found else 403 to "{}" }
        repeat(4) { try { ytm.finds(); fail("refused") } catch (e: InnerTubeException) { assertEquals(403, e.code) } }
        assertEquals("one, and once more with a new visitor id", listOf(false, false), asked.map { it.account })
        // What the listener searches goes on.
        assertEquals(1, ytm.search("beat it", SearchFilter.SONGS, typed = true).items.size)
    }

    @Test fun aRefusedAccountIsAskedTwiceAtMost() = runBlocking {
        val ytm = ytm(signedIn = true) { _, _ -> 403 to "{}" }
        try { ytm.search("beat it", SearchFilter.SONGS, typed = true); fail("refused") } catch (e: InnerTubeException) {
            assertEquals(tr(R.string.bp_search_refused_account), e.message)
        }
        assertEquals(listOf(true, true), asked.map { it.account })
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
