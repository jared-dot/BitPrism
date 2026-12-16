/*
 * Folding arrangement adapted from Auris/Convx FoldGeometry.kt and FoldingTabBar.kt,
 * revision 0b1eaf63211e14d70e6bbcbd7b01e884c19580cf, Convx Project (C) 2026, GPL-3.0.
 * Prism's staged clearance avoids covering controls during folding and predictive search back.
 */
package com.prism.music

/** Dp-space layout for the shared chrome. Material choice is deliberately not an input. */
internal object PrismChromeGeometry {
    const val EXPANDED_ROW = 58f
    const val INLINE_ROW = 48f
    const val PLAYER_HEIGHT = 56f
    const val SPACING = 8f
    data class Bounds(val height: Float, val navWidth: Float, val searchWidth: Float,
                      val miniX: Float, val miniY: Float, val miniWidth: Float, val miniHeight: Float,
                      val rowY: Float, val rowHeight: Float, val searchX: Float,
                      val groupFold: Float, val playerFold: Float, val searchFraction: Float,
                      val detachedAlpha: Float, val navAlpha: Float)
    private fun unit(t: Float) = if (t.isFinite()) t.coerceIn(0f, 1f) else 0f
    private fun smooth(t: Float): Float = unit(t).let { it * it * (3f - 2f * it) }
    private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
    private fun liftPhase(compact: Float, mini: Float) = .5f * unit(compact) * unit(mini)
    fun compactForDisplay(compact: Float, search: Float, mini: Float = 1f): Float {
        val c = unit(compact)
        val lift = liftPhase(c, mini)
        return if (search <= 0f) c else if (lift <= 0f) c * (1f - unit(search)) else c * (1f - smooth(search / lift))
    }
    fun searchForDisplay(compact: Float, search: Float, mini: Float = 1f): Float {
        val lift = liftPhase(compact, mini)
        return smooth((search - lift) / (1f - lift))
    }
    fun horizontalProgress(compact: Float): Float = smooth(compact / .72f)
    fun bounds(width: Float, compact: Float, search: Float, visibleMini: Float,
               keyboard: Float = 0f, tabsCount: Int = 4): Bounds {
        val w = if (width.isFinite()) width.coerceAtLeast(1f) else 1f
        val m = unit(visibleMini)
        val c = compactForDisplay(compact, search, m)
        val s = searchForDisplay(compact, search, m)
        val k = unit(keyboard) * unit(search)
        val across = horizontalProgress(c)
        val down = smooth((c - .72f) / .28f)
        // Keep the selected tab folded while search lifts the player; opening search from
        // either endpoint converges to the same layout, and closing retraces the path.
        val group = maxOf(horizontalProgress(compact), smooth(unit(search)))
        val rowHeight = mix(mix(EXPANDED_ROW, INLINE_ROW, s), INLINE_ROW, across * m)
        val circle = rowHeight.coerceAtMost(w)
        val miniHeight = mix(PLAYER_HEIGHT, INLINE_ROW, across)
        val rowY = (miniHeight + SPACING) * (1f - down) * m
        val navWidth = mix(w, circle, group) * (1f - k)
        val freeWidth = (w - navWidth).coerceAtLeast(0f)
        val requestedSearch = mix(mix(circle, (w - circle - SPACING).coerceAtLeast(circle), s), w, k)
        val searchWidth = requestedSearch.coerceIn(0f, freeWidth)
        val cell = w / tabsCount.coerceAtLeast(1)
        val integratedX = (w - cell / 2f - circle / 2f).coerceIn(0f, w-circle)
        val searchX = mix(integratedX, w - searchWidth, maxOf(group, s, k)).coerceIn(minOf(navWidth, w-searchWidth), w-searchWidth)
        // Do not start a second backdrop pass until the detached capsule has room.
        // Cross-fade only the icon while the surface separates from the shared group.
        val detachedAlpha = smooth((freeWidth - circle) / SPACING).let { if (k >= .999f) 1f else it }
        // Auris detaches Search and folds the selected tab to the leading edge. Slide the
        // player across BEFORE descending, ensuring all three bounds clear at inline landing.
        val inlineWidth = (w - 2f * (circle + SPACING)).coerceAtLeast(1f)
        val miniWidth = mix(w, inlineWidth, across)
        val miniX = minOf((circle + SPACING) * across, w-miniWidth).coerceAtLeast(0f)
        val miniY = (rowY - (miniHeight + SPACING) * (1f - down) + (rowHeight-miniHeight)*.5f*down).coerceAtMost(rowY)
        return Bounds(rowY + rowHeight, navWidth, searchWidth, miniX, miniY, miniWidth, miniHeight,
            rowY, rowHeight, searchX, group, across, s, detachedAlpha, 1f-k)
    }
    fun direction(from: Int, to: Int, popping: Boolean): Int =
        if (from >= 0 && to >= 0 && from != to) if (to > from) 1 else -1 else if (popping) -1 else 1
}
