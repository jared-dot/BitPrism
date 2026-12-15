package com.prism.music.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prism.music.R
import com.prism.music.data.model.MoodItem
import com.prism.music.tr
import com.prism.music.ui.LocalNavigator
import com.prism.music.ui.Routes
import com.prism.music.ui.components.Artwork
import com.prism.music.ui.theme.LocalAppSettings
import com.prism.music.ui.theme.LocalContainer
import com.prism.music.ui.theme.PrismIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull

/** Shared small artwork cache; never retains full category responses or decoded bitmaps. */
private object CategoryArt {
    val urls = android.util.LruCache<String, String>(48)
    val slots = Semaphore(2)
}

private fun MoodItem.identity() = "$id:${params.orEmpty()}"
private fun MoodItem.motif(): Int = when {
    title.contains("energ", true) || title.contains("workout", true) -> 1
    title.contains("relax", true) || title.contains("chill", true) || title.contains("sleep", true) -> 2
    title.contains("sad", true) || title.contains("blue", true) -> 3
    else -> 0
}
private fun MoodItem.tileColor(): Color = when (motif()) {
    1 -> Color(0xFF168650)
    2 -> Color(0xFF007FA4)
    3 -> Color(0xFF3249B5)
    else -> if (title.contains("feel good", true)) Color(0xFFD18800) else Color(color or 0xFF000000).let {
        // Darken bright provider colors to preserve white title contrast.
        androidx.compose.ui.graphics.lerp(it, Color.Black, .35f)
    }
}

