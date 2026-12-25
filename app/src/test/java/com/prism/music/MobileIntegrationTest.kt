package com.prism.music

import com.prism.music.data.model.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.prism.music.data.StoryParts
import com.prism.music.data.update.UpdateCoordinator
import com.prism.music.ui.screens.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w600dp-h900dp", application = android.app.Application::class)
class MobileIntegrationTest {
    @Test fun realShelfKeepsAnnualFirstAndCardsEqualWhenScrolled() {
        val made = lazy { AppContainer(org.robolectric.RuntimeEnvironment.getApplication()) }
        val items = listOf(SongItem(Song("s", "Long title ".repeat(10))),
            AlbumItem("album", "Album", "Artist", null), ArtistItem("a", "Singer", "", null),
            PlaylistItem("mix", "Station", "", null, isMix = true), PlaylistItem("p", "List", "", null))
        var opened = 0
        try {
            compose.setContent {
                val nav = com.prism.music.ui.Navigator(androidx.navigation.compose.rememberNavController(), openPlayer = {})
                androidx.compose.runtime.CompositionLocalProvider(
                    com.prism.music.ui.theme.LocalContainer provides made.value,
                    com.prism.music.ui.LocalNavigator provides nav,
                ) {
                    com.prism.music.ui.theme.PrismTheme(com.prism.music.data.prefs.AppSettings(reduceMotion = true), artworkColor = null) {
                        Column(Modifier.width(360.dp)) {
                            TopPicksShelf(com.prism.music.data.foryou.TopPicks.Feed(items, true), "Picks",
                                com.prism.music.data.prefs.SectionStyle.HERO,
                                AnnualPick(2030, "35 hours", null, { opened = 2030 }, {}), {}, {})
                        }
                    }
                }
            }
            val shelf = compose.onNode(hasScrollToIndexAction())
            val first = compose.onNode(hasText(tr(R.string.rewind, 2030)) and hasClickAction())
            first.assertWidthIsEqualTo(216.dp).assertHeightIsEqualTo(288.dp).performClick()
            assertEquals(2030, opened)
            items.forEachIndexed { i, item ->
                shelf.performScrollToIndex(i + 1)
                compose.onNode(hasText(item.title) and hasClickAction())
                    .assertWidthIsEqualTo(216.dp).assertHeightIsEqualTo(288.dp)
            }
        } finally { made.closeAfterTest() }
    }
    @Test fun optOutManualCheckLaterAndPermissionReturn() = kotlinx.coroutines.runBlocking {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val api = com.prism.music.data.update.ReleaseUpdate(app)
        api.prefs.edit().clear().commit()
        val release = com.prism.music.data.update.PublishedApk("vNext", "", "", "BitPrism.apk", "", 32,
            "a".repeat(64), 9L, app.packageName, setOf("b".repeat(64)))
        var calls = 0
        var granted = false
        val installs = java.util.concurrent.atomic.AtomicInteger()
        val manager = UpdateCoordinator(app, api, fetch = { calls++; release },
            canInstall = { granted }, launchInstaller = { installs.incrementAndGet(); granted })
        assertTrue(manager.auto)
        api.prefs.edit().putBoolean("auto", false).commit()
        assertNull(manager.check(false))
        assertEquals(0, calls)
        assertEquals(release, manager.check(true))
        assertTrue(manager.state.value.show)
        api.prefs.edit().putBoolean("auto", true).commit()
        manager.later()
        assertFalse(manager.due(release))
        assertTrue(manager.due(release.copy(versionCode = 10)))
        manager.check(false)
        assertEquals(1, calls)
        manager.state.value = manager.state.value.copy(phase = com.prism.music.data.update.Phase.READY)
        manager.install()
        kotlinx.coroutines.withTimeout(5000) { while (installs.get() != 1) kotlinx.coroutines.delay(10) }
        granted = true
        manager.resume()
        kotlinx.coroutines.withTimeout(5000) { while (installs.get() != 2) kotlinx.coroutines.delay(10) }
        assertFalse(api.prefs.contains("permissionVersion"))
    }
    @get:Rule val compose = createComposeRule()

    @Test fun portraitBoundsStayFixedAcrossRefreshAndContent() {
        val viewport = mutableStateOf(320)
        val titles = listOf("loading", "song", "artist", "album", "station", "annual", "mix")
        compose.setContent {
            val width = pickWidth(viewport.value.dp)
            Box {
                titles.forEachIndexed { i, title ->
                    Box(Modifier.testTag(title).pickFrame(width)) {
                        if (i == 0) Spacer(Modifier.size(1.dp))
                        else if (i == 1) Box(Modifier.fillMaxWidth().aspectRatio(1f))
                        else Text(title.repeat(i * 40))
                    }
                }
            }
        }
        for (size in listOf(320, 400, 560, 320)) {
            compose.runOnIdle { viewport.value = size }
            val width = minOf(280f, size * .60f)
            titles.forEach { compose.onNodeWithTag(it).assertWidthIsEqualTo(width.dp).assertHeightIsEqualTo((width / .75f).dp) }
        }
    }

    @Test fun decemberOnlyWithListeningAndVisibility() {
        fun year(date: String, enabled: Boolean = true, hidden: Int = 0, ms: Long = StoryParts.LIGHT_MS + 1) =
            annualYear(LocalDate.parse(date).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(), enabled, hidden, ms)
        assertNull(year("2030-11-30"))
        assertEquals(2030, year("2030-12-01"))
        assertEquals(2030, year("2030-12-31"))
        assertNull(year("2031-01-01"))
        assertNull(year("2030-12-01", enabled = false))
        assertNull(year("2030-12-01", ms = StoryParts.LIGHT_MS))
        assertNull(year("2030-12-01", hidden = 2030))
        assertEquals(2031, year("2031-12-01", hidden = 2030))
    }

    @Test fun foregroundAndWorkerShareFreshnessAndBackoff() {
        val now = 2 * UpdateCoordinator.DAY
        assertTrue(UpdateCoordinator.stale(now, 0, 0))
        assertFalse(UpdateCoordinator.stale(now, now - 5000, 0))
        assertFalse(UpdateCoordinator.stale(now, 0, now + 1))
        assertTrue(UpdateCoordinator.stale(now, now - UpdateCoordinator.DAY, now))
        // Opening BitPrism asks again after an hour.
        assertTrue(UpdateCoordinator.stale(now, now - UpdateCoordinator.HOUR, 0))
        assertFalse(UpdateCoordinator.stale(now, now - UpdateCoordinator.HOUR + 1, 0))
    }
}
