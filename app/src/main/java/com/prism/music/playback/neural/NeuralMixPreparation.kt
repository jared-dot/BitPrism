package com.prism.music.playback.neural

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.PowerManager
import android.os.Build
import android.os.SystemClock
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtSession
import com.prism.music.PrismApp
import com.prism.music.data.ModelStore
import com.prism.music.playback.BackgroundBudget
import com.prism.music.playback.sing.OrtLoader
import com.prism.music.playback.sing.PcmDecoder
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.nio.FloatBuffer
import java.security.MessageDigest
import kotlin.math.ceil

internal enum class NeuralQuality { OFF, AUTO, TWO, FOUR }
internal data class NeuralRequest(val from: String, val to: String, val start: Long, val into: Long,
                                  val length: Long, val ratio: Float, val beatMs: Double, val harmonic: Double?)
internal enum class NeuralStatus { IDLE, PREPARING, READY_TWO, READY_FOUR, FALLBACK }

/** Opt-in, local/cached audio only. One bounded pair, never waits for preparation on playback's thread. */
internal class NeuralMixPreparation(private val context: Context, private val local: (String, File) -> Uri?) {
    private val app get() = (context.applicationContext as? PrismApp)?.container
    private val prefs = context.getSharedPreferences("neural_automix", Context.MODE_PRIVATE)
    private val _quality = MutableStateFlow(runCatching { NeuralQuality.valueOf(prefs.getString("quality", "OFF") ?: "OFF") }.getOrDefault(NeuralQuality.OFF))
    val quality: StateFlow<NeuralQuality> = _quality
    private val _status = MutableStateFlow(NeuralStatus.IDLE)
    val status: StateFlow<NeuralStatus> = _status
    private val _download = MutableStateFlow<Float?>(null)
    val download: StateFlow<Float?> = _download
    private val _fourReady = MutableStateFlow(false)
    val fourReady: StateFlow<Boolean> = _fourReady
    private val _failure = MutableStateFlow(false)
    val failure: StateFlow<Boolean> = _failure
    private val serial = Mutex()
    private val modelLock = Mutex()
    private var job: Job? = null
    private var request: NeuralRequest? = null
    private var prepared: Pair<NeuralRequest, NeuralPair>? = null
    private var generation = 0L
    private val modelDir get() = File(context.filesDir, "models/automix-spleeter-four-v1")

