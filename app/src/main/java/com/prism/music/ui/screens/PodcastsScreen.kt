package com.prism.music.ui.screens

import androidx.compose.ui.unit.IntRect
import com.prism.music.ui.components.TrackMenuAnchor
import com.prism.music.ui.components.captureMenuBounds
import com.prism.music.R
import com.prism.music.tr
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.border
import com.prism.music.ui.components.PrismTextButton
import com.prism.music.ui.theme.PrismIcons
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.prism.music.ui.components.ActionSheet
import com.prism.music.ui.components.ActionHeader
import com.prism.music.ui.components.ActionGroup
import com.prism.music.ui.components.ActionItem
import com.prism.music.ui.components.ReferenceCollectionCard
import com.prism.music.ui.components.ReferenceCollectionRow
import com.prism.music.ui.components.ReferencePageLayout
import com.prism.music.data.model.BrowseItem
import com.prism.music.data.podcast.RssShow
import com.prism.music.data.podcast.PodcastDiscovery
import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import com.prism.music.ui.components.insetSeparator
import androidx.compose.foundation.shape.CircleShape
import com.prism.music.ui.components.shareTarget
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.prism.music.data.model.Episode
import com.prism.music.data.model.PlaylistItem
import com.prism.music.data.model.PodcastItem
import com.prism.music.data.model.PodcastPage
import com.prism.music.data.model.Shelf
import com.prism.music.data.model.Song
import com.prism.music.data.model.SongItem
import com.prism.music.data.podcast.EpisodeSearch
import com.prism.music.data.podcast.song
import com.prism.music.playback.QueueKind
import com.prism.music.playback.QueueSource
import com.prism.music.ui.Load
import com.prism.music.ui.LocalNavigator
import com.prism.music.ui.Routes
import com.prism.music.ui.components.Artwork
import com.prism.music.ui.components.EmptyState
import com.prism.music.ui.components.ErrorState
import com.prism.music.ui.components.ItemCarousel
import com.prism.music.ui.components.LoadingState
import com.prism.music.ui.components.PlayingBars
import com.prism.music.ui.components.RoundAction
import com.prism.music.ui.components.SectionHeader
import com.prism.music.ui.components.SongActionsSheet
import androidx.compose.ui.text.withLink
import com.prism.music.ui.components.SubPage
import com.prism.music.ui.components.quietFill
import com.prism.music.ui.rememberLoad
import com.prism.music.ui.theme.LocalAppSettings
import com.prism.music.ui.theme.LocalContainer
import com.prism.music.ui.theme.LocalUi
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.launch

/** A search on the Podcasts page: null lists while it's asking. */
private class PodcastSearch(val query: String, val shows: List<PodcastItem>?, val episodes: List<Episode>?, val providerError: Boolean = false)

/** What the Podcasts page shows: the account's shows and saved episodes (signed in), then YouTube Music's Podcasts page. */
private class PodcastsHome(val yourShows: List<PodcastItem>, val saved: List<Song>, val shelves: List<Shelf>)

/**
 * Podcasts, opened from the round button at the top of Home (as on Spotify's home page): episodes to finish,
 * the shows saved to the account, its "Episodes for later", then popular shows and episodes by category.
 */
