package com.prism.music.ui.screens.settings

import com.prism.music.data.prefs.PrismGlassDefaults as GlassDefaults
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.prism.music.R
import com.prism.music.data.prefs.AppSettings
import com.prism.music.data.prefs.asItComes
import com.prism.music.data.prefs.ArtworkChange
import com.prism.music.data.prefs.ArtworkSwatch
import com.prism.music.data.prefs.ColorSource
import com.prism.music.data.prefs.ContrastLevel
import com.prism.music.data.prefs.GlassKind
import com.prism.music.data.prefs.GlassLook
import com.prism.music.data.prefs.LightStyle
import com.prism.music.data.prefs.SurfaceTint
import com.prism.music.data.prefs.ThemeMode
import com.prism.music.tr
import com.prism.music.trp
import com.prism.music.ui.LocalNavigator
import com.prism.music.ui.Routes
import com.prism.music.ui.components.ColorPickerSheet
import com.prism.music.ui.components.PrismSheet
import com.prism.music.ui.screens.ColorSample
import com.prism.music.ui.screens.ColorStage
import com.prism.music.ui.screens.GlassChoice
import com.prism.music.ui.screens.GlassSample
import com.prism.music.ui.screens.LightStrip
import com.prism.music.ui.screens.LookChoices
import com.prism.music.ui.screens.Needs
import com.prism.music.ui.screens.PERFORMANCE_PAUSES
import com.prism.music.ui.screens.PageGround
import com.prism.music.ui.screens.ScreenChange
import com.prism.music.ui.screens.SettingEntry
import com.prism.music.ui.screens.SettingNeeds
import com.prism.music.ui.screens.ShowOption
import com.prism.music.ui.screens.StopEditor
import com.prism.music.ui.screens.WidgetConfigActivity
import com.prism.music.ui.screens.accentNote
import com.prism.music.ui.screens.rememberColors
import com.prism.music.ui.screens.whiteName
import com.prism.music.ui.screens.worded
import com.prism.music.ui.theme.Backdrop
import com.prism.music.ui.theme.BackdropScreen
import com.prism.music.ui.theme.ColorMath
import com.prism.music.ui.theme.LocalAppSettings
import com.prism.music.ui.theme.LocalContainer
import com.prism.music.ui.theme.LocalIsDark
import com.prism.music.ui.theme.PrismIcons
import com.prism.music.ui.theme.SpectrumPresets
import com.prism.music.ui.theme.ThemeColors
import com.prism.music.ui.theme.glassSnap
import com.prism.music.ui.theme.isNeutralSeed
import com.prism.music.ui.theme.PLAYER_BACKDROP
import com.prism.music.ui.theme.screensOnly
import com.prism.music.widget.WidgetOptionsStore
import com.prism.music.widget.WidgetStyle
import kotlin.math.roundToInt

private val page = SettingsPageId.THEME_COLORS

// ---------------------------------------------------------------------------- The page's merges (plan §2.5)

/** **Theme**: the three theme chips and the Pure black switch as one choice. Black is Dark on true black. */
enum class ThemeChoice(val label: String) {
    SYSTEM(tr(R.string.system)), LIGHT(tr(R.string.light)), DARK(tr(R.string.dark)), BLACK(tr(R.string.black)),
}

/** The stored theme ([mode], [pureBlack]) as the one control shows it. Pure black only shows as Black with Dark. */
fun themeToMerged(mode: ThemeMode, pureBlack: Boolean): ThemeChoice = when (mode) {
    ThemeMode.SYSTEM -> ThemeChoice.SYSTEM
    ThemeMode.LIGHT -> ThemeChoice.LIGHT
    ThemeMode.DARK -> if (pureBlack) ThemeChoice.BLACK else ThemeChoice.DARK
}

/**
 * What picking [choice] stores, from what was stored ([was]: mode, pure black). Dark and Black say which black they
 * are; System and Light leave pure black as it was (it only shows on dark pages), so "System, black at night" and a
 * stored "Light + pure black" both stay as they are.
 */
fun themeToStored(choice: ThemeChoice, was: Pair<ThemeMode, Boolean>): Pair<ThemeMode, Boolean> = when (choice) {
    ThemeChoice.SYSTEM -> ThemeMode.SYSTEM to was.second
    ThemeChoice.LIGHT -> ThemeMode.LIGHT to was.second
    ThemeChoice.DARK -> ThemeMode.DARK to false
    ThemeChoice.BLACK -> ThemeMode.DARK to true
}

/** **Glass also on**: "Glass on more of the screen" and "Frosted pages" as chips of one row. */
enum class GlassAlso(val label: String) {
    MORE(tr(R.string.tl_more_of_the_screen)), PAGES(tr(R.string.tl_artist_and_album_pages)),
}

