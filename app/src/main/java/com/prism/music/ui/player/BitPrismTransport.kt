package com.prism.music.ui.player

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.isFinished
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.prism.music.ui.theme.LocalAppSettings
import com.prism.music.ui.theme.PrismIcons

/** Draw both halves of a play triangle and continuously interpolate to the two pause bars. */
@Composable
internal fun PlayPauseMotion(playing: Boolean, description: String?, modifier: Modifier, tint: Color) {
    val reduced = LocalAppSettings.current.reduceMotion
    val fraction = animateFloatAsState(if (playing) 1f else 0f, if (reduced) snap() else tween(180, easing = FastOutSlowInEasing), label = "transportMorph")
    val path = remember { Path() }
    Canvas(modifier.then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)) {
        val t = fraction.value.coerceIn(0f, 1f)
        fun point(ax: Float, ay: Float, bx: Float, by: Float) = Offset((ax + (bx - ax) * t) * size.width, (ay + (by - ay) * t) * size.height)
        fun polygon(a: Offset, b: Offset, c: Offset, d: Offset) {
            path.reset(); path.moveTo(a.x, a.y); path.lineTo(b.x, b.y); path.lineTo(c.x, c.y); path.lineTo(d.x, d.y); path.close()
            drawPath(path, tint)
        }
        polygon(point(.28f,.12f,.27f,.14f), point(.53f,.27f,.44f,.14f), point(.53f,.73f,.44f,.86f), point(.28f,.88f,.27f,.86f))
        polygon(point(.53f,.27f,.57f,.14f), point(.86f,.50f,.74f,.14f), point(.86f,.50f,.74f,.86f), point(.53f,.73f,.57f,.86f))
    }
}

/** Reference-derived 600ms conveyor. The actual click handler remains the only playback command. */
@Composable
internal fun SkipMotion(icon: ImageVector, description: String?, pulse: Int, modifier: Modifier, tint: Color) {
    val reduced = LocalAppSettings.current.reduceMotion
    var cycles by remember { mutableStateOf(AnimationState(0f)) }
    var consumed by remember { mutableIntStateOf(pulse) }
    var target by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(pulse, reduced) {
        if (consumed != pulse) {
            target = SkipConveyor.target(cycles.value, target)
            consumed = pulse
        }
        if (reduced) { cycles = AnimationState(target); return@LaunchedEffect }
        val animation = cycles
        val distance = target - animation.value
        if (distance > 0f) {
            val continuing = !animation.isFinished
            val velocity = if (continuing && animation.velocity > 0f) animation.velocity else distance * 1000f / SkipConveyor.DURATION_MS
            val duration = minOf(SkipConveyor.DURATION_MS, (2f * distance * 1000f / velocity).toInt()).coerceAtLeast(1)
            val slope = (velocity * duration / (distance * 1000f)).coerceIn(0f, 2f)
            animation.animateTo(target, tween(duration, easing = Easing { x ->
                (slope - 1f)*x*x*x + 2f*(1f-slope)*x*x + slope*x
            }), sequentialAnimation = continuing)
        }
    }
    val double = icon == PrismIcons.Forward || icon == PrismIcons.Backward
    val backward = icon == PrismIcons.Backward || icon == PrismIcons.Previous
    // Exact two rounded contours from supplied BitChord ic_player_next.xml (960 viewport).
    // Cache paths; no per-frame Path construction or touch-indicator circle.
    val rear = remember { PathParser().parsePathString("M144.5,207.9 L462.0,434.4 A56,56 0 0 1 462.0,525.6 L144.5,752.1 A56,56 0 0 1 55.9,706.5 L55.9,253.5 A56,56 0 0 1 144.5,207.9 Z").toPath() }
    val front = remember { PathParser().parsePathString("M563.7,207.9 L881.3,434.4 A56,56 0 0 1 881.3,525.6 L563.7,752.1 A56,56 0 0 1 475.2,706.5 L475.2,253.5 A56,56 0 0 1 563.7,207.9 Z").toPath() }
    val rearCenter = remember(rear) { rear.getBounds().center }
    val frontCenter = remember(front) { front.getBounds().center }
    val legacyPath = remember { Path() }
    Canvas(modifier.then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)) {
        val progress = if (reduced) 0f else cycles.value % 1f
        scale(scaleX = if (backward) -1f else 1f, scaleY = 1f, pivot = center) {
            if (double) scale(size.width / 960f, size.height / 960f, pivot = Offset.Zero) {
                if (progress == 0f || progress >= SkipConveyor.SETTLED) {
                    drawPath(rear, tint); drawPath(front, tint)
                } else {
                    val pose = SkipConveyor.pose(progress)
                    if (pose.frontScale > 0f) scale(pose.frontScale, pivot = frontCenter) { drawPath(front, tint, alpha = pose.frontAlpha) }
                    translate((frontCenter.x - rearCenter.x) * pose.travel, 0f) { drawPath(rear, tint) }
                    if (pose.newScale > 0f) scale(pose.newScale, pivot = rearCenter) { drawPath(rear, tint, alpha = pose.newScale) }
                }
            } else {
                // The optional traditional skip-track style remains selectable in expanded Now Playing.
                val t = 1f - kotlin.math.abs(2f*progress-1f)
                val x = size.width*(.16f + .12f*t)
                legacyPath.reset(); legacyPath.moveTo(x,size.height*.16f)
                legacyPath.lineTo(x+size.width*.43f,size.height*.5f)
                legacyPath.lineTo(x,size.height*.84f); legacyPath.close()
                drawPath(legacyPath,tint)
                drawRoundRect(tint, topLeft=Offset(size.width*(.76f-.30f*t),size.height*.16f),
                    size=androidx.compose.ui.geometry.Size(size.width*.10f*(1f-t),size.height*.68f),
                    cornerRadius=androidx.compose.ui.geometry.CornerRadius(size.width*.025f),alpha=1f-t)
            }
        }
    }
}
