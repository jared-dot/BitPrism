package com.prism.music.ui.components

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import com.prism.music.ui.theme.GlassSurface
import com.prism.music.ui.theme.LocalAppSettings

/** Menus are material consumers, not independent backdrop sources. The outer Material window
 * only provides placement, semantics, scrim and gestures. All visible fill and optics live here. */
@Composable
internal fun PrismMenuSurface(shape: RoundedCornerShape, surface: Color,
                              modifier: Modifier = Modifier, elevation: Dp = 0.dp, content: @Composable BoxScope.() -> Unit) {
    val settings = LocalAppSettings.current
    val opacity = settings.menuTint.coerceIn(.1f, 1f)
    val hasSource = com.prism.music.ui.theme.LocalHazeState.current != null &&
        com.prism.music.ui.theme.glassSamplesThePage(settings, LocalHiddenByPlayer.current.invoke())
    val material = com.prism.music.ui.theme.glassPath(android.os.Build.VERSION.SDK_INT,
        settings.liquidGlass, settings.frostedGlass, hasSource)
    val effectiveOpacity = if (material != com.prism.music.ui.theme.GlassPath.SOLID) opacity else 1f
    CompositionLocalProvider(LocalMenuMaterial provides true) {
        GlassSurface(modifier = modifier, shape = shape, tint = surface.copy(alpha = opacity),
            elevation = elevation, menuSurface = true, menuBlurDp = settings.menuBlur) {
            val box = this
            MenuAppearance(surface, effectiveOpacity) { content(box) }
        }
    }
}
