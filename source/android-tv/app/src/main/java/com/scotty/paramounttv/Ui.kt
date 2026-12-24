package com.scotty.paramounttv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import com.scotty.paramounttv.catalog.Entry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

private val Ink = TvPalette.Ink
private val Accent = TvPalette.Blue
private val Paper = TvPalette.White
private val Muted = TvPalette.Muted

private val mast = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 38.sp, color = Paper, letterSpacing = (-0.5).sp)
private val meta = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, color = Paper)

private val stills = object : android.util.LruCache<String, ImageBitmap>(36) {}
private var artDir: java.io.File? = null

@Composable
internal fun Type(text: String, style: TextStyle, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) {
    BasicText(text = text, modifier = modifier, style = style, maxLines = maxLines, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvApp(browse: Browse, openHistory: Boolean = false) {
    val context = LocalContext.current
    artDir = context.cacheDir.resolve("stills").apply { mkdirs() }
    val scope = rememberCoroutineScope()
    val model = remember { AppModel(browse, scope, { (context as? android.app.Activity)?.finish() }).also { it.prime(openHistory) } }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, browse) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) scope.launch { browse.syncAccountViewing() }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(browse, lifecycle, model.gate) {
        if(model.gate == Gate.App) while(true) {
            kotlinx.coroutines.delay(30_000)
            if(lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) browse.syncAccountViewing()
        }
    }
    ReportActions(model)
    LaunchedEffect(Unit) { browse.playbackEvent("ui_design", "discovery_v2"); model.start() }
    LaunchedEffect(browse.accountViewingRevision) { model.accountViewingChanged() }
    DisposableEffect(model) { onDispose { browse.cancelAuthentication() } }
    TvNavigationHost(model)
}