fun glassAlsoToMerged(more: Boolean, frostedPages: Boolean): Set<GlassAlso> =
    setOfNotNull(GlassAlso.MORE.takeIf { more }, GlassAlso.PAGES.takeIf { frostedPages })

/** glass_more, frosted_pages. */
fun glassAlsoToStored(on: Set<GlassAlso>): Pair<Boolean, Boolean> = (GlassAlso.MORE in on) to (GlassAlso.PAGES in on)

// ---------------------------------------------------------------------------- Words

/** The light preset that is the White light ([LightStyle.WHITE]) rather than a split-light preset. */
internal const val THEME_WHITE_LIGHT = "WHITE"
private const val OWN_LIGHT = "CUSTOM"

private fun sourceLabel(v: ColorSource) = when (v) {
    ColorSource.ARTWORK -> tr(R.string.song_s_cover); ColorSource.DYNAMIC -> tr(R.string.wallpaper); ColorSource.CUSTOM -> tr(R.string.your_pick)
}

private fun tintLabel(v: SurfaceTint) = when (v) {
    SurfaceTint.AUTO -> tr(R.string.automatic_2); SurfaceTint.NEUTRAL -> tr(R.string.plain)
    SurfaceTint.ACCENT -> tr(R.string.accent_tint); SurfaceTint.CUSTOM -> tr(R.string.your_color)
}

private fun exactLabel(exact: Boolean) = if (exact) tr(R.string.exactly_as_picked) else tr(R.string.softened)
private fun bandsLabel(bands: Boolean) = if (bands) tr(R.string.bands) else tr(R.string.smooth)
private fun pageColorsLabel(picture: Boolean) = if (picture) tr(R.string.picture_s_color) else tr(R.string.your_accent)
private fun onOff(on: Boolean) = if (on) tr(R.string.tl_on) else tr(R.string.off)
/** Blur and Frost run 30-200% / 0-200% around 100%, which is how the glass is designed: that point says so in words. */
private fun designedOr(percent: String) = if (percent == "100%") tr(R.string.as_designed) else percent
private fun glassPercent(v: Float) = "${(v * 100).roundToInt()}%"
private fun glassSliderText(v: Float) = percent(v)

private fun strengthText(v: Float) =
    worded(when { v < 0.6f -> tr(R.string.faint); v < 1.4f -> tr(R.string.gentle); v < 2.2f -> tr(R.string.strong); else -> tr(R.string.very_strong) }, v)

/** The light's name as its row says it (White shows as Black on light pages). */
private fun lightLabel(key: String, dark: Boolean) = if (key == THEME_WHITE_LIGHT) whiteName(dark) else SpectrumPresets.label(key)

private fun lightKey(s: AppSettings) = if (s.lightStyle == LightStyle.WHITE) THEME_WHITE_LIGHT else s.spectrumPreset

private fun lightAccentText(s: AppSettings) = if (s.accentLight == 0) tr(R.string.same_as_your_accent) else ColorMath.toHex(s.accentLight)

/** Screen backgrounds' state: the designs picked and on how many screens, with what that screen's own settings are set to. */
private fun backgroundsText(s: AppSettings): String {
    val screens = s.backdrops.screensOnly
    return if (screens.isEmpty()) tr(R.string.designs_or_your_own_photo)
    // (The plural's own leading space is lost when the strings are compiled: the old row read "Auroraon 2 screens".)
    else screens.values.map { Backdrop.parse(it).first.label }.distinct().joinToString(" · ") + " " + trp(R.plurals.on_n_screens, screens.size).trim()
}

/** What a group's ⓘ says: what the part is, then everything its choice changes ([also]: more for the choice made). */
private fun changesInfo(what: String, changes: String, vararg also: String?): String =
    (listOf(tr(R.string.changes, what, changes)) + also.filterNotNull()).joinToString("\n\n")

private fun glassAlsoText(s: AppSettings) =
    glassAlsoToMerged(s.view.glass.more, s.frostedPages).joinToString(" · ") { it.label }.ifBlank { tr(R.string.tl_none) }

/**
 * "Reset this page": one line per row that differs from how Prism comes ("Theme: Black → System"), as the confirm
 * lists them. [dark]: Prism is in dark mode now (the White light is named Black on light pages).
 */
