package com.prism.music.ui.screens

import com.prism.music.data.prefs.SectionStyle
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.prism.music.R
import com.prism.music.tr
import com.prism.music.ui.*
import com.prism.music.ui.components.*
import com.prism.music.ui.theme.LocalContainer
import com.prism.music.ui.theme.PrismIcons

/** A real seed-based radio destination; queue generation is still PlayerConnection.playRadio. */
@Composable
fun RadioScreen(bottomPadding: Dp, showBack: Boolean = true) {
    val c = LocalContainer.current
    val nav = LocalNavigator.current
    val recent by c.library.recent.collectAsState()
    val liked by c.library.liked.collectAsState()
    val current by c.player.currentSong.collectAsState()
    val online by c.network.online.collectAsState()
    val seeds = remember(current, recent, liked) {
        (listOfNotNull(current) + recent + liked).distinctBy { it.id }
            .filterNot { it.isLocal || it.isRss || it.isEpisode || it.isLive || it.isUpload }.take(20)
    }
    SubPage(tr(R.string.radio_2), bottomPadding, showBack = showBack,
        actions = { RoundAction(PrismIcons.Person, tr(R.string.account), glass = true) { nav.go(Routes.SETTINGS) } }) {
        if (!online) item("offline") { Text(tr(R.string.you_re_offline), Modifier.padding(20.dp)) }
        item("radio-seeds") { DiscoveryHeading(tr(R.string.start_radio)) { nav.go(Routes.EXPLORE) } }
        if (seeds.isEmpty()) item("no-seeds") { EmptyState(PrismIcons.Radio, tr(R.string.nothing_here_yet), tr(R.string.moods_genres)) }
        items(seeds, key = { it.id }) { song -> SongRow(song) { c.player.playRadio(song, announce = true) } }
        if (online) item("radio-moods") {
            val moods = rememberLoad(c.ytm.moodsLoadKey()) { c.taste.rank(c.ytm.moodsAndGenres()) }
            when (val state = moods.state) {
                Load.Loading -> LoadingState()
                is Load.Err -> ErrorState(state.message) { moods.reload(false) }
                is Load.Ok -> HomeMoodDiscovery(state.value.picks, state.value.sections.flatMap { it.second }, tr(R.string.bp_find_your_mood), SectionStyle.CAROUSEL) {
                    nav.open(it) { song -> c.player.playTappedSingle(song.song) }
                }
            }
        }
    }
}
