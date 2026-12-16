package com.prism.music.ui.screens

import androidx.compose.ui.unit.IntRect
import com.prism.music.ui.components.TrackMenuAnchor
import com.prism.music.ui.components.ReferencePageLayout
import com.prism.music.ui.components.captureMenuBounds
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.lifecycle.compose.currentStateAsState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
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
    title.contains("energ", true) || title.contains("workout", true) || title.contains("motivation", true) -> 1
    title.contains("relax", true) || title.contains("chill", true) || title.contains("sleep", true) -> 2
    title.contains("sad", true) || title.contains("blue", true) || title.contains("heartbreak", true) -> 3
    title.contains("focus", true) -> 4
    title.contains("romance", true) || title.contains("love", true) -> 5
    else -> 0
}
private fun MoodItem.tileColor(): Color = when (motif()) {
    1 -> Color(0xFF59B747)
    2 -> Color(0xFF59ADE6)
    3 -> Color(0xFF3043AC)
    4 -> Color(0xFFF28400)
    5 -> Color(0xFFE54F91)
    else -> if (title.contains("feel good", true)) Color(0xFFE9AC40) else Color(color or 0xFF000000).let {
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
        CategoryArt.urls.get(cacheKey)?.let { value = it.takeIf(String::isNotEmpty); return@produceState }
        if (!loadArtwork || !online) return@produceState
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
    val tint = remember(mood.color) { Color(mood.color or 0xFF000000).let { androidx.compose.ui.graphics.lerp(it, Color.Black, .22f) } }
    // Reference-style luminance-to-color ramp; a real photo, not an opaque color overlay.
    val filter = remember(tint) {
        val low = androidx.compose.ui.graphics.lerp(tint, Color.Black, .52f)
        val high = androidx.compose.ui.graphics.lerp(tint, Color.White, .60f)
        val matrix = FloatArray(20)
        listOf(low.red to high.red, low.green to high.green, low.blue to high.blue).forEachIndexed { i, (a,b) ->
            val d = b-a
            matrix[i*5] = .2126f*d; matrix[i*5+1] = .7152f*d; matrix[i*5+2] = .0722f*d; matrix[i*5+4] = a*255f
        }
        matrix[18] = 1f
        androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(matrix))
    }
    Box(modifier.aspectRatio(ReferencePageLayout.EXPLORE_ASPECT).clip(RoundedCornerShape(ReferencePageLayout.EXPLORE_RADIUS.dp)).background(tint).clickable(onClickLabel = mood.title, onClick = onClick)) {
        if (art != null) {
            Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(.73f)) {
                Artwork(art, Modifier.matchParentSize(), RoundedCornerShape(0.dp), size = 226, contentScale = ContentScale.Crop, colorFilter = filter)
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .25f), Color.Transparent))))
            }
        } else MoodSymbol(mood.motif(), Modifier.align(Alignment.CenterEnd).fillMaxHeight(.72f).fillMaxWidth(.42f))
        Text(mood.title, Modifier.align(Alignment.TopStart).fillMaxWidth(.88f).padding(horizontal = 13.dp, vertical = 12.dp), color = Color.White,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun DiscoveryHeading(title: String, onMore: (() -> Unit)? = null) {
    com.prism.music.ui.components.SectionHeader(title, onMore = onMore)
}

@Composable
internal fun HomeMoodDiscovery(picks: List<MoodItem>, all: List<MoodItem>, title: String, style: com.prism.music.data.prefs.SectionStyle, onOpen: (MoodItem) -> Unit) {
    val nav = LocalNavigator.current
    val featured = remember(picks, all) { (picks.ifEmpty { all }).distinctBy { it.identity() }.take(5) }
    // The reference leads with Energy, Relax and Feeling Blue when the provider supplies them.
    val tiles = remember(picks, all) {
        val available = (picks + all).distinctBy { it.identity() }
        (listOf(1, 2, 3).mapNotNull { kind -> available.firstOrNull { it.motif() == kind } } + available)
            .distinctBy { it.identity() }.take(16)
    }
    if (featured.isNotEmpty()) {
        DiscoveryHeading(tr(R.string.bp_top_picks)) { nav.go(Routes.MOODS) }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val cardWidth = (maxWidth * .60f).coerceAtMost(280.dp)
            LazyRow(contentPadding = PaddingValues(horizontal = ReferencePageLayout.GUTTER.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(featured, key = { it.identity() }) { mood ->
                    Box(Modifier.width(cardWidth).aspectRatio(.75f).clip(RoundedCornerShape(12.dp)).background(mood.tileColor()).clickable(onClickLabel = mood.title) { onOpen(mood) }) {
                        Column(Modifier.fillMaxSize().padding(16.dp)) {
                            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                                MoodSymbol(mood.motif(), Modifier.fillMaxWidth(.84f).aspectRatio(1f), animated = true)
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(tr(R.string.bp_mood_for_you), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = .90f))
                            Text(mood.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(tr(mood.descriptionRes()), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = .90f), maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                        CollectionMark(Modifier.align(Alignment.TopEnd).padding(12.dp).size(21.dp, 14.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(ReferencePageLayout.SECTION_GAP.dp))
    }
    if (tiles.isNotEmpty()) {
        DiscoveryHeading(title) { nav.go(Routes.MOODS) }
        // GRID is the historical default for this section; the new default treatment is a
        // reference-style strip of square cards. Explicit list, spotlight and dial modes remain available.
        if (style != com.prism.music.data.prefs.SectionStyle.GRID && style != com.prism.music.data.prefs.SectionStyle.CAROUSEL) {
            StyledItems(style, tiles) { if (it is MoodItem) onOpen(it) }
            return
        }
        LazyRow(contentPadding = PaddingValues(horizontal = ReferencePageLayout.GUTTER.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(tiles, key = { it.identity() }) { mood ->
                DiscoveryMoodTile(mood, Modifier.width(ReferencePageLayout.SHELF_CARD.dp)) { onOpen(mood) }
            }
        }
    }
}

@Composable
internal fun DiscoveryMoodTile(mood: MoodItem, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = mood.title, onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(mood.tileColor())) {
            MoodSymbol(mood.motif(), Modifier.align(Alignment.Center).fillMaxSize(.70f))
            CollectionMark(Modifier.align(Alignment.TopEnd).padding(8.dp).size(17.dp, 11.dp))
        }
        Text(mood.title, Modifier.padding(top = ReferencePageLayout.CREDIT_GAP.dp), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CollectionMark(modifier: Modifier) = Canvas(modifier) {
    // Three shallow stacked collection arcs, in the original mark's 730:484 proportions.
    repeat(3) { i ->
        drawArc(Color.White.copy(alpha = .94f), 12f, 156f, false,
            Offset(size.width * .06f, size.height * (-.36f + i * .30f)), Size(size.width * .88f, size.height * .69f),
            style = Stroke(size.height * .12f, cap = StrokeCap.Round))
    }
}

/** Reference line-art silhouettes. Cached paths do not invalidate the page's glass while idle. */
@Composable
private fun MoodSymbol(motif: Int, modifier: Modifier, animated: Boolean = false) {
    val settings = LocalAppSettings.current
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateAsState()
    val hidden = com.prism.music.ui.components.LocalHiddenByPlayer.current
    val view = androidx.compose.ui.platform.LocalView.current
    var inView by remember { mutableStateOf(false) }
    val phase = remember { androidx.compose.animation.core.Animatable(0f) }
    val active = animated && !settings.reduceMotion && !hidden() && inView && lifecycleState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
    LaunchedEffect(active) {
        if (active) while (true) {
            phase.animateTo(1f, androidx.compose.animation.core.tween(3000, easing = androidx.compose.animation.core.LinearEasing))
            phase.snapTo(0f)
        } else phase.snapTo(0f)
    }
    val motion = if (animated) Modifier.onGloballyPositioned { coordinates ->
        val rect = coordinates.boundsInWindow()
        inView = rect.width > 0 && rect.height > 0 && rect.bottom > 0 && rect.top < view.height && rect.right > 0 && rect.left < view.width
    }.graphicsLayer {
        val wave = kotlin.math.sin(phase.value * 2f * kotlin.math.PI.toFloat())
        scaleX = 1f + wave * .045f
        scaleY = 1f + wave * .045f
        rotationZ = wave * 3f
    } else Modifier

    Spacer(modifier.then(motion).then(Modifier.drawWithCache {
        val w = size.width; val h = size.height
        val path = Path()
        fun at(x: Float, y: Float) = Offset(x*w, y*h)
        val ink = when(motif) {
            1 -> Color(0xFFE2F6A2); 2 -> Color(0xFFB4E9FF); 3 -> Color(0xFF6CC4FF)
            4 -> Color(0xFFFFD6A4); 5 -> Color(0xFFFFB8DC); else -> Color(0xFFFFE8A0)
        }
        val stroke = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
        when(motif) {
            1 -> { // seven vertices of the reference lightning emblem
                listOf(.486f to .123f, .886f to .123f, .532f to .509f, .877f to .509f, .114f to .895f, .409f to .614f, .105f to .614f).forEachIndexed { i,(x,y) ->
                    if(i==0) path.moveTo(x*w,y*h) else path.lineTo(x*w,y*h)
                }; path.close()
            }
            3 -> { // tapering continuous coil, not three separate semicircles
                for (k in 0..320) {
                    val t=k/320f; val angle=Math.PI.toFloat()+t*11f*Math.PI.toFloat()
                    val x=(.5f+.38f*(1f-.72f*t)*kotlin.math.cos(angle))*w
                    val y=(.10f+.78f*t+.075f*(1f-.55f*t)*kotlin.math.sin(angle))*h
                    if(k==0) path.moveTo(x,y) else path.lineTo(x,y)
                }
            }
            5 -> { path.moveTo(.5f*w,.87f*h); path.cubicTo(-.3f*w,.35f*h,.20f*w,-.03f*h,.5f*w,.30f*h); path.cubicTo(.80f*w,-.03f*h,1.3f*w,.35f*h,.5f*w,.87f*h); path.close() }
            0 -> { path.moveTo(.5f*w,.06f*h); path.quadraticTo(.56f*w,.44f*h,.94f*w,.5f*h); path.quadraticTo(.56f*w,.56f*h,.5f*w,.94f*h); path.quadraticTo(.44f*w,.56f*h,.06f*w,.5f*h); path.quadraticTo(.44f*w,.44f*h,.5f*w,.06f*h); path.close() }
        }
        onDrawBehind {
            when(motif) {
                2 -> listOf(Triple(.17f,.44f,.18f),Triple(.38f,.68f,.28f),Triple(.66f,.84f,.36f)).forEach { (cy,ww,hh) -> drawOval(ink, at((1f-ww)/2,cy-hh/2), Size(w*ww,h*hh),style=stroke) }
                4 -> for(i in 1..4) drawCircle(ink,radius=minOf(w,h)*.11f*i,style=stroke)
                else -> drawPath(path,ink,style=stroke)
            }
        }
    }))
}

private fun MoodItem.descriptionRes(): Int = when(motif()) {
    1 -> R.string.bp_mood_energy_desc
    2 -> R.string.bp_mood_relax_desc
    3 -> R.string.bp_mood_blue_desc
    4 -> R.string.bp_mood_focus_desc
    5 -> R.string.bp_mood_love_desc
    else -> if(title.contains("feel good",true)) R.string.bp_mood_good_desc else R.string.bp_mood_discover_desc
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun LibraryQuickRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onLongClick: (() -> Unit)? = null, onLongClickAt: ((IntRect?) -> Unit)? = null, onClick: () -> Unit) {
    val anchor = remember(label) { TrackMenuAnchor() }
    val longPress = onLongClickAt?.let { open -> { open(anchor.row) } } ?: onLongClick
    Row(Modifier.fillMaxWidth().captureMenuBounds { anchor.row = it }.clip(RoundedCornerShape(12.dp)).combinedClickable(onClickLabel = label, onLongClick = longPress, onClick = onClick)
        .heightIn(min = 54.dp).padding(horizontal = ReferencePageLayout.GUTTER.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.Icon(icon, null, Modifier.size(24.dp))
        Text(label, Modifier.weight(1f).padding(start = 16.dp), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        androidx.compose.material3.Icon(PrismIcons.ChevronRight, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