fun themeColorsChanges(s: AppSettings, dark: Boolean): List<String> {
    val d = s.asItComes()
    val out = ArrayList<String>()
    fun line(changed: Boolean, title: Int, now: String, default: String) { if (changed) out += resetLine(tr(title), now, default) }
    fun slider(name: String, now: Float, default: Float, words: (Float) -> String = ::glassSliderText) {
        if (now != default) out += resetLine(com.prism.music.data.looks.LookLabels.title(name), words(now), words(default))
    }
    line(s.themeMode != d.themeMode || s.pureBlack != d.pureBlack, R.string.theme, themeToMerged(s.themeMode, s.pureBlack).label, themeToMerged(d.themeMode, d.pureBlack).label)
    line(s.reduceMotion != d.reduceMotion, R.string.reduce_motion, onOff(s.reduceMotion), onOff(d.reduceMotion))
    line(s.colorSource != d.colorSource, R.string.accent_from, sourceLabel(s.colorSource), sourceLabel(d.colorSource))
    line(s.accent != d.accent, R.string.accent_color, ColorMath.toHex(s.accent), ColorMath.toHex(d.accent))
    line(s.accentExact != d.accentExact, R.string.how_it_s_used, exactLabel(s.accentExact), exactLabel(d.accentExact))
    line(s.accentLight != d.accentLight, R.string.light_mode_accent, lightAccentText(s), lightAccentText(d))
    line(s.artworkSwatch != d.artworkSwatch, R.string.which_of_its_colors, s.artworkSwatch.label, d.artworkSwatch.label)
    line(s.artworkVivid != d.artworkVivid, R.string.always_colorful, onOff(s.artworkVivid), onOff(d.artworkVivid))
    line(s.artworkChange != d.artworkChange, R.string.between_songs, s.artworkChange.label, d.artworkChange.label)
    line(s.contrast != d.contrast, R.string.text_contrast, s.contrast.label, d.contrast.label)
    line(LookChoices.glass(s) != LookChoices.glass(d), R.string.glass, LookChoices.glass(s).label, LookChoices.glass(d).label)
    slider("menu_tint", s.menuTint, d.menuTint)
    slider("menu_blur", s.menuBlur, d.menuBlur) { tr(R.string.dp, it.roundToInt()) }
    slider("glass_frost", s.view.glass.frost, d.view.glass.frost)
    slider("glass_blur", s.view.glass.blur, d.view.glass.blur)
    slider("glass_wash", s.view.glass.wash, d.view.glass.wash)
    slider("glass_highlights", s.view.glass.highlights, d.view.glass.highlights)
    slider("glass_shadow", s.view.glass.shadow, d.view.glass.shadow)
    return out
}

internal val currentThemeKeys = listOf(
    "theme_mode", "pure_black", "reduce_motion", "color_source", "accent", "accent_light", "accent_exact",
    "artwork_swatch", "artwork_vivid", "artwork_change", "contrast_level", "liquid_glass", "glass_kind", "frosted_glass",
    "menu_tint", "menu_blur", "glass_frost", "glass_blur", "glass_wash", "glass_highlights", "glass_shadow",
)

// ---------------------------------------------------------------------------- The page

/** Which color the picker is open for. */
private sealed interface ThemePicking {
    data object Accent : ThemePicking
    data object LightAccent : ThemePicking
    data object Surface : ThemePicking
    /** One color of your own light ([index] past the end adds one). */
    data class Stop(val index: Int) : ThemePicking
}

/**
 * Settings → Theme & colors (1.8.4's map, plan §2.3), rebuilt with the kit. This file is the only place for the page:
 * its composable, its lines in Settings' search ([themeColorsIndex]), its "Reset this page" keys
 * ([themeColorsLookKeys]), its line on the root ([themeColorsValue]) and the old group names it answers to
 * ([themeColorsOldGroups]).
 *
 * Six groups at most: Theme and motion · The light · Accent · Pages · Glass · Home-screen widgets (the last only while
 * a Prism widget is on the home screen). The pinned preview is the Color page's sample: your Prism in dark and in
 * light, its three parts numbered. Choices that need an example open in a pick sheet (the light, smooth or bands,
 * glass); choices that are a color are chips, and the preview shows them. Reads and writes what the old Customize
 * Prism (theme, Motion), Color and Glass & backgrounds pages did.
 */
