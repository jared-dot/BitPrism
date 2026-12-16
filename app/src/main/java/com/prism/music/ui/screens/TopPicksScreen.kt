package com.prism.music.ui.screens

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
    val owner = "${settings.authUser}:${settings.dataSyncId}:${settings.cookie.hashCode()}"
    val explicit = settings.behavior.explicitContent
    // Three real artist pages, bounded and account scoped. A refresh rotates the affinity pool;
    // the Home shelves themselves do not trigger additional network reads.
    val pages by key(owner, online) {
        produceState<List<Pair<SearchRank.KnownArtist, ArtistPage>>>(emptyList(), refresh, enabled, online) {
            value = emptyList()
            if (!online || !enabled) return@produceState
            val taste = try { c.taste.searchTaste() } catch (cancel: CancellationException) { throw cancel } catch (_: Exception) { SearchRank.Taste.NONE }
            val pool = taste.artists.values.filter { !it.id.isNullOrBlank() && !c.exclusions.isArtistExcluded(it.id, it.name) }
                .sortedByDescending { it.familiarity }.take(10)
            val day = java.time.LocalDate.now().toEpochDay() + refresh
            val rotate = if (pool.size <= 3) pool else pool.sortedByDescending { a ->
                a.familiarity + (("${a.id}:$day".hashCode().toLong() and 0xffff) / 65535.0) * .45
            }
            value = coroutineScope { rotate.take(3).map { known -> async(Dispatchers.IO) {
                try { withTimeoutOrNull(7000) { known to c.ytm.artist(known.id!!) } }
                catch (cancel: CancellationException) { throw cancel } catch (_: Exception) { null }
            } }.awaitAll().filterNotNull() }
        }
    }
    return key(owner, online) {
        val result by produceState<TopPicks.Feed?>(null, shelves, curated, recent, liked, albums, artists, disliked, downloaded, local, refresh, explicit, enabled, pages) {
            if (!enabled) { value = null; return@produceState }
            val computed = withContext(Dispatchers.Default) {
                val taste = try { c.taste.searchTaste() } catch (cancel: CancellationException) { throw cancel } catch (_: Exception) { SearchRank.Taste.NONE }
                val hasTaste = taste.songs.isNotEmpty() || taste.artists.isNotEmpty() || recent.isNotEmpty() || liked.isNotEmpty()
                val recentIds = recent.take(12).mapTo(HashSet()) { it.id }
                val likedIds = liked.mapTo(HashSet()) { it.id }
                val localSongs = local.map { it.song }
                val phoneSongs = (recent + liked.take(100) + downloaded.values.mapNotNull { it.song } + localSongs.take(200)).distinctBy { it.id }
                val albumCandidates = phoneSongs.filter { !it.isEpisode && !it.isVideo }.mapNotNull { song ->
                    val album = song.album ?: return@mapNotNull null
                    val id = album.id?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    AlbumItem(id, album.title, song.artistText, song.thumbnail)
                }.distinctBy { it.id }
                val provider = if (online) shelves.flatMap { shelf ->
                    val personal = shelf.strapline?.equals(settings.accountName, ignoreCase = true) == true && settings.accountName.isNotBlank()
                    val quick = shelf.startsRadios
                    shelf.items.take(32).filter { item -> item is SongItem || item is AlbumItem || item is ArtistItem ||
                        item is PlaylistItem && personal && item.isMix }.map { item -> item to if (personal || quick) .65 else .12 }
                } else emptyList()
                val knownReleases = try { c.releaseRadar.fresh().mapTo(HashSet()) { it.id } } catch (cancel: CancellationException) { throw cancel } catch (_: Exception) { emptySet<String>() }
                val artistCandidates = pages.flatMap { (known, page) ->
                    val year = java.time.LocalDate.now().year
                    val releases = page.shelves.flatMap { it.items }.filterIsInstance<AlbumItem>().distinctBy { it.id }
                    val newest = releases.firstOrNull { it.id in knownReleases } ?: releases.firstOrNull { com.prism.music.data.foryou.ReleaseRadar.kindAndYear(it.subtitle).second == year }
                    val tracks = page.shelves.flatMap { it.items }.filterIsInstance<SongItem>().take(8)
                    val radio = page.radioPlaylistId?.let { PlaylistItem(it, page.name, tr(R.string.bp_artist_station), page.thumbnail, true, page.radioVideoId, page.radioParams) }
                    val shuffle = page.shufflePlaylistId?.let { PlaylistItem(it, page.name, tr(R.string.bp_artist_mix), page.thumbnail, true, page.shuffleVideoId, page.shuffleParams) }
                    (releases.take(5) + tracks + listOfNotNull(radio, shuffle) + ArtistItem(page.id, page.name, page.subscribers.orEmpty(), page.thumbnail)).map { item ->
                        TopPicks.Candidate(item, known.familiarity, .6, if (item == newest) .8 else .25, SearchRank.norm(known.name), item == newest)
                    }
                }
                val candidates = provider + (if (online) (curated.map { SongItem(it) } + albums + artists + albumCandidates).map { it to .25 } else emptyList()) + phoneSongs.map { SongItem(it) to 0.0 }
                val filtered = com.prism.music.data.ExplicitFilter.items(explicit, candidates.map { it.first } + artistCandidates.map { it.item }).mapTo(HashSet(), ::topPickKey)
                val usable = (candidates.map { (item, weight) ->
                    val artist = when (item) { is SongItem -> item.song.primaryArtist; is ArtistItem -> item.title; is AlbumItem -> item.subtitle.split(" • ").maxByOrNull { taste.artist(it) }.orEmpty(); else -> "" }
                    val affinity = SearchRank.familiarity(item, taste) + when (item) {
                        is SongItem -> (if (item.id in likedIds) .3 else 0.0) + (if (item.id in recentIds) .12 else 0.0)
                        else -> 0.0
                    } - c.recFeedback.artistDoubt(artist)
                    TopPicks.Candidate(item, affinity, weight, if (item is SongItem && item.id !in recentIds) .22 else 0.0, SearchRank.norm(artist))
                } + artistCandidates).filter { candidate ->
                    val item = candidate.item
                    topPickKey(item) in filtered && when (item) {
                        is SongItem -> item.id !in disliked && !c.exclusions.blocks(item.song) && !c.exclusions.isSongExcluded(item.id) && !c.recFeedback.turnedDown(item.id, item.id in taste.songs || item.id in likedIds)
                        is ArtistItem -> !c.exclusions.isArtistExcluded(item.id, item.title)
                        is PlaylistItem -> !c.exclusions.isPlaylistExcluded(item.id)
                        else -> true
                    }
                }
                val offline = if (online) emptySet() else phoneSongs.filter { c.availableOffline(it.id) }.mapTo(HashSet()) { it.id }
                TopPicks.rank(usable, hasTaste, online, offline, draw = java.time.LocalDate.now().hashCode() + refresh)
            }
            value = computed
        }
        result
    }
}

