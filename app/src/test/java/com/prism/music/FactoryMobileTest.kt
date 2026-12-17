package com.prism.music

import android.app.Application
import android.content.Intent
import android.content.res.Configuration
import com.prism.music.data.prefs.*
import com.prism.music.data.foryou.pickOwner
import com.prism.music.ui.theme.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class FactoryMobileTest {
    private val app get() = RuntimeEnvironment.getApplication()

    @Test fun accountKeysAreStableAndContainNoCredentials() {
        val guest = AppSettings()
        val account = guest.copy(dataSyncId = "first", cookie = "SAPISID=fixture")
        assertNotEquals(guest.pickOwner(), account.pickOwner())
        assertNotEquals(account.copy(dataSyncId = "second").pickOwner(), account.pickOwner())
        assertEquals(account.copy(cookie = "SAPISID=rotated").pickOwner(), account.pickOwner())
        assertTrue(account.pickOwner().matches(Regex("[0-9a-f]{64}")))
    }

    @Test fun freshAndMissingPreferences() {
        for (s in listOf(SettingsRepository.defaultModel(), SettingsRepository.defaultModel(true))) {
            assertEquals("RECENT,MOODS,ARTISTS,EXPLORE", s.searchSections.joinToString(",") { it.name })
            assertEquals(listOf(NavTab.HOME, NavTab.EXPLORE, NavTab.PODCASTS, NavTab.LIBRARY, NavTab.SEARCH), s.navTabs)
            assertEquals(HomeHeader.TITLE_ONLY, s.home.header)
            assertFalse(s.smartDownloads || s.autoplay || s.mix.automix || s.immersivePlayer || s.performanceMode || s.reduceMotion)
            assertTrue(s.mix.on && s.mix.auto && s.showTrackLength && s.autoGrid && s.behavior.smoothScrolling)
            assertEquals("STEADY", s.djFlow.name)
            assertTrue(s.behavior.canvas.run { enabled && covers && useVideos })
            assertTrue(s.carLyrics && !s.carLyricsOnPhone && s.lyrics.onPlayer)
            assertEquals("TEXT", s.carLyricsStyle.name)
            assertEquals("ONE_LINE", s.behavior.carLyricsLines.name)
            assertEquals(9.873806f, s.menuBlur, 0f)
            assertEquals(.4011777f, s.menuTint, 0f)
            assertEquals(.7032799f, s.scrubberThickness, 0f)
            assertEquals("COVER", s.scrubberColor.name)
            assertEquals(HomeSections.initial.map(HomeSections::inYourLanguage), s.home.layout)
            assertEquals(20, s.home.layout.size)
            assertTrue(s.library.tiles.isEmpty())
            assertEquals(mapOf("ARTISTS" to LibraryView.GRID, "PLAYLISTS" to LibraryView.GRID), s.library.views)
            assertEquals(listOf("local:top_picks", "yt:moods", "local:recent", "local:quick_picks",
                HomeSections.yearKey(java.time.Year.now().value), "yt:shelf:the holiday season",
                "yt:shelf:happy hour vibes", "yt:shelf:throwbacks", "yt:shelf:new & trending songs"),
                s.home.layout.filter { it.visible }.map { it.key })
        }
        assertEquals("rule:year:2031", HomeSections.factory(2031)[8].key)
        assertEquals("rule:year:2032", HomeSections.factory(2032)[8].key)
        assertEquals(IconWeight.REGULAR to true, IconStyle.saved(app))
        assertTrue(IconStyle.savedLikeStar(app))
        assertEquals(IconPack.PRISM, IconStyle.savedPack(app))
        assertEquals(IconFill.OUTLINE, IconStyle.savedFill(app))
    }

    @Test fun explicitBackupSurvivesUntilReset() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val repo = SettingsRepository(app, scope)
        try {
            repo.editNow { it.clear() }
            repo.fromBackup(mapOf("menu_blur" to "f:4.5", "car_lyrics_on_phone" to "b:false",
                "nav_tabs" to "s:HOME,LIBRARY,SEARCH", "home_layout" to """s:[{"key":"rule:year:2017","title":"Custom"}]"""), true, false, native = true)
            val saved = repo.storedOf(repo.prefsLatest())
            assertEquals(4.5f, saved.menuBlur, 0f)
            assertFalse(saved.carLyricsOnPhone)
            assertEquals(listOf(NavTab.HOME, NavTab.LIBRARY, NavTab.SEARCH), saved.navTabs)
            assertTrue(saved.home.layout.any { it.key == "rule:year:2017" })
            assertEquals(saved.home.layout, repo.homeForYear(saved.home.layout, 2031))
            repo.resetOfficialDefaults()
            repo.editNow { } // Wait for the serialized reset write.
            val reset = repo.storedOf(repo.prefsLatest())
            assertEquals(9.873806f, reset.menuBlur, 0f)
            assertFalse(reset.carLyricsOnPhone)
            assertEquals(listOf(NavTab.HOME, NavTab.EXPLORE, NavTab.PODCASTS, NavTab.LIBRARY, NavTab.SEARCH), reset.navTabs)
            assertEquals(repo.officialDefaults().home.layout, reset.home.layout)
            assertEquals("rule:year:2031", repo.homeForYear(reset.home.layout, 2031)[8].key)
        } finally { scope.cancel() }
    }

    @Test fun launcherUsesSystemResourcesAndOneAlias() {
        assertEquals(AppIcon.SOLID, AppIcons.current(app))
        for (icon in listOf(AppIcon.SOLID, AppIcon.CLASSIC, AppIcon.MIDNIGHT, AppIcon.SOLID)) {
            AppIcons.set(app, icon)
            assertEquals(icon, AppIcons.current(app))
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(app.packageName)
            assertEquals(listOf("com.prism.music" + icon.alias), app.packageManager.queryIntentActivities(intent, 0).map { it.activityInfo.name })
        }
        for (night in listOf(false, true)) {
            val config = Configuration(app.resources.configuration)
            config.uiMode = if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            val resources = app.createConfigurationContext(config).resources
            fun layer(id: Int, tag: String): Int = resources.getXml(id).use { xml ->
                while (xml.next() != 1) if (xml.eventType == 2 && xml.name == tag)
                    return@use xml.getAttributeResourceValue("http://schemas.android.com/apk/res/android", "drawable", 0)
                error(tag)
            }
            val adaptive = R.mipmap.ic_launcher_solid
            assertEquals(if (night) AppIcon.MIDNIGHT.foreground else AppIcon.CLASSIC.foreground, layer(adaptive,"foreground"))
            assertEquals(if (night) AppIcon.MIDNIGHT.background else AppIcon.CLASSIC.background, layer(adaptive,"background"))
            assertEquals(R.drawable.prism_glass_monochrome, layer(adaptive,"monochrome"))
            assertEquals(AppIcon.CLASSIC.foreground, layer(R.mipmap.ic_launcher,"foreground"))
            assertEquals(AppIcon.MIDNIGHT.foreground, layer(R.mipmap.ic_launcher_midnight,"foreground"))
        }
    }
}
