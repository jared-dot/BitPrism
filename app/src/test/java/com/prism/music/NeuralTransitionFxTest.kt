package com.prism.music

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.prism.music.playback.FxScript
import com.prism.music.playback.TransitionFx
import com.prism.music.playback.neural.NeuralEnvelope
import com.prism.music.playback.neural.NeuralRegion
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.random.Random
import kotlin.math.abs

class NeuralTransitionFxTest {
    @Test fun bothDecksApplyIndependentStemGainsAndRejectUnrelatedPcm() {
        val rate=48000;val random=Random(7);val pcm=FloatArray(rate*2*2){random.nextFloat()*.3f-.15f}
        val region=NeuralRegion(rate,0,pcm,arrayOf(FloatArray(pcm.size){pcm[it]*.6f},FloatArray(pcm.size){pcm[it]*.4f}))
        fun run(incoming:Boolean, source:FloatArray):FloatArray {
            val fx=TransitionFx();fx.configure(AudioProcessor.AudioFormat(rate,2,C.ENCODING_PCM_FLOAT));fx.flush()
            fx.arm(FxScript(emptyList()).apply{neural=NeuralEnvelope(region,0,2000,incoming,.5f,true,false)},0)
            val out=FloatArray(source.size);var at=0
            while(at<source.size){val n=minOf(1024,source.size-at);val b=ByteBuffer.allocateDirect(n*4).order(ByteOrder.nativeOrder());for(i in 0 until n)b.putFloat(source[at+i]);b.flip();fx.queueInput(b);val o=fx.output.order(ByteOrder.nativeOrder());for(i in 0 until n)out[at+i]=o.float;at+=n}
            return out
        }
        val old=run(false,pcm);val next=run(true,pcm)
        fun energy(a:FloatArray,start:Int,end:Int)=a.sliceArray(start until end).sumOf{it.toDouble()*it}
        check(energy(old,rate/2,rate)>energy(next,rate/2,rate)*2)
        check(energy(old,rate*3,rate*7/2)<energy(next,rate*3,rate*7/2)/2)
        val unrelated=FloatArray(pcm.size){random.nextFloat()*.3f-.15f};val guarded=run(true,unrelated)
        check(unrelated.indices.all{abs(unrelated[it]-guarded[it])<1e-6})
    }
}