@Composable
internal fun TopPicksShelf(feed: TopPicks.Feed?, title: String, style: SectionStyle, onMore: (TopPicks.Feed) -> Unit, open: (BrowseItem) -> Unit) {
    val actualTitle = if (feed?.personalized == false) tr(R.string.bp_discover_music) else title
    SectionHeader(actualTitle, onMore = feed?.takeIf { it.items.isNotEmpty() }?.let { { onMore(it) } })
    if (feed == null) { LoadingState(); return }
    if (feed.items.isEmpty()) { EmptyState(PrismIcons.Album, tr(R.string.nothing_here_yet), tr(R.string.bp_top_picks_empty)); return }
    val items = feed.items.take(12)
    if (style == SectionStyle.HERO) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val width = (maxWidth * .60f).coerceAtMost(280.dp)
            val list = rememberLazyListState()
            val selected by remember(list, items) { derivedStateOf {
                if (list.isScrollInProgress) null else list.layoutInfo.visibleItemsInfo.maxByOrNull { info ->
                    (minOf(info.offset + info.size, list.layoutInfo.viewportEndOffset) - maxOf(info.offset, list.layoutInfo.viewportStartOffset)).coerceAtLeast(0)
                }?.key as? String
            } }
            var active by remember { mutableStateOf<String?>(null) }
            LaunchedEffect(selected) { active = null; if (selected != null) { delay(400); active = selected } }
            LazyRow(state = list, contentPadding = PaddingValues(horizontal = ReferencePageLayout.GUTTER.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(items, key = ::topPickKey) { item ->
                    TopPickPortrait(item, width, topPickKey(item) in feed.releases, active == topPickKey(item)) { open(item) }
                }
            }
        }
    } else StyledItems(style, items, open)
}

