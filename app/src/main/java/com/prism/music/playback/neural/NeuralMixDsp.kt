package com.prism.music.playback.neural

import com.prism.music.playback.sing.Fft
import com.prism.music.playback.sing.Resampler
import kotlin.math.*

/** Bounded, stereo Spleeter window. The estimator must return real neural magnitude estimates.
 * Uses Sing's existing FFT and band-limited resampler; no center/EQ substitute is accepted. */
internal object NeuralMixDsp {
    const val RATE = 44100
    const val FFT = 4096
    const val HOP = 1024
    const val FRAMES = 512
    const val BINS = 1024
    const val SPEC = FFT / 2 + 1
    const val PAD = FFT - HOP
    const val MAX_FRAMES = FRAMES * HOP - PAD
    const val TENSOR_SIZE = 2 * FRAMES * BINS
    private val window = DoubleArray(FFT) { .5 - .5 * cos(2 * PI * it / FFT) }

    fun resample(pcm: FloatArray, from: Int, to: Int): FloatArray {
        require(from in 8000..192000 && to in 8000..192000 && pcm.size % 2 == 0)
        if (from == to) return pcm
        val r = Resampler(2, from, to)
        return r.push(pcm) + r.finish()
    }

    fun separate(pcm: FloatArray, stemCount: Int, active: () -> Boolean = { true },
                 estimate: (FloatArray, Int) -> FloatArray): Array<FloatArray> {
        require(stemCount == 2 || stemCount == 4)
        require(pcm.size % 2 == 0 && pcm.size / 2 in 1..MAX_FRAMES && pcm.all { it.isFinite() })
        val n = pcm.size / 2
        val frameCount = (n + PAD + HOP - 1) / HOP
        val fft = Fft(FFT)
        val re = DoubleArray(FFT); val im = DoubleArray(FFT)
        val real = FloatArray(2 * frameCount * SPEC); val imag = FloatArray(real.size)
        val mag = FloatArray(TENSOR_SIZE)
        for (ch in 0..1) for (f in 0 until frameCount) {
            check(active())
            val start = f * HOP - PAD
            for (i in 0 until FFT) { val at = start + i; re[i] = if (at in 0 until n) pcm[at * 2 + ch] * window[i] else 0.0; im[i] = 0.0 }
            fft.transform(re, im)
            val off = (ch * frameCount + f) * SPEC
            val moff = (ch * FRAMES + f) * BINS
            for (k in 0 until SPEC) {
                real[off + k] = re[k].toFloat(); imag[off + k] = im[k].toFloat()
                if (k < BINS) mag[moff + k] = hypot(re[k], im[k]).toFloat()
            }
        }
        val estimates = Array(stemCount) { stem ->
            check(active())
            estimate(mag, stem).also { a -> require(a.size == TENSOR_SIZE && a.all { it.isFinite() && it >= 0f }) }
        }
        // Normalize estimates in place. Using Double for squares avoids Float overflow.
        for (i in mag.indices) {
            var total = 1e-10
            for (a in estimates) total += a[i].toDouble() * a[i]
            for (a in estimates) a[i] = ((a[i].toDouble() * a[i] + 1e-10 / stemCount) / total).toFloat()
        }
        val out = Array(stemCount) { FloatArray(pcm.size) }
        // The last stem is the mixture-consistent residual; all stems' networks participated in masks.
        for (stem in 0 until stemCount - 1) {
            val mask = estimates[stem]
            for (ch in 0..1) for (f in 0 until frameCount) {
                check(active())
                val off = (ch * frameCount + f) * SPEC
                val moff = (ch * FRAMES + f) * BINS
                var high = 0f
                for (k in 896 until BINS) high += mask[moff + k]
                high /= BINS - 896
                for (k in 0 until SPEC) {
                    val gain = if (k < BINS) mask[moff + k] else high
                    re[k] = real[off + k].toDouble() * gain; im[k] = imag[off + k].toDouble() * gain
                }
                im[0] = 0.0; im[FFT / 2] = 0.0
                for (k in 1 until FFT / 2) { re[FFT-k] = re[k]; im[FFT-k] = -im[k] }
                fft.transform(re, im, inverse = true)
                val start = f * HOP - PAD
                for (i in 0 until FFT) {
                    val at = start + i
                    if (at in 0 until n) out[stem][at * 2 + ch] += (re[i] * window[i] / 1.5).toFloat()
                }
            }
        }
        for (i in pcm.indices) {
            var remaining = pcm[i]
            for (s in 0 until stemCount - 1) remaining -= out[s][i]
            out.last()[i] = remaining
        }
        require(out.all { it.all(Float::isFinite) })
        return out
    }

    /** Source-specific gains. The neutral signal is always the original decoder output. */
    fun mix(original: Float, stems: Array<FloatArray>, index: Int, gains: FloatArray, wet: Float): Float {
        require(stems.size == gains.size)
        var delta = 0f
        for (s in stems.indices) delta += (gains[s] - 1f) * stems[s][index]
        return if (delta == 0f || wet == 0f) original else (original + delta * wet).coerceIn(-1f, 1f)
    }
}

