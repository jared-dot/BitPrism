package com.prism.music.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prism.music.R
import com.prism.music.tr
import com.prism.music.ui.LocalNavigator
import com.prism.music.ui.Routes
import com.prism.music.ui.components.RoundAction
import com.prism.music.ui.components.ScreenHeader
import com.prism.music.ui.components.pageTitleStyle
import com.prism.music.ui.theme.LocalAppSettings
import com.prism.music.ui.theme.LocalUi
import com.prism.music.ui.theme.PrismIcons

/** The exact Home profile slot, shared across primary mobile pages. */
@Composable
internal fun PrimaryProfileAction() {
    val nav = LocalNavigator.current
    val settings = LocalAppSettings.current
    // 1.8.8: with no Settings tab in the bar, this is where the coach's "Everything can look your way" points.
    val settingsMark = if (com.prism.music.data.prefs.NavTab.SETTINGS in settings.navTabs) null else com.prism.music.ui.tour.TourAnchor.SETTINGS_TAB
    if (com.prism.music.ui.theme.LocalTabletBrowsingChrome.current == null) ProfilePicture(
        Modifier.size(42.dp).then(settingsMark?.mark ?: Modifier).clickable(onClickLabel = tr(R.string.settings)) { nav.go(Routes.SETTINGS) }, description = tr(R.string.settings),
    )
}

@Composable
internal fun PrimaryPageHeader(title: String, actions: @Composable RowScope.() -> Unit = {}) {
    ScreenHeader(title) {
        actions()
        PrimaryProfileAction()
    }
}

/** Standalone secondary page: back at the leading edge; actions only at the trailing edge. */
@Composable
internal fun SecondaryPageHeader(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    val ui = LocalUi.current
    Column(Modifier.fillMaxWidth().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically) {
            RoundAction(PrismIcons.ArrowBack, tr(R.string.back), glass = true, onClick = onBack)
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
        }
        Text(title, style = pageTitleStyle(), maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = ui.gap(4.dp), bottom = ui.gap(8.dp)))
    }
}