@Composable
internal fun TopPicksScreen(bottomPadding: Dp) {
    val nav = LocalNavigator.current
    val c = LocalContainer.current
    val settings = LocalAppSettings.current
    val owner = "${settings.authUser}:${settings.dataSyncId}:${settings.cookie.hashCode()}"
    val online by c.network.online.collectAsState()
    val disliked by c.library.dislikedIds.collectAsState()
    val cached by produceState(emptyList<Shelf>(), owner) { value = emptyList(); value = c.homeCache.read().orEmpty() }
    val fallback = rememberTopPicks(cached, emptyList(), online, 0, enabled = nav.topPicksSnapshot?.first != owner)
    val snapshot = nav.topPicksSnapshot?.takeIf { it.first == owner }?.second
    val feed = snapshot ?: fallback
    val items = remember(feed, online, disliked) { feed?.items.orEmpty().filter { item ->
        (item !is SongItem || item.id !in disliked) && (online || item is SongItem && c.availableOffline(item.id))
    } }
    val title = if (feed?.personalized == false) tr(R.string.bp_discover_music) else tr(R.string.bp_top_picks)
    SubPage(title, bottomPadding) {
        if (feed == null) item { LoadingState() }
        else if (items.isEmpty()) item { EmptyState(PrismIcons.Album, tr(R.string.nothing_here_yet), tr(R.string.bp_top_picks_empty)) }
        else items(items, key = ::topPickKey) { item -> if (item is SongItem) ResultRow(item) { nav.open(item) { c.player.playTappedSingle(it.song) } } else ReferenceCollectionRow(item, separator = true) { nav.open(item) { c.player.playTappedSingle(it.song) } } }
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
    val active = selected && !hidden() && !settings.reduceMotion && lifecycle.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
    val motion = active && online && prefs.enabled && prefs.covers && (!metered || (!settings.dataSaver && prefs.onCellular)) &&
        !settings.performancePauses(com.prism.music.data.prefs.PerformancePart.CANVAS)
    val url = c.covers.art(item)
    val palette = rememberArtPalette(url)
    val clip by produceState<CanvasArtwork?>(null, item.id, motion) {
        value = null
        if (!motion) return@produceState
        value = try { withTimeoutOrNull(7000) {
            when (item) {
                is SongItem -> c.canvas.prismCoverFor(item.song)
                is AlbumItem -> c.ytm.album(item.id).songs.firstOrNull()?.let { c.canvas.prismCoverFor(it) }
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
    Box(Modifier.width(width).aspectRatio(.75f).captureMenuBounds { anchor.row = it }.clip(shape).background(base)
        .combinedClickable(onClick = origin.open, onLongClick = target?.let { { menu(it) } })) {
        Artwork(url, Modifier.matchParentSize().blur(24.dp), shape, size = 226)
        Box(Modifier.fillMaxWidth().aspectRatio(1f).graphicsLayer {
            if (station) {
                val wave = kotlin.math.sin(phase.value * 2f * kotlin.math.PI.toFloat())
                scaleX = 1.04f + .04f * wave; scaleY = scaleX; rotationZ = wave * 2f
            }
        }) {
            Artwork(url, Modifier.matchParentSize().collectionArtworkMotion(sourceToken = origin.token), RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp), size = 544)
            if (motion) clip?.let { CanvasPlayer(it, saved = false, isPlaying = true, modifier = Modifier.matchParentSize(), bottomFade = .18f) }
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent, base.copy(alpha = .90f), Color.Black.copy(alpha = .92f)))))
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
            Text(tr(when { release -> R.string.new_release; station -> R.string.bp_artist_station; else -> R.string.picked_for_you }), color = Color.White.copy(alpha = .85f), fontSize = 13.sp, maxLines = 1)
            Text(item.title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(shownKinds(item.subtitle), color = Color.White.copy(alpha = .8f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