@Composable
fun PodcastsScreen(bottomPadding: Dp, showBack: Boolean = true) {
    val c = LocalContainer.current
    val s = LocalAppSettings.current
    val nav = LocalNavigator.current
    val signedIn = s.isLoggedIn
    val load = rememberLoad("podcasts:${s.authUser}:${s.dataSyncId}:${s.cookie.hashCode()}") {
        coroutineScope {
            val shows = async { if (signedIn) runCatching { c.ytm.libraryPodcasts() }.getOrDefault(emptyList()) else emptyList() }
            val saved = async { if (signedIn) podcastResult { c.ytm.playlist("SE").songs.filter { it.isEpisode } }.getOrDefault(emptyList()) else emptyList() }
            // YouTube decides by the network's country whether there's a Podcasts page at all: where there isn't
            // (Egypt, #18) it answers "Requested entity was not found", signed in or not. The rest of the page still shows.
            val home = async { podcastResult { c.ytm.podcastsHome() } }
            val h = home.await()
            val yours = shows.await()
            val later = saved.await()
            if (h.isFailure && yours.isEmpty() && later.isEmpty() && h.exceptionOrNull() !is com.prism.music.data.innertube.InnerTubeException) throw h.exceptionOrNull()!!
            PodcastsHome(yours, later, h.getOrDefault(emptyList()))
        }
    }
    val resume by c.episodes.inProgress.collectAsState()
    val online by c.network.online.collectAsState()
    val rssShows by remember { rssShowsFlow(c) }.collectAsState(null)
    var addingRss by remember { mutableStateOf(false) }
    val onSong: (SongItem) -> Unit = { playEpisode(c, it.song, tr(R.string.podcasts)) }
    var retrySearch by remember { mutableStateOf(0) }
    // Search right here: shows and episodes only, as you type (a moment after the last key).
    var query by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf("") }
    val found by produceState<PodcastSearch?>(null, query, rssShows, online, retrySearch, s.authUser, s.dataSyncId) {
        val q = query.trim()
        if (q.length < 2) { value = null; return@produceState }
        value = PodcastSearch(q, null, null)
        kotlinx.coroutines.delay(300)
        val localShows = rssShows.orEmpty().filter { libraryMatches(q, it.title, it.author.orEmpty(), it.description.orEmpty()) }.map(::rssItem)
        val localEpisodes = rssShows.orEmpty().flatMap { show -> show.episodes.map { Episode(it.song(show), null, it.description) } }
            .filter { EpisodeSearch.matches(it, q) || libraryMatches(q, it.song.artistText) }
        if (!online) { value = PodcastSearch(q, localShows, localEpisodes, true); return@produceState }
        coroutineScope {
            val shows = async { podcastResult { c.ytm.search(q, com.prism.music.data.innertube.SearchFilter.PODCASTS, typed = true).items.filterIsInstance<PodcastItem>() } }
            val eps = async { podcastResult { c.ytm.search(q, com.prism.music.data.innertube.SearchFilter.EPISODES, typed = true).items.filterIsInstance<SongItem>().map { Episode(it.song, null, null) } } }
            val a = shows.await(); val b = eps.await()
            value = PodcastSearch(q, (localShows + a.getOrDefault(emptyList())).distinctBy { it.id },
                (localEpisodes + b.getOrDefault(emptyList())).distinctBy { it.song.id }, a.isFailure || b.isFailure)
        }
    }

    Column(Modifier.fillMaxSize()) {
        val podcastActions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
            var menu by remember { mutableStateOf(false) }
            Box {
                RoundAction(PrismIcons.More, tr(R.string.more), glass = true) { menu = true }
                com.prism.music.ui.components.PrismDropdownMenu(menu, { menu = false }) {
                    com.prism.music.ui.components.PrismDropdownMenuItem(text = { Text(tr(R.string.try_again)) }, leadingIcon = { Icon(PrismIcons.Sync, null) }, onClick = { menu = false; load.reload(false); retrySearch++ })
                    com.prism.music.ui.components.PrismDropdownMenuItem(text = { Text(tr(R.string.rss_add_a_podcast)) }, leadingIcon = { Icon(PrismIcons.Add, null) }, onClick = { menu = false; addingRss = true })
                }
            }
        }
        if (showBack) SecondaryPageHeader(tr(R.string.podcast), { nav.back() }, podcastActions)
        else PrimaryPageHeader(tr(R.string.podcast), podcastActions)
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        val gutter = ((maxWidth - com.prism.music.ui.components.SUBPAGE_MAX_WIDTH) / 2).coerceAtLeast(0.dp)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = gutter, end = gutter, top = com.prism.music.ui.theme.LocalTabletBrowsingChrome.current?.topRoom ?: 0.dp, bottom = bottomPadding + 28.dp)) {
        item(key = "search") {
            com.prism.music.ui.components.SearchField(query, tr(R.string.search_shows_and_episodes), { query = it }, Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        }
        found?.takeIf { it.query == query.trim() }?.let { f ->
            when {
                f.shows == null || f.episodes == null -> item(key = "searching") { LoadingState() }
                f.shows.isEmpty() && f.episodes.isEmpty() && !f.providerError -> item(key = "none") {
                    EmptyState(PrismIcons.Podcasts, tr(R.string.nothing_found), tr(R.string.no_shows_or_episodes_for_try, f.query))
                }
                else -> {
                    if (f.shows.isNotEmpty()) item(key = "found-shows") {
                        DiscoveryHeading(tr(R.string.shows))
                        PodcastCardRow(f.shows) { nav.open(it, onSong) }
                    }
                    if (f.episodes.isNotEmpty()) {
                        item(key = "found-eps-h") { SectionHeader(tr(R.string.episodes)) }
                        // YouTube's search can list an episode twice: each row a key of its own (#330's kind).
                        val eps = f.episodes
                        val keys = com.prism.music.ui.components.rowKeys(eps) { "fe:" + it.song.id }
                        items(eps.size, key = { keys[it] }) { i ->
                            val episode = eps[i]
                            EpisodeRow(episode, showShow = true, separator = i < eps.lastIndex) { playEpisode(c, episode.song, tr(R.string.podcast_search)) }
                        }
                    }
                }
            }
            if (f.providerError) item(key = "search-provider-error") { ErrorState(tr(R.string.bp_podcast_search_unavailable)) { retrySearch++ } }
            return@LazyColumn
        }
        if (query.trim().length >= 2) { item(key = "pending-search") { LoadingState() }; return@LazyColumn }
        item(key = "podcast-actions") {
            Column(Modifier.padding(top = 4.dp, bottom = 16.dp)) {
                LibraryQuickRow(PrismIcons.DownloadDone, tr(R.string.downloads)) { nav.go(Routes.PODCAST_DOWNLOADS) }
                LibraryQuickRow(PrismIcons.Podcasts, tr(R.string.your_shows)) { nav.go(Routes.podcastCollection("shows")) }
                LibraryQuickRow(PrismIcons.History, tr(R.string.continue_listening)) { nav.go(Routes.podcastCollection("continue")) }
                if (signedIn) {
                    LibraryQuickRow(PrismIcons.Bookmark, tr(R.string.episodes_for_later)) { nav.go(Routes.podcastCollection("saved")) }
                    LibraryQuickRow(PrismIcons.Podcasts, tr(R.string.bp_new_episodes)) { nav.go(Routes.podcastCollection("new")) }
                }
                LibraryQuickRow(PrismIcons.Settings, tr(R.string.bp_rss_manage)) { nav.go(Routes.podcastCollection("rss")) }
            }
        }
        if (resume.isNotEmpty()) {
            item(key = "resume-h") { DiscoveryHeading(tr(R.string.continue_listening)) { nav.go(Routes.podcastCollection("continue")) } }
            itemsIndexed(resume.take(5), key = { _, it -> "r:" + it.song.id }) { i, e ->
                EpisodeRow(
                    Episode(e.song, date = null, description = null, progress = e.fraction),
                    showShow = true,
                    leftMs = e.leftMs, separator = i < minOf(5, resume.size) - 1,
                ) { playEpisode(c, e.song, tr(R.string.continue_listening)) }
            }
        }
        // On the phone, so here whatever YouTube's page below does.
        item(key = "rss") { RssShowsSection(rssShows.orEmpty()) { addingRss = true } }
        when (val st = load.state) {
            Load.Loading -> item { LoadingState() }
            is Load.Err -> item { ErrorState(st.message) { load.reload(false) } }
            is Load.Ok -> {
                val home = st.value
                if (home.yourShows.isNotEmpty()) item(key = "yours") {
                    DiscoveryHeading(tr(R.string.your_shows)) { nav.go(Routes.podcastCollection("shows")) }
                    PodcastCardRow(home.yourShows.take(5)) { nav.open(it, onSong) }
                }
                if (home.saved.isNotEmpty()) {
                    item(key = "saved-h") { DiscoveryHeading(tr(R.string.episodes_for_later)) { nav.go(Routes.podcastCollection("saved")) } }
                    // A playlist ("SE") can hold an episode twice.
                    val later = home.saved.take(5)
                    val keys = com.prism.music.ui.components.rowKeys(later) { "sv:" + it.id }
                    items(later.size, key = { keys[it] }) { i ->
                        val song = later[i]
                        EpisodeRow(Episode(song, date = null, description = null), showShow = true, separator = i < later.lastIndex) { playEpisode(c, song, tr(R.string.episodes_for_later)) }
                    }
                }
                if (!signedIn && resume.isEmpty()) item(key = "hint") {
                    Text(
                        tr(R.string.sign_in_to_see_the_shows),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                }
                val picks = PodcastDiscovery.rank(home.shelves.flatMap { it.items }, resume.map { it.song }, home.yourShows, home.saved)
                if (picks.isNotEmpty()) item(key = "podcast-personal") {
                    DiscoveryHeading(tr(R.string.bp_podcast_for_you))
                    PodcastCardRow(picks.take(12)) { nav.open(it, onSong) }
                }
                home.shelves.forEachIndexed { place, shelf ->
                    val content = shelf.items.filter { it is PodcastItem || it is SongItem && it.song.isEpisode || it is PlaylistItem && com.prism.music.data.innertube.YouTubeMusic.isEpisodeList(it.id) }.distinctBy { it.id }
                    if (content.isNotEmpty()) item(key = "podcast-shelf:$place") {
                        DiscoveryHeading(shelf.title)
                        PodcastCardRow(content) { nav.open(it, onSong) }
                    }
                }
                if (home.shelves.isEmpty() && home.yourShows.isEmpty()) item {
                    EmptyState(PrismIcons.Podcasts, tr(R.string.no_podcasts_page_here), tr(R.string.prism_music_s_podcasts_page_isn))
                }
            }
        }
    }
        }
    }
    if (addingRss) AddRssShowDialog(onDismiss = { addingRss = false }) { show ->
        addingRss = false
        nav.go(Routes.podcast(show.id))
    }
}

