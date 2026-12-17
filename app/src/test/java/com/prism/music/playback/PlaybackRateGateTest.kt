package com.prism.music.playback

import org.junit.Assert.*
import org.junit.Test

class PlaybackRateGateTest {
    @Test fun rapidDragAndFlushLeaveOnlyOnePendingRead() {
        val flight = RateFlight()
        assertFalse(flight.defer())
        flight.begin()
        repeat(500) { assertTrue(flight.defer()) }
        assertTrue(flight.finish())
        assertFalse(flight.defer())
        flight.begin()
        assertFalse(flight.finish())
    }
    @Test fun repeatedKeysAndTemporaryFallbackRestoreFinalPitch() {
        val gate = PlaybackRateGate()
        val blocked = RateOutput(2, true, false)
        repeat(200) { i ->
            val target = RatePair(1f, combinedPitch(if (i%2==0) 12 else -12, i%3==0, 6))
            assertTrue(gate.take(target, normal, pcm))
            assertTrue(gate.take(normal, target, blocked, target))
            assertTrue(gate.take(target, normal, pcm))
            assertFalse(gate.take(target, normal, pcm))
        }
        assertEquals(1f, combinedPitch(-6, true, 6), 0f)
        assertEquals(1f, combinedPitch(0, false, 6), 0f)
    }
    private val normal = RatePair.NORMAL
    private val pcm = RateOutput(2, false, false)
    private val float = RateOutput(4, false, false)
    @Test fun rejectionDoesNotFeedBackEvenDuringRepeatedTrackInitialization() {
        val gate = PlaybackRateGate()
        val target = RatePair(1.25f, 1.2f)
        assertTrue(gate.take(target, normal, pcm))
        assertTrue(gate.rejected(normal))
        repeat(100) { assertFalse(gate.take(target, normal, pcm)); assertFalse(gate.rejected(normal)) }
        assertTrue(gate.take(target, normal, float))
        assertFalse(gate.take(target, normal, float))
        repeat(100) {
            assertFalse(gate.take(target, normal, pcm))
            assertFalse(gate.take(target, normal, float))
        }
    }
    @Test fun pitchSpeedCombinedAndResetAreDistinctAtomicPairs() {
        val gate = PlaybackRateGate()
        var actual = normal
        for (target in listOf(RatePair(1f, .8f), RatePair(1.2f, .8f), RatePair(.85f, .84f), normal)) {
            assertTrue(gate.take(target, actual, pcm))
            assertFalse(gate.take(target, actual, pcm))
            actual = target
            assertFalse(gate.rejected(actual))
        }
    }
    @Test fun explicitTrackOrMixHandoffRestoresOnce() {
        val gate = PlaybackRateGate()
        val target = RatePair(1.5f, 1f)
        assertTrue(gate.take(target, normal, pcm))
        assertFalse(gate.take(target, normal, pcm))
        gate.reset()
        assertTrue(gate.take(target, normal, pcm))
        assertFalse(gate.take(target, normal, pcm))
    }
}
