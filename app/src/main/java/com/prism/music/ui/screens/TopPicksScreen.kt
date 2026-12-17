package com.prism.music.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.animation.core.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.currentStateAsState
import com.prism.music.data.canvas.CanvasArtwork
import com.prism.music.ui.player.CanvasPlayer
import com.prism.music.ui.rememberArtworkOrigin
import com.prism.music.ui.collectionArtworkMotion
import com.prism.music.AppContainer
import com.prism.music.data.foryou.pickOwner
import com.prism.music.data.ExplicitFilter
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.prism.music.R
import com.prism.music.data.foryou.TopPicks
import com.prism.music.data.foryou.topPickKey
import com.prism.music.data.innertube.SearchRank
import com.prism.music.data.model.*
import com.prism.music.data.prefs.SectionStyle
import com.prism.music.tr
import com.prism.music.ui.LocalNavigator
import com.prism.music.ui.Routes
import com.prism.music.ui.components.*
import com.prism.music.ui.theme.LocalAppSettings
import com.prism.music.ui.theme.LocalContainer
import com.prism.music.ui.theme.PrismIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Reuse Prism's account-scoped Home cache and on-device listening taste; no new provider endpoints. */
@Composable
internal fun rememberTopPicks(shelves: List<Shelf>, curated: List<Song>, online: Boolean, refresh: Int, enabled: Boolean = true): TopPicks.Feed? {
    val c = LocalContainer.current
    val settings = LocalAppSettings.current
    val recent by c.library.recent.collectAsState(initial = emptyList())
    val liked by c.library.likedShown.collectAsState()
    val albums by c.library.albums.collectAsState()
    val artists by c.library.artists.collectAsState()
    val disliked by c.library.dislikedIds.collectAsState()
    val downloaded by c.downloadState.collectAsState()
    val local by c.localMusic.tracks.collectAsState()
    val owner = remember(settings.authUser, settings.dataSyncId, settings.cookie, settings.accountEmail) { settings.pickOwner() }
    val explicit = settings.behavior.explicitContent
    val blockedSongs by c.exclusions.songs.collectAsState()
    val blockedArtists by c.exclusions.artists.collectAsState()
    val blockedLists by c.exclusions.playlists.collectAsState()
    val favorites by c.artistPrefs.favorites.collectAsState()
    val lifecycle by androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val active = lifecycle == androidx.lifecycle.Lifecycle.State.RESUMED
    val signal = remember(recent, liked, favorites, artists, explicit, blockedArtists, blockedSongs, blockedLists, disliked) {
        listOf(recent.take(8).map { it.id }, liked.take(25).map { it.id }, favorites, artists.take(15), explicit.name,
            blockedArtists, blockedSongs, blockedLists, disliked).hashCode()
    }
    val store = c.homeCache.rotation
    return key(owner) {
        var lastRefresh by remember { mutableIntStateOf(refresh) }
        val result by produceState<TopPicks.Feed?>(null, active, online, signal, refresh, explicit, enabled,
            disliked, blockedSongs, blockedArtists, blockedLists, downloaded, local, shelves, curated, albums) {
            if (!enabled || !active) return@produceState
            val ticket = store.begin()
            val previous = withContext(Dispatchers.IO) { store.read(owner) }
            val visible = store.visible(owner, online) ?: previous
            value = visible.feed
            delay(450) // coalesce Room, account and provider updates
            val day = java.time.LocalDate.now().toEpochDay()
            val now = System.currentTimeMillis()
            val manual = lastRefresh != refresh
            val old = visible.feed
            val enough = old != null && old.items.any { c.pickAllowed(it, online) }
            if (enough && !manual && visible !== previous && signal == visible.taste &&
                now - visible.published < 90_000 && visible.day == day) return@produceState
            if (!online && enough && previous.online && !manual && visible === previous) return@produceState
            if (enough && visible === previous && !previous.due(now, day, signal, online, manual)) {
                if (signal == previous.taste) return@produceState
                delay((previous.published + 90_000 - now).coerceIn(0, 90_000))
            }
            val taste = try { c.taste.searchTaste() } catch (e: CancellationException) { throw e }
                catch (_: Exception) { SearchRank.Taste.NONE }
            val providerHistory = if (!online || !settings.isLoggedIn || com.prism.music.data.HistoryPause.paused(settings.behavior)) emptyList()
            else try {
                withTimeoutOrNull(3500) { c.ytm.history().take(40) }.orEmpty()
            } catch (cancel: CancellationException) { throw cancel } catch (_: Exception) { emptyList() }
            val history = (recent + providerHistory).distinctBy { it.id }
                .filter { !it.isEpisode && !it.isLive && !it.isVideo && !c.exclusions.outOfTaste(it, null) && it.id !in disliked }
            val counts = try {
                withContext(Dispatchers.IO) {
                    c.db.plays().tasteTopArtists(now - 90L * 86400000, now, 200)
                        .mapNotNull { row -> row.artistId?.let { it to row.plays } }.toMap()
                }
            } catch (cancel: CancellationException) { throw cancel } catch (_: Exception) { emptyMap() }
            val affinity = previous.learn(day, counts, history)
            val pool = (history + liked.take(100)).mapNotNull { song ->
                song.artists.firstOrNull()?.let { SearchRank.KnownArtist(it.id, it.name, null, .55) }
            } + taste.artists.values
            val knownById = pool.filter { !it.id.isNullOrBlank() && !c.exclusions.isArtistExcluded(it.id, it.name) }
                .associateBy { it.id!! }
            val weights = knownById.mapValues { (id, artist) ->
                artist.familiarity + 1.5 * kotlin.math.ln(1 + (affinity[id] ?: 0.0)) - c.recFeedback.artistDoubt(artist.name)
            }
            val selected = if (online) previous.select(weights, kotlin.random.Random.Default) else emptyList()
            val pages = coroutineScope { selected.map { id -> async(Dispatchers.IO) {
                try { withTimeoutOrNull(7000) { knownById.getValue(id) to c.ytm.artist(id) } }
                catch (cancel: CancellationException) { throw cancel } catch (_: Exception) { null }
            } }.awaitAll().filterNotNull() }
            if (selected.isNotEmpty() && pages.isEmpty() && enough && visible.online) return@produceState
            val computed = withContext(Dispatchers.Default) {
                val hasTaste = taste.songs.isNotEmpty() || taste.artists.isNotEmpty() || history.isNotEmpty() || liked.isNotEmpty()
                val recentIds = recent.take(12).mapTo(HashSet()) { it.id }
                val likedIds = liked.mapTo(HashSet()) { it.id }
                val localSongs = local.take(200).map { it.song }
                val phoneSongs = (history + liked.take(100) + downloaded.values.asSequence().mapNotNull { it.song }.take(200).toList() + localSongs).distinctBy { it.id }
                val albumCandidates = phoneSongs.filter { !it.isEpisode && !it.isVideo }.mapNotNull { song ->
                    val album = song.album ?: return@mapNotNull null
                    val id = album.id?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    AlbumItem(id, album.title, song.artistText, song.thumbnail)
                }.distinctBy { it.id }
                val provider = if (online) shelves.take(40).flatMap { shelf ->
                    val personal = shelf.strapline?.equals(settings.accountName, ignoreCase = true) == true && settings.accountName.isNotBlank()
                    val quick = shelf.startsRadios
                    shelf.items.take(32).filter { item -> item is SongItem || item is AlbumItem || item is ArtistItem ||
                        item is PlaylistItem && item.isMix && (personal || item.id.removePrefix("VL").startsWith("RD")) }.map { item -> item to if (personal || quick) .65 else .12 }
                } else emptyList()
                val knownReleases = try { c.releaseRadar.fresh().mapTo(HashSet()) { it.id } } catch (cancel: CancellationException) { throw cancel } catch (_: Exception) { emptySet<String>() }
                val artistCandidates = pages.flatMap { (known, page) ->
                    val year = java.time.LocalDate.now().year
                    val releases = page.shelves.flatMap { it.items }.filterIsInstance<AlbumItem>().distinctBy { it.id }
                    val newest = releases.firstOrNull { it.id in knownReleases }
                        ?: releases.firstOrNull { com.prism.music.data.foryou.ReleaseRadar.kindAndYear(it.subtitle).second == year }
                    val related = page.shelves.flatMap { it.items }.filterIsInstance<ArtistItem>().distinctBy { it.id }.take(3)
                    val tracks = page.shelves.flatMap { it.items }.filterIsInstance<SongItem>().take(8)
                    val radio = page.radioPlaylistId?.let { PlaylistItem(it, page.name, tr(R.string.bp_artist_station), page.thumbnail, true, page.radioVideoId, page.radioParams) }
                    val shuffle = page.shufflePlaylistId?.let { PlaylistItem(it, page.name, tr(R.string.bp_artist_mix), page.thumbnail, true, page.shuffleVideoId, page.shuffleParams) }
                    (listOfNotNull(newest) + releases.take(5) + tracks + related + listOfNotNull(radio, shuffle) + ArtistItem(page.id, page.name, page.subscribers.orEmpty(), page.thumbnail)).map { item ->
                        TopPicks.Candidate(item, known.familiarity, .6, if (item == newest) .8 else .25, if (item is ArtistItem) item.id else known.id.orEmpty(), item == newest)
                    }
                }
                // Use actual watch targets first. A song radio is the same fallback used by ForYou.
                val mixes = provider.map { it.first }.filterIsInstance<PlaylistItem>()
                val seeds = history.filter { !it.isLocal && !it.isUpload && c.pickAllowed(SongItem(it), true) }.take(40).shuffled()
                val stations = if (!online) emptyList() else listOfNotNull(
                    mixes.firstOrNull { it.title.contains("supermix", true) } ?: seeds.firstOrNull()?.let {
                        PlaylistItem("RDAMVM" + it.id, it.title, tr(R.string.bp_artist_station), it.thumbnail, true, it.id)
                    },
                    mixes.firstOrNull { it.title.contains("discover", true) } ?: seeds.getOrNull(1)?.let {
                        PlaylistItem("RDAMVM" + it.id, tr(R.string.bp_discover_music), it.primaryArtist, it.thumbnail, true, it.id)
                    }
                ).map { it to 1.5 }
                val candidates = stations + provider + (if (online) (curated.map { SongItem(it) } + albums.take(80) + artists.take(80) + albumCandidates).map { it to .25 } else emptyList()) + phoneSongs.map { SongItem(it) to 0.0 }
                val filtered = com.prism.music.data.ExplicitFilter.items(explicit, candidates.map { it.first } + artistCandidates.map { it.item }).mapTo(HashSet(), ::topPickKey)
                val usable = (candidates.map { (item, weight) ->
                    val artist = when (item) { is SongItem -> item.song.primaryArtist; is ArtistItem -> item.title; is AlbumItem -> item.subtitle.split(" • ").maxByOrNull { taste.artist(it) }.orEmpty(); else -> "" }
                    val affinity = SearchRank.familiarity(item, taste) + when (item) {
                        is SongItem -> (if (item.id in likedIds) .3 else 0.0) + (if (item.id in recentIds) .12 else 0.0)
                        else -> 0.0
                    } - c.recFeedback.artistDoubt(artist)
                    TopPicks.Candidate(item, affinity, weight, if (item is SongItem && item.id !in recentIds) .22 else 0.0, when (item) {
                        is ArtistItem -> item.id
                        is SongItem -> item.song.artists.firstOrNull()?.id
                        else -> null
                    } ?: taste.artists[SearchRank.norm(artist)]?.id ?: SearchRank.norm(artist))
                } + artistCandidates).filter { candidate ->
                    val item = candidate.item
                    topPickKey(item) in filtered && c.pickAllowed(item, online) &&
                        !c.exclusions.isArtistExcluded(candidate.artist, candidate.artist) &&
                        (item !is SongItem || !c.recFeedback.turnedDown(item.id, item.id in taste.songs || item.id in likedIds))
                }
                val offline = if (online) emptySet() else phoneSongs.filter { c.availableOffline(it.id) }.mapTo(HashSet()) { it.id }
                val recentKeys = if (visible === previous) previous.picks
                    else visible.feed?.items.orEmpty().take(12).map(::topPickKey) + previous.picks
                val feed = TopPicks.rank(usable, hasTaste, online, offline, draw = kotlin.random.Random.nextInt(), recent = recentKeys)
                val identities = usable.associate { topPickKey(it.item) to it.artist }
                feed to feed.items.take(12).mapNotNull { identities[topPickKey(it)]?.takeIf(String::isNotBlank) }
            }
            val (feed, displayed) = computed
            if (feed.items.isEmpty()) {
                if (!enough) value = feed
                return@produceState
            }
            // Offline lists and failed provider attempts must not displace a valid connected snapshot.
            if (!online || (selected.isNotEmpty() && pages.isEmpty())) {
                val temporary = previous.copy(day = day, published = System.currentTimeMillis(),
                    taste = signal, feed = feed, online = online)
                if (owner == c.settings.current.pickOwner() && store.fallback(ticket, temporary)) {
                    value = feed
                    lastRefresh = refresh
                }
                return@produceState
            }
            val next = previous.copy(day = day, published = System.currentTimeMillis(), taste = signal,
                affinity = affinity, artists = (pages.mapNotNull { it.first.id } + displayed + previous.artists).distinct().take(60),
                picks = (feed.items.take(12).map(::topPickKey) + previous.picks).distinct().take(60), feed = feed, online = online)
            val published = withContext(Dispatchers.IO) {
                ensureActive()
                owner == c.settings.current.pickOwner() && store.publish(ticket, next)
            }
            if (published) {
                value = feed
                lastRefresh = refresh
            }
        }
        remember(result, enabled, online, disliked, explicit, blockedSongs, blockedArtists, blockedLists, downloaded, local) {
            result?.takeIf { enabled }?.let { feed -> feed.copy(items = feed.items.filter { c.pickAllowed(it, online) }) }
        }
    }
}