/** Only actual completed podcast downloads; music downloads retain their own Library route. */
@Composable
fun PodcastDownloadsScreen(bottomPadding: Dp) {
    val c = LocalContainer.current
    val downloads by c.downloadState.collectAsState()
    val episodes = remember(downloads) { downloads.values.filter {
        it.state == androidx.media3.exoplayer.offline.Download.STATE_COMPLETED
    }.sortedByDescending { it.addedAt }.mapNotNull { it.song?.takeIf { song -> song.isEpisode } }.distinctBy { it.id } }
    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    val found = episodes.filter { libraryMatches(query, it.title, it.artistText) }
    val resumed by c.episodes.inProgress.collectAsState()
    val played by c.episodes.played.collectAsState()
    SubPage(tr(R.string.downloads), bottomPadding, collectionHeader = true) {
        item { com.prism.music.ui.components.SearchField(query, tr(R.string.search_shows_and_episodes), { query = it }, Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
        if (found.isEmpty()) item { EmptyState(PrismIcons.DownloadDone, tr(R.string.nothing_here_yet), tr(R.string.bp_podcast_download_empty)) }
        items(found, key = { it.id }) { song ->
            val progress = resumed.firstOrNull { it.song.id == song.id }
            EpisodeRow(Episode(song, null, null, progress?.fraction ?: 0f, song.id in played), showShow = true, leftMs = progress?.leftMs, separator = true) { playEpisode(c, song, tr(R.string.downloads)) }
        }
    }
}

/** Plays one episode on its own (no music radio follows); it resumes where it was left. */
fun playEpisode(c: com.prism.music.AppContainer, song: Song, from: String) {
    c.player.playQueue(listOf(song), 0, QueueSource(QueueKind.OTHER, from))
}

/** A show's page: its cover, host and description, then its episodes, newest first, loading more as you go. */
@Composable
fun PodcastScreen(id: String, bottomPadding: Dp) {
    // A show added by its feed has nothing on YouTube to ask for.
    if (id.startsWith(Song.RSS_PREFIX)) { RssShowScreen(id, bottomPadding); return }
    val c = LocalContainer.current
    val s = LocalAppSettings.current
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val load = rememberLoad("podcast:$id") { c.ytm.podcast(id) }
    val current by c.player.currentSong.collectAsState()
    val played by c.episodes.played.collectAsState()
    val resume by c.episodes.inProgress.collectAsState()
    // Pages loaded past the first, and the token for the next.
    val more = remember(id) { mutableStateListOf<Episode>() }
    var next by remember(id) { mutableStateOf<String?>(null) }
    var nextReady by remember(id) { mutableStateOf(false) }
    var loadingMore by remember(id) { mutableStateOf(false) }
    var saved by remember(id) { mutableStateOf<Boolean?>(null) }
    var sharing by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    // #536: this show's episodes, found by title and description; more pages load until enough are found.
    var query by androidx.compose.runtime.saveable.rememberSaveable(id) { mutableStateOf("") }
    var want by remember(id, query) { androidx.compose.runtime.mutableIntStateOf(EpisodeSearch.AT_ONCE) }

    val page = (load.state as? Load.Ok<PodcastPage>)?.value
    if (page != null && !nextReady) { next = page.continuation; saved = page.savedToLibrary; nextReady = true }
    val show = page?.let { PodcastItem(it.id, it.title, it.author?.name ?: "", it.thumbnail) }
    androidx.compose.runtime.LaunchedEffect(query, want, nextReady) {
        val pg = page
        if (query.isBlank() || show == null || pg == null || !nextReady) return@LaunchedEffect
        kotlinx.coroutines.delay(300) // a moment after the last key
        loadingMore = true
        try {
            EpisodeSearch.loadUntilFound(pg.episodes + more.toList(), next, query, want, { token -> c.ytm.podcastEpisodes(token, show) }) { eps, nxt ->
                more += eps
                next = nxt
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            c.player.reportError(tr(R.string.couldn_t_load_more_episodes))
        } finally {
            loadingMore = false
        }
    }

    SubPage(page?.title ?: tr(R.string.podcast), bottomPadding, actions = {
        if (show != null) RoundAction(PrismIcons.Share, tr(R.string.share), glass = true) { sharing = true }
    }) {
        when (val st = load.state) {
            Load.Loading -> item { LoadingState() }
            is Load.Err -> item { ErrorState(st.message) { load.reload(false) } }
            is Load.Ok -> {
                val p = st.value
                val episodes = (p.episodes + more).distinctBy { it.song.id }
                item(key = "header") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            PodcastShowArtwork(p.thumbnail)
                            Spacer(Modifier.height(14.dp))
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(p.title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                p.author?.let { a ->
                                    Text(
                                        a.name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(top = 4.dp).then(if (a.id != null) Modifier.clickable { nav.go(Routes.artist(a.id)) } else Modifier),
                                    )
                                }
                                Text(tr(R.string.podcast), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            val latest = episodes.firstOrNull { it.song.id !in played } ?: episodes.firstOrNull()
                            PodcastPlayPill(latest, p.title, Modifier.weight(1f))
                            if (s.isLoggedIn && saved != null) {
                                val on = saved == true
                                RoundAction(if (on) PrismIcons.BookmarkFilled else PrismIcons.Bookmark, if (on) tr(R.string.remove_from_library) else tr(R.string.save_to_library), glass = true) {
                                    saved = !on
                                    scope.launch {
                                        runCatching { c.ytm.setLibrarySaved(p.playlistId, !on) }.onFailure {
                                            saved = on
                                            c.player.reportError(tr(R.string.couldn_t_update_your_library_check))
                                        }
                                    }
                                }
                            }
                        }
                        // Some shows have none on YouTube (JRE's page showed nothing at all): said plainly.
                        Text(
                            p.description ?: tr(R.string.youtube_has_no_description_for_this),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 14.dp).then(if (p.description != null) Modifier.clickable { expanded = !expanded } else Modifier),
                        )
                    }
                }
                item(key = "eps-h") { DiscoveryHeading(tr(R.string.episodes)) }
                item(key = "eps-find") {
                    com.prism.music.ui.components.SearchField(
                        query, tr(R.string.search_this_show_s_episodes), { query = it },
                        Modifier.padding(horizontal = 16.dp, vertical = 4.dp).testTag("episodeSearch"),
                    )
                }
                val shown = EpisodeSearch.filter(episodes, query)
                if (shown.isEmpty() && !loadingMore && next == null) item(key = "eps-none") {
                    EmptyState(PrismIcons.Podcasts, tr(R.string.nothing_found), tr(R.string.no_episodes_of_this_show_for, query.trim()))
                }
                itemsIndexed(shown, key = { _, it -> "e:" + it.song.id }) { i, e ->
                    val local = resume.firstOrNull { it.song.id == e.song.id }
                    EpisodeRow(
                        e.copy(
                            progress = local?.fraction ?: e.progress,
                            played = e.played || e.song.id in played,
                        ),
                        playing = current?.id == e.song.id,
                        leftMs = local?.leftMs, separator = i < shown.lastIndex,
                        about = ShowAbout(p.title, p.description),
                    ) { playEpisode(c, e.song, p.title) }
                }
                if ((next != null || loadingMore) && show != null) item(key = "more") {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        if (loadingMore) LoadingState()
                        // Searching: the next pages load until that many more are found.
                        else if (query.isNotBlank()) PrismTextButton(onClick = { want = shown.size + EpisodeSearch.AT_ONCE }) { Text(tr(R.string.more_episodes)) }
                        else PrismTextButton(onClick = {
                            val token = next ?: return@PrismTextButton
                            loadingMore = true
                            scope.launch {
                                runCatching { c.ytm.podcastEpisodes(token, show) }
                                    .onSuccess { (eps, nxt) -> more += eps; next = nxt?.takeIf { eps.isNotEmpty() } }
                                    .onFailure { c.player.reportError(tr(R.string.couldn_t_load_more_episodes)) }
                                loadingMore = false
                            }
                        }) { Text(tr(R.string.more_episodes)) }
                    }
                }
            }
        }
    }
    if (sharing && show != null) com.prism.music.ui.components.ShareSheet(show.shareTarget()) { sharing = false }
}

