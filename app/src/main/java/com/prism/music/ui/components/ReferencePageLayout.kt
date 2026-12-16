package com.prism.music.ui.components

/** Measurements shared by the BitPrism browsing pages. Reference: BitChord sharedUi
 * Common.kt, HomeScreen.kt, LibraryScreen.kt and ExploreScreen.kt. Not player chrome. */
internal object ReferencePageLayout {
    const val GUTTER = 16
    const val SHELF_CARD = 150
    const val CARD_GAP = 12
    const val CARD_RADIUS = 12
    const val CREDIT_GAP = 10
    const val SECTION_GAP = 26
    const val GRID_ROW_GAP = 20
    const val PREVIEW_COUNT = 5
    const val EXPLORE_ASPECT = 1.72f
    const val EXPLORE_RADIUS = 18
    const val PUSH_MS = 320

    /** Width is the available content width, after gutters; never use screen width for a pane. */
    fun columns(available: Float, preferred: Int = 0): Int {
        val w = available.takeIf { it.isFinite() }?.coerceAtLeast(1f) ?: 1f
        val fit = ((w + CARD_GAP) / (140 + CARD_GAP)).toInt().coerceIn(1, 5)
        return if (preferred > 0) preferred.coerceIn(1, 5) else if (w >= 240f) fit.coerceAtLeast(2) else 1
    }

    fun cardWidth(available: Float, columns: Int): Float =
        ((available - CARD_GAP * (columns.coerceAtLeast(1) - 1)) / columns.coerceAtLeast(1)).coerceAtLeast(1f)

    // Keep Small/Large/custom shelf sizes, normalize only the standard 152 dp preset.
    fun shelfWidth(configured: Float): Float = if (configured == 152f) SHELF_CARD.toFloat() else configured

    fun previewWidth(viewport: Float): Float = SHELF_CARD.toFloat().coerceAtMost((viewport - GUTTER * 2).coerceAtLeast(1f))

    /** Both slides use these opposite endpoints and exactly the same tween. */
    fun enterX(width: Int, direction: Int): Int = width * if (direction < 0) -1 else 1
    fun exitX(width: Int, direction: Int): Int = -enterX(width, direction)
}
