package com.prism.music.ui.player

/** Normalized contour commands shared by every animated play/pause transport. */
internal object PlayPauseGeometry {
    inline fun emit(fraction: Float, move: (Float, Float) -> Unit, line: (Float, Float) -> Unit, close: () -> Unit) {
        val t = fraction.coerceIn(0f, 1f)
        // The previous two independently antialiased polygons touched here, leaving an internal seam.
        // One closed contour has no interior edge to rasterize. Preserve the original outer silhouette.
        if (t == 0f) {
            move(.28f, .12f); line(.53f, .27f); line(.86f, .50f); line(.53f, .73f); line(.28f, .88f); close()
            return
        }
        move(.28f - .01f*t, .12f + .02f*t)
        line(.53f - .09f*t, .27f - .13f*t)
        line(.53f - .09f*t, .73f + .13f*t)
        line(.28f - .01f*t, .88f - .02f*t); close()
        move(.53f + .04f*t, .27f - .13f*t)
        line(.86f - .12f*t, .50f - .36f*t)
        line(.86f - .12f*t, .50f + .36f*t)
        line(.53f + .04f*t, .73f + .13f*t); close()
    }
}