/** The shows added by their feeds, and the way to add one. */
@Composable
private fun RssShowsSection(shows: List<com.prism.music.data.podcast.RssShow>, onAdd: () -> Unit) {
    val nav = LocalNavigator.current
    Column(Modifier.fillMaxWidth()) {
        if (shows.isNotEmpty()) {
            DiscoveryHeading(tr(R.string.rss_your_shows)) { nav.go(Routes.podcastCollection("rss")) }
            PodcastCardRow(shows.take(5).map(::rssItem)) { nav.go(Routes.podcast(it.id)) }
        }
        LibraryQuickRow(PrismIcons.Add, tr(R.string.rss_add_a_podcast), onClick = onAdd)
    }
}

/** Paste a feed's address: the show is read and kept, or the dialog says why it can't be. */
@Composable
private fun AddRssShowDialog(onDismiss: () -> Unit, onAdded: (com.prism.music.data.podcast.RssShow) -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    var address by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf(false) }
    val add = {
        if (address.isNotBlank() && !busy) {
            busy = true
            problem = null
            scope.launch {
                try {
                    val show = c.rssPodcastsReady().add(address)
                    // onAdded opens the show's page, and navigating has to happen on the main thread.
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) { onAdded(show) }
                } catch (e: com.prism.music.data.podcast.RssException) {
                    problem = e.message
                }
                busy = false
            }
        }
    }
    com.prism.music.ui.components.PrismAlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr(R.string.rss_add_a_podcast), Modifier.weight(1f, fill = false))
                InfoMark(info, tr(R.string.rss_add_a_podcast)) { info = !info }
            }
        },
        text = {
            Column {
                InfoText(info, tr(R.string.rss_add_info), Modifier.padding(bottom = 10.dp))
                com.prism.music.ui.components.PrismTextField(
                    address, { address = it; problem = null },
                    Modifier.fillMaxWidth().testTag("rssAddress"), enabled = !busy, singleLine = true,
                    placeholder = { Text(tr(R.string.rss_feed_address)) },
                    supportingText = if (problem != null) ({ Text(problem.orEmpty()) }) else null,
                    isError = problem != null,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri, imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                        autoCorrectEnabled = false,
                    ),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { add() }),
                )
                if (busy) com.prism.music.ui.components.PrismProgressBar(null, Modifier.fillMaxWidth().padding(top = 10.dp))
            }
        },
        confirmButton = { PrismTextButton(onClick = { add() }, enabled = address.isNotBlank() && !busy) { Text(tr(R.string.add)) } },
        dismissButton = { PrismTextButton(onClick = onDismiss, enabled = !busy) { Text(tr(R.string.cancel)) } },
    )
}

