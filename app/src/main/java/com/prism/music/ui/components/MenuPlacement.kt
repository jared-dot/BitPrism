package com.prism.music.ui.components

/** Positions the shadow-inclusive window while aligning the actual material to its anchor. */
internal object MenuPlacement {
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