internal class NeuralRegion(val rate: Int, val firstFrame: Long, val original: FloatArray, val stems: Array<FloatArray>) {
    init { require(rate > 0 && firstFrame >= 0 && original.isNotEmpty() && original.size % 2 == 0 && stems.size in listOf(2,4) && stems.all { it.size == original.size }) }
    val lastFrame = firstFrame + original.size / 2
    fun covers(startMs: Long, endMs: Long) = startMs * rate / 1000 >= firstFrame && ceil(endMs * rate / 1000.0).toLong() <= lastFrame
    fun energy(stem: Int, fromMs: Long, toMs: Long): Double {
        val a = ((fromMs * rate / 1000 - firstFrame) * 2).coerceIn(0L, original.size.toLong()).toInt()
        val b = ((toMs * rate / 1000 - firstFrame) * 2).coerceIn(a.toLong(), original.size.toLong()).toInt()
        var sum = 0.0; var total = 1e-9
        for (i in a until b step 4) { sum += stems[stem][i].toDouble().pow(2); total += original[i].toDouble().pow(2) }
        return sum / total
    }
}

/** One deck's song-clock envelope. No dependency on the other player's wall clock. */
internal class NeuralEnvelope(val region: NeuralRegion, val startMs: Long, val durationMs: Long,
                             val incoming: Boolean, val pivot: Float, val vocals: Boolean, val rhythm: Boolean) {
    val endMs = startMs + durationMs
    private fun smooth(t: Float): Float { val x = t.coerceIn(0f,1f); return x*x*(3-2*x) }
    fun gains(ms: Double, out: FloatArray) {
        val p = ((ms - startMs) / durationMs).toFloat().coerceIn(0f,1f)
        out.fill(1f)
        if (p <= 0f || p >= 1f) return
        val edge = smooth(p/.08f) * smooth((1-p)/.08f)
        if (vocals) {
            val cut = if (incoming) 1-smooth((p-pivot)/.14f) else smooth((p-(pivot-.14f))/.14f)
            out[0] = 1-edge*cut
        }
        if (rhythm && out.size == 4) {
            val cut = if (incoming) 1-smooth((p-pivot+.05f)/.10f) else smooth((p-pivot+.05f)/.10f)
            out[1] = 1-edge*cut*.75f // actual drums
            out[2] = 1-edge*cut       // actual bass
        }
    }
}

internal data class NeuralPair(val outgoing: NeuralEnvelope, val incoming: NeuralEnvelope)
internal object NeuralMixPlanner {
    /** Existing musical planner supplies beat/phrase positions and ratio. Select stem envelopes only with evidence. */
    fun plan(a: NeuralRegion, b: NeuralRegion, start: Long, into: Long, length: Long, ratio: Float,
             beatMs: Double, harmonic: Double?): NeuralPair? {
        if (length !in 2000L..10000L || ratio !in .90f..1.10f || beatMs !in 250.0..1100.0 ||
            harmonic == null || harmonic > .55 || a.stems.size != b.stems.size) return null
        val inLength = (length * ratio).roundToLong()
        if (!a.covers(start,start+length) || !b.covers(into,into+inLength)) return null
        val beatCount = (length / beatMs).toInt()
        if (beatCount < 3) return null
        // Prefer a beat with little lead-vocal energy in both windows; tie towards the middle.
        var best = .5f; var cost = Double.POSITIVE_INFINITY
        for (beat in 1 until beatCount) {
            val p = (beat*beatMs/length).toFloat()
            if (p !in .28f.. .72f) continue
            val at = start + (length*p).toLong(); val bt = into + (inLength*p).toLong()
            val v = a.energy(0,at-180,at+180)+b.energy(0,bt-180,bt+180)+abs(p-.5)*.15
            if (v < cost) { cost=v; best=p }
        }
        if (!cost.isFinite()) return null
        val vocal = a.energy(0,start,start+length) > .015 && b.energy(0,into,into+inLength) > .015
        val rhythm = a.stems.size == 4 && a.energy(1,start,start+length)+a.energy(2,start,start+length) > .03 && b.energy(1,into,into+inLength)+b.energy(2,into,into+inLength) > .03
        if (!vocal && !rhythm) return null
        return NeuralPair(NeuralEnvelope(a,start,length,false,best,vocal,rhythm),NeuralEnvelope(b,into,inLength,true,best,vocal,rhythm))
    }
}

/** Alignment guard using the actual decoder PCM, not deck wall time. Bounded work per buffer;
 * if encoder delay, skip-silence, source version or sample rate differs, return no match. */
internal object NeuralAlignment {
    fun offset(region: NeuralRegion, expected: Long, count: Int, sample: (Int,Int)->Float): Int? {
        if (count < 48 || expected < -count.toLong() || expected > region.original.size / 2L) return null
        val start = expected.toInt()
        val begin = maxOf(0,-start+96)
        val end = minOf(count,region.original.size/2-start-96,begin+192)
        if(end-begin<48)return null
        var energy=0.0
        for(f in begin until end step 3) for(ch in 0..1){val x=sample(f,ch).toDouble();energy+=x*x}
        if(energy<1e-5)return null
        fun error(delta:Int):Double {
            var sum=0.0
            for(f in begin until end step 3)for(ch in 0..1){val d=sample(f,ch)-region.original[(start+f+delta)*2+ch];sum+=d*d}
            return sum/energy
        }
        // Try exact position first. Most buffers need no search at all.
        if(error(0)<.001)return 0
        var best=0;var err=Double.POSITIVE_INFINITY
        for(d in -96..96 step 4){val e=error(d);if(e<err){err=e;best=d}}
        val coarse=best
        for(d in (coarse-3).coerceAtLeast(-96)..(coarse+3).coerceAtMost(96)){val e=error(d);if(e<err){err=e;best=d}}
        return best.takeIf{err<.015}
    }
}
