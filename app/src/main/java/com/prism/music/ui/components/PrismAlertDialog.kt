package com.prism.music.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.prism.music.ui.theme.LocalAppSettings
import kotlinx.coroutines.launch

/** The shared alert wrapper has one rounded material and no whole-window blur lease. */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun PrismAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
) {
    CountsAsOpenWindow()
    val settings = LocalAppSettings.current
    val maxHeight = (LocalConfiguration.current.screenHeightDp.dp - 80.dp).coerceAtLeast(120.dp)
    val scope = rememberCoroutineScope()
    val dismiss by rememberUpdatedState(onDismissRequest)
    val progress = remember { Animatable(if (settings.reduceMotion) 1f else 0f) }
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(settings.reduceMotion) { if (!closing) {
        if (settings.reduceMotion) progress.snapTo(1f) else progress.animateTo(1f, tween(180))
    } }
    BasicAlertDialog(onDismissRequest = {
        if (!closing) {
            closing = true
            scope.launch {
                if (settings.reduceMotion) progress.snapTo(0f) else progress.animateTo(0f, tween(150))
                dismiss()
            }
        }
    }) {
        PrismMenuSurface(RoundedCornerShape(28.dp), MaterialTheme.colorScheme.surfaceContainerLow,
            Modifier.graphicsLayer { alpha = progress.value; scaleX = .96f + .04f * progress.value; scaleY = scaleX }) {
            Column(Modifier.fillMaxWidth().heightIn(max = maxHeight).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                title?.let { ProvideTextStyle(MaterialTheme.typography.headlineSmall) { it() } }
                text?.let { body -> androidx.compose.foundation.layout.Box(Modifier.weight(1f, fill = false)) { ProvideTextStyle(MaterialTheme.typography.bodyMedium) { body() } } }
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    dismissButton?.invoke()
                    confirmButton()
                }
            }
        }
    }
}
