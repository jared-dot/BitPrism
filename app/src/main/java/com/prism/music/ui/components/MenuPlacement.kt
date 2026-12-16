package com.prism.music.ui.components

/** Positions the shadow-inclusive window while aligning the actual material to its anchor. */
internal object MenuPlacement {
    /** Pivot is the anchor center horizontally, and the edge of the menu nearest the anchor vertically. */
    fun pivot(left: Int, top: Int, right: Int, bottom: Int, popupX: Int, popupY: Int,
              popupWidth: Int, popupHeight: Int, inset: Int): Pair<Float, Float> {
        val w = popupWidth.coerceAtLeast(1)
        val h = popupHeight.coerceAtLeast(1)
        val x = (((left.toLong() + right) * .5f - popupX) / w).coerceIn(0f, 1f)
        val center = (top.toLong() + bottom) * .5f
        val edge = if (popupY + h * .5f >= center) inset else h - inset
        return x to (edge.toFloat() / h).coerceIn(0f, 1f)
    }
    fun position(left: Int, top: Int, right: Int, bottom: Int, windowWidth: Int, windowHeight: Int,
                 popupWidth: Int, popupHeight: Int, inset: Int, rtl: Boolean): Pair<Int, Int> {
        val maxX = (windowWidth - popupWidth).coerceAtLeast(0)
        val maxY = (windowHeight - popupHeight).coerceAtLeast(0)
        val start = left - inset
        val end = right - popupWidth + inset
        val preferred = if (rtl) end else start
        val alternative = if (rtl) start else end
        val x = when { preferred in 0..maxX -> preferred; alternative in 0..maxX -> alternative; else -> preferred.coerceIn(0, maxX) }
        val below = bottom - inset
        val above = top - popupHeight + inset
        val y = when { below in 0..maxY -> below; above in 0..maxY -> above; else -> below.coerceIn(0, maxY) }
        return x to y
    }
}
