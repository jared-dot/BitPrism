package com.prism.music.ui.screens

/** A motion hero is exclusive only after its own decoder presents a valid frame. */
internal object ArtistHeroPresentation {
    const val SEAM_FADE_START = .84f
    fun usesMotion(url: String?, firstFrame: Boolean): Boolean = !url.isNullOrBlank() && firstFrame
}
