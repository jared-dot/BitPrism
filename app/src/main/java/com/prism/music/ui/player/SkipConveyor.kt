package com.prism.music.ui.player

/** Reference timing: 600 ms, front gone at 35%, replacement begins at 28%, settled at 90%. */
internal object SkipConveyor {
    const val DURATION_MS = 600
    const val SETTLED = .90f
    data class Pose(val frontScale: Float, val frontAlpha: Float, val travel: Float, val newScale: Float)
    private fun smooth(t: Float) = t.coerceIn(0f,1f).let { it*it*(3f-2f*it) }
    fun pose(progress: Float): Pose {
        val p = progress.coerceIn(0f,1f)
        val c = (p/.35f).coerceIn(0f,1f)
        val t = (p/SETTLED).coerceIn(0f,1f)
        return Pose(1f-smooth(c),1f-smooth(c*c),t+t*t*(1f-t),smooth((p-.28f)/(SETTLED-.28f)))
    }
    /** Preserve the current cycle and at most one pending cycle, not an unbounded tap backlog. */
    fun target(cycles: Float, target: Float): Float {
        val boundary = cycles - cycles % 1f + 1f
        return if (cycles < target) boundary+1f else boundary
    }
}