@Composable
fun ThemeColorsPage(bottomPadding: Dp, find: String? = null, showBack: Boolean = true, onSearch: (() -> Unit)? = null) {
    val s = LocalAppSettings.current
    val prefs = LocalContainer.current.settings
    val nav = LocalNavigator.current
    val dark = LocalIsDark.current
    val d = s.asItComes()
    val white = s.lightStyle == LightStyle.WHITE
    val widgets = placedWidgets()
    var picking by remember { mutableStateOf<ThemePicking?>(null) }

    SettingsPageScaffold(
        page.title, bottomPadding, showBack = showBack, onSearch = onSearch, find = find,
        reset = PageReset(themeColorsChanges(s, dark)) {
            // One serialized preference edit; clearing the keys restores the Prism Glass defaults.
            prefs.resetLookKeys(currentThemeKeys)
        },
    ) {
        if (s.performanceMode) item("performance") { PerformanceNote() }

        group(tr(R.string.app_icon)) {
            val context = androidx.compose.ui.platform.LocalContext.current
            var icon by remember { mutableStateOf(com.prism.music.ui.theme.AppIcons.current(context)) }
            val choices = listOf(com.prism.music.ui.theme.AppIcon.CLASSIC, com.prism.music.ui.theme.AppIcon.MIDNIGHT,
                com.prism.music.ui.theme.AppIcon.SPECTRUM) + if (Build.VERSION.SDK_INT >= 33) listOf(com.prism.music.ui.theme.AppIcon.SOLID) else emptyList()
            ChoiceRow(tr(R.string.app_icon), choices, icon, { it.label }, info = tr(R.string.pg_theme_1)) {
                com.prism.music.ui.theme.AppIcons.set(context, it); icon = it
            }
        }

        group(tr(R.string.tl_theme_and_motion)) {
            val theme = themeToMerged(s.themeMode, s.pureBlack)
            ChoiceRow(
                tr(R.string.theme), ThemeChoice.entries.filter { it != ThemeChoice.BLACK }, if (theme == ThemeChoice.BLACK) ThemeChoice.DARK else theme, { it.label }, info = tr(R.string.tl_theme_info),
                changed = s.themeMode != d.themeMode || s.pureBlack != d.pureBlack,
            ) { picked ->
                val (mode, black) = themeToStored(picked, s.themeMode to s.pureBlack)
                prefs.setThemeMode(mode)
                prefs.setPureBlack(black)
            }
            SwitchRow(
                tr(R.string.reduce_motion), s.reduceMotion, value = tr(R.string.calmer_quicker_animations),
                info = tr(R.string.no_drifting_backgrounds_no_artwork_bounce), changed = s.reduceMotion != d.reduceMotion,
            ) { prefs.setReduceMotion(it) }
        }

        group(
            tr(R.string.accent),
            info = changesInfo(
                tr(R.string.the_accent_a_second_color_for), tr(R.string.artist_names_and_links_on_album_all),
                if (s.colorSource == ColorSource.DYNAMIC) tr(R.string.wallpaper_taken_from_your_phone_s_all) else null,
                // Picture's color takes over the accent on exactly the pages it shows most on.
                if (s.pageColors) tr(R.string.tl_pages_use_picture) else null,
            ),
        ) {
            val sources = ColorSource.entries.filter { it != ColorSource.DYNAMIC || Build.VERSION.SDK_INT >= 31 || it == s.colorSource }
            ChoiceRow(tr(R.string.accent_from), sources, s.colorSource, ::sourceLabel, changed = s.colorSource != d.colorSource) { prefs.setColorSource(it) }
            when (s.colorSource) {
                ColorSource.CUSTOM -> {
                    val presets = listOf(
                        Triple(tr(R.string.pg_theme_2), 0xFFFA435C.toInt(), 0xFFD92345.toInt()), Triple(tr(R.string.pg_theme_3), 0xFFFF649A.toInt(), 0xFFCF3278.toInt()),
                        Triple(tr(R.string.pg_theme_4), 0xFFFF963B.toInt(), 0xFFB85A13.toInt()), Triple(tr(R.string.pg_theme_5), 0xFFFFD65A.toInt(), 0xFF8E6900.toInt()),
                        Triple(tr(R.string.pg_theme_6), 0xFF62D783.toInt(), 0xFF19773C.toInt()), Triple(tr(R.string.pg_theme_7), 0xFF64DFC5.toInt(), 0xFF087A65.toInt()),
                        Triple(tr(R.string.pg_theme_8), 0xFF48D0D2.toInt(), 0xFF08757D.toInt()), Triple(tr(R.string.pg_theme_9), 0xFF65D7FF.toInt(), 0xFF096C96.toInt()),
                        Triple(tr(R.string.pg_theme_10), 0xFF70A8FF.toInt(), 0xFF245EBD.toInt()), Triple(tr(R.string.pg_theme_11), 0xFF9898FF.toInt(), 0xFF4D42B5.toInt()),
                        Triple(tr(R.string.pg_theme_12), 0xFFC297FF.toInt(), 0xFF773BC1.toInt()), Triple(tr(R.string.pg_theme_13), 0xFFBFC3CC.toInt(), 0xFF555A63.toInt()),
                    )
                    val current = presets.firstOrNull { it.second == s.accent && it.third == s.accentLight } ?: Triple(tr(R.string.pg_theme_14), s.accent, s.accentLight)
                    PickListRow(tr(R.string.pg_accent_preset), presets, current, { it.first }) { prefs.setAccentPreset(it.second, it.third) }
                    PickRow(
                        tr(R.string.accent_color), ColorMath.toHex(s.accent), changed = s.accent != d.accent, showValue = false,
                        thumbnail = { Box(Modifier.fillMaxSize().background(Color(s.accent))) },
                    ) { picking = ThemePicking.Accent }
                    if (!isNeutralSeed(s.accent)) ChoiceRow(
                        tr(R.string.how_it_s_used), listOf(false, true), s.accentExact, ::exactLabel,
                        info = tr(R.string.prism_can_soften_it_to_suit), changed = s.accentExact != d.accentExact,
                    ) { prefs.setAccentExact(it) }
                    // 0 = the same as the accent; the picker starts from the accent, and "Use the same" in it clears it.
                    PickRow(
                        tr(R.string.light_mode_accent), lightAccentText(s), info = tr(R.string.light_pages_get_an_accent_of),
                        changed = s.accentLight != d.accentLight,
                        thumbnail = { Box(Modifier.fillMaxSize().background(Color(if (s.accentLight == 0) s.accent else s.accentLight))) },
                    ) { picking = ThemePicking.LightAccent }
                }
                ColorSource.ARTWORK -> {
                    ChoiceRow(
                        tr(R.string.which_of_its_colors), ArtworkSwatch.entries, s.artworkSwatch, { it.label },
                        info = tr(R.string.which_of_the_cover_s_colors), changed = s.artworkSwatch != d.artworkSwatch,
                    ) { prefs.setArtworkSwatch(it) }
                    SwitchRow(
                        tr(R.string.always_colorful), s.artworkVivid, value = tr(R.string.grey_or_black_and_white_covers),
                        changed = s.artworkVivid != d.artworkVivid,
                    ) { prefs.setArtworkVivid(it) }
                    ChoiceRow(
                        tr(R.string.between_songs), ArtworkChange.entries, s.artworkChange, { it.label },
                        info = s.artworkChange.label + ": " + when (s.artworkChange) {
                            ArtworkChange.INSTANT -> tr(R.string.the_new_color_appears_the_moment)
                            ArtworkChange.FADE -> tr(R.string.the_color_fades_to_the_new)
                            ArtworkChange.SLOW -> tr(R.string.a_slow_gentle_fade_of_a)
                            ArtworkChange.ALBUM -> tr(R.string.songs_from_the_same_album_keep)
                        },
                        changed = s.artworkChange != d.artworkChange,
                    ) { prefs.setArtworkChange(it) }
                }
                ColorSource.DYNAMIC -> {}
            }
        }

        group(tr(R.string.pg_theme_15)) {
            ChoiceRow(tr(R.string.text_contrast), ContrastLevel.entries, s.contrast, { it.label }, changed = s.contrast != d.contrast) { prefs.setContrast(it) }
        }

        group(tr(R.string.pg_theme_16)) {
            SliderRow(tr(R.string.pg_theme_17), s.menuTint, .1f..1f, ::glassSliderText, changed = s.menuTint != d.menuTint) { prefs.setMenuTint(it) }
            SliderRow(tr(R.string.pg_theme_18), s.menuBlur, 0f..30f, { tr(R.string.dp, it.roundToInt()) }, changed = s.menuBlur != d.menuBlur) { prefs.setMenuBlur(it) }
        }
        group(tr(R.string.glass)) {
            ChoiceRow(tr(R.string.glass), GlassChoice.entries, com.prism.music.ui.screens.LookChoices.glass(s), { it.label },
                changed = com.prism.music.ui.screens.LookChoices.glass(s) != com.prism.music.ui.screens.LookChoices.glass(d)) {
                com.prism.music.ui.screens.LookChoices.setGlass(prefs, it)
            }
            SliderRow(tr(R.string.pg_theme_19), s.view.glass.frost, GlassLook.FROST_RANGE, ::glassSliderText,
                changed = s.view.glass.frost != d.view.glass.frost,
                defaultValue = GlassDefaults.TINT,
                info = tr(R.string.pg_theme_20)) { prefs.setGlassFrost(glassSnap(it)) }
            SliderRow(tr(R.string.pg_theme_21), s.view.glass.blur, GlassLook.BLUR_RANGE, ::glassSliderText,
                changed = s.view.glass.blur != d.view.glass.blur,
                defaultValue = GlassDefaults.BLUR,
                info = tr(R.string.pg_theme_22)) { prefs.setGlassBlur(it) }
            SliderRow(tr(R.string.pg_theme_23), s.view.glass.wash, 0f..1f, ::glassSliderText,
                changed = s.view.glass.wash != d.view.glass.wash,
                defaultValue = GlassDefaults.WASH,
                info = tr(R.string.pg_theme_24)) { prefs.setGlassWash(it) }
            SliderRow(tr(R.string.pg_theme_25), s.view.glass.highlights, 0f..1f, ::glassSliderText,
                changed = s.view.glass.highlights != d.view.glass.highlights,
                defaultValue = GlassDefaults.HIGHLIGHTS,
                info = tr(R.string.pg_theme_26)) { prefs.setGlassHighlights(it) }
            SliderRow(tr(R.string.pg_theme_27), s.view.glass.shadow, 0f..1f, ::glassSliderText,
                changed = s.view.glass.shadow != d.view.glass.shadow,
                defaultValue = GlassDefaults.SHADOW,
                info = tr(R.string.pg_theme_28)) { prefs.setGlassShadow(it) }
            LinkRow(tr(R.string.pg_theme_29), action = true) { prefs.resetGlassDefaults() }
        }

        // Only while a Prism widget is on the home screen: each opens its own settings (the same screen as holding it).
        if (widgets.isNotEmpty()) group(tr(R.string.home_screen_widgets), info = tr(R.string.each_widget_can_have_its_own)) {
            val context = LocalContext.current
            widgets.forEach { w ->
                LinkRow(w.label, value = if (w.own) tr(R.string.your_own_settings) else tr(R.string.as_designed), changed = w.own) {
                    context.startActivity(
                        Intent(context, WidgetConfigActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, w.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            }
        }
    }

    picking?.let { p ->
        val (title, initial) = when (p) {
            ThemePicking.Accent -> tr(R.string.accent_color) to s.accent
            ThemePicking.LightAccent -> tr(R.string.light_mode_accent) to (s.accentLight.takeIf { it != 0 } ?: s.accent)
            ThemePicking.Surface -> tr(R.string.background_color) to s.surfaceColor
            is ThemePicking.Stop -> tr(R.string.light_color, p.index + 1) to (s.spectrumStops.getOrNull(p.index) ?: s.spectrumStops.lastOrNull() ?: s.accent)
        }
        fun withColor(c: Int): AppSettings = when (p) {
            ThemePicking.Accent -> s.copy(colorSource = ColorSource.CUSTOM, accent = c)
            ThemePicking.LightAccent -> s.copy(accentLight = c)
            ThemePicking.Surface -> s.copy(surfaceTint = SurfaceTint.CUSTOM, surfaceColor = c)
            is ThemePicking.Stop -> s.copy(
                spectrumPreset = OWN_LIGHT,
                spectrumStops = if (p.index >= s.spectrumStops.size) s.spectrumStops + c else s.spectrumStops.mapIndexed { i, old -> if (i == p.index) c else old },
            )
        }
        val reset: Pair<String, () -> Unit>? = when {
            p is ThemePicking.Stop && p.index < s.spectrumStops.size && s.spectrumStops.size > 2 ->
                tr(R.string.remove_this_color) to { prefs.setSpectrumStops(s.spectrumStops.filterIndexed { i, _ -> i != p.index }) }
            p == ThemePicking.LightAccent && s.accentLight != 0 -> tr(R.string.use_the_same) to { prefs.setAccentLight(0) }
            else -> null
        }
        ColorPickerSheet(
            title, initial,
            onDismiss = { picking = null },
            note = when (p) {
                ThemePicking.Accent, ThemePicking.LightAccent -> { c -> accentNote(c, s.accentExact) }
                else -> null
            },
            reset = reset,
            // While you pick: Prism with that color, dark and light (light only for light mode's own accent).
            preview = { c ->
                val next = withColor(c)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (p != ThemePicking.LightAccent) ColorSample(rememberColors(next, true), Modifier.weight(1f), height = 128.dp)
                    ColorSample(rememberColors(next, false), Modifier.weight(1f), height = 128.dp)
                }
            },
        ) { c ->
            when (p) {
                ThemePicking.Accent -> prefs.setAccent(c)
                ThemePicking.LightAccent -> prefs.setAccentLight(c)
                ThemePicking.Surface -> prefs.setSurfaceColor(c)
                is ThemePicking.Stop -> prefs.setSpectrumStops(withColor(c).spectrumStops)
            }
        }
    }
}

/**
 * The pinned preview: your Prism as it is now, in dark and in light side by side, the three parts numbered (① the
 * light, ② the accent, ③ the background); as a strip, one row of it in the mode Prism is in.
 */
@Composable
private fun ThemePreview(strip: Boolean) {
    val s = LocalAppSettings.current
    if (strip) {
        val song by LocalContainer.current.player.currentSong.collectAsState()
        Box(Modifier.fillMaxSize().padding(3.dp), contentAlignment = Alignment.Center) { ColorStage(rememberColors(s, LocalIsDark.current), song, compact = true) }
    } else Row(Modifier.fillMaxSize().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ColorSample(rememberColors(s, true), Modifier.weight(1f), marks = true)
        ColorSample(rememberColors(s, false), Modifier.weight(1f), marks = true)
    }
}

/**
 * A light in the pick sheet: a large ring and strip of it on the page's real background, so lights that look alike
 * as small swatches (Sunset, Ember, Gold; Ocean, Ice, Aurora) can be told apart. [empty]: your own, with no colors yet.
 */
@Composable
private fun LightSwatch(c: ThemeColors, empty: Boolean) {
    val shape = RoundedCornerShape(12.dp)
    Box(Modifier.fillMaxWidth().height(76.dp).clip(shape).border(1.dp, c.line, shape)) {
        PageGround(c, Modifier.matchParentSize())
        Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            val outline = Brush.linearGradient(listOf(c.ink3, c.ink3))
            Box(Modifier.size(40.dp).clip(CircleShape).border(4.dp, if (empty) outline else Brush.sweepGradient(c.ring), CircleShape), contentAlignment = Alignment.Center) {
                if (empty) Icon(PrismIcons.Add, null, Modifier.size(18.dp), tint = c.scheme.onBackground)
            }
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f).height(14.dp).clip(CircleShape).background(if (empty) outline else Brush.horizontalGradient(*c.run.toTypedArray())))
        }
    }
}

