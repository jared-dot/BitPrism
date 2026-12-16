package com.prism.music

import com.prism.music.playback.neural.*
import org.junit.Test
import kotlin.math.*
import kotlin.random.Random

class NeuralMixDspTest {
    private fun audio(frames: Int) = FloatArray(frames*2) { (sin(it*.093)*.21+sin(it*.013)*.13).toFloat() }
    @Test fun normalizedTwoAndFourStemMasksReconstructMixture() {
        val input=audio(8192)
        for (n in listOf(2,4)) {
            var calls=0
            val stems=NeuralMixDsp.separate(input,n) { mag, s ->
                calls++;FloatArray(mag.size){mag[it]*(s+1)}
            }
            check(calls==n && stems.size==n)
            check(input.indices.all { i->abs(stems.sumOf { it[i].toDouble() }-input[i])<1e-6 })
            check(stems.all { it.any { x -> abs(x)>1e-5 } })
            check(input.indices.all { i->NeuralMixDsp.mix(input[i],stems,i,FloatArray(n){1f},1f).toBits()==input[i].toBits() })
        }
    }
    @Test fun isolatedStemGainDoesNotChangeOtherStems() {
        val a=arrayOf(floatArrayOf(.1f),floatArrayOf(.2f),floatArrayOf(.3f),floatArrayOf(.05f))
        check(abs(NeuralMixDsp.mix(.65f,a,0,floatArrayOf(0f,1f,1f,1f),1f)-.55f)<1e-6)
        check(abs(NeuralMixDsp.mix(.65f,a,0,floatArrayOf(1f,0f,0f,1f),1f)-.15f)<1e-6)
    }
    @Test fun plannerRejectsUncertainOrIncompleteRegionsAndExchangesStems() {
        val input=audio(44100*6);val stems=Array(4){FloatArray(input.size){i->input[i]/4}}
        val a=NeuralRegion(44100,0,input,stems);val b=NeuralRegion(44100,0,input,stems)
        check(NeuralMixPlanner.plan(a,b,1000,1000,4000,1f,500.0,null)==null)
        check(NeuralMixPlanner.plan(a,b,1000,1000,4000,1f,500.0,.8)==null)
        check(NeuralMixPlanner.plan(a,b,4000,1000,4000,1f,500.0,.1)==null)
        val p=checkNotNull(NeuralMixPlanner.plan(a,b,1000,1000,4000,1f,500.0,.1))
        val old=FloatArray(4);val incoming=FloatArray(4)
        p.outgoing.gains(1400.0,old);p.incoming.gains(1400.0,incoming)
        check(old[0]>incoming[0] && old[1]>incoming[1] && old[2]>incoming[2])
        p.outgoing.gains(4400.0,old);p.incoming.gains(4400.0,incoming)
        check(old[0]<incoming[0] && old[1]<incoming[1] && old[2]<incoming[2])
        p.outgoing.gains(5000.0,old);check(old.all{it==1f})
    }
    @Test fun pcmGuardMatchesKnownOffsetAndRejectsUnrelatedAudio() {
        val r=Random(17);val input=FloatArray(4096){r.nextFloat()-.5f}
        val region=NeuralRegion(48000,0,input,arrayOf(input.copyOf(),FloatArray(input.size)))
        check(NeuralAlignment.offset(region,400,256){f,ch->input[(400+f+12)*2+ch]}==12)
        val unrelated=FloatArray(512){r.nextFloat()-.5f}
        check(NeuralAlignment.offset(region,400,256){f,ch->unrelated[f*2+ch]}==null)
        check(NeuralAlignment.offset(region,Long.MAX_VALUE,256){_,_->0f}==null)
    }
    @Test fun resamplingHasBoundedLengthAndNoNonfiniteValues() {
        val pcm=audio(4800);val converted=NeuralMixDsp.resample(pcm,48000,44100)
        check(abs(converted.size/2-4410)<=2 && converted.all{it.isFinite()})
    }
    @Test fun rejectsMalformedNeuralOutputs() {
        check(runCatching{NeuralMixDsp.separate(audio(512),4){_,_->FloatArray(32)}}.isFailure)
        check(runCatching{NeuralMixDsp.separate(audio(512),2){m,_->FloatArray(m.size){Float.NaN}}}.isFailure)
    }
}