    fun setQuality(value: NeuralQuality) {
        if (_quality.value == value) return
        _quality.value = value; prefs.edit().putString("quality",value.name).apply(); cancel()
    }
    fun cancel() { generation++; job?.cancel(); job = null; request = null; prepared = null; _status.value = NeuralStatus.IDLE }
    fun take(r: NeuralRequest): NeuralPair? = prepared?.takeIf { it.first == r && quality.value != NeuralQuality.OFF && permitted() }?.second
    private fun permitted(): Boolean {
        val c = app ?: return false
        val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        return !power.isPowerSaveMode && (Build.VERSION.SDK_INT < 29 || power.currentThermalStatus < PowerManager.THERMAL_STATUS_MODERATE) &&
            !am.isLowRamDevice && am.memoryClass >= 256 && android.os.Process.is64Bit() && !c.settings.current.performanceMode &&
            !c.sing.onNow && c.sing.progress.value.isEmpty() && !c.cast.casting
    }
    fun prepare(scope: CoroutineScope, r: NeuralRequest, availableMs: Long) {
        if (quality.value == NeuralQuality.OFF || r.length !in 2000L..10000L || r.harmonic == null || r.harmonic > .55 || availableMs < 1000) return
        if (request == r) return
        cancel(); request = r
        val token = generation
        val wanted = quality.value
        val deadline = SystemClock.elapsedRealtime() + availableMs.coerceAtMost(60000)
        _status.value = NeuralStatus.PREPARING
        job = scope.launch {
            val result = try {
                withContext(Dispatchers.IO) {
                    serial.withLock {
                        val caller = coroutineContext.job
                        fun active() = caller.isActive && SystemClock.elapsedRealtime() < deadline && permitted()
                        val c = app ?: return@withLock null
                        val runtime = ModelStore.Model.singRuntime() ?: return@withLock null
                        if (!active() || !c.models.ready(runtime)) return@withLock null
                        val env = OrtLoader.environment(c.models.dir(runtime))
                        val lengths = if (wanted == NeuralQuality.TWO) listOf(2) else listOf(4,2)
                        for (count in lengths) {
                            if (!active()) break
                            val files = if (count == 4) modelLock.withLock { verifiedFiles() } else {
                                if (!c.models.ready(ModelStore.Model.SING_MODEL)) null else listOf("vocals.fp16.onnx", "accompaniment.fp16.onnx").map { File(c.models.dir(ModelStore.Model.SING_MODEL),it) }.takeIf { it.all(File::isFile) }
                            } ?: continue
                            try {
                                val a = decode(r.from,r.start,r.start+r.length,::active) ?: break
                                val b = decode(r.to,r.into,r.into+ceil(r.length*r.ratio.toDouble()).toLong(),::active) ?: break
                                fun separate(w: Decoded, id: String): NeuralRegion {
                                    if (count == 2) c.sing.store.reader(id)?.use { cached ->
                                        val m = cached.meta
                                        val frames = w.samples.size / 2
                                        if (m.complete && m.method == "FULL" && m.rate == w.rate && cached.contiguousFrom(w.first) >= frames) {
                                            val voice = FloatArray(w.samples.size)
                                            if (cached.read(w.first, frames, voice) == frames) {
                                                return NeuralRegion(w.rate, w.first, w.samples, arrayOf(voice, FloatArray(voice.size) { w.samples[it] - voice[it] }))
                                            }
                                        }
                                    }

                                    val pcm = NeuralMixDsp.resample(w.samples,w.rate,NeuralMixDsp.RATE)
                                    val stems = NeuralMixDsp.separate(pcm,count,::active) { mag, stem ->
                                        check(active()); BackgroundBudget.pace(::active); check(active())
                                        OrtSession.SessionOptions().use { opt ->
                                            opt.setIntraOpNumThreads(2)
                                            opt.setCPUArenaAllocator(false); opt.setMemoryPatternOptimization(false)
                                            opt.addConfigEntry("session.intra_op.allow_spinning","0")
                                            env.createSession(files[stem].absolutePath,opt).use { session ->
                                                require(session.inputNames.size == 1 && session.outputNames.size == 1)
                                                OnnxTensor.createTensor(env,FloatBuffer.wrap(mag),longArrayOf(2,1,512,1024)).use { tensor ->
                                                    session.run(mapOf(session.inputNames.first() to tensor)).use { output ->
                                                        val result = output[0] as OnnxTensor
                                                        require((result.info as ai.onnxruntime.TensorInfo).shape.contentEquals(longArrayOf(2,1,512,1024)))
                                                        val buffer = result.floatBuffer
                                                        FloatArray(buffer.remaining()).also { buffer.get(it) }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    val native = Array(count) { i -> NeuralMixDsp.resample(stems[i],NeuralMixDsp.RATE,w.rate).copyOf(w.samples.size) }
                                    for (i in w.samples.indices) { var left=w.samples[i]; for (s in 0 until count-1) left-=native[s][i]; native.last()[i]=left }
                                    return NeuralRegion(w.rate,w.first,w.samples,native)
                                }
                                val aa = separate(a,r.from); val bb = separate(b,r.to)
                                if (active()) NeuralMixPlanner.plan(aa,bb,r.start,r.into,r.length,r.ratio,r.beatMs,r.harmonic)?.let { return@withLock it }
                            } catch (e: CancellationException) { throw e } catch (_: Exception) { /* Try the next genuine tier. */ }
                        }
                        null
                    }
                }
            } catch (e: CancellationException) { throw e } catch (_: Exception) { null } catch (_: OutOfMemoryError) { null } catch (_: LinkageError) { null }
            if (token == generation) {
                prepared = result?.let { r to it }
                _status.value = when (result?.incoming?.region?.stems?.size) { 4 -> NeuralStatus.READY_FOUR; 2 -> NeuralStatus.READY_TWO; else -> NeuralStatus.FALLBACK }
            }
        }
    }

    private data class Decoded(val rate: Int, val first: Long, val samples: FloatArray)
    private fun decode(id: String, from: Long, to: Long, active: () -> Boolean): Decoded? {
        if (!active()) return null
        val scratch = File.createTempFile("neural-", ".audio", context.cacheDir)
        try {
            val uri = local(id,scratch) ?: return null
            if (!active()) return null
            PcmDecoder(context,uri).use { decoder ->
                val startMs = (from-550).coerceAtLeast(0)
                decoder.seekTo(startMs*1000)
                var first = -1L; var cursor = 0L; var out: FloatArray? = null; var used = 0; var rate = 0
                while (active()) {
                    val part = decoder.read() ?: break
                    if (out == null) {
                        rate=decoder.sampleRate
                        if (rate !in 22050..96000 || decoder.firstFrame < 0) return null
                        cursor=decoder.firstFrame
                        first=maxOf(cursor,startMs*rate/1000)
                        val end=ceil((to+550)*rate/1000.0).toLong()
                        if (end<=first || end-first > rate*11L) return null
                        out=FloatArray(((end-first)*2).toInt())
                    }
                    if (rate != decoder.sampleRate) return null
                    val skip=(first-cursor).coerceIn(0,part.size/2L).toInt()*2
                    val copy=minOf(out.size-used,part.size-skip)
                    if(copy>0){part.copyInto(out,used,skip,skip+copy);used+=copy}
                    cursor+=part.size/2
                    if(used==out.size)break
                }
                val pcm=out ?: return null
                if(!active() || used==0 || first>from*rate/1000 || first+used/2 < ceil(to*rate/1000.0).toLong())return null
                return Decoded(rate,first,pcm.copyOf(used))
            }
        } finally { scratch.delete() }
    }

    suspend fun refreshModels() = withContext(Dispatchers.IO) { modelLock.withLock { _fourReady.value = verifiedFiles()!=null } }
    suspend fun installModels(four: Boolean) {
        _failure.value=false
        val c=app ?: return
        val runtime=ModelStore.Model.singRuntime() ?: return
        try {
            _download.value=0f
            check(c.models.download(runtime) && c.models.download(ModelStore.Model.SING_MODEL))
            if (!four) return
            withContext(Dispatchers.IO) { modelLock.withLock {
                check(modelDir.usableSpace > 100_000_000L || context.filesDir.usableSpace > 100_000_000L)
                modelDir.mkdirs()
                for ((i,entry) in FourStemFiles.entries.withIndex()) {
                    coroutineContext.ensureActive()
                    val dest=File(modelDir,entry.file)
                    if (verified(dest,entry.sha)) continue
                    val tmp=File(modelDir,entry.file+".part")
                    try {
                        val req=Request.Builder().url("${FourStemFiles.BASE}/${entry.file}").build()
                        // No authenticated provider headers or cookies. HTTPS only, including redirected request.
                        c.http.newCall(req).execute().use { response ->
                            check(response.isSuccessful && response.request.url.isHttps)
                            val body=response.body
                            val digest=MessageDigest.getInstance("SHA-256")
                            var total=0L
                            tmp.outputStream().use { out -> body.byteStream().use { input ->
                                val bytes=ByteArray(65536)
                                while(true){coroutineContext.ensureActive();val n=input.read(bytes);if(n<0)break;total+=n;check(total<=24_000_000);digest.update(bytes,0,n);out.write(bytes,0,n);_download.value=(i+(total/19_700_000f).coerceIn(0f,1f))/4}
                            }}
                            check(hex(digest.digest())==entry.sha)
                        }
                        if(dest.exists())check(dest.delete())
                        check(tmp.renameTo(dest))
                    } finally { tmp.delete() }
                }
                _fourReady.value=verifiedFiles()!=null
                check(_fourReady.value)
            } }
        } catch(e:CancellationException){throw e} catch(_:Exception){_failure.value=true} finally {_download.value=null}
    }
    suspend fun clearFourModels() { cancel();withContext(Dispatchers.IO){serial.withLock{modelLock.withLock{modelDir.deleteRecursively();_fourReady.value=false}}} }
    private fun verifiedFiles():List<File>?=FourStemFiles.entries.map { File(modelDir,it.file).takeIf { f->verified(f,it.sha) } ?: return null }
    private fun verified(file:File,sha:String):Boolean=runCatching{
        if(!file.isFile || file.length() !in 15_000_000L..24_000_000L)false else {
            val d=MessageDigest.getInstance("SHA-256");file.inputStream().use{input->val b=ByteArray(65536);while(true){val n=input.read(b);if(n<0)break;d.update(b,0,n)}};hex(d.digest())==sha
        }
    }.getOrDefault(false)
    private fun hex(b:ByteArray)=b.joinToString(""){"%02x".format(it)}
}

/** Published Xet SHA-256 pointers, not hashes of the pointer text. Pinned model-tree revision. */
internal enum class FourStemFiles(val file:String,val sha:String){
    VOCALS("vocals.fp16.onnx","db47148ab1c52709ce694893f532c91abfe3edc4d46238939570e036a22878ca"),
    DRUMS("drums.fp16.onnx","7ae4002e5633634674f74dc3356d5875b0da894d59ce0f60e844bb8f9cb8aa92"),
    BASS("bass.fp16.onnx","ba4c4949a27222492cca49859901a873b4b71461dc48c7c5a51f93d31eb11f55"),
    OTHER("other.fp16.onnx","3cc59116cb7195946ab9596d8ca25984d09c0f8a70db8cf85d063132f97bc61d");
    companion object { const val BASE="https://huggingface.co/Best-Practice/spleeter-4stems-onnx/resolve/486643021f18a4d057d282fff1d11b89a30e9887" }
}