/** Shared production input/Back host, also used by silent native navigation fixtures. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TvNavigationHost(model: AppModel) {
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val focusScope = rememberCoroutineScope()
    val rootFocus = remember { FocusRequester() }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val localView = androidx.compose.ui.platform.LocalView.current
    val view = androidx.activity.compose.LocalActivity.current?.window?.decorView ?: localView
    var nativeImeVisible by remember { mutableStateOf(false) }
    // Floating TV keyboards need not resize the app or dispatch a new layout.
    // Observe native visibility only while a field is editing.
    DisposableEffect(view, model.keyboard > 0) {
        val observer = object : Runnable {
            var wasVisible = false
            override fun run() {
                if(model.keyboard <= 0) return
                val visible = androidx.core.view.ViewCompat.getRootWindowInsets(view)
                    ?.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime()) == true
                nativeImeVisible = visible
                if(wasVisible && !visible) {
                    model.keyboard = 0; focusManager.clearFocus(force = true); rootFocus.requestFocus()
                    return
                }
                wasVisible = visible
                view.postDelayed(this, 80)
            }
        }
        if(model.keyboard > 0) view.post(observer) else nativeImeVisible = false
        onDispose { view.removeCallbacks(observer) }
    }
    val imeVisible = WindowInsets.isImeVisible || nativeImeVisible
    LaunchedEffect(imeVisible) {
        if (!imeVisible && model.keyboard > 0) {
            model.keyboard = 0; focusManager.clearFocus(force = true); rootFocus.requestFocus()
        }
    }
    LaunchedEffect(model.gate, model.gateIndex, model.player, model.keyboard, model.pane, model.listIndex) {
        val query = model.pane == Pane.List && model.selected()?.action == "query"
        val typing = model.keyboard > 0 && (model.gate == Gate.Password || model.gate == Gate.Pin || model.gate == Gate.Form || query)
        if (model.player == null && !typing) rootFocus.requestFocus()
    }
    LaunchedEffect(model.keyboard) { if(model.keyboard == 0) keyboard?.hide() }
    DisposableEffect(lifecycle, model) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if(event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) focusScope.launch {
                withFrameNanos { }
                if(model.player == null && model.keyboard == 0) rootFocus.requestFocus()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    MaterialTheme {
        Box(
            Modifier.fillMaxSize().background(Ink).testTag("tv-remote-root").focusRequester(rootFocus).focusable()
                .onPreviewKeyEvent { event ->
                    if (event.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_BACK) false
                    else if (model.player != null) false
                    else if (imeVisible) false
                    else model.remoteKey(event.nativeKeyEvent, event.key)
                },
        ) {
            when {
                model.player != null -> key(model.playbackRevision) { PlayerScreen(model) }
                model.gate == Gate.App -> Magazine(model)
                model.gate == Gate.Profiles -> ChoiceList(model, "Who’s watching", model.rows)
                model.gate == Gate.Code -> CodeScreen(model)
                model.gate == Gate.Password -> PasswordScreen(model)
                model.gate == Gate.Pin -> PinScreen(model)
                model.gate == Gate.Form -> AccountForm(model)
                else -> Welcome(model)
            }
        }
    }
    // Register after text fields so their internal Back callback cannot leave
    // our remote selection in typing mode after consuming the same press.
    BackHandler {
        if (imeVisible || model.keyboard > 0) {
            keyboard?.hide(); model.keyboard = 0; focusManager.clearFocus(force = true); rootFocus.requestFocus()
        } else model.back()
    }
}

@Composable
internal fun Magazine(model: AppModel) {
    LaunchedEffect(model.pageId, model.rows, model.browse.signedIn) { model.prepareDiscovery() }
    Box(Modifier.fillMaxSize().background(Ink)) {
        if(model.seriesView != null) key(model.pageId) { SeriesScreen(model) }
        else if(model.discovery && model.discoveryRails.isNotEmpty()) key(model.pageId) { DiscoveryContent(model) }
        else key(model.pageId) { ApplicationPage(model) }
        NavigationRail(model)
        if(model.pane == Pane.Inspector) Details(model)
    }
}

@Composable
private fun Details(model: AppModel) {
    val entry = model.selected() ?: return
    val mark = model.browse.viewing(entry)
    val current = model.browse.seriesCurrent(entry)
    val actions = model.actionsFor(entry)
    var previousActions by remember(entry.ref, entry.title) { mutableStateOf(actions) }
    LaunchedEffect(actions) {
        val selectedAction = previousActions.getOrNull(model.inspector)
        model.inspector = actions.indexOf(selectedAction).takeIf { it >= 0 } ?: model.inspector.coerceIn(0, (actions.size - 1).coerceAtLeast(0))
        previousActions = actions
    }
    val actionScroll = rememberLazyListState()
    val detailScroll = rememberScrollState()
    var previousScrollTick by remember(entry.ref, entry.title) { androidx.compose.runtime.mutableIntStateOf(model.detailScrollTick) }
    LaunchedEffect(model.detailScrollTick) {
        val delta = model.detailScrollTick - previousScrollTick
        previousScrollTick = model.detailScrollTick
        detailScroll.animateScrollTo((detailScroll.value + delta * 72).coerceIn(0, detailScroll.maxValue))
    }
    LaunchedEffect(model.inspector, actions) {
        val item = actionScroll.layoutInfo.visibleItemsInfo.firstOrNull { it.index == model.inspector }
        if(item == null || item.offset < 0 || item.offset + item.size > actionScroll.layoutInfo.viewportEndOffset) actionScroll.animateScrollToItem(model.inspector)
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Ink).testTag("screen-details")) {
        val image = entry.backdrop.ifBlank { entry.image }
        if(image.isNotBlank()) Still(image, Modifier.align(Alignment.CenterEnd).fillMaxWidth(0.88f).fillMaxHeight(), if(entry.backdrop.isNotBlank()) ContentScale.Crop else ContentScale.Fit)
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Ink, 0.28f to Ink.copy(alpha = 0.94f), 0.55f to Ink.copy(alpha = 0.53f), 1f to Ink.copy(alpha = 0.05f))))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Ink.copy(alpha = 0.25f), 0.4f to Color.Transparent, 1f to Ink)))
        Box(Modifier.align(Alignment.TopStart).padding(start = 35.dp, top = 25.dp)) { MountainSymbol(31.dp) }
        Row(Modifier.align(Alignment.TopEnd).padding(32.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) { Glyph("back", Muted, 15.dp); Type("Back", meta.copy(fontSize = 12.sp, color = Muted)) }
        Column(Modifier.align(Alignment.BottomStart).padding(start = 82.dp, end = 42.dp, bottom = 32.dp).heightIn(max = maxHeight - 112.dp)) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(detailScroll)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    LabelPill(if(entry.extra == "live") "LIVE" else if(entry.episodeNumber > 0) "S${entry.seasonNumber} · EPISODE ${entry.episodeNumber}" else if(entry.action == "show") "SERIES" else if(entry.action == "none") "ABOUT THE SERIES" else "ON DEMAND")
                    if(entry.action == "play" && entry.extra != "live" && mark.badge.isNotBlank()) LabelPill(mark.badge, if(mark.completed || mark.watchedBefore) TvPalette.Watched else TvPalette.Cyan)
                }
                if(entry.logo.isNotBlank()) Still(entry.logo, Modifier.width(345.dp).height(94.dp).padding(top = 14.dp), ContentScale.Fit)
                else Type(if(entry.action == "none" && entry.title == "About") model.pageTitle else entry.title, mast.copy(fontSize = 42.sp, lineHeight = 46.sp, fontWeight = FontWeight.Black, letterSpacing = (-1).sp), Modifier.fillMaxWidth(0.74f).padding(top = 16.dp), maxLines = 2)
                if(entry.logo.isNotBlank() && entry.episodeNumber > 0) Type(entry.title, ScreenTitle.copy(fontSize = 26.sp, lineHeight = 31.sp), Modifier.padding(top = 9.dp), maxLines = 2)
                if(entry.facts().isNotEmpty()) Type(entry.facts().joinToString("   ·   "), meta.copy(fontSize = 11.sp, color = Muted), Modifier.padding(top = 12.dp), maxLines = 1)
                Type(entry.description(), meta.copy(fontSize = 15.sp, color = Color(0xFFCAD5E5), lineHeight = 23.sp), Modifier.fillMaxWidth(0.67f).padding(top = 15.dp), maxLines = if(entry.action == "none") Int.MAX_VALUE else 4)
                if(current != null) {
                    Type("${if(model.browse.viewing(current).completed) "Last watched" else "Continue"} · ${episodeLabel(current)}", meta.copy(fontSize = 14.sp, color = TvPalette.Cyan), Modifier.padding(top = 14.dp), maxLines = 1)
                    Type(model.browse.viewing(current).label, meta.copy(fontSize = 12.sp, color = Muted), Modifier.padding(top = 5.dp))
                } else if(mark.label.isNotBlank()) Type(mark.label, meta.copy(fontSize = 13.sp, color = TvPalette.Cyan), Modifier.padding(top = 12.dp))
            }
            LazyRow(state = actionScroll, modifier = Modifier.fillMaxWidth().padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(end = 12.dp, top = 4.dp, bottom = 4.dp)) {
                items(actions.size) { index ->
                    val action = actions[index]
                    val selected = model.inspector == index
                    val label = if(action == "Open" && entry.action == "show") "Browse seasons" else action
                    SeriesButton(label, if(action == "Mark watched") "check" else if(action.contains("My List")) "save" else if(action == "Cancel") "back" else if(action == "Open") "tv" else "play", selected,
                        Modifier.testTag(if(selected) "selected-row" else "detail-$index"), primary = action.startsWith("Play") || action.startsWith("Resume") || action == "Watch live", onClick = { model.chooseInspector(index) })
                }
            }
            if(model.status.isNotBlank()) Type(model.status, meta.copy(fontSize = 12.sp, color = Muted), Modifier.padding(top = 12.dp))
        }
    }
}

@Composable
private fun LabelPill(label: String, color: Color = TvPalette.Cyan) {
    Type(label, meta.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = color), Modifier.background(color.copy(alpha = 0.10f), RoundedCornerShape(4.dp)).border(0.5.dp, color.copy(alpha = 0.25f), RoundedCornerShape(4.dp)).padding(horizontal = 8.dp, vertical = 4.dp), maxLines = 1)
}

@Composable
internal fun RemoteChoice(label: String, focused: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit = {}) {
    val reveal = remember { BringIntoViewRequester() }
    LaunchedEffect(focused) { if(focused) reveal.bringIntoView() }
    val icon = when {
        label.startsWith("Play") || label.startsWith("Resume") -> "play"
        label.contains("My List") -> "save"
        label.startsWith("Cancel") || label.startsWith("Return") || label.startsWith("Back") -> "back"
        label.contains("Retry") || label.contains("Check") || label.startsWith("Reset") || label.startsWith("Get a new") -> "retry"
        label.startsWith("Activate") -> "tv"
        label.contains("email") -> "mail"
        label.startsWith("Sign in") -> "lock"
        label.startsWith("Create") -> "add"
        else -> "arrow"
    }
    BrandedAction(label, focused, icon, modifier.bringIntoViewRequester(reveal).fillMaxWidth().padding(vertical = 4.dp), onClick = onClick)
}

internal fun episodeLabel(entry: com.scotty.paramounttv.catalog.Entry): String =
    if (entry.episodeNumber > 0) "S${entry.seasonNumber} E${entry.episodeNumber} · ${entry.title}" else entry.title

@Composable
internal fun Still(url: String, modifier: Modifier, scale: ContentScale) {
    var bitmap by remember(url) { mutableStateOf(stills.get(url)) }
    LaunchedEffect(url) {
        if (bitmap == null && url.startsWith("https://")) {
            val loaded = withContext(Dispatchers.IO) { loadStill(url) }
            if (loaded != null) {
                stills.put(url, loaded)
                bitmap = loaded
            }
        }
    }
    val image = bitmap
    if (image != null) Image(bitmap = image, contentDescription = "", modifier = modifier, contentScale = scale)
}

internal suspend fun prefetch(rows: List<Entry>) {
    val urls = rows.flatMap { listOf(it.episodeImage, it.backdrop.ifBlank { it.image }) }.filter { it.startsWith("https://") }.distinct()
    withContext(Dispatchers.IO) {
        for (batch in urls.chunked(4)) kotlinx.coroutines.coroutineScope {
            batch.map { url -> async { if (stills.get(url) == null) loadStill(url)?.let { stills.put(url, it) } } }.forEach { it.await() }
        }
    }
}

private fun artFile(url: String): java.io.File? {
    val root = artDir ?: return null
    val name = java.security.MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).joinToString("") { "%02x".format(it) } + ".img"
    return java.io.File(root, name)
}

private fun loadStill(url: String): ImageBitmap? {
    if (!com.scotty.paramounttv.catalog.ParamountClient.https(url)) return null
    val cached = artFile(url)
    if (cached != null && cached.isFile && cached.length() > 0) {
        android.graphics.BitmapFactory.decodeFile(cached.absolutePath)?.let { return it.asImageBitmap() }
    }
    var address = url
    repeat(4) {
        if (!com.scotty.paramounttv.catalog.ParamountClient.https(address)) return null
        val connection = java.net.URL(address).openConnection() as java.net.HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 8000; connection.readTimeout = 12000
            connection.setRequestProperty("User-Agent", "SmoothParamount/${BuildConfig.VERSION_NAME} (Android TV)")
            val status = connection.responseCode
            if (status in 300..399) {
                val redirect = connection.getHeaderField("Location") ?: return null
                address = java.net.URI(address).resolve(redirect).toString()
            } else {
                if (status != 200 || connection.contentType?.startsWith("image/") != true) return null
                val bytes = connection.inputStream.use { com.scotty.paramounttv.catalog.ParamountClient.readBounded(it, 2 * 1024 * 1024) }
                val decoded = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
                cached?.writeBytes(bytes)
                return decoded.asImageBitmap()
            }
        } catch (_: Exception) { return null }
        finally { connection.disconnect() }
    }
    return null
}