/** The RSS shows' store, first made off the main thread: making it reads their one file, however many shows are in it. */
private suspend fun com.prism.music.AppContainer.rssPodcastsReady() = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { rssPodcasts }

/** The shows, null until that first read is done. */
private fun rssShowsFlow(c: com.prism.music.AppContainer) = kotlinx.coroutines.flow.flow<List<com.prism.music.data.podcast.RssShow>?> {
    emitAll(c.rssPodcastsReady().shows)
}

/**
 * The page of a show added by its feed: as a YouTube show's, from what's kept on the phone, so it opens at once and works
 * offline. The feed is asked for what's new on opening; if it can't answer, the page says so and shows what it has.
 */
@Composable
private fun RssShowScreen(id: String, bottomPadding: Dp) {
    val c = LocalContainer.current
    val nav = LocalNavigator.current
    val shows by remember { rssShowsFlow(c) }.collectAsState(null)
    val show = shows?.firstOrNull { it.id == id }
    val current by c.player.currentSong.collectAsState()
    val played by c.episodes.played.collectAsState()
    val resume by c.episodes.inProgress.collectAsState()
    var refreshProblem by remember(id) { mutableStateOf<String?>(null) }
    var refreshVersion by remember(id) { mutableStateOf(0) }
    var refreshing by remember(id) { mutableStateOf(false) }
    var query by androidx.compose.runtime.saveable.rememberSaveable(id) { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(id, refreshVersion) {
        refreshProblem = null
        refreshing = true
        try {
            c.rssPodcastsReady().refresh(id) { ep -> c.episodes.positionOf(ep) > 0 || c.player.currentSong.value?.id == ep }
        } catch (e: com.prism.music.data.podcast.RssException) {
            refreshProblem = e.message
        } finally { refreshing = false }
    }

    SubPage(show?.title ?: tr(R.string.podcast), bottomPadding, actions = {
        if (show != null) {
            RoundAction(PrismIcons.Sync, tr(R.string.try_again), glass = true, enabled = !refreshing) { refreshVersion++ }
            RoundAction(PrismIcons.Delete, tr(R.string.rss_remove_show), glass = true) { removing = true }
        }
    }) {
        // Still being read: not "gone" yet.
        if (shows == null) { item { LoadingState() }; return@SubPage }
        if (show == null) {
            item { EmptyState(PrismIcons.Podcasts, tr(R.string.rss_show_gone), tr(R.string.rss_show_gone_detail)) }
            return@SubPage
        }
        val dates = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM)
        val episodes = show.episodes.map { e ->
            Episode(e.song(show), date = e.publishedAt?.let { dates.format(java.util.Date(it)) }, description = e.description)
        }
        item(key = "header") {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    PodcastShowArtwork(show.image)
                    Spacer(Modifier.height(14.dp))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(show.title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        show.author?.let { a ->
                            Text(a, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                        }
                        Text(tr(R.string.podcast), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
                    }
                }
                Spacer(Modifier.height(14.dp))
                val latest = episodes.firstOrNull { it.song.id !in played } ?: episodes.firstOrNull()
                PodcastPlayPill(latest, show.title, Modifier.fillMaxWidth())
                show.description?.let { d ->
                    Text(
                        d, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 14.dp).clickable { expanded = !expanded },
                    )
                }
                val clipboard = androidx.compose.ui.platform.LocalContext.current.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                LibraryQuickRow(PrismIcons.Link, tr(R.string.bp_rss_copy_address)) { clipboard.setPrimaryClip(android.content.ClipData.newPlainText(show.title, show.feedUrl)) }
                if (refreshing) LoadingState()
                refreshProblem?.let { p ->
                    Text(tr(R.string.rss_couldnt_refresh, p), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 10.dp))
                }
            }
        }
        item(key = "eps-h") { DiscoveryHeading(tr(R.string.episodes)) }
        // #536: the feed's episodes are all on the phone already: found as you type.
        item(key = "eps-find") {
            com.prism.music.ui.components.SearchField(
                query, tr(R.string.search_this_show_s_episodes), { query = it },
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp).testTag("episodeSearch"),
            )
        }
        val shown = EpisodeSearch.filter(episodes, query)
        if (shown.isEmpty()) item(key = "eps-none") {
            EmptyState(PrismIcons.Podcasts, tr(R.string.nothing_found), tr(R.string.no_episodes_of_this_show_for, query.trim()))
        }
        itemsIndexed(shown, key = { _, it -> "e:" + it.song.id }) { i, e ->
            val local = resume.firstOrNull { it.song.id == e.song.id }
            EpisodeRow(
                e.copy(progress = local?.fraction ?: 0f, played = e.song.id in played),
                playing = current?.id == e.song.id,
                leftMs = local?.leftMs, separator = i < shown.lastIndex,
                about = ShowAbout(show.title, show.description),
            ) { playEpisode(c, e.song, show.title) }
        }
    }
    if (removing && show != null) com.prism.music.ui.components.PrismAlertDialog(
        onDismissRequest = { removing = false },
        title = { Text(tr(R.string.rss_remove_show_title, show.title)) },
        text = { Text(tr(R.string.rss_remove_show_detail)) },
        confirmButton = {
            PrismTextButton(onClick = {
                removing = false
                // Your place in its episodes goes with it (a place in an episode that can't be played would stay on the list).
                // Written whole off the main thread, and on c.scope: leaving the page doesn't stop it.
                c.scope.launch(kotlinx.coroutines.Dispatchers.Main) {
                    c.rssPodcastsReady().remove(id).forEach { ep -> c.episodes.forget(ep); c.episodes.unmarkPlayed(ep) }
                }
                nav.back()
            }) { Text(tr(R.string.remove)) }
        },
        dismissButton = { PrismTextButton(onClick = { removing = false }) { Text(tr(R.string.cancel)) } },
    )
}

