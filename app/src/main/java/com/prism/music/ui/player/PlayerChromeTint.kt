package com.prism.music.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.isSupported
import androidx.compose.ui.graphics.layer.drawLayer

/** Only the phone player opts in. The layout remains compact even when white mode uses normal ink. */
internal val LocalReferencePlayerLayout = compositionLocalOf { false }
internal val LocalSpatialPlayerChrome = compositionLocalOf { false }
internal val LocalSpatialChromeSoftened = compositionLocalOf { false }

@Composable
internal fun playerChromeInk(slider: Boolean = false): Color? {
    if (!LocalSpatialPlayerChrome.current) return null
    val v = PlayerChromeTint.ink(slider, LocalSpatialChromeSoftened.current) / 255f
    return Color(v, v, v)
}

internal fun neutralChromeFill(ink: Color?) = ink?.let { SolidColor(it) }

/**
 * Spatial chrome, adapted from BitChord's GPL-3.0 PlayerChrome.kt (vibrantChrome/additiveChrome).
 * See docs/migration/REFERENCE-ATTRIBUTION.md. Record ONLY control geometry into cache-owned local
 * graphics layers. The destination is the live player background at the actual screen position,
 * including its existing mesh/blur/gradient/animation. No captured bitmap, palette, independent
 * gradient or duplicated fullscreen backdrop. The two blend passes preserve alpha at mask edges.
 *
 * This modifier must be outside any isolated fade/mask belonging to its control, and inside the
 * same player drawing target as the background. Do not put it on the whole player or on a separate
 * overlay window. The deck uses ModulateAlpha so it does not isolate its destination while fading.
 * Older Android versions without ColorDodge keep a spatial additive blend (not optical parity).
 */
internal fun Modifier.spatialPlayerChrome(enabled: Boolean): Modifier {
    if (!enabled) return this
    return drawWithCache {
        val supportsDodge = BlendMode.ColorDodge.isSupported()
        val ink = obtainGraphicsLayer().apply {
            blendMode = if (supportsDodge) BlendMode.ColorDodge else BlendMode.Plus
            alpha = if (supportsDodge) PlayerChromeTint.DODGE_ALPHA else PlayerChromeTint.ADDITIVE_FALLBACK_ALPHA
        }
        val floor = if (supportsDodge) obtainGraphicsLayer().apply {
            blendMode = BlendMode.Plus
            alpha = PlayerChromeTint.FLOOR_ALPHA
        } else null
        onDrawWithContent {
            // Keep the original geometry, transforms, alpha, glyph edges and draw order. Only these
            // small layers are recorded; the background is already in the destination framebuffer.
            floor?.record { this@onDrawWithContent.drawContent() }
            ink.record { this@onDrawWithContent.drawContent() }
            floor?.let { drawLayer(it) }
            drawLayer(ink)
        }
    }
}

@Composable
internal fun Modifier.playerChrome(): Modifier = spatialPlayerChrome(LocalSpatialPlayerChrome.current)
