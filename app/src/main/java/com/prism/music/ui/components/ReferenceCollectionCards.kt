package com.prism.music.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import com.prism.music.R
import com.prism.music.tr
import com.prism.music.data.model.*
import com.prism.music.ui.collectionArtworkMotion
import com.prism.music.ui.rememberArtworkOrigin
import com.prism.music.ui.theme.LocalContainer
import com.prism.music.ui.theme.PrismIcons

/** Phone-only collection presentation; preserve all action/selection and transition contracts. */
internal val LocalReferenceCollection = compositionLocalOf { false }

@Composable
internal fun ReferenceCollectionContent(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalReferenceCollection provides (com.prism.music.ui.theme.LocalTabletBrowsingChrome.current == null), content = content)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ReferenceCollectionCard(item: BrowseItem, modifier: Modifier = Modifier, width: Dp = Dp.Unspecified,
    onLongClick: (() -> Unit)? = null, onLongClickAt: ((IntRect?) -> Unit)? = null,
    squareArtwork: Boolean = true, onClick: () -> Unit) {
    if (com.prism.music.ui.theme.LocalTabletBrowsingChrome.current != null) {
        ItemCard(item, modifier, width, onLongClick, onLongClickAt, squareArtwork, onClick)
        return
    }
    val anchor = remember(item.id) { TrackMenuAnchor() }
    val menu = rememberPlayMenu { anchor.row }
    val longPress = onLongClickAt?.let { callback -> { callback(anchor.row) } } ?: onLongClick ?: item.playable()?.let { target -> { menu(target) } }
    val origin = rememberArtworkOrigin(item, onClick)
    val shape = RoundedCornerShape(12.dp)
    val scheme = MaterialTheme.colorScheme
    val pinned by LocalContainer.current.library.pinned.collectAsState()
    val isPinned = pinned.any { it.removePrefix("VL") == item.id.removePrefix("VL") }
    val sizeModifier = if (width == Dp.Unspecified) Modifier.fillMaxWidth() else Modifier.width(width)
    Column(modifier.then(sizeModifier).captureMenuBounds { anchor.row = it }.combinedClickable(onClick = origin.open, onLongClick = longPress)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            Artwork(LocalContainer.current.covers.art(item), Modifier.matchParentSize().collectionArtworkMotion(sourceToken = origin.token), shape,
                size = 544, placeholderIcon = referenceItemIcon(item))
            Box(Modifier.matchParentSize().border(.5.dp, scheme.onSurface.copy(alpha = .10f), shape))
            if (isPinned) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(26.dp).clip(RoundedCornerShape(8.dp)).background(scheme.surface.copy(alpha = .88f)), contentAlignment = Alignment.Center) {
                Icon(PrismIcons.PinFilled, tr(R.string.pinned), Modifier.size(15.dp), tint = scheme.onSurface)
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (item.subtitle.isNotBlank()) Text(com.prism.music.data.model.shownKinds(item.subtitle), style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ReferenceCollectionRow(item: BrowseItem, onLongClick: (() -> Unit)? = null, separator: Boolean = false,
    onLongClickAt: ((IntRect?) -> Unit)? = null, onClick: () -> Unit) {
    if (com.prism.music.ui.theme.LocalTabletBrowsingChrome.current != null) {
        com.prism.music.ui.screens.ResultRow(item, onLongClick, separator = separator, onLongClickAt = onLongClickAt, onClick = onClick)
        return
    }
    val anchor = remember(item.id) { TrackMenuAnchor() }
    val menu = rememberPlayMenu { anchor.row }
    val longPress = onLongClickAt?.let { callback -> { callback(anchor.row) } } ?: onLongClick ?: item.playable()?.let { target -> { menu(target) } }
    val origin = rememberArtworkOrigin(item, onClick)
    val scheme = MaterialTheme.colorScheme
    val pinned by LocalContainer.current.library.pinned.collectAsState()
    Row(Modifier.fillMaxWidth().captureMenuBounds { anchor.row = it }.insetSeparator(separator, scheme.background, 76.dp)
        .combinedClickable(onClick = origin.open, onLongClick = longPress).heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Artwork(LocalContainer.current.covers.art(item), Modifier.size(48.dp).collectionArtworkMotion(sourceToken = origin.token), RoundedCornerShape(7.dp), size = 226, placeholderIcon = referenceItemIcon(item))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (item.subtitle.isNotBlank()) Text(com.prism.music.data.model.shownKinds(item.subtitle), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (pinned.any { it.removePrefix("VL") == item.id.removePrefix("VL") }) Icon(PrismIcons.PinFilled, tr(R.string.pinned), Modifier.size(15.dp), tint = scheme.primary)
        if (longPress != null) androidx.compose.material3.IconButton(onClick = longPress, modifier = Modifier.size(44.dp)) {
            Icon(PrismIcons.More, tr(R.string.more), Modifier.size(20.dp), tint = scheme.onSurfaceVariant)
        } else Icon(PrismIcons.ChevronRight, null, Modifier.size(20.dp), tint = scheme.onSurfaceVariant.copy(alpha = .6f))
    }
}

private fun referenceItemIcon(item: BrowseItem) = when (item) {
    is ArtistItem -> PrismIcons.Person
    is AlbumItem -> PrismIcons.Album
    is PodcastItem -> PrismIcons.Podcasts
    is SongItem -> PrismIcons.Song
    else -> PrismIcons.QueueMusic
}
