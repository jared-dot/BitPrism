package com.prism.music.data.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import androidx.work.*
import com.prism.music.R
import com.prism.music.tr
import kotlinx.coroutines.*
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

@kotlinx.serialization.Serializable
internal data class PublishedApk(val tag: String, val notes: String, val date: String, val name: String, val url: String,
    val bytes: Long, val digest: String?, val versionCode: Long? = null, val packageId: String? = null, val certificates: Set<String> = emptySet()) {
    /** What tells one offered version from another ("Later", and carrying on after the install permission). */
    val key: Long get() = versionCode ?: tag.hashCode().toLong()
}

/** Public releases only. No credentials and no arbitrary download destination. APK archive is the final authority. */
internal class ReleaseUpdate(private val context: Context) {
    val prefs = context.getSharedPreferences("release_updates", Context.MODE_PRIVATE)
    private val http = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).callTimeout(3, TimeUnit.MINUTES).build()
    /** Downloads: as long as it takes on a slow connection, but not on one that has stopped. */
    private val transfers = http.newBuilder().callTimeout(0, TimeUnit.MILLISECONDS).readTimeout(30, TimeUnit.SECONDS).build()
    private val dir get() = File(context.cacheDir,"share/updates")
    val apk get() = File(dir,"BitPrism-update.apk")
    private fun digest(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString(""){"%02x".format(it)}
    @Suppress("DEPRECATION") private fun infoFlags() = if(Build.VERSION.SDK_INT>=28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
    @Suppress("DEPRECATION") private fun code(info: PackageInfo) = if(Build.VERSION.SDK_INT>=28)info.longVersionCode else info.versionCode.toLong()
    @Suppress("DEPRECATION") private fun certs(info: PackageInfo): Set<String> = (if(Build.VERSION.SDK_INT>=28) info.signingInfo?.apkContentsSigners else info.signatures).orEmpty().map { digest(it.toByteArray()) }.toSet()
    @Suppress("DEPRECATION") private fun installed() = context.packageManager.getPackageInfo(context.packageName,infoFlags())
    fun installedCode() = code(installed())
    fun matchesMetadata(release: PublishedApk): Boolean {
        val i=installed()
        return release.versionCode?.let { ReleasePolicy.compatible(i.packageName,release.packageId.orEmpty(),code(i),it,certs(i),release.certificates) } == true && release.digest!=null
    }
    /**
     * Whether [release] can be offered: by its metadata file, or, published without one, by its version and GitHub's own
     * checksum. Either way the downloaded APK's package, version and signer have the last word ([verifyArchive]).
     */
    fun offers(release: PublishedApk): Boolean =
        if (release.versionCode != null) matchesMetadata(release)
        else release.digest != null && ReleasePolicy.newerVersion(com.prism.music.BuildConfig.VERSION_NAME, release.tag)
    private fun get(url:String,client:OkHttpClient=http):Response {
        var next=url
        repeat(6){
            val u=next.toHttpUrlOrNull() ?: throw IOException("Invalid release URL")
            check(ReleasePolicy.trusted(u.host,u.isHttps) && u.username.isEmpty() && u.password.isEmpty() && u.port==443)
            val r=client.newCall(Request.Builder().url(u).header("Accept","application/vnd.github+json").build()).execute()
            if(r.code in 300..399){val location=r.header("Location"); r.close();next=location?.let{u.resolve(it)?.toString()}?:throw IOException("Missing redirect")}
            else if(r.isSuccessful)return r else { val status=r.code
                if (status == 429 || status == 403) {
                    val now = System.currentTimeMillis()
                    val until = r.header("Retry-After")?.toLongOrNull()?.let { now + it * 1000 }
                        ?: r.header("X-RateLimit-Reset")?.toLongOrNull()?.times(1000) ?: (now + 3600000)
                    prefs.edit().putLong("limited", maxOf(now + 60000, until)).apply()
                }
                r.close();throw IOException("GitHub HTTP $status") }
        }
        throw IOException("Too many redirects")
    }
    private fun readBounded(response:Response,limit:Int):String=response.use{r->
        val body=r.body;check(body.contentLength()<=limit);val out=java.io.ByteArrayOutputStream();body.byteStream().use{input->val b=ByteArray(8192);while(true){val n=input.read(b);if(n<0)break;check(out.size()+n<=limit);out.write(b,0,n)}};out.toString("UTF-8")
    }
    suspend fun checkForUpdate(allowPrerelease:Boolean=prefs.getBoolean("prerelease",false)):PublishedApk? = withContext(Dispatchers.IO){
        val releases=JSONArray(readBounded(get("https://api.github.com/repos/${ReleasePolicy.CURRENT_REPOSITORY}/releases?per_page=15"),4*1024*1024))
        var best:PublishedApk?=null
        for(i in 0 until releases.length()){
            ensureActive();val release=releases.optJSONObject(i)?:continue
            if(!ReleasePolicy.eligible(release.optBoolean("draft"),release.optBoolean("prerelease"),allowPrerelease))continue
            val assets=release.optJSONArray("assets")?:continue
            val rows=(0 until assets.length()).mapNotNull{assets.optJSONObject(it)}
            val metadataAsset = rows.firstOrNull { it.optString("name") == "bitprism-release.json" }
            val metadata = metadataAsset?.let { a ->
                try{JSONObject(readBounded(get(a.getString("browser_download_url")),65536))}catch(e:CancellationException){throw e}catch(_:org.json.JSONException){null}
            }
            if (metadata == null) {
                // A metadata file that can't be read is left alone; without one, the release speaks for itself ([offers]).
                if (metadataAsset != null) continue
                val apk = rows.firstOrNull { ReleasePolicy.apkName(it.optString("name")) && it.optLong("size") in 1..350_000_000L } ?: continue
                val plain = PublishedApk(release.optString("tag_name"), release.optString("body").take(8000), release.optString("published_at"),
                    apk.optString("name"), apk.optString("browser_download_url"), apk.optLong("size"), ReleasePolicy.sha256(apk.optString("digest")))
                if (offers(plain) && (best == null || best.versionCode == null && ReleasePolicy.newerVersion(best.tag, plain.tag))) best = plain
                continue
            }
            if (metadata.isNull("sha256")) continue
            val candidate=rows.firstOrNull{a->ReleasePolicy.apkName(a.optString("name")) && a.optLong("size") in 1..350_000_000L && metadata.optString("asset")==a.optString("name")}?:continue
            val tag = release.optString("tag_name")
            val rawDigest = if (candidate.isNull("digest")) null else candidate.optString("digest")
            val rawMetadataDigest = metadata.optString("sha256")
            if (!ReleasePolicy.validDigests(rawDigest, rawMetadataDigest)) continue
            val digest = ReleasePolicy.sha256(rawMetadataDigest ?: rawDigest)
            val certArray=metadata.optJSONArray("signingSha256")
            val certs=if(certArray==null)emptySet() else (0 until certArray.length()).mapNotNull{ReleasePolicy.sha256(certArray.optString(it))}.toSet()
            val found=PublishedApk(tag,release.optString("body").take(8000),release.optString("published_at"),candidate.optString("name"),candidate.optString("browser_download_url"),candidate.optLong("size"),digest,metadata.optLong("versionCode",-1)?.takeIf{it>0},metadata.optString("packageId"),certs)
            if (certArray == null || certs.size != certArray.length() || !matchesMetadata(found)) continue
            if(best==null || found.versionCode!=null && found.versionCode>(best.versionCode?:0))best=found
        }
        best
    }
    suspend fun download(release:PublishedApk, progress:(Float)->Unit):File=withContext(Dispatchers.IO){
        dir.mkdirs();check(dir.usableSpace>release.bytes+32_000_000);val partial=File.createTempFile("update-",".part.apk",dir)
        try{
            val hash=MessageDigest.getInstance("SHA-256");var size=0L
            get(release.url,transfers).use{r->r.body.byteStream().use{input->partial.outputStream().use{out->val bytes=ByteArray(65536);while(true){ensureActive();val n=input.read(bytes);if(n<0)break;size+=n;check(size<=release.bytes);hash.update(bytes,0,n);out.write(bytes,0,n);progress(size.toFloat()/release.bytes)}}}}
            ensureActive();check(size==release.bytes);val actual=hash.digest().joinToString(""){"%02x".format(it)};check(release.digest==null||actual==release.digest)
            progress(1f);check(verifyArchive(partial,release.versionCode));if(apk.exists())check(apk.delete());check(partial.renameTo(apk));apk
        }finally{partial.delete()}
    }
    @Suppress("DEPRECATION") fun verifyArchive(file:File, expected:Long? = null):Boolean=runCatching{
        val archive=context.packageManager.getPackageArchiveInfo(file.absolutePath,infoFlags())?:return@runCatching false
        if(expected != null && code(archive) != expected) return@runCatching false
        val current=installed();ReleasePolicy.compatible(current.packageName,archive.packageName,code(current),code(archive),certs(current),certs(archive))
    }.getOrDefault(false)
    fun validFile(release: PublishedApk): Boolean {
        if (!offers(release) || !apk.isFile || apk.length() != release.bytes) return false
        val hash = MessageDigest.getInstance("SHA-256")
        apk.inputStream().use { input ->
            val buffer = ByteArray(65536)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                hash.update(buffer, 0, read)
            }
        }
        return hash.digest().joinToString("") { "%02x".format(it) } == release.digest &&
            verifyArchive(apk, release.versionCode)
    }
    fun cleanPartial() { dir.listFiles()?.filter { it.name.endsWith(".part.apk") }?.forEach { it.delete() } }

    fun install(release: PublishedApk):Boolean{
        check(validFile(release))
        val file = apk
        if(!context.packageManager.canRequestPackageInstalls()){
            // Some TVs have only the whole list of apps, or keep it under Security.
            val pages = listOf(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:${context.packageName}")),
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES), Intent(Settings.ACTION_SECURITY_SETTINGS), Intent(Settings.ACTION_SETTINGS))
            for (page in pages) try { context.startActivity(page.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return false } catch (_: android.content.ActivityNotFoundException) {}
            return false
        }
        val uri=FileProvider.getUriForFile(context,"${context.packageName}.share",file)
        context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK));return true
    }
    fun schedule(enabled:Boolean){
        prefs.edit().putBoolean("auto",enabled).apply()
        val manager=WorkManager.getInstance(context)
        if (!enabled) {
            manager.cancelUniqueWork("bitprism-release-check")
            context.getSystemService(NotificationManager::class.java).cancel(813)
            return
        }
        val request=PeriodicWorkRequestBuilder<ReleaseCheckWorker>(24,TimeUnit.HOURS).setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).setRequiresBatteryNotLow(true).build()).setBackoffCriteria(BackoffPolicy.EXPONENTIAL,1,TimeUnit.HOURS).build()
        manager.enqueueUniquePeriodicWork("bitprism-release-check",ExistingPeriodicWorkPolicy.KEEP,request)
    }
}

class ReleaseCheckWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params){
    override suspend fun doWork():Result {
        val coordinator = UpdateCoordinator.get(applicationContext)
        val u=coordinator.api
        if(!u.prefs.getBoolean("auto",true))return Result.success()
        return try {
            val release=coordinator.check(false)?:return Result.success();val code=release.versionCode?:return Result.success()
            // Never notify solely from an untrusted tag or unverified release name.
            if(!coordinator.due(release)||!u.matchesMetadata(release)||code<=u.prefs.getLong("notified",0))return Result.success()
            if(Build.VERSION.SDK_INT>=33 && applicationContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return Result.success()
            val nm=applicationContext.getSystemService(NotificationManager::class.java)
            if(!nm.areNotificationsEnabled())return Result.success()
            nm.createNotificationChannel(NotificationChannel("bitprism-updates",tr(R.string.bp_updates),NotificationManager.IMPORTANCE_DEFAULT))
            val launch=applicationContext.packageManager.getLaunchIntentForPackage(applicationContext.packageName)?:return Result.success()
            launch.putExtra("showUpdate",true)
            val pending=PendingIntent.getActivity(applicationContext,813,launch,PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            nm.notify(813,NotificationCompat.Builder(applicationContext,"bitprism-updates").setSmallIcon(android.R.drawable.stat_sys_download_done).setContentTitle(tr(R.string.bp_update_available)).setContentText(release.tag).setContentIntent(pending).setAutoCancel(true).build())
            u.prefs.edit().putLong("notified",code).apply();Result.success()
        }catch(e:CancellationException){throw e}catch(_:Exception){if(runAttemptCount<3)Result.retry()else Result.success()}
    }
}
