package com.prism.music.playback

internal data class RatePair(val speed: Float, val pitch: Float) {
    companion object { val NORMAL = RatePair(1f, 1f) }
}
internal data class RateOutput(val encoding: Int, val offload: Boolean, val tunneling: Boolean)

/** Main-thread request gate. Each requested pair can be attempted once per output format;
 * even an alternating format must not cause an unbounded sink-feedback loop. */
internal class PlaybackRateGate {
    private var request: RatePair? = null
    private var expected: RatePair? = null
    private val attempted = mutableSetOf<RateOutput?>()
    private var reported = false

    fun reset() { request = null; expected = null; attempted.clear(); reported = false }

    fun take(wanted: RatePair, actual: RatePair, output: RateOutput?, requested: RatePair = wanted): Boolean {
        if (request != requested) {
            reset()
            request = requested
        }
        if (!attempted.add(output)) return false
        expected = wanted
        reported = false
        return wanted != actual
    }

    fun rejected(actual: RatePair): Boolean {
        if (reported || expected == null || expected == actual) return false
        reported = true
        return true
    }
}