/**
 * One episode: its picture, title, the date and length (or what's left), a bar for how far in it is, and the start
 * of its description. A played one is dimmed with a tick.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EpisodeRow(
    e: Episode,
    showShow: Boolean = false,
    playing: Boolean = false,
    leftMs: Long? = null,
    /** The show it's from (its name and description), for the details sheet. */
    about: ShowAbout? = null,
    separator: Boolean = false,
    extraActions: List<com.prism.music.ui.components.SheetItem> = emptyList(),
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val c = LocalContainer.current
    val current by c.player.currentSong.collectAsState()
    val isPlaying by c.player.isPlaying.collectAsState()
    val active = current?.id == e.song.id || playing
    val ui = LocalUi.current
    var menu by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf(false) }
    val song = e.song
    val anchor = remember(song.id) { TrackMenuAnchor() }
    var openedAnchor by remember(song.id) { mutableStateOf<IntRect?>(null) }
    val dim = e.played && !active
    Row(
        Modifier.fillMaxWidth().captureMenuBounds { anchor.row = it }.insetSeparator(separator, scheme.background, 88.dp).combinedClickable(onClick = onClick, onLongClick = { openedAnchor = anchor.row; menu = true })
            .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            // YouTube's episode pictures are wide, a feed's are square covers.
            val picture = Modifier.size(60.dp)
            Artwork(song.thumbnail, picture, RoundedCornerShape(7.dp), size = 226, placeholderIcon = PrismIcons.Podcasts)
            if (active && isPlaying) Box(picture.clip(RoundedCornerShape(7.dp)).background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                PlayingBars(Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                song.title, maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium,
                color = when { active -> scheme.primary; dim -> scheme.onSurfaceVariant; else -> scheme.onSurface },
            )
            val length = when {
                e.played -> tr(R.string.played)
                leftMs != null && leftMs > 0 -> tr(R.string.left_2, formatLength(leftMs / 1000))
                song.durationSec > 0 -> formatLength(song.durationSec.toLong())
                else -> null
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                if (e.played) Icon(PrismIcons.CheckCircle, null, Modifier.size(14.dp).padding(end = 3.dp), tint = scheme.primary)
                Text(
                    listOfNotNull(if (showShow) song.artistText.takeIf { song.artists.isNotEmpty() } else null, e.date, length).joinToString(" • "),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
                )
            }
            if (e.progress > 0.01f && !e.played) com.prism.music.ui.components.PrismProgressBar({ e.progress }, Modifier.padding(top = 6.dp).fillMaxWidth(0.6f))
            e.description?.let {
                // Tapping the start of the description opens all of it.
                Text(
                    it.replace(Regex("\\s+"), " "), maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant.copy(alpha = 0.85f),
                    modifier = Modifier.padding(top = 4.dp).clickable(onClickLabel = tr(R.string.episode_details)) { details = true },
                )
            }
        }
        IconButton(onClick = { if (active) c.player.togglePlay() else onClick() }, modifier = Modifier.size(44.dp)) {
            Icon(if (active && isPlaying) PrismIcons.Pause else PrismIcons.Play, tr(if (active && isPlaying) R.string.widget_pause else R.string.widget_play), tint = scheme.onSurface)
        }
        IconButton(onClick = { openedAnchor = anchor.button; menu = true }, modifier = Modifier.captureMenuBounds { anchor.button = it }) { Icon(PrismIcons.More, tr(R.string.more), tint = scheme.onSurfaceVariant.copy(alpha = 0.8f)) }
    }
    val scope = rememberCoroutineScope()
    val settings = LocalAppSettings.current
    val nav = LocalNavigator.current
    if (menu) SongActionsSheet(song, anchor = openedAnchor, extra = buildList {
        add(com.prism.music.ui.components.SheetItem(PrismIcons.Info, tr(R.string.episode_details)) { details = true })
        song.podcastId?.let { id -> add(com.prism.music.ui.components.SheetItem(PrismIcons.Podcasts, tr(R.string.bp_open_show)) { nav.go(Routes.podcast(id)) }) }
        if (settings.isLoggedIn && !song.isRss && extraActions.isEmpty()) add(com.prism.music.ui.components.SheetItem(PrismIcons.Bookmark, tr(R.string.bp_save_episode)) {
            scope.launch { podcastResult { c.ytm.addToPlaylist("SE", song.id) }.onFailure { c.player.reportError(tr(R.string.couldn_t_update_your_library_check)) } }
        })
        addAll(extraActions)
    }) { menu = false }
    if (details) EpisodeDetailsSheet(e, about, leftMs) { details = false }
}

/** A show's name and description, as its page has them. */
data class ShowAbout(val title: String, val description: String?)

/**
 * Everything about an episode (H6): its whole description (links open in the browser), date and length, then the show
 * it's from. YouTube gives some shows no description at all; that's said rather than left blank.
 */
