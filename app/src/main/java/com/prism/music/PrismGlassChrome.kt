package com.prism.music

import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prism.music.data.prefs.AppSettings
import com.prism.music.ui.Routes
import com.prism.music.ui.player.MiniPlayer
import com.prism.music.ui.theme.GlassSurface
import com.prism.music.ui.theme.PrismIcons

/** Root-owned query and focus. The existing SearchScreen owns providers, filters, results and history. */
@Stable
class PrismSearchSession {
    val query = mutableStateOf("")
    val focused = mutableStateOf(false)
    var submitCount by mutableIntStateOf(0)
        private set
    fun submit() { if (query.value.isNotBlank()) submitCount++ }
}

/** The search box's text with its cursor: at the end whenever the text comes from elsewhere (a search kept from before). */
@Stable
internal class SearchFieldText(private val session: PrismSearchSession) {
    private var last by mutableStateOf(atEnd(session.query.value))
    val value: androidx.compose.ui.text.input.TextFieldValue
        get() = session.query.value.let { if (last.text == it) last else atEnd(it) }

    fun change(to: androidx.compose.ui.text.input.TextFieldValue) { last = to; session.query.value = to.text }

    private fun atEnd(text: String) = androidx.compose.ui.text.input.TextFieldValue(text, androidx.compose.ui.text.TextRange(text.length))
}

/** One mini-player and one bottom geometry. The expanding field is anchored on the right,
 * and the tab capsule on the left. All positions derive from one root-owned fold, search, player and keyboard state. */
