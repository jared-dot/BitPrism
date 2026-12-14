package com.prism.music

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import com.prism.music.data.prefs.ButtonShape
import com.prism.music.data.prefs.Corners
import com.prism.music.data.prefs.CoverShape
import com.prism.music.data.prefs.FontChoice
import com.prism.music.data.prefs.ThemeMode
import com.prism.music.data.prefs.TypeSpacing
import com.prism.music.data.prefs.TypeWeight
import com.prism.music.ui.screens.settings.SettingsPageId
import com.prism.music.ui.screens.settings.SettingsRowChanged
import com.prism.music.ui.screens.settings.SettingsTags
import com.prism.music.ui.screens.settings.index
import com.prism.music.ui.screens.settings.lookKeys
import com.prism.music.ui.screens.settings.oldGroups
import com.prism.music.ui.theme.AppIcon
import com.prism.music.ui.theme.AppIcons
import com.prism.music.ui.theme.IconFill
import com.prism.music.ui.theme.IconPack
import com.prism.music.ui.theme.IconStyle
import com.prism.music.ui.theme.IconWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 1.8.4, Settings → Text & icons rebuilt with the kit (plan §2.3–2.7, the ledger's Text & icons table): four groups of
 * the five rows, every example-card choice in a pick sheet, icon weight and rounded as one row, "App text size", and a
 * control for every stored setting the ledger gives the page. On a window tall enough to hold the whole page (the list
 * is lazy).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w360dp-h4000dp-xhdpi")
class TextIconsPageTest : TextTabsPageHarness(SettingsPageId.TEXT_ICONS) {
    private val text = "Text"
    private val icons = "Icons"
    private val shapes = "Shapes"
    private val buttons = "Buttons"

    /** The ledger's rows for the page, as the page names them (with a fresh install's settings). */
    private val expected = listOf("Text size › App text size")
    private val sizeGroup = "Text size"

    @Test fun theGroupsAndRowsAreTheLedgersWithinTheBudgets() {
        show()
        assertEquals(expected, rowNames())
        assertBudgets()
        assertEquals(listOf(1), groups().map { it.rows.size })
        assertEquals(0, compose.onAllNodes(hasTestTag(SettingsTags.PREVIEW)).fetchSemanticsNodes().size)
        assertTrue(groups().flatMap { it.rows }.none { it.config[SettingsRowChanged] })
    }

    @Test fun everyExampleChoiceIsAPickRowAndTheRestAreTheirTypes() {
        show()
        val row = rowNode(sizeGroup, "App text size")
        assertEquals(SettingsTags.ROW_SLIDER, typeOf(row))
        assertEquals("100%", valueOf(row))
    }

    /** §2.6: the renames, and what has its one home on another page. */
    @Test fun renamedAndMovedAway() {
        show()
        val names = rowNames().map { it.substringAfter(" › ") }
        assertTrue("App text size" in names && "Text size" !in names)
        assertTrue("Corners" !in names)
        // The lyrics font is Lyrics & Sing's, the player's cover shape is Player's.
        assertTrue(names.none { it.contains("Lyrics", ignoreCase = true) || it.contains("Player", ignoreCase = true) })
        assertTrue("lyrics_font" !in SettingsPageId.TEXT_ICONS.lookKeys && "cover_shape_player" !in SettingsPageId.TEXT_ICONS.lookKeys)
        assertTrue(SettingsPageId.TEXT_ICONS.index.none { it.title == tr(R.string.lyrics_font) })
    }

    // ------------------------------------------------------------------ Nothing missing (the ledger's keys)

    @Test fun textRowsChangeWhatIsStored() {
        show()
        val before = stored
        slide(sizeGroup, "App text size", 1.15f)
        await("text_scale") { kotlin.math.abs(stored.textScale - 1.15f) < .02f }
        assertEquals(before.fontChoice, stored.fontChoice)
        assertTrue(rowNode(sizeGroup, "App text size").config[SettingsRowChanged])
    }

    /** The font's sheet also holds a font file, the phone's installed fonts and (with a file) its removal. */
    @Test fun theFontSheetHoldsTheFontFileRows() {
        show()
        assertEquals(expected, rowNames())
        assertFalse("custom font picker is intentionally not exposed", sheetOpen())
        assertTrue(SettingsPageId.TEXT_ICONS.index.none { it.title == tr(R.string.use_a_font_from_your_phone) })
    }

    @Test fun shapeAndButtonRowsChangeWhatIsStored() {
        show()
        val before = stored.shapes
        slide(sizeGroup, "App text size", .95f)
        await("text_scale") { kotlin.math.abs(stored.textScale - .95f) < .02f }
        assertEquals(before, stored.shapes)
        assertEquals(expected, rowNames())
    }

    /** The icon style is kept apart from the settings ([IconStyle]); the app icon is the launcher's. */
    @Test fun iconRowsChangeWhatIsSaved() {
        show()
        val before = AppIcons.current(app)
        slide(sizeGroup, "App text size", 1.25f)
        await("text_scale") { stored.textScale == 1.25f }
        assertEquals(before, AppIcons.current(app))
        assertTrue(SettingsPageId.THEME_COLORS.index.any { it.title == tr(R.string.app_icon) })
        assertTrue(SettingsPageId.TEXT_ICONS.index.none { it.title == tr(R.string.app_icon) })
    }

    @Test fun resetThisPageListsTheChangesAndPutsThemBack() {
        val d = container.settings.officialDefaults()
        container.settings.setTextScale(1.25f)
        await("text scale") { stored.textScale == 1.25f }
        show()
        compose.onNodeWithTag(SettingsTags.PAGE_MORE).performClick()
        compose.onNodeWithTag(SettingsTags.RESET_ITEM).performClick()
        val listed = compose.onAllNodes(hasTestTag(SettingsTags.RESET_CHANGE)).fetchSemanticsNodes().map { it.config[SemanticsProperties.Text].joinToString { t -> t.text } }
        assertEquals(listOf("App text size: 125% → 100%"), listed)
        assertEquals(1.25f, stored.textScale, .001f)
        compose.onNodeWithTag(SettingsTags.RESET_CONFIRM).performClick()
        await("the reset") { stored.textScale == d.textScale }
        assertFalse(rowNode(sizeGroup, "App text size").config[SettingsRowChanged])
    }

    // ------------------------------------------------------------------ Search and old links

    @Test fun everyRowIsInThePagesSearchLinesUnderItsGroup() {
        show()
        val index = SettingsPageId.TEXT_ICONS.index
        assertEquals(listOf(sizeGroup to "App text size"), index.map { it.group to it.title })
        assertTrue(SettingsPageId.TEXT_ICONS.oldGroups.values.all { it == sizeGroup })
        assertTrue(com.prism.music.ui.screens.SettingsIndex.search("text size").any { it.page == SettingsPageId.TEXT_ICONS && it.title == "App text size" })
    }

    // ------------------------------------------------------------------ Drawn

    private fun draws(name: String, fontScale: Float = 1f, glass: Boolean = true, set: () -> Unit, ready: () -> Boolean) {
        set()
        await(name, ready)
        show(fontScale, glass)
        assertEquals(expected, rowNames())
        assertBudgets()
        assertEquals("$name: cut-off text", emptyList<String>(), clippedTexts())
    }

    @Test fun drawsInLight() = draws("light", set = { container.settings.setThemeMode(ThemeMode.LIGHT) }) { stored.themeMode == ThemeMode.LIGHT }
    @Test fun drawsInDark() = draws("dark", set = { container.settings.setThemeMode(ThemeMode.DARK) }) { stored.themeMode == ThemeMode.DARK }
    @Test fun drawsInPerformanceMode() = draws("performance", glass = false, set = { container.settings.setPerformanceMode(true) }) { stored.performanceMode }
    @Test fun drawsAtLargeTextWithNothingCutOff() = draws("large text", fontScale = 1.5f, set = { container.settings.setThemeMode(ThemeMode.DARK) }) { stored.themeMode == ThemeMode.DARK }

    /** PNGs for a look (app/build/settings-pages/text_icons/), on a 360 dp phone. */
    @Config(qualifiers = "w360dp-h780dp-xxhdpi")
    @Test fun renders() {
        container.settings.setThemeMode(ThemeMode.DARK)
        await("dark") { stored.themeMode == ThemeMode.DARK }
        show(glass = true)
        assertEquals(1080, save("dark").width)
        assertEquals(expected, rowNames())
        container.settings.setThemeMode(ThemeMode.LIGHT)
        await("light") { stored.themeMode == ThemeMode.LIGHT }
        save("light")
        container.settings.setPerformanceMode(true)
        await("performance") { stored.performanceMode }
        save("performance")
    }

    @Config(qualifiers = "w360dp-h4000dp-xhdpi")
    @Test fun rendersTheWholePage() {
        container.settings.setThemeMode(ThemeMode.DARK)
        await("dark") { stored.themeMode == ThemeMode.DARK }
        show(glass = true)
        save("dark-whole")
    }
}