@Composable
private fun EpisodeDetailsSheet(e: Episode, about: ShowAbout?, leftMs: Long?, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val song = e.song
    com.prism.music.ui.components.ActionSheet(song.thumbnail, onDismiss) { _ ->
        com.prism.music.ui.components.ActionHeader(
            song.thumbnail, song.title,
            listOfNotNull(
                e.date,
                song.durationSec.takeIf { it > 0 }?.let { formatLength(it.toLong()) },
                leftMs?.takeIf { it > 0 && !e.played }?.let { tr(R.string.left_2, formatLength(it / 1000)) },
                tr(R.string.played).takeIf { e.played },
            ).joinToString(" • ").ifEmpty { null },
            shape = LocalUi.current.shape(8.dp), placeholderIcon = PrismIcons.Podcasts,
        )
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
            PodcastPlayPill(e, about?.title ?: song.artistText, Modifier.fillMaxWidth())
            Spacer(Modifier.height(16.dp))
            Text(
                e.description?.let { withLinks(it, scheme.primary) } ?: androidx.compose.ui.text.AnnotatedString(if (song.isRss) tr(R.string.rss_no_description) else tr(R.string.youtube_has_no_description_for_this_2)),
                style = MaterialTheme.typography.bodyMedium,
                color = if (e.description == null) scheme.onSurfaceVariant else scheme.onSurface,
            )
            val showName = about?.title ?: song.artistText.takeIf { song.artists.isNotEmpty() }
            if (showName != null) {
                Text(
                    tr(R.string.about_the_show), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 22.dp, bottom = 6.dp),
                )
                Text(showName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                // Only on a show's own page do we have its description; elsewhere the show's name is enough.
                if (about != null) Text(
                    about.description?.let { withLinks(it, scheme.primary) } ?: androidx.compose.ui.text.AnnotatedString(if (song.isRss) tr(R.string.rss_no_description) else tr(R.string.youtube_has_no_description_for_this)),
                    style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

private val URL_IN_TEXT = Regex("""https?://[^\s<>"')\]]+""")

/** [text] with every web address in it tappable (opened in the browser). */
private fun withLinks(text: String, color: androidx.compose.ui.graphics.Color): androidx.compose.ui.text.AnnotatedString =
    androidx.compose.ui.text.buildAnnotatedString {
        var at = 0
        for (m in URL_IN_TEXT.findAll(text)) {
            append(text.substring(at, m.range.first))
            val url = m.value.trimEnd('.', ',', ';', ':', '!', '?')
            withLink(
                androidx.compose.ui.text.LinkAnnotation.Url(
                    url, androidx.compose.ui.text.TextLinkStyles(androidx.compose.ui.text.SpanStyle(color = color)),
                ),
            ) { append(url) }
            at = m.range.first + url.length
        }
        append(text.substring(at))
    }

/** "1 hr 12 min", "47 min", "40 sec". */
private fun formatLength(sec: Long): String {
    val h = sec / 3600
    val m = (sec % 3600) / 60
    return when {
        h > 0 && m > 0 -> tr(R.string.hr_min, h, m)
        h > 0 -> tr(R.string.hr, h)
        m > 0 -> tr(R.string.min, m)
        else -> tr(R.string.sec, sec)
    }
}


private suspend fun <T> podcastResult(block: suspend () -> T): Result<T> = try { Result.success(block()) }
catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }

private fun rssItem(show: RssShow) = PodcastItem(show.id, show.title, show.author.orEmpty(), show.image)

@Composable
private fun PodcastCardRow(items: List<BrowseItem>, open: (BrowseItem) -> Unit) {
    var menu by remember { mutableStateOf<BrowseItem?>(null) }
    LazyRow(contentPadding = PaddingValues(horizontal = ReferencePageLayout.GUTTER.dp), horizontalArrangement = Arrangement.spacedBy(ReferencePageLayout.CARD_GAP.dp)) {
        items(items.distinctBy { it.id }, key = { it.id }) { item ->
            ReferenceCollectionCard(item, width = ReferencePageLayout.SHELF_CARD.dp, onLongClick = { menu = item }) { open(item) }
        }
    }
    menu?.let { item -> PodcastItemMenu(item, { menu = null }) { open(item) } }
    Spacer(Modifier.height(ReferencePageLayout.SECTION_GAP.dp))
}

@Composable
private fun PodcastShowArtwork(url: String?) {
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Artwork(url, Modifier.size((maxWidth * .84f).coerceAtMost(300.dp)), RoundedCornerShape(12.dp), size = 544, placeholderIcon = PrismIcons.Podcasts)
    }
}

@Composable
private fun PodcastPlayPill(episode: Episode?, from: String, modifier: Modifier = Modifier) {
    val c = LocalContainer.current
    val current by c.player.currentSong.collectAsState()
    val playing by c.player.isPlaying.collectAsState()
    val active = episode != null && current?.id == episode.song.id
    val scheme = MaterialTheme.colorScheme
    Row(modifier.heightIn(min = 50.dp).clip(RoundedCornerShape(12.dp)).background(scheme.onSurface.copy(alpha = if (episode == null) .35f else 1f))
        .clickable(enabled = episode != null) { if (active) c.player.togglePlay() else episode?.let { playEpisode(c, it.song, from) } }
        .padding(horizontal = 16.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Icon(if (active && playing) PrismIcons.Pause else PrismIcons.Play, null, tint = scheme.surface)
        Spacer(Modifier.width(8.dp))
        Text(tr(if (active && playing) R.string.widget_pause else R.string.widget_play), color = scheme.surface, style = MaterialTheme.typography.titleMedium)
    }
}

/** Dedicated saved, subscribed, resume and RSS destinations, sharing the show's real episode actions. */
@Composable
fun PodcastCollectionScreen(kind: String, bottomPadding: Dp) {
    val c = LocalContainer.current
    val nav = LocalNavigator.current
    val settings = LocalAppSettings.current
    val owner = "${settings.authUser}:${settings.dataSyncId}:${settings.cookie.hashCode()}"
    val resume by c.episodes.inProgress.collectAsState()
    val played by c.episodes.played.collectAsState()
    val rss by remember { rssShowsFlow(c) }.collectAsState(null)
    val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    var menuShow by remember { mutableStateOf<PodcastItem?>(null) }
    var query by androidx.compose.runtime.saveable.rememberSaveable(kind) { mutableStateOf("") }
    val shows = if (kind == "shows" && settings.isLoggedIn) rememberLoad("podcast-shows:$owner") { c.ytm.libraryPodcasts() } else null
    val saved = if (kind in setOf("saved", "new") && settings.isLoggedIn) rememberLoad("podcast-$kind:$owner") { c.ytm.playlistAll(if (kind == "saved") "SE" else "RDPN") } else null
    val title = tr(when (kind) { "shows" -> R.string.your_shows; "saved" -> R.string.episodes_for_later; "continue" -> R.string.continue_listening; "new" -> R.string.bp_new_episodes; else -> R.string.bp_rss_manage })
    SubPage(title, bottomPadding, collectionHeader = true, actions = {
        if (kind == "saved" && settings.isLoggedIn) RoundAction(PrismIcons.Edit, tr(R.string.bp_manage_saved), glass = true) { nav.go("podcasts/manage-saved") }
        if (kind == "rss" || kind == "shows") RoundAction(PrismIcons.Add, tr(R.string.rss_add_a_podcast), glass = true) { adding = true }
        if (shows != null || saved != null) RoundAction(PrismIcons.Sync, tr(R.string.try_again), glass = true) { shows?.reload?.invoke(false); saved?.reload?.invoke(false) }
    }) {
        item(key = "collection-search") { com.prism.music.ui.components.SearchField(query, tr(R.string.search_shows_and_episodes), { query = it }, Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
        if (kind == "shows" || kind == "rss") {
            val remote = (shows?.state as? Load.Ok<List<PodcastItem>>)?.value.orEmpty()
            val list = ((if (kind == "shows") remote else emptyList()) + rss.orEmpty().map(::rssItem)).distinctBy { it.id }.filter { libraryMatches(query, it.title, it.subtitle) }
            if (rss == null || shows?.state == Load.Loading) item { LoadingState() }
            (shows?.state as? Load.Err)?.let { error -> item { ErrorState(error.message) { shows?.reload?.invoke(false) } } }
            if (list.isEmpty() && rss != null && shows?.state != Load.Loading) item { EmptyState(PrismIcons.Podcasts, tr(R.string.nothing_here_yet), tr(R.string.bp_podcast_shows_empty)) }
            items(list, key = { it.id }) { show -> ReferenceCollectionRow(show, onLongClick = { menuShow = show }, separator = true) { nav.go(Routes.podcast(show.id)) } }
        } else {
            val page = (saved?.state as? Load.Ok<com.prism.music.data.model.CollectionPage>)?.value
            val songs = if (kind == "continue") resume.map { it.song } else page?.songs.orEmpty().filter { it.isEpisode }
            val found = songs.filter { libraryMatches(query, it.title, it.artistText) }
            if (saved?.state == Load.Loading) item { LoadingState() }
            (saved?.state as? Load.Err)?.let { error -> item { ErrorState(error.message) { saved?.reload?.invoke(false) } } }
            if (found.isEmpty() && saved?.state != Load.Loading) item { EmptyState(PrismIcons.Podcasts, tr(R.string.nothing_here_yet), tr(R.string.bp_podcast_episodes_empty)) }
            val keys = com.prism.music.ui.components.rowKeys(found) { it.id }
            items(found.size, key = { keys[it] }) { i ->
                val song = found[i]
                val progress = resume.firstOrNull { it.song.id == song.id }
                val actions = if (kind == "saved" && page != null) listOf(com.prism.music.ui.components.SheetItem(PrismIcons.Delete, tr(R.string.remove_from_this_playlist)) {
                    scope.launch { podcastResult { c.ytm.removeFromPlaylist("SE", song.id, page.setVideoIds[song.id]) }.onSuccess { saved?.reload?.invoke(false) }.onFailure { c.player.reportError(tr(R.string.couldn_t_update_your_library_check)) } }
                }) else emptyList()
                EpisodeRow(Episode(song, null, null, progress?.fraction ?: 0f, song.id in played), showShow = true, leftMs = progress?.leftMs,
                    separator = true, extraActions = actions) { playEpisode(c, song, title) }
            }
        }
    }
    menuShow?.let { show -> PodcastItemMenu(show, { menuShow = null }) { nav.go(Routes.podcast(show.id)) } }
    if (adding) AddRssShowDialog({ adding = false }) { show -> adding = false; nav.go(Routes.podcast(show.id)) }
}

@Composable
private fun PodcastItemMenu(item: BrowseItem, dismiss: () -> Unit, open: () -> Unit) {
    val c = LocalContainer.current
    val nav = LocalNavigator.current
    val settings = LocalAppSettings.current
    val scope = rememberCoroutineScope()
    if (item is SongItem) {
        SongActionsSheet(item.song, extra = listOf(com.prism.music.ui.components.SheetItem(PrismIcons.Play, tr(R.string.widget_play)) { open() }), onDismiss = dismiss)
    } else ActionSheet(item.thumbnail, dismiss) { close ->
        ActionHeader(item.thumbnail, item.title, item.subtitle, shape = RoundedCornerShape(12.dp), placeholderIcon = PrismIcons.Podcasts)
        ActionGroup(null, buildList {
            add(ActionItem(PrismIcons.Podcasts, tr(R.string.bp_open_show)) { open() })
            if (item is PodcastItem && !item.id.startsWith(Song.RSS_PREFIX) && settings.isLoggedIn) {
                add(ActionItem(PrismIcons.Bookmark, tr(R.string.save_to_library)) {
                    scope.launch { podcastResult { c.ytm.setLibrarySaved(item.playlistId, true) }.onFailure { c.player.reportError(tr(R.string.couldn_t_update_your_library_check)) } }
                })
            }
            if (item is PodcastItem && item.id.startsWith(Song.RSS_PREFIX)) add(ActionItem(PrismIcons.Settings, tr(R.string.bp_rss_manage)) { nav.go(Routes.podcastCollection("rss")) })
        }) { action -> close(action.onClick) }
    }
}