private fun AppContainer.pickAllowed(item: BrowseItem, online: Boolean): Boolean {
    if (item.id.isBlank() || !online && (item !is SongItem || !availableOffline(item.id))) return false
    return when (item) {
        is SongItem -> !item.song.isEpisode && !item.song.isVideo && !item.song.isLive &&
            ExplicitFilter.plays(settings.current.behavior.explicitContent, item.song) &&
            item.id !in library.dislikedIds.value && !exclusions.outOfTaste(item.song, null) &&
            !recFeedback.turnedDown(item.id, item.id in library.likedIds.value)
        is AlbumItem -> !exclusions.isPlaylistExcluded(item.playlistId) &&
            item.subtitle.split(" • ").none { exclusions.isArtistExcluded(null, it) }
        is ArtistItem -> !exclusions.isArtistExcluded(item.id, item.title)
        is PlaylistItem -> item.isMix && !exclusions.isPlaylistExcluded(item.id) &&
            !exclusions.isPlaylistExcluded(item.id.removePrefix("VL")) &&
            !exclusions.isPlaylistExcluded("VL" + item.id.removePrefix("VL")) &&
            !exclusions.isArtistExcluded(null, item.title) && item.seedVideoId?.let {
                exclusions.isSongExcluded(it) || it in library.dislikedIds.value
            } != true
        else -> false
    }
}

