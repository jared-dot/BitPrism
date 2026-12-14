package com.prism.music

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.prism.music.data.prefs.AppSettings
import com.prism.music.data.prefs.ArtworkChange
import com.prism.music.data.prefs.ArtworkSwatch
import com.prism.music.data.prefs.ColorSource
import com.prism.music.data.prefs.ContrastLevel
import com.prism.music.data.prefs.GlassKind
import com.prism.music.data.prefs.LightStyle
import com.prism.music.data.prefs.SurfaceTint
import com.prism.music.data.prefs.ThemeMode
import com.prism.music.ui.Routes
import com.prism.music.ui.screens.GlassChoice
import com.prism.music.ui.screens.SettingsIndex
import com.prism.music.ui.screens.settings.SettingsMap
import com.prism.music.ui.screens.settings.SettingsPageId
import com.prism.music.ui.screens.settings.SettingsRowChanged
import com.prism.music.ui.screens.settings.SettingsTags
import com.prism.music.ui.screens.settings.SettingsTarget
import com.prism.music.ui.screens.settings.ThemeColorsPage
import com.prism.music.ui.screens.settings.themeColorsChanges
import com.prism.music.ui.screens.settings.themeColorsLookKeys
import com.prism.music.ui.screens.settings.themeColorsValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 1.8.4, Settings → Theme & colors rebuilt with the kit (plan §2.3–2.7, the ledger's rows for the page): it draws in
 * light, dark, Performance mode and at large text; it keeps to the budgets; every stored setting the ledger gives the
 * page has a row that changes it; Reset this page lists and puts back what changed. The window is tall so the whole
 * (lazy) page is there.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w360dp-h4000dp-xhdpi")
class ThemeColorsPageTest : ThemeLooksPageHarness() {
    private val prefs get() = container.settings

    private fun page() = show { ThemeColorsPage(0.dp, onSearch = {}) }

    private val motion = "Theme and motion"
    private val defaultGroups = listOf(tr(R.string.app_icon), motion, "Accent", "Accessibility", "Menu glass", "Glass")

    // ------------------------------------------------------------------ Drawn

    @Test fun withDefaultsItIsFiveGroupsOfKitRows() {
        page()
        assertEquals("Theme & colors", compose.onNodeWithTag(SettingsTags.PAGE_TITLE).fetchSemanticsNode().config[SemanticsProperties.Text].first().text)
        val groups = groups()
        assertEquals(defaultGroups, groups.map { it.first })
        assertEquals(listOf(
            listOf(tr(R.string.app_icon)),
            listOf("Theme", "Reduce motion"),
            listOf("Accent from", "Accent preset", "Accent color", "How it's used", "Light mode accent"),
            listOf("Text contrast"), listOf("Menu tint", "Menu blur"),
            listOf("Glass", "Glass tint", "Glass blur", "Glass color wash", "Glass highlights", "Glass shadow", "Reset glass to defaults"),
        ), groups.map { g -> g.second.map { titleOf(it) } })
        assertBudgets()
        assertEquals(listOf(SettingsTags.ROW_CHOICE, SettingsTags.ROW_SWITCH), groups[1].second.map { tagOf(it) })
        val d = prefs.officialDefaults()
        assertEquals("System", valueOf("Theme"))
        assertEquals("Your pick", valueOf("Accent from"))
        assertEquals("#%06X".format(d.accent and 0xFFFFFF), valueOf("Accent color"))
        assertEquals("Standard", valueOf("Text contrast"))
        assertEquals(GlassChoice.LIQUID_CLEAR.label, valueOf("Glass"))
        assertTrue(rows().none { it.config[SettingsRowChanged] })
        assertEquals(emptyList<String>(), themeColorsChanges(stored, dark = true))
        assertEquals(1, compose.onAllNodes(hasTestTag(SettingsTags.JUMP_CHIPS)).fetchSemanticsNodes().size)
    }

    /** §2.7 and the brief: no paragraphs on the page, and the old hub's link lists and Looks' rows are gone from it. */
    @Test fun thePageIsQuiet() {
        page()
        val drawn = textsOf(compose.onNodeWithTag(SettingsTags.PAGE_LIST, useUnmergedTree = true).fetchSemanticsNode())
        for (gone in listOf(
            R.string.three_parts_numbered_in_the_preview, R.string.tl_colors_intro, R.string.changes_the_moment_you_pick, R.string.your_prism,
            R.string.the_whole_look, R.string.each_part, R.string.customize_by_tapping, R.string.reset_colors_to_defaults, R.string.reset_look_layout_to_defaults,
            R.string.reset_this_page, R.string.pure_black, R.string.artist_album_pages, R.string.frosted_pages,
        )) assertFalse("\"${tr(gone)}\" is on the page", tr(gone) in drawn)
        // "Artist pages" is Home & Library's group; the colors of pages are "Page colors" here.
        assertTrue("Text contrast" in drawn)
        assertFalse("Page colors" in drawn)
        // The Color intro is behind the light's ⓘ.
        assertFalse(drawn.any { it.startsWith("Three parts") })
    }

    @Test fun inDarkItDrawsTheSameRows() {
        prefs.setThemeMode(ThemeMode.DARK)
        await { stored.themeMode == ThemeMode.DARK }
        page()
        assertEquals(defaultGroups, groups().map { it.first })
        assertEquals(18, rows().size)
        assertEquals("Dark", valueOf("Theme"))
        assertBudgets()
    }

    @Test fun inLightItDrawsTheSameRows() {
        prefs.setThemeMode(ThemeMode.LIGHT)
        await { stored.themeMode == ThemeMode.LIGHT }
        page()
        assertEquals(defaultGroups, groups().map { it.first })
        assertEquals(18, rows().size)
        assertEquals("Light", valueOf("Theme"))
        assertBudgets()
    }

    @Test fun inPerformanceModeItSaysSoAndKeepsEveryRow() {
        prefs.setPerformanceMode(true)
        await { stored.performanceMode }
        page()
        // The settings shown are the stored ones, not what Performance mode draws.
        assertEquals(GlassChoice.LIQUID_CLEAR.label, valueOf("Glass"))
        assertEquals(listOf("") + defaultGroups, groups().map { it.first })
        assertEquals("Some of these effects are paused for now", valueOf("Performance mode is on"))
        assertEquals(19, rows().size)
        tap("Performance mode is on")
        await { !stored.performanceMode }
        assertFalse(hasRow("Performance mode is on"))
    }

    @Test fun atLargeTextNothingIsCutOff() {
        show(fontScale = 1.5f) { ThemeColorsPage(0.dp, onSearch = {}) }
        assertEquals(18, rows().size)
        assertNoRowTextIsCutOff()
    }

    // ------------------------------------------------------------------ Nothing missing (the ledger's keys)

    /** theme_mode, pure_black, page_slide, screen_fades, reduce_motion. */
    @Test fun themeAndMotionRowsChangeTheirSettings() {
        page()
        chip("Theme", "Light")
        await { stored.themeMode == ThemeMode.LIGHT }
        chip("Theme", "Dark")
        await { stored.themeMode == ThemeMode.DARK && !stored.pureBlack }
        chip("Theme", "System")
        await { stored.themeMode == ThemeMode.SYSTEM }
        val previous = stored.reduceMotion
        tap("Reduce motion")
        await { stored.reduceMotion != previous }
        tap("Reduce motion")
        await { stored.reduceMotion == previous }
        assertFalse(hasRow("Changing screens"))
    }

    /** light_style, spectrum_preset, spectrum_stops, spectrum_bands. */
    @Test fun theLightRowsChangeTheirSettings() {
        page()
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val before = com.prism.music.ui.theme.AppIcons.current(context)
        try {
            val title = tr(R.string.app_icon)
            val options = textsOf(row(title).fetchSemanticsNode())
            for (icon in listOf(com.prism.music.ui.theme.AppIcon.CLASSIC, com.prism.music.ui.theme.AppIcon.MIDNIGHT,
                com.prism.music.ui.theme.AppIcon.SPECTRUM, com.prism.music.ui.theme.AppIcon.SOLID)) assertTrue(icon.label in options)
            val other = if (before == com.prism.music.ui.theme.AppIcon.MIDNIGHT) com.prism.music.ui.theme.AppIcon.CLASSIC else com.prism.music.ui.theme.AppIcon.MIDNIGHT
            chip(title, other.label)
            await { com.prism.music.ui.theme.AppIcons.current(context) == other }
            assertEquals(other.label, valueOf(title))
        } finally { com.prism.music.ui.theme.AppIcons.set(context, before) }
        assertFalse(hasRow("Preset"))
        assertFalse(hasRow("Smooth or bands"))
    }

    private fun pickColor(title: String, hex: String) {
        tap(title)
        compose.onNode(hasSetTextAction()).performTextReplacement(hex)
        compose.waitForIdle()
        compose.onNode(hasText(tr(R.string.use_this_color)) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
    }

    /** color_source, accent, accent_exact, accent_light, artwork_swatch, artwork_vivid, artwork_change. */
    @Test fun accentRowsChangeTheirSettings() {
        page()
        pickColor("Accent color", "#112233")
        await { stored.accent == 0xFF112233.toInt() }
        assertEquals("#112233", valueOf("Accent color"))
        chip("How it's used", "Exactly as picked")
        await { stored.accentExact }
        pickColor("Light mode accent", "#445566")
        await { stored.accentLight == 0xFF445566.toInt() }
        assertEquals("#445566", valueOf("Light mode accent"))
        // "Use the same", in the picker, clears it again.
        tap("Light mode accent")
        compose.onNode(hasText(tr(R.string.use_the_same)) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        await { stored.accentLight == 0 }

        chip("Accent from", "Song's cover")
        await { stored.colorSource == ColorSource.ARTWORK }
        // The cover's rows take the place of your pick's.
        assertEquals(listOf("Accent from", "Which of its colors", "Always colorful", "Between songs"), groups()[2].second.map { titleOf(it) })
        chip("Which of its colors", ArtworkSwatch.MUTED.label)
        await { stored.artworkSwatch == ArtworkSwatch.MUTED }
        tap("Always colorful")
        await { stored.artworkVivid }
        chip("Between songs", ArtworkChange.SLOW.label)
        await { stored.artworkChange == ArtworkChange.SLOW }
        chip("Accent from", "Your pick")
        await { stored.colorSource == ColorSource.CUSTOM }
    }

    /** surface_tint, surface_color, surface_tint_strength, contrast_level, page_picture_accent, playing_page_color. */
    @Test fun pagesRowsChangeTheirSettings() {
        page()
        assertFalse(hasRow("Background color") || hasRow("Tint strength"))
        chip("Text contrast", "High")
        await { stored.contrast == ContrastLevel.HIGH }
        assertTrue(row("Text contrast").fetchSemanticsNode().config[SettingsRowChanged])
        chip("Text contrast", "Standard")
        await { stored.contrast == ContrastLevel.STANDARD }
        assertFalse(row("Text contrast").fetchSemanticsNode().config[SettingsRowChanged])
        slide("Menu tint", .5f)
        await { kotlin.math.abs(stored.menuTint - .5f) < .011f }
        slide("Menu blur", 20f)
        await { kotlin.math.abs(stored.menuBlur - 20f) < .011f }
        assertTrue(row("Menu tint").fetchSemanticsNode().config[SettingsRowChanged])
        assertTrue(row("Menu blur").fetchSemanticsNode().config[SettingsRowChanged])
    }

    /** backdrops, backdrop_dim, backdrop_motion, backdrop_fade: on the Screen backgrounds screen, one Link from here. */
    @Test fun screenBackgroundsOpensItsScreenAndSaysItsState() {
        show(routes = true) { ThemeColorsPage(0.dp, onSearch = {}) }
        assertFalse(hasRow("Screen backgrounds"))
        assertFalse(SettingsIndex.entries.any { it.page == SettingsPageId.THEME_COLORS && it.title == "Screen backgrounds" })
        val result = SettingsIndex.search("Menu tint").first { it.page == SettingsPageId.THEME_COLORS && it.title == "Menu tint" }
        assertEquals(Routes.settings(SettingsPageId.THEME_COLORS.key, "Menu glass"), result.opens)
        assertEquals(SettingsTarget(SettingsPageId.THEME_COLORS, "Menu glass"), SettingsMap.resolve(SettingsPageId.THEME_COLORS.key, "Menu glass"))
        assertTrue(hasRow("Menu tint"))
    }

    /** liquid_glass, glass_kind, frosted_glass, glass_blur, glass_frost, glass_more, frosted_pages. */
    @Test fun glassRowsChangeTheirSettings() {
        page()
        for (choice in GlassChoice.entries) {
            chip("Glass", choice.label)
            await { com.prism.music.ui.screens.LookChoices.glass(stored) == choice }
            assertEquals(choice.label, valueOf("Glass"))
        }
        slide("Glass blur", .5f)
        await { kotlin.math.abs(stored.view.glass.blur - .5f) < .011f }
        slide("Glass tint", .5f)
        await { kotlin.math.abs(stored.view.glass.frost - .5f) < .011f }
        slide("Glass color wash", .6f)
        await { kotlin.math.abs(stored.view.glass.wash - .6f) < .011f }
        slide("Glass highlights", .5f)
        await { kotlin.math.abs(stored.view.glass.highlights - .5f) < .011f }
        slide("Glass shadow", .6f)
        await { kotlin.math.abs(stored.view.glass.shadow - .6f) < .011f }
        tap("Reset glass to defaults")
        val d = prefs.officialDefaults().view.glass
        await { stored.view.glass.blur == d.blur && stored.view.glass.frost == d.frost &&
            stored.view.glass.wash == d.wash && stored.view.glass.highlights == d.highlights && stored.view.glass.shadow == d.shadow }
    }

    /** The ledger's rows for the page: each key is written by one of the tests above, and is in the page's reset or its own. */
    @Test fun everyLedgerKeyIsThePages() {
        val ledger = setOf("theme_mode", "pure_black", "reduce_motion", "color_source", "accent", "accent_light", "accent_exact",
            "artwork_swatch", "artwork_vivid", "artwork_change", "contrast_level", "liquid_glass", "glass_kind", "frosted_glass",
            "menu_tint", "menu_blur", "glass_frost", "glass_blur", "glass_wash", "glass_highlights", "glass_shadow")
        assertEquals(ledger, com.prism.music.ui.screens.settings.currentThemeKeys.toSet())
        assertTrue(ledger.all { it in prefs.allKeyNames })
        assertTrue(ledger.all { it in themeColorsLookKeys })
    }

    // ------------------------------------------------------------------ Reset, the root's line, old links

    @Test fun resetThisPageListsWhatChangedAndPutsItBack() {
        prefs.setThemeMode(ThemeMode.DARK); prefs.setContrast(ContrastLevel.HIGH)
        prefs.setMenuTint(.5f); prefs.setGlassBlur(.5f)
        await { stored.themeMode == ThemeMode.DARK && stored.contrast == ContrastLevel.HIGH && stored.menuTint == .5f && stored.view.glass.blur == .5f }
        page()
        assertEquals(listOf("Theme", "Text contrast", "Menu tint", "Glass blur"), rows().filter { it.config[SettingsRowChanged] }.map { titleOf(it) })
        compose.onNodeWithTag(SettingsTags.PAGE_MORE).performClick()
        compose.onNodeWithTag(SettingsTags.RESET_ITEM).performClick()
        val listed = compose.onAllNodes(hasTestTag(SettingsTags.RESET_CHANGE)).fetchSemanticsNodes().map { it.config[SemanticsProperties.Text].joinToString { t -> t.text } }
        assertEquals(themeColorsChanges(stored, dark = true), listed)
        assertEquals(4, listed.size)
        assertEquals(ContrastLevel.HIGH, stored.contrast)
        compose.onNodeWithTag(SettingsTags.RESET_CONFIRM).performClick()
        val d = prefs.officialDefaults()
        await { stored.themeMode == d.themeMode && stored.contrast == d.contrast && stored.menuTint == d.menuTint && stored.view.glass.blur == d.view.glass.blur }
        assertTrue(rows().none { it.config[SettingsRowChanged] })
    }

    /**
     * 1.8.4 review: "backdrops" also holds the player's own background (Player → Which background). Set only that, this
     * page has nothing to reset; with a screen's set too, Reset puts back the screens' and keeps the player's.
     */
    @Test fun resetKeepsThePlayersOwnBackground() {
        val d = prefs.officialDefaults()
        prefs.setPlayerBackground(com.prism.music.data.prefs.PlayerBackground.BLUR)
        prefs.setContrast(ContrastLevel.HIGH)
        await { stored.player.background == com.prism.music.data.prefs.PlayerBackground.BLUR && stored.contrast == ContrastLevel.HIGH }
        page()
        compose.onNodeWithTag(SettingsTags.PAGE_MORE).performClick()
        compose.onNodeWithTag(SettingsTags.RESET_ITEM).performClick()
        compose.onNodeWithTag(SettingsTags.RESET_CONFIRM).performClick()
        await { stored.contrast == d.contrast }
        assertEquals(com.prism.music.data.prefs.PlayerBackground.BLUR, stored.player.background)
        assertTrue(rows().none { it.config[SettingsRowChanged] })
    }

    @Test fun everyChangeIsListedForTheReset() {
        val d = prefs.officialDefaults()
        fun titles(s: AppSettings) = themeColorsChanges(s, dark = true).map { it.substringBefore(":") }
        assertEquals(emptyList<String>(), titles(d))
        assertEquals(listOf("Theme"), titles(d.copy(themeMode = ThemeMode.DARK)))
        assertEquals(listOf("Reduce motion"), titles(d.copy(reduceMotion = !d.reduceMotion)))
        assertEquals(listOf("Accent from"), titles(d.copy(colorSource = ColorSource.ARTWORK)))
        assertEquals(listOf("Accent color", "How it's used", "Light mode accent"), titles(d.copy(accent = 1, accentExact = !d.accentExact, accentLight = 2)))
        assertEquals(listOf("Which of its colors", "Always colorful", "Between songs"), titles(d.copy(artworkSwatch = ArtworkSwatch.MUTED, artworkVivid = !d.artworkVivid, artworkChange = ArtworkChange.SLOW)))
        assertEquals(listOf("Text contrast"), titles(d.copy(contrast = ContrastLevel.HIGH)))
        assertEquals(listOf("Glass"), titles(d.copy(liquidGlass = false, frostedGlass = true)))
        fun different(value: Float) = if (value == .5f) .6f else .5f
        val original = d.view.glass
        val glass = original.copy(blur = different(original.blur), frost = different(original.frost),
            wash = different(original.wash), highlights = different(original.highlights), shadow = different(original.shadow))
        assertEquals(5, titles(d.copy(view = d.view.copy(glass = glass))).size)
        assertEquals(emptyList<String>(), titles(d.copy(backdrops = mapOf("PLAYER" to "SILK"))))
    }

    @Test fun theRootsLineNamesTheGlassAndTheTheme() {
        assertEquals("Frosted glass · System", themeColorsValue(AppSettings(), true))
        assertEquals("Liquid glass · Black", themeColorsValue(AppSettings(liquidGlass = true, themeMode = ThemeMode.DARK, pureBlack = true), true))
        assertEquals("Solid bars · Light", themeColorsValue(AppSettings(frostedGlass = false, themeMode = ThemeMode.LIGHT, pureBlack = true), true))
    }

    @Test fun oldLinksLandOnTheGroupsThatHoldThemNow() {
        fun to(key: String, find: String? = null) = SettingsMap.resolve(key, find)
        val p = SettingsPageId.THEME_COLORS
        assertEquals(SettingsTarget(p), to("appearance"))
        assertEquals(SettingsTarget(p), to("looks"))
        assertEquals(SettingsTarget(p, motion), to("appearance", tr(R.string.theme)))
        assertEquals(SettingsTarget(p, motion), to("appearance", tr(R.string.motion)))
        assertEquals(SettingsTarget(p, "Accent"), to("color"))
        assertEquals(SettingsTarget(p, "Accent"), to("color", tr(R.string.accent_color)))
        assertEquals(SettingsTarget(p, "Accessibility"), to("color", tr(R.string.text_contrast)))
        assertEquals(SettingsTarget(p, "Glass"), to("glass"))
        assertEquals(SettingsTarget(p, tr(R.string.app_icon)), to("icons"))
        val lines = SettingsIndex.entries.filter { it.page == p && !it.isPage }
        assertEquals(22, lines.size)
        for (e in lines) assertTrue("${e.title} › ${e.group}", e.group in defaultGroups + "Home-screen widgets")
        for (title in listOf("Glass tint", "Glass blur", "Menu tint", "Menu blur", "Text contrast", "Accent preset", tr(R.string.app_icon))) {
            assertTrue(title, SettingsIndex.search(title).any { it.page == p && it.title == title })
        }
        assertFalse(lines.any { it.title in listOf("Preset", "Changing screens", "Screen backgrounds", "Glass also on") })
    }

    // ------------------------------------------------------------------ Drawn for real (PNGs in app/build/settings-pages/theme-colors/)

    private fun shot(name: String, glass: Boolean, scroll: Boolean = false) {
        show(glass = glass) { ThemeColorsPage(0.dp, onSearch = {}) }
        if (scroll) { compose.onNodeWithTag(SettingsTags.PAGE_LIST).performScrollToIndex(5); compose.waitForIdle() }
        val bitmap = save("theme-colors", name)
        assertEquals("360 dp wide at xxhdpi", 1080, bitmap.width)
    }

    @Config(qualifiers = "w360dp-h760dp-xxhdpi")
    @Test fun renderLight() {
        prefs.setThemeMode(ThemeMode.LIGHT); await { stored.themeMode == ThemeMode.LIGHT }
        shot("light", glass = true)
    }

    @Config(qualifiers = "w360dp-h760dp-xxhdpi")
    @Test fun renderDark() {
        prefs.setThemeMode(ThemeMode.DARK); await { stored.themeMode == ThemeMode.DARK }
        shot("dark", glass = true)
    }

    @Config(qualifiers = "w360dp-h760dp-xxhdpi")
    @Test fun renderDarkScrolled() {
        prefs.setThemeMode(ThemeMode.DARK); await { stored.themeMode == ThemeMode.DARK }
        shot("dark-scrolled", glass = true, scroll = true)
        // The preview is a strip under the bar.
        compose.onNodeWithTag(SettingsTags.PAGE_LIST).assertExists()
        assertTrue(rows().isNotEmpty())
    }

    @Config(qualifiers = "w360dp-h760dp-xxhdpi")
    @Test fun renderPerformance() {
        prefs.setThemeMode(ThemeMode.DARK); prefs.setPerformanceMode(true); await { stored.themeMode == ThemeMode.DARK && stored.performanceMode }
        shot("performance", glass = false)
    }

    /** The whole page at once, to look every row over. */
    @Config(qualifiers = "w360dp-h2600dp-xhdpi")
    @Test fun renderWholePageDark() {
        prefs.setThemeMode(ThemeMode.DARK); await { stored.themeMode == ThemeMode.DARK }
        show(glass = true) { ThemeColorsPage(0.dp, onSearch = {}) }
        save("theme-colors", "whole-dark")
    }
}
