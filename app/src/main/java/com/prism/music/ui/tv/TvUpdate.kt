package com.prism.music.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.prism.music.R
import com.prism.music.data.update.Phase
import com.prism.music.data.update.UpdateCoordinator
import com.prism.music.data.update.UpdateState
import com.prism.music.tr
import com.prism.music.ui.theme.PrismIcons

/** How the update is going, in a line. */
private fun UpdateState.line(): String? = when (phase) {
    Phase.DOWNLOADING -> "${tr(R.string.download_progress)} $progress%"
    Phase.CHECKING, Phase.VERIFYING -> tr(R.string.checking)
    Phase.READY -> tr(if (denied) R.string.bp_update_permission else R.string.bp_update_verified)
    Phase.INSTALLING -> tr(R.string.installing_prism, release?.tag.orEmpty())
    Phase.ERROR -> tr(if (release == null) R.string.bp_update_failed else R.string.bp_update_rejected)
    Phase.AVAILABLE -> release?.let { tr(R.string.bp_update_size, it.tag, it.bytes / 1_000_000) }
    Phase.IDLE -> null
}

/** Settings → About on the TV: whether BitPrism looks for updates, and looking now. */
@Composable
internal fun tvUpdateRows(): List<TvSettingRow> {
    val updates = UpdateCoordinator.get(LocalContext.current)
    val state by updates.state.collectAsState()
    var auto by remember { mutableStateOf(updates.auto) }
    val checked = updates.api.prefs.getLong("checked", 0) > 0
    return listOf(
        TvSettingRow(
            TvSetting(tr(R.string.bp_update_auto), on = auto, info = tr(R.string.bp_update_auto_detail)),
            TvSettingAction.Flip({ auto = it; updates.setAuto(it); if (it) updates.resume() }, auto),
        ),
        TvSettingRow(
            TvSetting(tr(R.string.bp_update_check), state.line() ?: if (checked) tr(R.string.bp_update_none) else null),
            TvSettingAction.Run { if (state.release != null) updates.reopen() else if (!state.busy) updates.manual() },
        ),
    )
}

/**
 * A newer BitPrism on the TV: its version and size, and Update or Later, over a top-level place ([allowed], its focus key [under]). The
 * download carries on with the panel closed; Back is Later.
 */
@Composable
internal fun TvUpdatePanel(allowed: Boolean, under: String) {
    val updates = UpdateCoordinator.get(LocalContext.current)
    val state by updates.state.collectAsState()
    val release = state.release ?: return
    if (!allowed || !state.show) return
    val memory = LocalTvFocusMemory.current
    // Its own focus while it's open, and the place's again after it.
    remember { memory.lastFocused.remove(SCREEN); memory.opening(SCREEN); true }
    DisposableEffect(Unit) { onDispose { memory.opening(under) } }
    HoldsAmbient()
    BackHandler { updates.later() }
    CompositionLocalProvider(LocalTvScreen provides SCREEN) {
        Box(Modifier.fillMaxSize().tvHoldsFocus()) {
            val act = when (state.phase) {
                Phase.DOWNLOADING -> TvAction(tr(R.string.cancel), PrismIcons.Close) { updates.cancel() }
                Phase.READY -> TvAction(tr(R.string.bp_update_install), PrismIcons.Check) { updates.install() }
                Phase.ERROR -> TvAction(tr(R.string.try_again), PrismIcons.Download) { updates.download() }
                Phase.AVAILABLE -> TvAction(tr(R.string.update), PrismIcons.Download) { updates.download() }
                // Checking the file, or Android's installer opening: the button stays put, so focus does too.
                else -> TvAction(tr(R.string.checking), PrismIcons.Download) {}
            }
            TvActionPanel(
                tr(R.string.prism_is_available, release.tag),
                listOf(act, TvAction(tr(R.string.later), PrismIcons.Close) { updates.later() }),
                note = state.line(),
            )
        }
    }
}

private const val SCREEN = "update"