/**
 * At the top of a page of the look while Performance mode is pausing some of its effects (as the old pages said it):
 * a card with its switch, which turns Performance mode off. The kit has no such part yet.
 */
@Composable
internal fun PerformanceNote() {
    val prefs = LocalContainer.current.settings
    SettingsGroup(null) {
        SwitchRow(
            tr(R.string.performance_mode_is_on), true, value = tr(R.string.some_of_these_effects_are_paused),
            info = tr(R.string.paused_you_can_still_change_them, PERFORMANCE_PAUSES.lowercase()),
        ) { prefs.setPerformanceMode(it) }
    }
}

/** A Prism widget on the home screen: its name there, and whether it has settings of its own. */
private class PlacedWidget(val id: Int, val label: String, val own: Boolean)

/** The Prism widgets on the home screen now, looked at again whenever the page comes back (one added or removed meanwhile). */
@Composable
private fun placedWidgets(): List<PlacedWidget> {
    val context = LocalContext.current
    val manager = remember { AppWidgetManager.getInstance(context) }
    var tick by remember { mutableStateOf(0) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) { lifecycle.currentStateFlow.collect { if (it == androidx.lifecycle.Lifecycle.State.RESUMED) tick++ } }
    return remember(tick) {
        WidgetStyle.entries.flatMap { style ->
            runCatching { manager.getAppWidgetIds(android.content.ComponentName(context, style.provider)).toList() }.getOrDefault(emptyList()).map { id ->
                val label = runCatching { manager.getAppWidgetInfo(id).loadLabel(context.packageManager) }.getOrNull() ?: style.name
                PlacedWidget(id, label, own = !WidgetOptionsStore.get(context, id).isDefault)
            }
        }
    }
}

