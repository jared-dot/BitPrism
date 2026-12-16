package com.prism.music.ui.components

import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.prism.music.ui.theme.LocalAppSettings
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first

/** Non-observable layout coordinates. A row's scroll does not recompose the menu owner. */
class TrackMenuAnchor {
    var row: IntRect? = null
    var button: IntRect? = null
}
internal fun Rect.menuRect(): IntRect? = if (isEmpty || !left.isFinite() || !top.isFinite() || !right.isFinite() || !bottom.isFinite()) null
    else IntRect(left.roundToInt(), top.roundToInt(), right.roundToInt(), bottom.roundToInt()).takeIf { it.width > 0 && it.height > 0 }
/** Capture layout bounds without making scrolling/repositioning a Compose state update. */
internal fun Modifier.captureMenuBounds(record: (IntRect?) -> Unit): Modifier =
    onGloballyPositioned { record(it.boundsInWindow().menuRect()) }

internal val LocalAnchoredActionMenu = compositionLocalOf { false }

/** Shared placement calculation in window pixels. Prefer below an anchor, then above, then clamp.
 * Long menus stay within the visible window; they never force the content outside the scrollable viewport. */
internal object TrackMenuPlacement {
    data class Placement(val x: Int, val y: Int, val pivotX: Float, val pivotY: Float)
    fun isAnchorVisible(left: Int, top: Int, right: Int, bottom: Int, width: Int, height: Int): Boolean =
        right > left && bottom > top && right > 0 && bottom > 0 && left < width && top < height

    fun isParentAnchor(left: Int, top: Int, right: Int, bottom: Int, width: Int, height: Int): Boolean =
        isAnchorVisible(left, top, right, bottom, width, height) && right - left < width && bottom - top < height / 2

    fun place(left: Int, top: Int, right: Int, bottom: Int, width: Int, height: Int,
              popupWidth: Int, popupHeight: Int, inset: Int, rtl: Boolean): Placement {
        val maxX = (width - popupWidth - inset).coerceAtLeast(inset)
        val maxY = (height - popupHeight - inset).coerceAtLeast(inset)
        val x = (if (rtl) left else right - popupWidth).coerceIn(inset, maxX)
        val below = bottom + inset
        val above = top - popupHeight - inset
        val y = (if (below <= maxY) below else if (above >= inset) above else if (height-bottom >= top) below else above).coerceIn(inset, maxY)
        val px = ((left + (right-left)*.5f - x) / popupWidth.coerceAtLeast(1)).coerceIn(0f,1f)
        val py = ((top + (bottom-top)*.5f - y) / popupHeight.coerceAtLeast(1)).coerceIn(0f,1f)
        return Placement(x,y,px,py)
    }
}

/** Floating track actions keep the same renderer, source, menu settings, semantics and action callbacks.
 * Only the placement/transition differs from a full workflow sheet. The optional anchor is captured
 * when opening, so a scrolling list cannot drag an already open menu around the screen. */
@Composable
internal fun AnchoredActionMenu(anchor: IntRect?, onDismiss: () -> Unit, surface: Color,
    content: @Composable ColumnScope.(close: (then: () -> Unit) -> Unit) -> Unit) {
    CountsAsOpenWindow()
    val settings = LocalAppSettings.current
    val reduce = settings.reduceMotion
    val density = LocalDensity.current
    val inset = with(density) { 12.dp.roundToPx() }
    val safeHeight = (LocalConfiguration.current.screenHeightDp.dp - 48.dp).coerceAtLeast(96.dp)
    val width = (LocalConfiguration.current.screenWidthDp.dp * .64f).coerceIn(216.dp, 320.dp)
        .coerceAtMost((LocalConfiguration.current.screenWidthDp.dp - 32.dp).coerceAtLeast(96.dp))
    val state = remember { MutableTransitionState(false).apply { targetState = true } }
    var closing by remember { mutableStateOf(false) }
    val dismiss by rememberUpdatedState(onDismiss)
    val close: (() -> Unit) -> Unit = { selected ->
        // Commit the first choice on the click itself. Removing the anchor can dispose
        // this popup before its transition finishes, cancelling any pending effects.
        if (!closing) {
            closing = true
            state.targetState = false
            selected()
        }
    }
    LaunchedEffect(closing) {
        if (closing) {
            snapshotFlow { state.isIdle && !state.currentState }.first { it }
            dismiss()
        }
    }
    val pivot = remember { mutableStateOf(TransformOrigin(.9f, .9f)) }
    val position = remember(anchor, inset) {
        object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
                // Use the caller's measured control; for inline popup callers use Compose's own
                // measured parent if it is a real, bounded anchor rather than the whole viewport.
                val measured = anchorBounds.takeIf {
                    TrackMenuPlacement.isParentAnchor(it.left,it.top,it.right,it.bottom,windowSize.width,windowSize.height)
                }
                val explicit = anchor?.takeIf {
                    TrackMenuPlacement.isAnchorVisible(it.left,it.top,it.right,it.bottom,windowSize.width,windowSize.height)
                }
                val rect = explicit ?: measured ?: IntRect(windowSize.width-inset*2,windowSize.height-inset*2,windowSize.width-inset,windowSize.height-inset)
                val p = TrackMenuPlacement.place(rect.left,rect.top,rect.right,rect.bottom,windowSize.width,windowSize.height,popupContentSize.width,popupContentSize.height,inset,layoutDirection == LayoutDirection.Rtl)
                val next = TransformOrigin(p.pivotX,p.pivotY)
                if (pivot.value != next) pivot.value = next
                return IntOffset(p.x,p.y)
            }
        }
    }
    Popup(popupPositionProvider = position, onDismissRequest = { close {} }, properties = PopupProperties(focusable = true)) {
        AnimatedVisibility(visibleState = state,
            enter = if (reduce) EnterTransition.None else fadeIn(tween(150)) + scaleIn(tween(210,easing=FastOutSlowInEasing), initialScale=.88f,transformOrigin=pivot.value),
            exit = if (reduce) ExitTransition.None else fadeOut(tween(135)) + scaleOut(tween(170,easing=FastOutSlowInEasing), targetScale=.88f,transformOrigin=pivot.value)) {
            BoxWithConstraints(Modifier.padding(4.dp)) {
                // Popup constraints reflect the current available window (including resized panes).
                // Keep both dimensions inside those constraints before placing the glass surface.
                val availableWidth = minOf(width, (maxWidth - 24.dp).coerceAtLeast(1.dp))
                val availableHeight = minOf(safeHeight, (maxHeight - 24.dp).coerceAtLeast(1.dp))
                PrismMenuSurface(RoundedCornerShape(28.dp), surface, Modifier.width(availableWidth), elevation = 10.dp) {
                    CompositionLocalProvider(LocalAnchoredActionMenu provides true) {
                        Column(Modifier.fillMaxWidth().heightIn(max=availableHeight).verticalScroll(rememberScrollState()).padding(vertical=10.dp)) {
                            content(close)
                        }
                    }
                }
            }
        }
    }
}
