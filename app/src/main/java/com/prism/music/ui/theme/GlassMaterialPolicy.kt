package com.prism.music.ui.theme

import com.prism.music.data.prefs.PrismGlassDefaults

/** Schmitt trigger for a neutral optical material. Inputs are linear relative luminance. */
internal object GlassMaterialPolicy {
    fun unit(value: Float, fallback: Float): Float = if (value.isFinite()) value.coerceIn(0f, 1f) else fallback
    const val SHADOW_RADIUS_DP = 10f
    const val SHADOW_OFFSET_DP = 2f
    fun shadowAlpha(slider: Float, darkTone: Float): Float = unit(slider, PrismGlassDefaults.SHADOW) * (.30f - .15f * unit(darkTone, 0f))
    fun washAlpha(wash: Float, lens: Boolean): Float = if (lens) .12f + unit(wash, PrismGlassDefaults.WASH) * .48f else unit(wash, PrismGlassDefaults.WASH) * .66f
    fun specular(base: Float, highlights: Float): Float = (base * unit(highlights, PrismGlassDefaults.HIGHLIGHTS) * 2.2f).coerceIn(0f, 1f)
    data class Edges(val specular: Float, val rim: Float, val sides: Float, val shadow: Float,
                     val ambient: Float, val outline: Float, val outlineEnds: Float)
    private val clearDark = Edges(.52f, .55f, .10f, .18f, .22f, .26f, 0f)
    private val clearLight = Edges(.55f, 1f, .05f, .10f, .30f, .32f, 0f)
    private val regularDark = Edges(.48f, .45f, .10f, .22f, .12f, .28f, .10f)
    private val regularLight = Edges(.48f, .70f, .05f, .14f, .15f, .32f, .42f)
    fun edges(dark: Boolean, clear: Boolean): Edges = when {
        clear && dark -> clearDark
        clear -> clearLight
        dark -> regularDark
        else -> regularLight
    }
    fun calibratedHighlight(seed: Float, slider: Float): Float = (seed * unit(slider, PrismGlassDefaults.HIGHLIGHTS) / .65f).coerceIn(0f, 1f)
    fun blurRadius(maxDp: Float, scale: Float): Float = maxDp.coerceAtLeast(0f) * (if (scale.isFinite()) scale.coerceIn(0f, 1f) else PrismGlassDefaults.BLUR)
    /** Haze 2.x quality fraction, not a literal input-pixel scale. */
    fun samplingQuality(blurDp: Float): Float {
        if (!blurDp.isFinite()) return .5f
        return .5f * (1f - ((blurDp - 2f) / 10f).coerceIn(0f, 1f))
    }
    /** Haze 2.2 maps q to sqrt(.25 + .75*q), not a literal input scale.
     * Its circular-corner approximation starts below q=.5; keep clear and travelling lenses above that floor. */
    fun opticalQuality(blurDp: Float, edgeDetail: Boolean): Float {
        if (!blurDp.isFinite()) return .5f
        if (!edgeDetail) return samplingQuality(blurDp)
        return (.5f + .5f * (1f - (blurDp / 8f).coerceIn(0f, 1f)))
    }
    /** Subtle lift from actual sampled pixels (whitePoint in Haze's optical shader), not an opaque white plate. */
    fun luminanceLift(base: Float, darkTone: Float, frost: Float): Float =
        (base * unit(frost, 1f) + .18f * unit(darkTone, 0f)).coerceIn(-.95f, .95f)
    /** Auris defaults: 3 dp chrome diffusion, restrained dark lift and 1.7/1.5 saturation.
     * Keep Prism's saved 0..1 blur control: .20 (the default) maps to 3 dp.
     * Haze's chroma and white-point channels are not the same as Auris's saturation matrix. */
    fun chromeBlurDp(blur: Float, clear: Boolean): Float = blurRadius(if (clear) 8f else 15f, blur)
    fun chromeWash(wash: Float, tone: Float): Float {
        val dark = unit(tone, 0f)
        return ((.40f + (.15f - .40f) * dark) * (2f * unit(wash, PrismGlassDefaults.WASH))).coerceIn(0f, .80f)
    }
    fun chromeWhitePoint(tone: Float, frost: Float): Float {
        val dark = unit(tone, 0f)
        val amount = if (frost.isFinite()) frost.coerceIn(0f, 2f) else PrismGlassDefaults.TINT
        return (.08f + .16f * dark) * amount
    }
    fun chromeChroma(tone: Float, wash: Float): Float =
        1f + (.50f + .20f * unit(tone, 0f)) * (1f - .35f * unit(wash, PrismGlassDefaults.WASH))
    /** Match the authored Haze Edge profile, which is independent of the lighting height fraction. */
    fun lensEdgeDp(activity: Float, presence: Float, clear: Boolean): Float {
        val base = if (clear) 28f else 20f
        val moving = 20f + 8.8f * unit(activity, 0f)
        return base + (moving - base) * unit(presence, 0f)
    }
    /** Persisted menu sliders may contain invalid floating-point values after an import. */
    fun menuBlur(value: Float): Float = if (value.isFinite()) value.coerceIn(0f, 30f) else 15f
    fun samplesVisibleSource(sdk: Int, liquid: Boolean, frosted: Boolean, paused: Boolean, hidden: Boolean): Boolean =
        sdk >= 31 && (liquid || frosted) && !paused && !hidden
    /** Bound the amount of temporary deformation; the resting geometry never changes. */
    fun lensMaterial(lift: Float): Float {
        val t = unit(lift, 0f)
        return t * t * (3f - 2f * t)
    }
    fun remaining(start: Float, fraction: Float): Float = start * (1f - if (fraction.isFinite()) fraction.coerceIn(0f, 1f) else 0f)
    fun dark(luminance: Float, previous: Boolean?): Boolean = when (previous) {
        true -> luminance < .42f
        false -> luminance < .27f
        null -> luminance < .35f
    }
    /** Visible fraction of a sheet; rounded to avoid redundant native blur radius changes. */
    fun sheetExposure(windowHeight: Float, top: Float, sheetHeight: Float): Float {
        if (!windowHeight.isFinite() || !top.isFinite() || !sheetHeight.isFinite() || sheetHeight <= 0f) return 0f
        return ((windowHeight - top) / sheetHeight).coerceIn(0f, 1f)
    }
}