// ---------------------------------------------------------------------------- The page's parts for the map

/** The root's line for Theme & colors: the glass and the theme ("Frosted Glass · Black"). */
fun themeColorsValue(s: AppSettings, dark: Boolean): String = listOf(
    when { s.liquidGlass -> tr(R.string.liquid_glass); s.frostedGlass -> tr(R.string.frosted_glass); else -> tr(R.string.solid_bars) },
    themeToMerged(s.themeMode, s.pureBlack).label,
).joinToString(" · ")

/**
 * The look settings "Reset this page" puts back: every look setting the page's rows write, with the backgrounds the
 * Screen backgrounds row leads to. (How screens change isn't a look setting: the page's reset puts it back itself.)
 */
val themeColorsLookKeys: List<String> = listOf(
    "menu_tint", "menu_blur", "glass_wash", "glass_highlights", "glass_shadow",
    "theme_mode", "pure_black", "reduce_motion",
    "light_style", "spectrum_preset", "spectrum_stops", "spectrum_bands",
    "color_source", "accent", "accent_exact", "accent_light", "artwork_swatch", "artwork_vivid", "artwork_change",
    "surface_tint", "surface_color", "surface_tint_strength", "contrast_level", "page_picture_accent", "playing_page_color",
    "backdrops", "backdrop_dim", "backdrop_motion", "backdrop_fade",
    "liquid_glass", "glass_kind", "frosted_glass", "glass_blur", "glass_frost", "glass_more", "frosted_pages",
)

