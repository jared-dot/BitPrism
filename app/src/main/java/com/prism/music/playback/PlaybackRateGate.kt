package com.prism.music.playback

// Resolve once in semitones so cancelling adjustments produce exactly unity.
internal fun combinedPitch(song: Int, sing: Boolean, key: Int): Float {
    val steps = song.coerceIn(-12, 12) + if (sing) key.coerceIn(-6, 6) else 0
    return Math.pow(2.0, steps / 12.0).toFloat()
}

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
    private var restored = false
    private var reported = false

    fun reset() { request = null; expected = null; attempted.clear(); restored = false; reported = false }

    fun take(wanted: RatePair, actual: RatePair, output: RateOutput?, requested: RatePair = wanted): Boolean {
        if (request != requested) {
            reset()
            request = requested
        }
        // A neutral fallback owns the output temporarily. Returning to the original
        // PCM format must restore the request once, even if PCM was already tried.
        if (!attempted.add(output)) {
            if (restored || expected != RatePair.NORMAL || wanted != requested || wanted == RatePair.NORMAL) return false
            restored = true
        }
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

/** Only one command in the playback looper at a time. Re-read the latest song,
 * owner and controls on completion, never retain a stale target or player. */
internal class RateFlight {
    private var busy = false
    private var dirty = false
    fun defer(): Boolean {
        if (busy) dirty = true
        return busy
    }
    fun begin() { busy = true }
    fun finish(): Boolean {
        busy = false
        return dirty.also { dirty = false }
    }
}
