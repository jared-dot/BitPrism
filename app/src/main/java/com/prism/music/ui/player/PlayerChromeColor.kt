package com.prism.music.ui.player

import kotlin.math.pow

/** Neutral mask parameters. The GPU blends these into the actual destination, never a song-wide swatch.
 * The scalar reference below is used by unit tests to verify the blend math on an opaque sRGB deck. */
internal object PlayerChromeTint {
    const val GLYPH_INK = 170
    const val SLIDER_INK = 176
    const val SOFT_GLYPH_INK = 162
    const val SOFT_SLIDER_INK = 168
    const val FLOOR_ALPHA = 0.26f
    // Keep a portion of the destination when dodge clips a channel.
    const val DODGE_ALPHA = 0.85f
    const val TRACK_ALPHA = 0.60f
    const val ADDITIVE_FALLBACK_ALPHA = 0.82f

    fun ink(slider: Boolean, softened: Boolean): Int = when {
        slider && softened -> SOFT_SLIDER_INK
        slider -> SLIDER_INK
        softened -> SOFT_GLYPH_INK
        else -> GLYPH_INK
    }

    /** Plus underlay, then ColorDodge. Alpha includes edge coverage and the inactive track's opacity.
     * This is a numerical oracle, not the runtime renderer; no CPU bitmap or palette is used at runtime. */
    internal fun compositeChannel(backdrop: Double, ink: Int, coverage: Double, dodge: Boolean = true): Double {
        val d = backdrop.coerceIn(0.0, 1.0)
        val a = coverage.coerceIn(0.0, 1.0)
        val s = ink.coerceIn(0, 254) / 255.0
        if (!dodge) return (d + a * s * ADDITIVE_FALLBACK_ALPHA).coerceAtMost(1.0)
        val floor = (d + a * s * FLOOR_ALPHA).coerceAtMost(1.0)
        val dodgeCoverage = a * DODGE_ALPHA
        return floor * (1.0 - dodgeCoverage) + (floor / (1.0 - s)).coerceAtMost(1.0) * dodgeCoverage
    }

    internal fun composite(backdrop: Int, ink: Int, coverage: Double = 1.0, dodge: Boolean = true): Int {
        fun ch(shift: Int) = (255 * compositeChannel(((backdrop ushr shift) and 255) / 255.0, ink, coverage, dodge) + .5).toInt()
        return (255 shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    private fun linear(x: Double): Double = if (x <= .04045) x / 12.92 else ((x + .055) / 1.055).pow(2.4)
    internal fun luminance(rgb: Int): Double {
        fun ch(shift: Int) = linear(((rgb ushr shift) and 255) / 255.0)
        return .2126 * ch(16) + .7152 * ch(8) + .0722 * ch(0)
    }
}