/** Old group titles → this page's groups (their titles are their keys). */
val themeColorsOldGroups: Map<String, String> by lazy {
    val motion = tr(R.string.tl_theme_and_motion)
    val pages = tr(R.string.pages)
    mapOf(
        tr(R.string.theme) to motion, tr(R.string.motion) to motion,
        tr(R.string.spectrum) to tr(R.string.accent),
        tr(R.string.accent_color) to tr(R.string.accent),
        tr(R.string.text_contrast) to tr(R.string.pg_theme_15),
        tr(R.string.the_light) to tr(R.string.accent), tr(R.string.pages) to tr(R.string.accent),
        tr(R.string.page_background) to tr(R.string.accent), tr(R.string.artist_album_pages) to tr(R.string.accent),
        tr(R.string.backgrounds) to tr(R.string.glass),
    )
}

/** The page's lines in Settings' search, each in the group it is drawn in. */
val themeColorsIndex: List<SettingEntry> by lazy {
    val motion = tr(R.string.tl_theme_and_motion)
    val accent = tr(R.string.accent)
    val glass = tr(R.string.glass)
    val custom = Needs(tr(R.string.pick_your_pick_for_the_accent)) { it.colorSource == ColorSource.CUSTOM }
    val cover = Needs(tr(R.string.pick_song_s_cover_for_the)) { it.colorSource == ColorSource.ARTWORK }
    listOf(
        SettingEntry(page, tr(R.string.app_icon), tr(R.string.app_icon), tr(R.string.icon_pack_app_icon_corners)),
        SettingEntry(page, motion, tr(R.string.theme), tr(R.string.dark_light_system_mode_night)),
        SettingEntry(page, motion, tr(R.string.reduce_motion), tr(R.string.animations_accessibility) + " " + tr(R.string.motion)),
        SettingEntry(page, accent, tr(R.string.accent_from), tr(R.string.song_cover_wallpaper_your_pick_now)),
        SettingEntry(page, accent, tr(R.string.pg_accent_preset), needs = custom),
        SettingEntry(page, accent, tr(R.string.accent_color), tr(R.string.color_accent_picker_wheel_hex_code), needs = custom),
        SettingEntry(page, accent, tr(R.string.how_it_s_used), tr(R.string.accent_color_exact_softened_as_picked), needs = Needs(tr(R.string.pick_your_pick_for_the_accent)) { it.colorSource == ColorSource.CUSTOM && !isNeutralSeed(it.accent) }),
        SettingEntry(page, accent, tr(R.string.light_mode_accent), tr(R.string.accent_color_light_theme), needs = custom),
        SettingEntry(page, accent, tr(R.string.which_of_its_colors), tr(R.string.song_cover_vibrant_muted_dominant_swatch), needs = cover),
        SettingEntry(page, accent, tr(R.string.always_colorful), needs = cover),
        SettingEntry(page, accent, tr(R.string.between_songs), needs = cover),
        SettingEntry(page, tr(R.string.pg_theme_15), tr(R.string.text_contrast), tr(R.string.high_contrast_accessibility_readability_legible)),
        SettingEntry(page, tr(R.string.pg_theme_16), tr(R.string.pg_theme_17)), SettingEntry(page, tr(R.string.pg_theme_16), tr(R.string.pg_theme_18)),
        SettingEntry(page, glass, tr(R.string.glass), tr(R.string.liquid_glass) + " " + tr(R.string.frosted_glass)),
        SettingEntry(page, glass, tr(R.string.pg_theme_19), tr(R.string.glass_frost)),
        SettingEntry(page, glass, tr(R.string.pg_theme_21), tr(R.string.glass_blur)),
        SettingEntry(page, glass, tr(R.string.pg_theme_23)), SettingEntry(page, glass, tr(R.string.pg_theme_25)), SettingEntry(page, glass, tr(R.string.pg_theme_27)),
        SettingEntry(page, glass, tr(R.string.pg_theme_29)),
        SettingEntry(page, tr(R.string.home_screen_widgets), tr(R.string.home_screen_widgets), tr(R.string.widget_background_transparent_see_through_color)),
    )
}
