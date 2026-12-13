package com.prism.music

import kotlin.math.roundToInt

/** Pure geometry shared with the local regression tests. Fraction is a logical tab index. */
internal object PrismaLens {
    const val WIDTH = 1.12f
    const val HEIGHT = 1.42f
    fun expandedWidth(cell: Float, height: Float, expansion: Float): Float {
        val e = expansion.coerceIn(0f, 1f)
        val resting = (cell - 8f).coerceAtLeast(12f)
        val activeHeight = (height - 10f).coerceAtLeast(32f) * HEIGHT
        val active = maxOf(resting * WIDTH, activeHeight * 1.35f).coerceAtMost(cell * 1.40f)
        return resting + (active - resting) * e
    }
    fun expandedHeight(cell: Float, height: Float, expansion: Float): Float {
        val e = expansion.coerceIn(0f, 1f)
        val resting = (height - 10f).coerceAtLeast(32f)
        val active = minOf(resting * HEIGHT, expandedWidth(cell, height, 1f) / 1.35f)
        return resting + (maxOf(resting, active) - resting) * e
    }
    /** A tap and a drag both retain their lift while the selection spring is travelling. */
    fun shouldLift(enabled: Boolean, reduceMotion: Boolean, pressed: Boolean, center: Float, target: Int): Boolean =
        enabled && !reduceMotion && (pressed || (center.isFinite() && kotlin.math.abs(center - target) > .035f))
    fun position(x: Float, width: Float, count: Int): Float =
        if (count < 1 || width <= 0f) 0f else (x / (width / count) - .5f).coerceIn(0f, (count - 1).toFloat())
    fun target(position: Float, count: Int): Int = position.roundToInt().coerceIn(0, (count - 1).coerceAtLeast(0))
}


/** Bounded acceleration response in tab steps. No frame loop or Compose dependency at rest. */
internal class PrismaLensDeformation {
    private var lastTime = Long.MIN_VALUE
    private var lastPosition = 0f
    private var speed = 0f
    private var value = 0f

    fun update(position: Float, timeNanos: Long): Float {
        if (!position.isFinite()) { reset(); return 0f }
        val dt = if (lastTime == Long.MIN_VALUE) 0f else (timeNanos - lastTime) / 1_000_000_000f
        if (!dt.isFinite() || dt < .001f || dt > .10f) {
            reset(); lastTime = timeNanos; lastPosition = position; return 0f
        }
        val nextSpeed = (kotlin.math.abs(position - lastPosition) / dt).coerceAtMost(30f)
        val acceleration = (nextSpeed - speed) / dt
        val target = (acceleration * .0015f).coerceIn(-.08f, .08f)
        // Reverse the deformation promptly at braking; settle more gently at steady speed.
        val response = if (target * value < 0f) .018f else .045f
        value += (target - value) * (1f - kotlin.math.exp(-dt / response))
        speed = nextSpeed
        lastTime = timeNanos
        lastPosition = position
        return value.coerceIn(-.08f, .08f)
    }

    private fun reset() {
        lastTime = Long.MIN_VALUE; lastPosition = 0f; speed = 0f; value = 0f
    }
}
