package com.prism.music.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.prism.music.ui.theme.LocalAppSettings
import com.prism.music.ui.theme.PrismIcons

/** Draw both halves of a play triangle and continuously interpolate to the two pause bars. */
@Composable
internal fun PlayPauseMotion(playing: Boolean, description: String?, modifier: Modifier, tint: Color) {
    val reduced = LocalAppSettings.current.reduceMotion
    val fraction by animateFloatAsState(if (playing) 1f else 0f, if (reduced) snap() else tween(180, easing = FastOutSlowInEasing), label = "transportMorph")
    val path = remember { Path() }
    Canvas(modifier.then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)) {
        val t = fraction.coerceIn(0f, 1f)
        fun point(ax: Float, ay: Float, bx: Float, by: Float) = Offset((ax + (bx - ax) * t) * size.width, (ay + (by - ay) * t) * size.height)
        fun polygon(a: Offset, b: Offset, c: Offset, d: Offset) {
            path.reset(); path.moveTo(a.x, a.y); path.lineTo(b.x, b.y); path.lineTo(c.x, c.y); path.lineTo(d.x, d.y); path.close()
            drawPath(path, tint)
        }
        polygon(point(.28f,.12f,.27f,.14f), point(.53f,.27f,.44f,.14f), point(.53f,.73f,.44f,.86f), point(.28f,.88f,.27f,.86f))
        polygon(point(.53f,.27f,.57f,.14f), point(.86f,.50f,.74f,.14f), point(.86f,.50f,.74f,.86f), point(.53f,.73f,.57f,.86f))
    }
}

/** A tap immediately dispatches playback. A new pulse cancels the old animation, not the command. */
@Composable
internal fun SkipMotion(icon: ImageVector, description: String?, pulse: Int, modifier: Modifier, tint: Color) {
    val reduced = LocalAppSettings.current.reduceMotion
    val squeeze = remember { Animatable(0f) }
    LaunchedEffect(pulse, reduced) {
        if (pulse == 0 || reduced) squeeze.snapTo(0f)
        else {
            squeeze.animateTo(1f, tween(90, easing = FastOutSlowInEasing))
            squeeze.animateTo(0f, tween(150, easing = FastOutSlowInEasing))
        }
    }
    val double = icon == PrismIcons.Forward || icon == PrismIcons.Backward
    val backward = icon == PrismIcons.Backward || icon == PrismIcons.Previous
    val path = remember { Path() }
    if (!double) {
        // Preserve the selected single-triangle-with-bar style at rest.
        Icon(icon, description, modifier.graphicsLayer {
            translationX = size.width * (if (backward) -1 else 1) * .08f * squeeze.value
            scaleX = 1f - .12f * squeeze.value
        }, tint = tint)
        return
    }
    Canvas(modifier.then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)) {
        val t = squeeze.value.coerceIn(0f, 1f)
        scale(scaleX = if (backward) -1f else 1f, scaleY = 1f, pivot = center) {
            fun triangle(left: Float, opacity: Float) {
                val x = left * size.width
                path.reset(); path.moveTo(x, size.height * .16f)
                path.lineTo(x + size.width * .43f, size.height * .50f)
                path.lineTo(x, size.height * .84f); path.close()
                drawPath(path, tint, alpha = opacity)
            }
            triangle(.06f + .22f * t, 1f)
            triangle(.50f - .22f * t, 1f - t)
        }
    }
}
