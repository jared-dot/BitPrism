package com.prism.music.ui.screens

import com.prism.music.R
import com.prism.music.tr
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

internal data class VoiceSearchUi(val listening: Boolean, val level: Float, val message: String?, val toggle: () -> Unit)

@Composable
internal fun rememberVoiceSearch(onText: (String) -> Unit): VoiceSearchUi {
    val context = LocalContext.current
    val text by rememberUpdatedState(onText)
    var listening by remember { mutableStateOf(false) }
    var level by remember { mutableFloatStateOf(0f) }
    var message by remember { mutableStateOf<String?>(null) }
    val recognizer = remember { arrayOfNulls<SpeechRecognizer>(1) }
    fun stop() {
        val old = recognizer[0]; recognizer[0] = null
        old?.cancel(); old?.destroy()
        listening = false; level = 0f
    }
    fun start() {
        stop(); message = null
        if (!SpeechRecognizer.isRecognitionAvailable(context)) { message = tr(R.string.speech_recognition_is_unavailable); return }
        try {
            val engine = SpeechRecognizer.createSpeechRecognizer(context)
            recognizer[0] = engine
            engine.setRecognitionListener(object : RecognitionListener {
                private fun active() = recognizer[0] === engine
                override fun onReadyForSpeech(params: Bundle?) { if (active()) listening = true }
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) { if (active()) level = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f) }
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() { if (active()) level = 0f }
                override fun onError(error: Int) { if (active()) { stop(); message = if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) tr(R.string.no_speech_recognized_tap_to_retry) else tr(R.string.voice_search_failed_tap_to_retry, error) } }
                override fun onResults(results: Bundle?) { if (active()) { results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let(text); stop() } }
                override fun onPartialResults(partialResults: Bundle?) { if (active()) partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let(text) }
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
            listening = true
            engine.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            })
        } catch (_: Exception) { stop(); message = tr(R.string.voice_recognition_unavailable_tap_to_retry) }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) start() else message = tr(R.string.microphone_permission_is_needed_for_voice)
    }
    DisposableEffect(Unit) { onDispose { stop() } }
    return VoiceSearchUi(listening, level, message) {
        if (listening) stop()
        else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start()
        else permission.launch(Manifest.permission.RECORD_AUDIO)
    }
}
