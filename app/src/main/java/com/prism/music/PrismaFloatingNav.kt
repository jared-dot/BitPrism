package com.prism.music

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import dev.chrisbanes.haze.rememberHazeState
import dev.chrisbanes.haze.hazeSource
import com.prism.music.ui.theme.LocalHazeState
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.prism.music.data.prefs.AppSettings
import com.prism.music.ui.Routes
import com.prism.music.ui.theme.GlassSurface
import com.prism.music.ui.theme.PrismIcons
import kotlin.math.abs

/** Unclipped optical lens is a sibling of the glass capsule, never a child of its clipped surface. */
@Composable
internal fun PrismaFloatingTabs(tabs: List<Tab>, route: String?, height: Dp, compact: Float, settings: AppSettings,
                               tint: Color, onSelect: (String) -> Unit, onExpand: (() -> Unit)? = null,
                               compactTarget: Boolean = false, searchMorph: Float = 0f, searchInteractionBlocked: Boolean = false,
                               integratedSearch: Boolean = false, detachedSearchAlpha: Float = 0f, fullGroupWidth: Dp? = null) {
    val search = remember(tabs, integratedSearch) { if (integratedSearch) null else tabs.firstOrNull { it.route == Routes.SEARCH } }
    val main = remember(tabs, integratedSearch) { if (integratedSearch) tabs else tabs.filterNot { it.route == Routes.SEARCH } }
    val searching = search != null && route?.substringBefore('?') == Routes.SEARCH
    var previous by remember { mutableStateOf(main.firstOrNull()?.route) }
    LaunchedEffect(route, main) { main.firstOrNull { isSelected(it, route) }?.let { previous = it.route } }
    Row(Modifier.testTag(NAV_TABS_TAG).fillMaxWidth().height(maxOf(height, if (search != null) 64.dp else height)),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (main.isNotEmpty()) {
            val selected = main.indexOfFirst { isSelected(it, route) }
            val selectedTarget = main.indexOfFirst { it.route == previous }.coerceAtLeast(0)
            val actualTarget = if (selected >= 0) selected else selectedTarget
            var pressed by remember { mutableStateOf(false) }
            var dragging by remember { mutableStateOf(false) }
            var point by remember { mutableFloatStateOf(0f) }
            val currentSelect by rememberUpdatedState(onSelect)
            val morph = if (onExpand != null) compact.coerceIn(0f, 1f) else 0f
            val lensEnabled = morph < .01f && !compactTarget && !searchInteractionBlocked && searchMorph < .01f
            val canDrag by rememberUpdatedState(lensEnabled)
            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            val motion = remember(settings.reduceMotion) { if (settings.reduceMotion) snap<Float>() else spring<Float>(dampingRatio = .80f, stiffness = Spring.StiffnessMedium) }
            val immediate = remember { snap<Float>() }
            val center = animateFloatAsState(if (pressed) point else actualTarget.toFloat(), if (dragging) immediate else motion, label = "prismaLensCenter")
            val lift by remember(center, lensEnabled, settings.reduceMotion, pressed, actualTarget) {
                derivedStateOf { PrismaLens.shouldLift(lensEnabled, settings.reduceMotion, pressed, center.value, actualTarget) }
            }
            val expansion = animateFloatAsState(if (lift) 1f else 0f, motion, label = "prismaLensExpansion")
            val lensBackdrop = rememberHazeState()
            val localLensVisible by remember(expansion, lift) { derivedStateOf { lift || expansion.value > .015f } }
            val opticalLens = LocalHazeState.current != null && settings.liquidGlass &&
                com.prism.music.ui.theme.glassSamplesThePage(settings, com.prism.music.ui.components.LocalHiddenByPlayer.current.invoke())
            val movingGlass = opticalLens && localLensVisible && lensEnabled && !searching
            val lensPosition = remember(center) { derivedStateOf { if (dragging) point else center.value } }
            val deformation = remember { mutableFloatStateOf(0f) }
            // Sample motion only while a visible moving lens consumes it; no idle frame callbacks.
            LaunchedEffect(movingGlass, settings.reduceMotion) {
                if (movingGlass && !settings.reduceMotion) {
                    val model = PrismaLensDeformation()
                    try {
                        while (true) withFrameNanos { now ->
                            deformation.floatValue = model.update(lensPosition.value, now)
                        }
                    } finally { deformation.floatValue = 0f }
                } else deformation.floatValue = 0f
            }
            BoxWithConstraints(Modifier.weight(1f).height(height)) {
                val availableWidth = maxWidth
                CompositionLocalProvider(com.prism.music.ui.theme.LocalAdaptiveGlassDark provides com.prism.music.ui.theme.LocalAdaptiveGlassDark.current) {
                com.prism.music.ui.theme.AdaptiveGlassContent {
                val fixedGroup = integratedSearch && fullGroupWidth != null
                val groupWidth = fullGroupWidth ?: availableWidth
                val groupAlpha = if (fixedGroup) (1f - morph * 3f).coerceIn(0f, 1f) else 1f
                val cell = (if (fixedGroup) groupWidth else availableWidth) / main.size
                val otherWeight = (1f - morph).coerceAtLeast(.001f)
                val selectedWeight = 1f + (main.size - 1) * morph
                val normalCell = availableWidth * (otherWeight / (selectedWeight + (main.size - 1) * otherWeight))
                val selectedCell = availableWidth - normalCell * (main.size - 1)
                val lensCell = if (!fixedGroup && morph > 0f) selectedCell else cell
                val lensVisibility = ((if (fixedGroup) groupAlpha else 1f - morph) * (1f - searchMorph)).coerceIn(0f, 1f)
                // Local capture only exists while a moving lens consumes it. It contains the
                // rendered base bar AND tab glyphs, never the lens itself (no feedback loop).
                Box(Modifier.matchParentSize().then(if (movingGlass) Modifier.hazeSource(lensBackdrop) else Modifier)) {
                GlassSurface(Modifier.matchParentSize(), shape = RoundedCornerShape(50), tint = tint, adaptive = true) {}
                if (lensVisibility > .001f && !searching) PrismaSelectionLens(
                    availableWidth, lensCell, height, normalCell, selectedCell, actualTarget, if (fixedGroup) 0f else morph,
                    lensPosition, expansion, deformation, lensVisibility, false, movingGlass)
                // Auris keeps the expanded row at its original width and clips it to the
                // shrinking capsule. The selected glyph has its own moving layer below.
                if (!fixedGroup || groupAlpha > .001f) Box(Modifier.matchParentSize()
                    .then(if (fixedGroup && morph > .001f) Modifier.clip(RoundedCornerShape(50)) else Modifier)) {
                val rowModifier = if (fixedGroup) Modifier.wrapContentSize(Alignment.CenterStart, unbounded = true)
                    .requiredSize(groupWidth, height).graphicsLayer { alpha = groupAlpha }
                else Modifier.matchParentSize()
                Row(rowModifier.pointerInput(main, rtl) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        if (!canDrag) return@awaitEachGesture
                        fun logical(x: Float) = if (rtl) size.width - x else x
                        point = PrismaLens.position(logical(down.position.x), size.width.toFloat(), main.size)
                        pressed = true
                        var valid = true
                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!canDrag || event.changes.count { it.pressed } > 1) { valid = false; break }
                                val dx = change.position.x - down.position.x
                                val dy = change.position.y - down.position.y
                                if (!dragging && abs(dy) > viewConfiguration.touchSlop && abs(dy) > abs(dx)) { valid = false; break }
                                if (!dragging && abs(dx) > viewConfiguration.touchSlop && abs(dx) > abs(dy)) dragging = true
                                if (dragging) {
                                    point = PrismaLens.position(logical(change.position.x), size.width.toFloat(), main.size)
                                    change.consume()
                                }
                                if (!change.pressed) {
                                    if (valid && dragging) currentSelect(main[PrismaLens.target(point, main.size)].route)
                                    break
                                }
                            }
                        } finally { pressed = false; dragging = false }
                    }
                }, verticalAlignment = Alignment.CenterVertically) {
                    main.forEachIndexed { index, tab ->
                        val active = if (pressed && lensEnabled) index == PrismaLens.target(point, main.size) else index == actualTarget
                        val isCurrent = index == actualTarget
                        val visible = if (fixedGroup) {
                            if (tab.route == Routes.SEARCH) (1f - detachedSearchAlpha).coerceIn(0f, 1f) else 1f
                        } else if (isCurrent) 1f else (1f - morph * 1.35f).coerceIn(0f, 1f)
                        val interactive = !searchInteractionBlocked && searchMorph < .01f &&
                            (if (fixedGroup) !compactTarget && morph < .05f else isCurrent || (!compactTarget && morph < .05f))
                        // The legacy non-folding path retains its existing weighted cells.
                        // The full folding row never squeezes label widths during handoff.
                        Box(Modifier.weight(if (fixedGroup) 1f else if (isCurrent) selectedWeight else otherWeight).fillMaxHeight()) {
                            if (visible > .001f) TabItem(tab, active, settings.navLabels, if (fixedGroup) 0f else morph,
                                Modifier.fillMaxSize().graphicsLayer { alpha = visible * (1f - searchMorph) }
                                    .then(if (integratedSearch && tab.route == Routes.SEARCH && interactive) Modifier.testTag("prism:search-toggle") else Modifier)
                                    .then(if (!fixedGroup && isCurrent && onExpand != null && (compactTarget || morph > .01f)) Modifier.testTag("prism:expand-nav") else Modifier)
                                    .then(if (!interactive) Modifier.clearAndSetSemantics { hideFromAccessibility() } else Modifier),
                                externalIndicator = true, enabled = interactive,
                                clickLabel = if (isCurrent && onExpand != null && (compactTarget || morph > .01f)) "Expand navigation" else tab.label) {
                                if (isCurrent && onExpand != null && (compactTarget || morph > .01f)) onExpand() else onSelect(tab.route)
                            }
                        }
                    }
                }
                }
                if (fixedGroup && morph > .001f) {
                    val tab = main[actualTarget]
                    val circle = minOf(height, availableWidth)
                    val originalX = cell * (actualTarget + .5f) - circle / 2
                    val selectedX = (originalX * (1f - morph)).coerceIn(0.dp, (availableWidth - circle).coerceAtLeast(0.dp))
                    val enabled = !searchInteractionBlocked && (compactTarget || morph >= .05f)
                    Box(Modifier.align(Alignment.CenterStart).offset(x = selectedX).size(circle, height)
                        .graphicsLayer { alpha = morph }) {
                        TabItem(tab, true, com.prism.music.data.prefs.NavLabels.NEVER, 1f,
                            Modifier.fillMaxSize().then(if (enabled) Modifier.testTag("prism:expand-nav")
                                else Modifier.clearAndSetSemantics { hideFromAccessibility() }),
                            externalIndicator = true, enabled = enabled, clickLabel = "Expand navigation") {
                            onExpand?.invoke()
                        }
                    }
                }
                }
                if (movingGlass && lensVisibility > .001f) CompositionLocalProvider(LocalHazeState provides lensBackdrop) {
                    PrismaSelectionLens(availableWidth, lensCell, height, normalCell, selectedCell, actualTarget, morph,
                        lensPosition, expansion, deformation, lensVisibility, true, true)
                }
                }
                }
            }
        }
        if (search != null) {
            GlassSurface(Modifier.size(64.dp), shape = RoundedCornerShape(32.dp), tint = tint, adaptive = true) {
                val navigator = com.prism.music.ui.LocalNavigator.current
                Box(Modifier.fillMaxSize().clip(RoundedCornerShape(50)).clickable(onClickLabel = if (searching) tr(R.string.close) else search.label) {
                    if (searching) {
                        val target = previous ?: main.firstOrNull()?.route
                        if (target != null) onSelect(target) else navigator.back()
                    } else onSelect(search.route)
                }, contentAlignment = Alignment.Center) {
                    Icon(if (searching) PrismIcons.Close else search.icon, if (searching) tr(R.string.close) else search.label,
                        Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

/** Resting indicator is inexpensive; active glass reads the actual exported tab row. */
@Composable
private fun BoxScope.PrismaSelectionLens(maxWidth: Dp, cell: Dp, height: Dp, normalCell: Dp,
    selectedCell: Dp, target: Int, morph: Float, center: State<Float>, expansion: State<Float>,
    deformation: State<Float>, visibility: Float, optical: Boolean, moving: Boolean) {
    val lift = expansion.value.coerceIn(0f, 1f)
    val presence = com.prism.music.ui.theme.GlassMaterialPolicy.lensMaterial(lift)
    val position = if (morph > 0f) normalCell * target + selectedCell / 2 else cell * (center.value + .5f)
    val squash = deformation.value * lift
    val w = (PrismaLens.expandedWidth(cell.value, height.value, lift) * (1f + squash)).dp.coerceAtMost(maxWidth)
    val h = (PrismaLens.expandedHeight(cell.value, height.value, lift) * (1f - squash)).dp
    val shape = remember { RoundedCornerShape(50) }
    val x = (position - w / 2).coerceIn(0.dp, (maxWidth - w).coerceAtLeast(0.dp))
    Box(Modifier.align(Alignment.CenterStart).offset(x = x)
        .wrapContentSize(Alignment.CenterStart, unbounded = true).size(w, h)) {
        if (optical) {
            // Optical layer draws on top of the exported row, with no input handlers.
            GlassSurface(Modifier.matchParentSize().graphicsLayer { alpha = presence }, shape = shape,
                tint = Color.Transparent, elevation = 0.dp, navigationLens = true, adaptive = true,
                lensVisibility = visibility, lensActivity = lift) {}
        } else {
            // Cross-fade the plate as the optical lens lifts/settles. No second refractive pass at rest.
            val alpha = .16f * visibility * if (moving) (1f - presence) else 1f
            Box(Modifier.matchParentSize().background(MaterialTheme.colorScheme.onSurface.copy(alpha = alpha), shape))
        }
    }
}
