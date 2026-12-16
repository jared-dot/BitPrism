package com.prism.music.ui.screens.settings

import androidx.compose.runtime.*
import com.prism.music.R
import com.prism.music.tr
import com.prism.music.data.ModelStore
import com.prism.music.playback.neural.NeuralQuality
import com.prism.music.playback.neural.NeuralStatus
import com.prism.music.ui.theme.LocalContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
internal fun NeuralMixRows() {
    val c = LocalContainer.current
    val neural = c.mixTempo.neural
    val quality by neural.quality.collectAsState()
    val status by neural.status.collectAsState()
    val four by neural.fourReady.collectAsState()
    val progress by neural.download.collectAsState()
    val failed by neural.failure.collectAsState()
    val models by c.models.states.collectAsState()
    val runtime = ModelStore.Model.singRuntime()
    val two = runtime != null && models[runtime] == ModelStore.State.Ready && models[ModelStore.Model.SING_MODEL] == ModelStore.State.Ready
    val scope = rememberCoroutineScope()
    var job by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(neural) { neural.refreshModels() }
    fun label(mode: NeuralQuality) = tr(when(mode) {
        NeuralQuality.OFF -> R.string.bp_neural_off
        NeuralQuality.AUTO -> R.string.bp_neural_auto
        NeuralQuality.TWO -> R.string.bp_neural_two
        NeuralQuality.FOUR -> R.string.bp_neural_four
    })
    PickListRow(tr(R.string.bp_neural_mode), NeuralQuality.entries, quality, ::label,
        info = tr(R.string.bp_neural_detail), changed = quality != NeuralQuality.OFF) { neural.setQuality(it) }
    val detail = tr(when(status) {
        NeuralStatus.IDLE -> R.string.bp_neural_idle
        NeuralStatus.PREPARING -> R.string.bp_neural_preparing
        NeuralStatus.READY_TWO -> R.string.bp_neural_ready_two
        NeuralStatus.READY_FOUR -> R.string.bp_neural_ready_four
        NeuralStatus.FALLBACK -> R.string.bp_neural_fallback
    })
    LinkRow(tr(R.string.bp_neural_install_two), value = if(two) tr(R.string.bp_model_ready) else null,
        info = detail, enabled = runtime != null && progress == null && job?.isActive != true, action = true) {
        job = scope.launch { neural.installModels(false) }
    }
    LinkRow(tr(R.string.bp_neural_install_four), value = progress?.let { "${(it*100).toInt()}%" } ?: if(four) tr(R.string.bp_model_ready) else null,
        info = if(failed) tr(R.string.bp_model_failed) else tr(R.string.bp_neural_storage), enabled = runtime != null && progress == null && job?.isActive != true, action = true) {
        job = scope.launch { neural.installModels(true) }
    }
    if(progress != null || job?.isActive == true) LinkRow(tr(R.string.cancel), action = true) { job?.cancel() }
    if(four && progress == null) LinkRow(tr(R.string.bp_remove_four), action = true) { scope.launch { neural.clearFourModels() } }
}