/** No generated fake album covers: use a real playlist thumbnail from the category route. */
@Composable
internal fun DiscoveryCategoryCard(mood: MoodItem, modifier: Modifier = Modifier, loadArtwork: Boolean = true, onClick: () -> Unit) {
    val c = LocalContainer.current
    val settings = LocalAppSettings.current
    val online by c.network.online.collectAsState()
    val cacheKey = "${c.ytm.moodsLoadKey()}:${settings.dataSyncId}:${mood.identity()}"
    val art by produceState(CategoryArt.urls.get(cacheKey)?.takeIf { it.isNotEmpty() }, cacheKey, online, loadArtwork) {
        if (!loadArtwork || !online || CategoryArt.urls.get(cacheKey) != null) return@produceState
        try {
            val found = CategoryArt.slots.withPermit {
                CategoryArt.urls.get(cacheKey) ?: withTimeoutOrNull(6000) {
                    c.ytm.categoryArtwork(mood.id, mood.params).orEmpty()
                }?.also { CategoryArt.urls.put(cacheKey, it) }
            }
            value = found?.takeIf { it.isNotEmpty() }
        } catch (cancel: CancellationException) { throw cancel }
        catch (_: Exception) { /* The real category remains available even if preview artwork fails. */ }
    }
    val tint = mood.tileColor()
    Box(modifier.aspectRatio(1.7f).clip(RoundedCornerShape(14.dp)).background(tint).clickable(onClickLabel = mood.title, onClick = onClick)) {
        if (art != null) {
            Artwork(art, Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(.62f), RoundedCornerShape(0.dp), size = 226, contentScale = ContentScale.Crop)
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(tint, tint.copy(alpha = .96f), tint.copy(alpha = .08f)))))
        } else MoodSymbol(mood.motif(), Modifier.align(Alignment.CenterEnd).fillMaxHeight(.72f).fillMaxWidth(.42f))
        Text(mood.title, Modifier.align(Alignment.TopStart).fillMaxWidth(.76f).padding(12.dp), color = Color.White,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun DiscoveryHeading(title: String, onMore: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 20.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (onMore != null) Text(tr(R.string.show_all), Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onMore).padding(10.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
internal fun HomeMoodDiscovery(picks: List<MoodItem>, all: List<MoodItem>, title: String, onOpen: (MoodItem) -> Unit) {
    val nav = LocalNavigator.current
    val featured = remember(picks) { picks.distinctBy { it.identity() }.take(5) }
    val tiles = remember(picks, all) { (picks + all).distinctBy { it.identity() }.take(16) }
    if (featured.isNotEmpty()) {
        DiscoveryHeading(tr(R.string.bp_top_picks)) { nav.go(Routes.MOODS) }
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(featured, key = { it.identity() }) { mood ->
                Box(Modifier.width(168.dp).aspectRatio(.75f).clip(RoundedCornerShape(16.dp)).background(mood.tileColor()).clickable(onClickLabel = mood.title) { onOpen(mood) }) {
                    MoodSymbol(0, Modifier.align(Alignment.Center).offset(y = (-20).dp).size(108.dp))
                    CollectionMark(Modifier.align(Alignment.TopEnd).padding(12.dp).size(24.dp))
                    Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
                        Text(tr(R.string.moods_genres), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = .82f))
                        Text(mood.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Text(tr(R.string.explore), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = .86f), maxLines = 2)
                    }
                }
            }
        }
    }
    if (tiles.isNotEmpty()) {
        DiscoveryHeading(title) { nav.go(Routes.MOODS) }
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(tiles, key = { it.identity() }) { mood ->
                Column(Modifier.width(118.dp).clip(RoundedCornerShape(14.dp)).clickable(onClickLabel = mood.title) { onOpen(mood) }) {
                    Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp)).background(mood.tileColor())) {
                        MoodSymbol(mood.motif(), Modifier.align(Alignment.Center).fillMaxSize(.67f))
                        CollectionMark(Modifier.align(Alignment.TopEnd).padding(8.dp).size(19.dp))
                    }
                    Text(mood.title, Modifier.padding(top = 7.dp), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun CollectionMark(modifier: Modifier) = Canvas(modifier) {
    repeat(3) { i ->
        drawArc(Color.White.copy(alpha = .88f), 205f, 130f, false,
            Offset(size.width * .1f, size.height * (.12f + i * .20f)), Size(size.width * .8f, size.height * .56f),
            style = Stroke(size.width * .08f, cap = StrokeCap.Round))
    }
}

/** Lightweight vector motifs, independent of image cache and playback state. */
@Composable
private fun MoodSymbol(motif: Int, modifier: Modifier) {
    val path = remember { Path() }
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val ink = Color.White.copy(alpha = .68f)
        val stroke = Stroke((minOf(w, h) * .055f).coerceAtLeast(1f), cap = StrokeCap.Round)
        path.reset()
        when (motif) {
            1 -> {
                path.moveTo(w * .60f, h * .06f); path.lineTo(w * .18f, h * .55f); path.lineTo(w * .45f, h * .55f)
                path.lineTo(w * .37f, h * .94f); path.lineTo(w * .82f, h * .43f); path.lineTo(w * .55f, h * .43f); path.close()
                drawPath(path, ink, style = stroke)
            }
            2 -> repeat(3) { i -> drawOval(ink, Offset(w * .16f, h * (.12f + .25f * i)), Size(w * .68f, h * .24f), style = stroke) }
            3 -> repeat(3) { i -> drawArc(ink, 18f, 144f, false, Offset(w * .08f, h * (-.12f + .27f * i)), Size(w * .84f, h * .53f), style = stroke) }
            else -> {
                path.moveTo(w * .5f, h * .04f)
                path.quadraticTo(w * .53f, h * .46f, w * .96f, h * .5f)
                path.quadraticTo(w * .53f, h * .54f, w * .5f, h * .96f)
                path.quadraticTo(w * .47f, h * .54f, w * .04f, h * .5f)
                path.quadraticTo(w * .47f, h * .46f, w * .5f, h * .04f); path.close()
                drawPath(path, ink, style = stroke)
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun LibraryQuickRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).combinedClickable(onClickLabel = label, onLongClick = onLongClick, onClick = onClick)
        .heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.Icon(icon, null, Modifier.size(26.dp))
        Text(label, Modifier.weight(1f).padding(start = 14.dp), style = MaterialTheme.typography.titleMedium)
        androidx.compose.material3.Icon(PrismIcons.ChevronRight, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