@Composable
internal fun PrismGlassChrome(
    tabs: List<Tab>, active: Tab, settings: AppSettings, compact: Boolean, searching: Boolean,
    compactProgress: State<Float>, searchProgress: State<Float>, miniProgress: State<Float>, keyboardProgress: State<Float>, onExpand: () -> Unit, onSelect: (String) -> Unit,
    onSearch: () -> Unit, onActivateSearch: (Boolean) -> Unit, onOpenPlayer: () -> Unit,
    searchActive: Boolean, searchSession: PrismSearchSession, initialFocus: Boolean, initialVoice: Boolean,
    onActivated: () -> Unit,
) {
    val mini = miniProgress.value.coerceIn(0f, 1f)
    val fold = compactProgress.value.coerceIn(0f, 1f)
    val search = searchProgress.value.coerceIn(0f, 1f)
    val keyboardAmount = keyboardProgress.value.coerceIn(0f, 1f)
    var fieldReady by remember { mutableStateOf(false) }
    val tint = navFill(settings.navBarFill)
    val totalHeight = PrismChromeGeometry.bounds(360f, fold, search, mini, keyboardAmount, tabs.size).height.dp
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val context = LocalContext.current
    val voice = com.prism.music.ui.screens.rememberVoiceSearch { searchSession.query.value = it }
    LaunchedEffect(voice.message) { voice.message?.let { android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_SHORT).show() } }
    LaunchedEffect(searchActive, initialFocus, initialVoice, fieldReady) {
        if (!searchActive) { if (voice.listening) voice.toggle(); searchSession.focused.value = false; return@LaunchedEffect }
        if (fieldReady && (initialFocus || initialVoice)) {
            // Wait for the actual field to attach, not a guessed fold animation duration.
            withFrameNanos { }
            if (initialVoice) voice.toggle() else {
                focusRequester.requestFocus()
                keyboard?.show()
            }
            onActivated()
        }
    }
    fun submit() { searchSession.submit(); focus.clearFocus(); keyboard?.hide() }
    BoxWithConstraints(Modifier.fillMaxWidth().height(totalHeight)) {
        val availableWidth = maxWidth
        val geometry = PrismChromeGeometry.bounds(availableWidth.value, fold, search, mini, keyboardAmount, tabs.size)
        val rowHeight = geometry.rowHeight.dp
        val searchWidth = geometry.searchWidth.dp
        val navWidth = geometry.navWidth.dp
        val detached = compact || searching || geometry.detachedAlpha > .001f
        val navInteractive = keyboardAmount < .01f
        if (navWidth > 1.dp && geometry.navAlpha > .001f) {
            Box(Modifier.offset(y = geometry.rowY.dp).width(navWidth).height(rowHeight)
                .graphicsLayer { alpha = geometry.navAlpha }
                .testTag(if (compact && !searching) "prism:compact-nav" else "prism:expanded-nav")) {
                PrismaFloatingTabs(tabs, active.route, rowHeight, geometry.groupFold, settings, tint,
                    onSelect = { if (it == Routes.SEARCH) onSearch() else onSelect(it) },
                    onExpand = { if (searching) onSearch() else onExpand() },
                    compactTarget = compact || searching, searchInteractionBlocked = !navInteractive,
                    integratedSearch = true, detachedSearchAlpha = geometry.detachedAlpha, fullGroupWidth = availableWidth)
            }
        }
        // Exactly one detached Search surface. At rest Search is an ordinary tab inside
        // the shared capsule; during fold it detaches, and during search it grows in place.
        if (detached && geometry.detachedAlpha > .001f && searchWidth > 1.dp) {
            Box(Modifier.offset(x = geometry.searchX.dp, y = geometry.rowY.dp)
                .width(searchWidth).height(rowHeight).graphicsLayer { alpha = geometry.detachedAlpha }) {
                GlassSurface(Modifier.fillMaxSize(), shape = RoundedCornerShape(50), tint = tint, elevation = 2.dp, adaptive = true) {
                    if ((searching || search > .001f) && geometry.searchFraction > .001f && searchWidth > 120.dp) Row(Modifier.fillMaxSize().padding(horizontal = 4.dp).graphicsLayer { alpha = ((searchWidth.value - 120f) / 32f).coerceIn(0f, 1f) }, verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(48.dp).testTag("prism:search-toggle").clip(CircleShape).clickable(enabled = searching, onClickLabel = "Close search") {
                            if (voice.listening) voice.toggle(); onSearch()
                        }, contentAlignment = Alignment.Center) {
                            Icon(PrismIcons.ArrowBack, "Close search", Modifier.size(24.dp))
                        }
                        Spacer(Modifier.width(4.dp))
                        if (searchActive) {
                            DisposableEffect(Unit) {
                                fieldReady = true
                                onDispose { fieldReady = false }
                            }
                            val field = remember { SearchFieldText(searchSession) }
                            Box(Modifier.weight(1f)) {
                                if (searchSession.query.value.isEmpty()) Text(if (voice.listening) "Listening…" else "Search music", maxLines = 1,
                                    overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                BasicTextField(value = field.value, onValueChange = field::change, singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = { submit() }),
                                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester).onFocusChanged { searchSession.focused.value = it.isFocused }
                                        .onPreviewKeyEvent { e ->
                                            val enter = e.key == androidx.compose.ui.input.key.Key.Enter || e.key == androidx.compose.ui.input.key.Key.NumPadEnter
                                            if (enter && e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown) submit()
                                            enter
                                        })
                            }
                        } else Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(32.dp)).clickable(enabled = searching) { onActivateSearch(false) }, contentAlignment = Alignment.CenterStart) {
                            // What was searched last stays in sight, never an empty box that fills in when it's tapped.
                            val kept = searchSession.query.value
                            Text(kept.ifEmpty { "Search music" }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (kept.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                        }
                        // One button at the end: the microphone while the box is empty, clear once there's text.
                        if (searchSession.query.value.isNotEmpty() && !voice.listening) Box(Modifier.size(48.dp).clip(CircleShape).clickable(enabled = searching) {
                            searchSession.query.value = ""
                            if (searchActive) { runCatching { focusRequester.requestFocus() }; keyboard?.show() }
                        }, contentAlignment = Alignment.Center) {
                            Icon(PrismIcons.Close, "Clear search", Modifier.size(20.dp))
                        } else Box(Modifier.size(48.dp).clip(CircleShape).clickable(enabled = searching) {
                            if (!searchActive) onActivateSearch(true) else { focus.clearFocus(); keyboard?.hide(); voice.toggle() }
                        }, contentAlignment = Alignment.Center) {
                            Icon(if (voice.listening) PrismIcons.Close else PrismIcons.Mic, if (voice.listening) "Cancel listening" else "Voice search",
                                Modifier.size(24.dp).graphicsLayer { if (voice.listening) { scaleX = 1f + voice.level * .12f; scaleY = scaleX } },
                                tint = if (voice.listening) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                        }
                    } else Box(Modifier.fillMaxSize().testTag("prism:search-toggle").clip(CircleShape)
                        .clickable(enabled = compact || searching, onClickLabel = if (searching) "Close search" else "Search") {
                            if (voice.listening) voice.toggle(); onSearch()
                        }, contentAlignment = Alignment.Center) {
                        Icon(if (searching) PrismIcons.ArrowBack else PrismIcons.Search,
                            if (searching) "Close search" else "Search", Modifier.size(28.dp))
                    }
                }
            }
        }
        // The mini-player stays one composition node through the whole fold. Place it
        // above the shrinking tab row until it has horizontal clearance, then descend.
        if (mini > .005f) {
            MiniPlayer(Modifier.offset(x = geometry.miniX.dp, y = geometry.miniY.dp).width(geometry.miniWidth.dp)
                .then(if (mini < .999f) Modifier.graphicsLayer { alpha = mini } else Modifier), compactProgress = geometry.playerFold,
                chromeHeight = geometry.miniHeight.dp, foldingChrome = true, onOpen = onOpenPlayer)
        }
    }
}