@Composable
internal fun rememberPickOpen(open: (BrowseItem) -> Unit): (BrowseItem) -> Unit {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    var job by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    return { item ->
        job?.cancel()
        if (item !is PlaylistItem || !item.isMix) open(item)
        else job = scope.launch {
            val owner = c.settings.current.pickOwner()
            if (!c.pickAllowed(item, c.network.online.value)) return@launch
            val history = c.library.recent.first()
            val known = try { c.taste.searchTaste().songs.keys }
                catch (cancel: CancellationException) { throw cancel } catch (_: Exception) { emptySet() }
            val seeds = history.take(40).filter { !it.isLocal && !it.isUpload && c.pickAllowed(SongItem(it), true) }
                .distinctBy { it.id }.shuffled().take(3)
            val radios = seeds.filter { it.id != item.seedVideoId &&
                !c.exclusions.isPlaylistExcluded("RDAMVM" + it.id) &&
                !c.exclusions.isPlaylistExcluded("VLRDAMVM" + it.id)
            }.map { it.id to "RDAMVM" + it.id }
            val results = coroutineScope {
                (listOf(item.seedVideoId to item.id.removePrefix("VL")) + radios)
                    .mapIndexed { index, (video, list) -> async(Dispatchers.IO) {
                        try { withTimeoutOrNull(6500) { c.radio(video, list, if (index == 0) item.params else null).songs } }
                        catch (e: CancellationException) { throw e } catch (_: Exception) { null }
                    } }.awaitAll()
            }
            if (owner != c.settings.current.pickOwner() || !c.pickAllowed(item, c.network.online.value)) return@launch
            val heard = history.mapTo(hashSetOf()) { it.id } + known
            val discovery = item.title.contains("discover", ignoreCase = true) || item.title == tr(R.string.bp_discover_music)
            val songs = TopPicks.station(results.first().orEmpty(), results.drop(1).filterNotNull().flatten(),
                heard, discovery) { c.pickAllowed(SongItem(it), true) && !it.isLocal && !it.isUpload }
            if (songs.isNotEmpty()) c.player.playQueue(songs, source = com.prism.music.playback.QueueSource(
                com.prism.music.playback.QueueKind.RADIO, item.title))
            else android.widget.Toast.makeText(c.app, tr(R.string.nothing_to_play_in, item.title),
                android.widget.Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
internal fun TopPicksShelf(feed: TopPicks.Feed?, title: String, style: SectionStyle, annual: AnnualPick?, onMore: (TopPicks.Feed) -> Unit, open: (BrowseItem) -> Unit) {
    val actualTitle = if (feed?.personalized == false) tr(R.string.bp_discover_music) else title
    SectionHeader(actualTitle, onMore = feed?.takeIf { it.items.isNotEmpty() }?.let { { onMore(it) } })
    val items = feed?.items.orEmpty().take(12)
    if (style != SectionStyle.HERO && annual != null) {
        BoxWithConstraints(Modifier.fillMaxWidth()) { AnnualPortrait(annual, pickWidth(maxWidth)) }
    }
    if (items.isEmpty() && feed != null && annual == null) {
        EmptyState(PrismIcons.Album, tr(R.string.nothing_here_yet), tr(R.string.bp_top_picks_empty))
        return
    }
    if (style == SectionStyle.HERO) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val width = pickWidth(maxWidth)
            val list = rememberLazyListState()
            // Keep a newly loaded annual entry visible when the row was resting at its start.
            LaunchedEffect(annual?.year) {
                if (annual != null && list.firstVisibleItemIndex <= 1 && list.firstVisibleItemScrollOffset == 0 &&
                    !list.isScrollInProgress) list.scrollToItem(0)
            }
            val selected by remember(list, items) { derivedStateOf {
                if (list.isScrollInProgress) null else list.layoutInfo.visibleItemsInfo.maxByOrNull { info ->
                    (minOf(info.offset + info.size, list.layoutInfo.viewportEndOffset) - maxOf(info.offset, list.layoutInfo.viewportStartOffset)).coerceAtLeast(0)
                }?.key as? String
            } }
            var active by remember { mutableStateOf<String?>(null) }
            LaunchedEffect(selected) { active = null; if (selected != null) { delay(400); active = selected } }
            LazyRow(state = list, contentPadding = PaddingValues(horizontal = ReferencePageLayout.GUTTER.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                if (annual != null) item("annual:${annual.year}") { AnnualPortrait(annual, width) }
                if (feed == null) item("loading") { Box(Modifier.pickFrame(width).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) { LoadingState() } }
                items(items, key = ::topPickKey) { item ->
                    TopPickPortrait(item, width, feed?.releases?.contains(topPickKey(item)) == true, active == topPickKey(item)) { open(item) }
                }
            }
        }
    } else if (feed == null) LoadingState() else StyledItems(style, items, open)
}

@Composable
internal fun TopPicksScreen(bottomPadding: Dp) {
    val nav = LocalNavigator.current
    val c = LocalContainer.current
    val online by c.network.online.collectAsState()
    val feed = rememberTopPicks(emptyList(), emptyList(), online, 0)
    val items = feed?.items.orEmpty()
    val open = rememberPickOpen { item -> nav.open(item) { c.player.playTappedSingle(it.song) } }
    val title = if (feed?.personalized == false) tr(R.string.bp_discover_music) else tr(R.string.bp_top_picks)
    SubPage(title, bottomPadding) {
        if (feed == null) item { LoadingState() }
        else if (items.isEmpty()) item { EmptyState(PrismIcons.Album, tr(R.string.nothing_here_yet), tr(R.string.bp_top_picks_empty)) }
        else items(items, key = ::topPickKey) { item -> if (item is SongItem) ResultRow(item) { open(item) } else ReferenceCollectionRow(item, separator = true) { open(item) } }
    }
}

/** BitChord-style portrait composition, one settled clip owner and real artwork fallbacks. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TopPickPortrait(item: BrowseItem, width: Dp, release: Boolean, selected: Boolean, open: () -> Unit) {
    val c = LocalContainer.current
    val settings = LocalAppSettings.current
    val metered by c.network.metered.collectAsState()
    val online by c.network.online.collectAsState()
    val lifecycle by androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val hidden = LocalHiddenByPlayer.current
    val prefs = settings.behavior.canvas
    var inView by remember(item.id) { mutableStateOf(false) }
    val active = selected && inView && !hidden() && !settings.reduceMotion && lifecycle.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
    val motion = active && online && prefs.enabled && prefs.covers && (!metered || (!settings.dataSaver && prefs.onCellular)) &&
        !settings.performancePauses(com.prism.music.data.prefs.PerformancePart.CANVAS)
    val url = c.covers.art(item)
    val palette = rememberArtPalette(url)
    val clip by produceState<CanvasArtwork?>(null, item.id, motion, url) {
        value = null
        if (!motion) return@produceState
        value = try { withTimeoutOrNull(7000) {
            when (item) {
                is SongItem -> c.canvas.prismCoverFor(item.song)
                is AlbumItem -> if (c.covers.albumArt(item.id, null) == null) c.canvas.artistArtwork.album(c.ytm.album(item.id))?.let { CanvasArtwork(it, title = item.title) } else null
                is ArtistItem -> c.canvas.artistArtwork.find(c.ytm.artist(item.id))?.video?.let { CanvasArtwork(it, title = item.title) }
                else -> null
            }
        } } catch (cancel: CancellationException) { throw cancel } catch (_: Exception) { null }
    }
    val station = item is PlaylistItem && item.isMix
    val phase = remember { Animatable(0f) }
    LaunchedEffect(active, station) {
        if (active && station) while (true) { phase.animateTo(1f, tween(9000, easing = LinearEasing)); phase.snapTo(0f) }
        else phase.snapTo(0f)
    }
    val shape = RoundedCornerShape(12.dp)
    val origin = rememberArtworkOrigin(item, open)
    val anchor = remember(item.id) { TrackMenuAnchor() }
    val menu = rememberPlayMenu { anchor.row }
    val target = item.playable()
    val base = palette?.dominant ?: Color(0xFF30343E)
    Box(Modifier.pickFrame(width).onGloballyPositioned {
        inView = it.boundsInWindow().height > it.size.height * .12f
    }.captureMenuBounds { anchor.row = it }.clip(shape).background(base)
        .combinedClickable(onClick = origin.open, onLongClick = target?.let { { menu(it) } })) {
        Artwork(url, Modifier.matchParentSize().blur(24.dp), shape, size = 226)
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(androidx.compose.ui.graphics.RectangleShape).graphicsLayer {
            if (station) {
                val wave = kotlin.math.sin(phase.value * 2f * kotlin.math.PI.toFloat())
                scaleX = 1.04f + .04f * wave; scaleY = scaleX; rotationZ = wave * 2f
            }
        }) {
            Artwork(url, Modifier.matchParentSize().collectionArtworkMotion(sourceToken = origin.token), RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp), size = 544)
            if (motion && (item !is AlbumItem || c.covers.albumArt(item.id, null) == null)) clip?.let { CanvasPlayer(it, saved = false, isPlaying = true, modifier = Modifier.matchParentSize(), bottomFade = .18f) }
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent, base.copy(alpha = .90f), Color.Black.copy(alpha = .92f)))))
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
            Text(tr(when { release -> R.string.new_release; station -> R.string.bp_artist_station; else -> R.string.picked_for_you }), color = Color.White.copy(alpha = .85f), fontSize = 13.sp, maxLines = 1)
            Text(item.title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(shownKinds(item.subtitle), color = Color.White.copy(alpha = .8f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun AlbumMotionLayer(page: CollectionPage, modifier: Modifier) {
    val c = LocalContainer.current
    val settings = LocalAppSettings.current
    val online by c.network.online.collectAsState()
    val metered by c.network.metered.collectAsState()
    val lifecycle by androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val prefs = settings.behavior.canvas
    if (!online || !prefs.enabled || !prefs.covers || settings.reduceMotion ||
        settings.performancePauses(com.prism.music.data.prefs.PerformancePart.CANVAS) ||
        (metered && (settings.dataSaver || !prefs.onCellular)) || LocalHiddenByPlayer.current() ||
        !lifecycle.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) || c.covers.albumArt(page.id, null) != null) return
    var visible by remember { mutableStateOf(false) }
    Box(modifier.onGloballyPositioned { visible = it.boundsInWindow().height > it.size.height * .12f }) {
        if (visible) key(page.id, page.songs) {
            val video by produceState<String?>(null) {
                delay(350)
                value = c.canvas.artistArtwork.album(page)
            }
            video?.let { CanvasPlayer(CanvasArtwork(it, title = page.title), saved = false,
                isPlaying = true, modifier = Modifier.matchParentSize(), bottomFade = .18f) }
        }
    }
}

internal fun pickWidth(viewport: Dp) = (viewport * .60f).coerceAtMost(280.dp)
internal fun Modifier.pickFrame(width: Dp) = size(width, width / .75f).clip(RoundedCornerShape(12.dp))

@Composable
private fun AnnualPortrait(pick: AnnualPick, width: Dp) {
    val base = rememberArtPalette(pick.cover)?.dominant ?: Color(0xFF30343E)
    Box(Modifier.pickFrame(width).background(base).clickable(onClick = pick.open)) {
        Artwork(pick.cover, Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(12.dp), size = 544)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent, base.copy(alpha = .90f), Color.Black.copy(alpha = .92f)))))
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
            Text(tr(R.string.your_year_in_music), color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(tr(R.string.rewind, pick.year), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(pick.time, color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        androidx.compose.material3.IconButton(pick.hide, Modifier.align(Alignment.TopEnd)) {
            androidx.compose.material3.Icon(PrismIcons.Close, tr(R.string.hide), tint = Color.White,
                modifier = Modifier.background(Color.Black.copy(alpha = .55f), androidx.compose.foundation.shape.CircleShape))
        }
    }
}
