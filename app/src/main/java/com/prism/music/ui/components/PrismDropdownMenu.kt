package com.prism.music.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.prism.music.data.prefs.PerformancePart
import com.prism.music.ui.theme.LocalAppSettings

/** Same frosted material policy as PrismSheet, but with Material's anchor placement and enter/exit animation. */
@Composable
internal fun PrismDropdownMenu(expanded: Boolean, onDismissRequest: () -> Unit,
                               modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val settings = LocalAppSettings.current
    val scheme = MaterialTheme.colorScheme
    val blur = android.os.Build.VERSION.SDK_INT >= 31 && !settings.performancePauses(PerformancePart.GLASS)
    val tint = if (blur) settings.menuTint.coerceIn(0f, 1f) else 1f
    val surface = scheme.surfaceContainerLow
    DropdownMenu(expanded = expanded, onDismissRequest = onDismissRequest, modifier = modifier,
        shape = RoundedCornerShape(30.dp), containerColor = surface.copy(alpha = tint),
        tonalElevation = 0.dp, shadowElevation = 12.dp,
        border = BorderStroke(.5.dp, scheme.onSurface.copy(alpha = .12f))) {
        MenuWindowBlur(settings.menuBlur, blur)
        MenuAppearance(surface, tint) { content() }
    }
}
