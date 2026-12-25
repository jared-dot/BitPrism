package com.prism.music.ui.screens.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.currentStateAsState
import com.prism.music.BuildConfig
import com.prism.music.R
import com.prism.music.tr
import com.prism.music.data.update.*
import com.prism.music.ui.components.OpenWindows
import com.prism.music.ui.components.PrismAlertDialog

@Composable
internal fun ReleaseUpdateRows() {
    val coordinator = UpdateCoordinator.get(LocalContext.current)
    val state by coordinator.state.collectAsState()
    val api = coordinator.api
    var pre by remember { mutableStateOf(api.prefs.getBoolean("prerelease", false)) }
    var auto by remember { mutableStateOf(coordinator.auto) }
    SwitchRow(tr(R.string.bp_update_prerelease), pre, enabled = !state.busy) {
        pre = it
        coordinator.channel(it)
    }
    SwitchRow(tr(R.string.bp_update_auto), auto, info = tr(R.string.bp_update_auto_detail)) {
        auto = it
        api.schedule(it)
        if (!it) coordinator.later() else coordinator.resume()
    }
    state.release?.let { release ->
        LinkRow(tr(R.string.bp_update_available), value = release.tag, action = true) { coordinator.reopen() }
    }
    val checked = api.prefs.getLong("checked", 0)
    val status = when {
        state.phase == Phase.ERROR -> R.string.bp_update_failed
        state.release != null -> R.string.bp_update_available
        checked > 0 -> R.string.bp_update_none
        else -> null
    }
    LinkRow(tr(R.string.bp_update_check), value = if (state.busy) tr(R.string.bp_update_working)
        else checked.takeIf { it > 0 }?.let { java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it)) },
        info = status?.let { tr(it) }, enabled = !state.busy, action = true) { coordinator.manual() }
}

@Composable
internal fun UpdatePopup(allowed: Boolean) {
    val coordinator = UpdateCoordinator.get(LocalContext.current)
    val state by coordinator.state.collectAsState()
    val release = state.release ?: return
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    val lifecycle by androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    var presented by remember(release.versionCode) { mutableStateOf(false) }
    val available = allowed && lifecycle == androidx.lifecycle.Lifecycle.State.RESUMED && (presented || OpenWindows.count == 0)
    LaunchedEffect(state.show, available) {
        if (!state.show) presented = false
        else if (available && !presented) {
            kotlinx.coroutines.delay(1000)
            presented = true
        }
    }
    if (!presented || !state.show || !available) return
    PrismAlertDialog(onDismissRequest = coordinator::later,
        title = { Text(tr(R.string.prism_is_available, release.tag)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("v${BuildConfig.VERSION_NAME} → " + tr(R.string.bp_update_size, release.tag, release.bytes / 1_000_000))
                when (state.phase) {
                    Phase.DOWNLOADING -> {
                        Text("${tr(R.string.download_progress)} ${state.progress}%")
                        com.prism.music.ui.components.PrismProgressBar({ state.progress / 100f }, Modifier.padding(vertical = 8.dp))
                    }
                    Phase.VERIFYING, Phase.CHECKING -> Text(tr(R.string.checking))
                    Phase.READY -> Text(tr(if (state.denied) R.string.bp_update_permission else R.string.bp_update_verified))
                    Phase.INSTALLING -> Text(tr(R.string.installing_prism, release.tag))
                    Phase.ERROR -> Text(tr(R.string.bp_update_rejected))
                    else -> Unit
                }
                Text(ReleasePolicy.plainNotes(release.notes), Modifier.padding(top = 12.dp))
                TextButton(onClick = { runCatching { uri.openUri(ReleasePolicy.page(release.tag)) } }) { Text(tr(R.string.bp_update_view)) }
            }
        },
        dismissButton = { TextButton(onClick = coordinator::later) { Text(tr(R.string.later)) } },
        confirmButton = {
            when (state.phase) {
                Phase.DOWNLOADING -> TextButton(onClick = { coordinator.cancel() }) { Text(tr(R.string.cancel)) }
                Phase.READY -> TextButton(onClick = coordinator::install) { Text(tr(R.string.bp_update_install)) }
                Phase.AVAILABLE, Phase.ERROR -> TextButton(onClick = coordinator::download) {
                    Text(tr(if (state.phase == Phase.ERROR) R.string.try_again else R.string.update))
                }
                else -> Unit
            }
        })
}
