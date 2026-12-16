package com.prism.music.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.MenuItemColors
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.prism.music.ui.theme.LocalAppSettings

/** Anchor-aware, focusable popup. No Material rectangle or second background is drawn. */
@Composable
internal fun PrismDropdownMenu(expanded: Boolean, onDismissRequest: () -> Unit,
                               modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val state = remember { MutableTransitionState(false) }
    state.targetState = expanded
    val reduceMotion = LocalAppSettings.current.reduceMotion
    val density = LocalDensity.current
    val shadowPadding = 12.dp
    val inset = with(density) { shadowPadding.roundToPx() }
    val origin = remember { mutableStateOf(TransformOrigin.Center) }
    val position = remember(inset) {
        object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize,
                                           layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
                val (x, y) = MenuPlacement.position(anchorBounds.left, anchorBounds.top,
                    anchorBounds.right, anchorBounds.bottom, windowSize.width, windowSize.height,
                    popupContentSize.width, popupContentSize.height, inset, layoutDirection == LayoutDirection.Rtl)
                val (px, py) = MenuPlacement.pivot(anchorBounds.left, anchorBounds.top, anchorBounds.right,
                    anchorBounds.bottom, x, y, popupContentSize.width, popupContentSize.height, inset)
                val pivot = TransformOrigin(px, py)
                if (origin.value != pivot) origin.value = pivot
                return IntOffset(x, y)
            }
        }
    }
    val maxHeight = (LocalConfiguration.current.screenHeightDp.dp - 64.dp - shadowPadding * 2).coerceAtLeast(48.dp)
    if (state.currentState || state.targetState) {
        CountsAsOpenWindow()
        Popup(popupPositionProvider = position, onDismissRequest = onDismissRequest,
            properties = PopupProperties(focusable = true)) {
            AnimatedVisibility(visibleState = state,
                enter = if (reduceMotion) EnterTransition.None else fadeIn(tween(140)) + scaleIn(tween(180), initialScale = .94f, transformOrigin = origin.value),
                exit = if (reduceMotion) ExitTransition.None else fadeOut(tween(120)) + scaleOut(tween(120), targetScale = .94f, transformOrigin = origin.value)) {
                Box(Modifier.padding(shadowPadding)) {
                    PrismMenuSurface(RoundedCornerShape(30.dp), MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = modifier.widthIn(min = 112.dp, max = 280.dp).width(IntrinsicSize.Max), elevation = 12.dp) {
                        Column(Modifier.heightIn(max = maxHeight).verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
                            content = content)
                    }
                }
            }
        }
    }
}

/** Keep Material semantics, keyboard and accessibility behavior, but clip each ripple to the shared row shape. */
@Composable
internal fun PrismDropdownMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    colors: MenuItemColors = MenuDefaults.itemColors(),
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp),
    interactionSource: MutableInteractionSource? = null,
) {
    androidx.compose.material3.DropdownMenuItem(text, onClick,
        modifier.padding(horizontal = 4.dp).clip(RoundedCornerShape(14.dp)),
        leadingIcon, trailingIcon, enabled, colors, contentPadding, interactionSource)
}
