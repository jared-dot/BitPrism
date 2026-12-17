package com.prism.music

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import com.prism.music.data.prefs.CardSize
import com.prism.music.data.prefs.MiniPlayerStyle
import com.prism.music.data.prefs.MiniProgress
import com.prism.music.data.prefs.NavBarFill
import com.prism.music.data.prefs.NavBarSize
import com.prism.music.data.prefs.NavBarStyle
import com.prism.music.data.prefs.NavLabels
import com.prism.music.data.prefs.NavTab
import com.prism.music.data.prefs.ScrubberColor
import com.prism.music.data.prefs.TabBarPosition
import com.prism.music.data.prefs.TabTint
import com.prism.music.data.prefs.ThemeMode
import com.prism.music.data.prefs.TitleSize
import com.prism.music.data.prefs.UiDensity
import com.prism.music.ui.screens.settings.SettingsPageId
import com.prism.music.ui.screens.settings.SettingsRowChanged
import com.prism.music.ui.screens.settings.SettingsTags
import com.prism.music.ui.screens.settings.index
import com.prism.music.ui.screens.settings.oldGroups
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 1.8.4, Settings → Tabs & mini player rebuilt with the kit (plan §2.3–2.7, the ledger's Tabs & mini player table): four
 * groups of the five rows and the tabs' list, the status bar's two switches as one choice, the mini player's three
 * button switches as show chips, "Mini player progress color", and a control for every stored setting the ledger
 * gives the page. On a window tall enough to hold the whole page (the list is lazy).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w360dp-h4000dp-xhdpi")
class TabsMiniPlayerPageTest : TextTabsPageHarness(SettingsPageId.TABS_MINI_PLAYER) {
    private val bar = "Navigation bar"
    private val tabs = "Tabs"
    private val mini = "Mini player"
    private val pages = "Pages"

    /** The ledger's rows for the page, as the page names them (with a fresh install's settings, on a phone). */
    private val compactTitle = "Compact on scroll"
    private val expected = listOf("Navigation bar › Compact on scroll", "Tabs › Home", "Tabs › Open BitPrism on", "Mini player › Mini player buttons", "Pages › Status bar")

    @Test fun theGroupsAndRowsAreTheLedgersWithinTheBudgets() {
        show()
        assertEquals(expected, rowNames())
        assertBudgets()
        assertEquals(listOf(1, 2, 1, 1), groups().map { it.rows.size })
        assertEquals(0, compose.onAllNodes(hasTestTag(SettingsTags.PREVIEW)).fetchSemanticsNodes().size)
        assertTrue(groups().flatMap { it.rows }.filter { typeOf(it) != listTag }.none { it.config[SettingsRowChanged] })
        assertTrue(SettingsPageId.TABS_MINI_PLAYER.index.none { it.title == tr(R.string.swipe_between_tabs) })
    }

    @Test fun theRowsAreTheirTypesAndSayTheirValues() {
        show()
        assertEquals(SettingsTags.ROW_SWITCH, typeOf(rowNode(bar, compactTitle)))
        assertEquals(listTag, typeOf(rowNode(tabs, "Home")))
        assertEquals(SettingsTags.ROW_CHOICE, typeOf(rowNode(tabs, "Open BitPrism on")))
        assertEquals(SettingsTags.ROW_CHOICE, typeOf(rowNode(mini, "Mini player buttons")))
        assertEquals(SettingsTags.ROW_CHOICE, typeOf(rowNode(pages, "Status bar")))
        assertEquals("Home", valueOf(rowNode(tabs, "Open BitPrism on")))
        assertEquals("Play/pause · Next", valueOf(rowNode(mini, "Mini player buttons")))
    }

    // ------------------------------------------------------------------ Nothing missing (the ledger's keys)

    @Test fun navigationBarRowsChangeWhatIsStored() {
        show()
        val before = stored.navHideOnScroll
        val style = stored.navStyle
        tap(bar, compactTitle)
        await("nav_hide_on_scroll") { stored.navHideOnScroll != before }
        assertTrue(rowNode(bar, compactTitle).config[SettingsRowChanged])
        assertEquals(style, stored.navStyle)
        tap(bar, compactTitle)
        await("nav_hide_on_scroll restored") { stored.navHideOnScroll == before }
    }

    /**
     * tab_bar_position only means something on a tablet or a wide window: the row is there then. Down the side the
     * tabs draw no line, so "Hide the tab's line" goes: still seven.
     */
    @Test fun onATabletTheTabsCanSitDownTheSide() {
        show(wide = true)
        assertEquals(expected, rowNames())
        assertBudgets()
        val position = stored.behavior.tabBarPosition
        val before = stored.navHideOnScroll
        tap(bar, compactTitle)
        await("tablet compact on scroll") { stored.navHideOnScroll != before }
        assertEquals(position, stored.behavior.tabBarPosition)
    }

    /** 1.8.4 review: with only "Tabs on a tablet" changed (not a Look key), Reset lists it and puts it back. */
    @Test fun resetPutsBackTabsOnATablet() {
        show(wide = true)
        val d = container.settings.officialDefaults()
        val position = stored.behavior.tabBarPosition
        tap(bar, compactTitle)
        await("tablet changed") { stored.navHideOnScroll != d.navHideOnScroll }
        compose.onNodeWithTag(SettingsTags.PAGE_MORE).performClick()
        compose.onNodeWithTag(SettingsTags.RESET_ITEM).performClick()
        val listed = compose.onAllNodes(hasTestTag(SettingsTags.RESET_CHANGE)).fetchSemanticsNodes().map { it.config[SemanticsProperties.Text].joinToString { t -> t.text } }
        assertEquals(1, listed.size)
        assertTrue(listed.single().startsWith("Compact on scroll:"))
        compose.onNodeWithTag(SettingsTags.RESET_CONFIRM).performClick()
        await("tablet reset") { stored.navHideOnScroll == d.navHideOnScroll }
        assertEquals(position, stored.behavior.tabBarPosition)
    }

    /** nav_tabs, tab_names, start_tab: the tabs' list works as it did (tick, move, rename), with "Open BitPrism on" under it. */
    @Test fun theTabsListStillTicksMovesAndRenames() {
        show()
        val defaults = listOf(NavTab.HOME, NavTab.EXPLORE, NavTab.PODCASTS, NavTab.LIBRARY, NavTab.SEARCH)
        assertEquals(listOf(NavTab.HOME, NavTab.EXPLORE, NavTab.PODCASTS, NavTab.LIBRARY, NavTab.SEARCH), stored.navTabs)
        container.settings.setNavTabs(defaults)
        await("custom five tabs") { stored.navTabs == defaults }
        assertEquals(defaults, stored.navTabs)
        compose.onNodeWithTag("nav-choice:PODCASTS", useUnmergedTree = true).performClick()
        await("hide podcast") { stored.navTabs == defaults - NavTab.PODCASTS }
        compose.onNodeWithTag("nav-choice:DOWNLOADS", useUnmergedTree = true).performClick()
        await("optional downloads") { stored.navTabs == listOf(NavTab.HOME, NavTab.EXPLORE, NavTab.LIBRARY, NavTab.DOWNLOADS, NavTab.SEARCH) }
        compose.onNodeWithTag("nav-up:DOWNLOADS", useUnmergedTree = true).performClick()
        await("reorder downloads") { stored.navTabs == listOf(NavTab.HOME, NavTab.EXPLORE, NavTab.DOWNLOADS, NavTab.LIBRARY, NavTab.SEARCH) }
        compose.onNode(hasContentDescription(tr(R.string.rename_2, NavTab.LIBRARY.label))).assertExists()
        container.settings.setTabName(NavTab.LIBRARY, "Shelf")
        await("tab_names") { stored.tabNames[NavTab.LIBRARY] == "Shelf" }
        compose.onNode(hasText("Shelf") and androidx.compose.ui.test.hasAnyAncestor(hasTestTag(listTag)), useUnmergedTree = true).assertExists()
        chip(tabs, "Open BitPrism on", "Shelf")
        await("start_tab") { stored.startTab == NavTab.LIBRARY }
        assertEquals("Shelf", valueOf(rowNode(tabs, "Open BitPrism on")))
        assertBudgets()
    }

    @Test fun miniPlayerRowsChangeWhatIsStored() {
        show()
        assertEquals(Triple(false, true, true), Triple(stored.miniPrevButton, stored.view.miniPlayButton, stored.miniSkipButtons))
        chip(mini, "Mini player buttons", "Previous")
        await("mini_prev_button") { stored.miniPrevButton }
        chip(mini, "Mini player buttons", "Play/pause")
        await("mini_play_button") { !stored.view.miniPlayButton }
        chip(mini, "Mini player buttons", "Next")
        await("mini_skip_buttons") { !stored.miniSkipButtons }
        assertEquals("Previous", valueOf(rowNode(mini, "Mini player buttons")))
        assertEquals(expected, rowNames())
    }

    @Test fun pagesRowsChangeWhatIsStored() {
        show()
        chip(pages, "Status bar", "Hidden on the player")
        await("hide_status_bar_player") { !stored.hideStatusBar && stored.hideStatusBarPlayer }
        assertEquals("Hidden on the player", valueOf(rowNode(pages, "Status bar")))
        chip(pages, "Status bar", "Hidden everywhere")
        await("hide_status_bar") { stored.hideStatusBar }
        assertTrue(stored.hideStatusBarPlayer)
        chip(pages, "Status bar", "Shown")
        await("shown") { !stored.hideStatusBar && !stored.hideStatusBarPlayer }
    }

    /** Both switches stored on (possible before 1.8.4): shown as Hidden everywhere, and left as they are. */
    @Test fun bothStatusBarSwitchesStoredOnReadAsHiddenEverywhere() {
        container.settings.setHideStatusBar(true)
        container.settings.setHideStatusBarPlayer(true)
        await("both on") { stored.hideStatusBar && stored.hideStatusBarPlayer }
        show()
        assertEquals("Hidden everywhere", valueOf(rowNode(pages, "Status bar")))
        assertTrue(rowNode(pages, "Status bar").config[SettingsRowChanged])
        // A tap on the choice it already shows writes nothing.
        chip(pages, "Status bar", "Hidden everywhere")
        compose.waitForIdle()
        assertTrue(stored.hideStatusBar && stored.hideStatusBarPlayer)
    }

    @Test fun resetThisPageListsTheChangesAndPutsThemBack() {
        val d = container.settings.officialDefaults()
        container.settings.setNavHideOnScroll(!d.navHideOnScroll)
        container.settings.setMiniPrevButton(!d.miniPrevButton)
        container.settings.setHideStatusBarPlayer(true)
        await("the changes") { stored.navHideOnScroll != d.navHideOnScroll && stored.miniPrevButton != d.miniPrevButton && stored.hideStatusBarPlayer }
        show()
        compose.onNodeWithTag(SettingsTags.PAGE_MORE).performClick()
        compose.onNodeWithTag(SettingsTags.RESET_ITEM).performClick()
        val listed = compose.onAllNodes(hasTestTag(SettingsTags.RESET_CHANGE)).fetchSemanticsNodes().map { it.config[SemanticsProperties.Text].joinToString { t -> t.text } }
        assertEquals(3, listed.size)
        assertTrue(listed.any { it.startsWith("Compact on scroll:") })
        assertTrue(listed.any { it.startsWith("Mini player buttons:") })
        assertTrue(listed.any { it.startsWith("Status bar:") })
        compose.onNodeWithTag(SettingsTags.RESET_CONFIRM).performClick()
        await("the reset") { stored.navHideOnScroll == d.navHideOnScroll && stored.miniPrevButton == d.miniPrevButton && stored.hideStatusBarPlayer == d.hideStatusBarPlayer }
        assertEquals(expected, rowNames())
    }

    // ------------------------------------------------------------------ Search and old links

    @Test fun everyRowIsInThePagesSearchLinesUnderItsGroup() {
        show()
        val index = SettingsPageId.TABS_MINI_PLAYER.index
        val missing = groups().flatMap { g -> g.rows.filter { typeOf(it) != listTag }.map { g.title to titleOf(it) } }
            .filter { (g, t) -> index.none { it.group == g && (it.title == t || it.shown == t) } }
        assertTrue("missing $missing", missing.isEmpty())
        assertTrue(index.any { it.group == tabs && it.title == tabs })
        assertTrue(index.all { it.group in groups().map { g -> g.title } })
        assertEquals("Pages", SettingsPageId.TABS_MINI_PLAYER.oldGroups["Screen"])
        fun found(q: String) = com.prism.music.ui.screens.SettingsIndex.search(q).filter { it.page == SettingsPageId.TABS_MINI_PLAYER }.map { it.shown }
        assertTrue("Status bar" in found("hide the status bar"))
        assertTrue("Mini player buttons: Previous" in found("previous button"))
        assertFalse(index.any { it.title == "Height" || it.title == "Mini player progress color" })
    }

    // ------------------------------------------------------------------ Drawn

    private fun draws(name: String, fontScale: Float = 1f, glass: Boolean = true, set: () -> Unit, ready: () -> Boolean) {
        set()
        await(name, ready)
        show(fontScale, glass)
        assertEquals(expected, rowNames())
        assertBudgets()
        assertEquals("$name: cut-off text", emptyList<String>(),
            // The kit's small bar title (shown once the page is scrolled) has 128 dp between the round buttons at
            // 360 dp, and "Tabs & mini player" ends in "…" there: the scaffold's, reported to the coordinator.
            clippedTexts().filterNot { it.startsWith("Tabs & mini player (") && it.endsWith("ellipsized true)") })
    }

    @Test fun drawsInLight() = draws("light", set = { container.settings.setThemeMode(ThemeMode.LIGHT) }) { stored.themeMode == ThemeMode.LIGHT }
    @Test fun drawsInDark() = draws("dark", set = { container.settings.setThemeMode(ThemeMode.DARK) }) { stored.themeMode == ThemeMode.DARK }
    @Test fun drawsInPerformanceMode() = draws("performance", glass = false, set = { container.settings.setPerformanceMode(true) }) { stored.performanceMode }
    @Test fun drawsAtLargeTextWithNothingCutOff() = draws("large text", fontScale = 1.5f, set = { container.settings.setThemeMode(ThemeMode.DARK) }) { stored.themeMode == ThemeMode.DARK }

    /** PNGs for a look (app/build/settings-pages/tabs_mini_player/), on a 360 dp phone. */
    @Config(qualifiers = "w360dp-h780dp-xxhdpi")
    @Test fun renders() {
        container.settings.setThemeMode(ThemeMode.DARK)
        await("dark") { stored.themeMode == ThemeMode.DARK }
        show(glass = true)
        assertEquals(1080, save("dark").width)
        pageList().performScrollToIndex(4)
        compose.waitForIdle()
        save("dark-scrolled")
        pageList().performScrollToIndex(0)
        container.settings.setThemeMode(ThemeMode.LIGHT)
        await("light") { stored.themeMode == ThemeMode.LIGHT }
        save("light")
        container.settings.setThemeMode(ThemeMode.DARK)
        container.settings.setPerformanceMode(true)
        await("performance") { stored.performanceMode && stored.themeMode == ThemeMode.DARK }
        save("performance")
    }

    @Test fun rendersTheWholePage() {
        container.settings.setThemeMode(ThemeMode.DARK)
        await("dark") { stored.themeMode == ThemeMode.DARK }
        show(glass = true)
        save("dark-whole")
    }
}
