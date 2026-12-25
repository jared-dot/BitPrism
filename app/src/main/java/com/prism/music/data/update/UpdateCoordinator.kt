package com.prism.music.data.update

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

internal enum class Phase { IDLE, CHECKING, AVAILABLE, DOWNLOADING, VERIFYING, READY, INSTALLING, ERROR }
internal data class UpdateState(val phase: Phase = Phase.IDLE, val release: PublishedApk? = null,
    val progress: Int = 0, val show: Boolean = false, val denied: Boolean = false) {
    val busy get() = phase in setOf(Phase.CHECKING, Phase.DOWNLOADING, Phase.VERIFYING, Phase.INSTALLING)
}

internal class UpdateCoordinator(
    private val app: Context,
    val api: ReleaseUpdate = ReleaseUpdate(app),
    private val fetch: suspend () -> PublishedApk? = { api.checkForUpdate() },
    private val canInstall: () -> Boolean = { app.packageManager.canRequestPackageInstalls() },
    private val launchInstaller: (PublishedApk) -> Boolean = api::install,
) {
    companion object {
        @Volatile private var instance: UpdateCoordinator? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: UpdateCoordinator(context.applicationContext).also { instance = it }
        }
        const val DAY = 86_400_000L
        const val HOUR = 3_600_000L
        /** Without a connection nothing was asked, so this is soon enough to try again. */
        const val OFFLINE_RETRY = 600_000L
        /** Whether opening BitPrism asks GitHub: not more than once an hour. */
        fun stale(now: Long, checked: Long, retry: Long) =
            now >= retry && (checked == 0L || now - checked !in 0 until HOUR)
    }

    private val prefs = api.prefs
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private var transfer: Job? = null
    val state = MutableStateFlow(UpdateState())
    val auto get() = prefs.getBoolean("auto", true)
    /** Without the daily background check (a TV has no notifications to say it in). */
    fun setAuto(on: Boolean) = prefs.edit().putBoolean("auto", on).apply()
    private val restored = scope.async {
        api.cleanPartial()
        val saved = prefs.getString("release", null) ?: return@async
        val release = runCatching { Json.decodeFromString<PublishedApk>(saved) }
            .getOrNull()?.takeIf { api.offers(it) }
        if (release != null) {
            val ready = runCatching { api.validFile(release) }.getOrDefault(false)
            state.value = UpdateState(if (ready) Phase.READY else Phase.AVAILABLE, release)
        } else {
            // Installed by now: the file is only taking up space.
            prefs.edit().remove("release").apply()
            api.apk.delete()
        }
    }

    fun due(r: PublishedApk) = auto && (prefs.getLong("laterCode", 0) != r.key ||
        System.currentTimeMillis() >= prefs.getLong("later", 0))

    fun later() {
        val r = state.value.release ?: return
        prefs.edit().putLong("laterCode", r.key).putLong("later", System.currentTimeMillis() + DAY).apply()
        state.update { it.copy(show = false) }
    }

    fun channel(pre: Boolean) {
        prefs.edit().putBoolean("prerelease", pre).remove("release").remove("checked").apply()
        state.value = UpdateState()
    }

    /** Android only lets an app open the installer while it's on screen. */
    @Volatile private var inFront = false

    fun leave() { inFront = false }

    /**
     * On every return to the app (Android can keep it running for days): what was found earlier is there at once, and
     * GitHub is asked again after an hour. The check is a few KB, so mobile data and a low battery don't hold it back.
     */
    fun resume(notification: Boolean = false) {
        inFront = true
        scope.launch {
            restored.await()
            val current = state.value
            if (current.phase == Phase.INSTALLING) state.update { it.copy(phase = Phase.READY) }
            if (current.release != null && prefs.contains("permissionVersion") && prefs.getLong("permissionVersion", 0) == current.release.key) {
                prefs.edit().remove("permissionVersion").apply()
                state.update { it.copy(show = true, denied = !canInstall()) }
                if (canInstall()) install()
                return@launch
            }
            if (!auto || current.busy) return@launch
            val network = app.getSystemService(ConnectivityManager::class.java)
            val online = network.getNetworkCapabilities(network.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            if (online) runCatching { check(false) }
            state.update { if (it.release != null && (notification || due(it.release))) it.copy(show = true) else it }
        }
    }

    fun manual() { scope.launch { runCatching { check(true) } } }

    suspend fun check(manual: Boolean): PublishedApk? {
        restored.await()
        val requested = System.currentTimeMillis()
        if (state.value.busy) return null
        return lock.withLock {
            val old = state.value
            val last = prefs.getLong("checked", 0)
            if (old.busy || !manual && !auto) return@withLock null
            if (requested < prefs.getLong("limited", 0)) {
                if (manual) state.value = old.copy(phase = Phase.ERROR, show = false)
                return@withLock null
            }
            if (last >= requested || !manual && !stale(requested, last, prefs.getLong("retry", 0))) {
                if (manual && old.release != null) state.value = old.copy(show = true)
                return@withLock old.release
            }
            state.value = old.copy(phase = Phase.CHECKING)
            try {
                val found = fetch()
                prefs.edit().putLong("checked", System.currentTimeMillis()).putString("release", found?.let { Json.encodeToString(PublishedApk.serializer(), it) })
                    .remove("retry").remove("failures").apply()
                val phase = when {
                    found == null -> Phase.IDLE
                    found.digest == old.release?.digest && old.phase == Phase.READY -> Phase.READY
                    else -> Phase.AVAILABLE
                }
                state.value = UpdateState(phase, found, show = found != null && (manual || due(found)))
                found
            } catch (e: CancellationException) { state.value = old; throw e }
            catch (e: Exception) {
                val unreached = e is java.net.UnknownHostException || e is java.net.SocketException || e is java.net.SocketTimeoutException
                val failures = (prefs.getInt("failures", 0) + 1).coerceAtMost(6)
                prefs.edit().putInt("failures", failures).putLong("retry", requested + if (unreached) OFFLINE_RETRY else 900_000L shl failures).apply()
                state.value = if (manual) old.copy(phase = Phase.ERROR) else old
                throw e
            }
        }
    }

    fun reopen() { state.update { it.copy(show = it.release != null) } }

    fun cancel() = transfer?.cancel()
    fun download() {
        if (transfer?.isActive == true) return
        transfer = scope.launch {
            lock.withLock {
                val r = state.value.release ?: return@withLock
                if (state.value.busy || state.value.phase == Phase.READY) return@withLock
                state.value = UpdateState(Phase.DOWNLOADING, r, show = true)
                try {
                    api.download(r) { fraction ->
                        state.update { it.copy(phase = if (fraction >= 1f) Phase.VERIFYING else Phase.DOWNLOADING,
                            progress = (fraction * 100).toInt()) }
                    }
                    state.update { it.copy(phase = Phase.READY) }
                    // Straight on to Android's own question, if the window is still open.
                    if (state.value.show && inFront) install()
                } catch (e: CancellationException) {
                    state.update { it.copy(phase = Phase.AVAILABLE) }
                    throw e
                } catch (_: Exception) { state.update { it.copy(phase = Phase.ERROR) } }
            }
        }
    }

    fun install() {
        scope.launch {
            lock.withLock {
                val r = state.value.release ?: return@withLock
                if (state.value.phase != Phase.READY) return@withLock
                state.update { it.copy(phase = Phase.VERIFYING, denied = false) }
                try {
                    if (!canInstall()) prefs.edit().putLong("permissionVersion", r.key).commit()
                    state.update { it.copy(phase = Phase.INSTALLING) }
                    if (launchInstaller(r)) prefs.edit().remove("permissionVersion").apply()
                } catch (_: Exception) {
                    prefs.edit().remove("permissionVersion").apply()
                    state.update { it.copy(phase = Phase.ERROR) }
                }
            }
        }
    }
}
