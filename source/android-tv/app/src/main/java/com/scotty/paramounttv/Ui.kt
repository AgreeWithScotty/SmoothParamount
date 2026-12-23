package com.scotty.paramounttv

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import com.scotty.paramounttv.catalog.Entry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest

private val Ink = Color(0xFF080B13)
private val Accent = Color(0xFF5C9CFF)
private val Paper = Color(0xFFF7F7F5)
private val Muted = Color(0xFF9CAAC3)
private val Tile = Color(0xFF111827)
private val FocusLine = Color(0xFFFFFFFF)

private val mast = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black, fontSize = 40.sp, color = Paper, letterSpacing = (-0.5).sp)
private val navType = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Paper)
private val tileType = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Paper)
private val meta = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, color = Paper)

private val stills = object : android.util.LruCache<String, ImageBitmap>(36) {}
private var artDir: java.io.File? = null

@Composable
internal fun Type(text: String, style: TextStyle, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) {
    BasicText(text = text, modifier = modifier, style = style, maxLines = maxLines, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
}

private fun friendly(detail: String): String = when (detail) {
    "showMovieHybrid" -> "Shows and movies"
    "promotion", "brands" -> "Collection"
    "schedule" -> "Schedule"
    "videoConfig" -> "Videos"
    "onnow" -> "On now"
    else -> detail
}

private fun linearKind(kind: String) = kind in setOf("settings", "account", "diagnostics", "search", "profiles", "manage-profiles", "subscription", "devices", "help")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvApp(browse: Browse) {
    val context = LocalContext.current
    artDir = context.cacheDir.resolve("stills").apply { mkdirs() }
    val scope = rememberCoroutineScope()
    val model = remember { AppModel(browse, scope, { (context as? android.app.Activity)?.finish() }).also { it.prime() } }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, browse) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) scope.launch { browse.syncAccountViewing() }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    ReportActions(model)
    LaunchedEffect(Unit) { model.start() }
    LaunchedEffect(browse.accountViewingRevision) { model.accountViewingChanged() }
    DisposableEffect(model) { onDispose { browse.cancelAuthentication() } }
    val rootFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val imeVisible = WindowInsets.isImeVisible
    BackHandler {
        if (imeVisible) {
            keyboard?.hide(); model.keyboard = 0; rootFocus.requestFocus()
        } else model.back()
    }
    LaunchedEffect(imeVisible) {
        if (!imeVisible && model.keyboard > 0) {
            model.keyboard = 0; rootFocus.requestFocus()
        }
    }
    LaunchedEffect(model.gate, model.player, model.keyboard, model.pane, model.listIndex) {
        val query = model.pane == Pane.List && model.selected()?.action == "query"
        val typing = model.keyboard > 0 && (model.gate == Gate.Password || model.gate == Gate.Pin || model.gate == Gate.Form || query)
        if (model.player == null && !typing) rootFocus.requestFocus()
    }
    MaterialTheme {
        Box(
            Modifier.fillMaxSize().background(Ink).focusRequester(rootFocus).focusable()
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
}

@Composable
private fun Welcome(model: AppModel) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(48.dp, 28.dp)) {
        Image(painterResource(R.drawable.paramount_tv_banner), "Smooth Paramount+", Modifier.width(350.dp).height(140.dp), contentScale = ContentScale.Fit)
        listOf("Activation code", "Email and password", "Browse the catalog", "Create account", "Reset password").forEachIndexed { index, label ->
            val selected = model.gateIndex == index
            RemoteChoice(label, selected, Modifier.testTag(if (selected) "welcome-selected" else "welcome-$index"))
        }
        if (model.message.isNotEmpty()) Type(model.message, meta.copy(color = Color(0xFFFF8A80)), Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun AccountForm(model: AppModel) {
    val form = model.form ?: return
    val keyboard = LocalSoftwareKeyboardController.current
    val requesters = remember(form) { form.fields.map { FocusRequester() } }
    LaunchedEffect(model.keyboard, model.gateIndex) {
        if (model.keyboard > 0 && form.fields.getOrNull(model.gateIndex)?.options?.isEmpty() == true) {
            requesters[model.gateIndex].requestFocus(); keyboard?.show()
        } else keyboard?.hide()
    }
    Column(Modifier.fillMaxSize().background(Ink).verticalScroll(rememberScrollState()).padding(48.dp, 28.dp)) {
        Type(form.title.uppercase(), mast.copy(fontSize = 30.sp))
        Type(form.description, meta, Modifier.padding(top = 12.dp, bottom = 16.dp).fillMaxWidth(0.85f))
        form.fields.forEachIndexed { index, field ->
            val selected = model.gateIndex == index
            val reveal = remember { BringIntoViewRequester() }
            LaunchedEffect(selected) { if (selected) reveal.bringIntoView() }
            Column(Modifier.bringIntoViewRequester(reveal).padding(bottom = 6.dp)) {
                Type(field.label, meta.copy(color = if (selected) Accent else Muted))
                if (field.options.isEmpty()) Field(form.values[field.key].orEmpty(), { if (!form.busy) form.values[field.key] = if (field.key == "pin") it.filter(Char::isDigit).take(4) else it }, field.label, selected, requesters[index], when { field.secret -> KeyboardType.Password; field.key == "email" -> KeyboardType.Email; field.key == "zip" -> KeyboardType.Number; else -> KeyboardType.Text }, field.secret)
                else RemoteChoice("‹  ${form.values[field.key].orEmpty()}  ›", selected)
            }
        }
        listOf(form.submit, "Cancel").forEachIndexed { index, label ->
            val selected = model.gateIndex == form.fields.size + index
            val reveal = remember { BringIntoViewRequester() }
            LaunchedEffect(selected) { if (selected) reveal.bringIntoView() }
            RemoteChoice(label, selected, Modifier.bringIntoViewRequester(reveal))
        }
        if (form.notice.isNotBlank()) Type(form.notice, meta, Modifier.padding(top = 12.dp))
    }
}

@Composable
private fun CoverTile(title: String, line: String, selected: Boolean, modifier: Modifier, icon: String = "") {
    val scale by animateFloatAsState(if (selected) 1.03f else 1f, tween(120), label = "cover")
    Box(
        modifier.fillMaxWidth().height(92.dp).graphicsLayer { scaleX = scale; scaleY = scale }
            .background(if (selected) Color(0xFF2A2418) else Tile)
            .border(if (selected) 3.dp else 0.dp, if (selected) FocusLine else Color.Transparent)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            if (icon.isNotBlank()) Still(icon, Modifier.width(64.dp).height(64.dp), ContentScale.Fit)
            Column {
                Type(title, tileType.copy(fontSize = 28.sp, color = if (selected) Accent else Paper))
                Type(line, meta.copy(color = Muted))
            }
        }
    }
}

@Composable
private fun CodeScreen(model: AppModel) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(48.dp, 28.dp)) {
        Type("SIGN IN", mast)
        Type("Open paramountplus.com/androidtv and enter this code.", meta, Modifier.padding(top = 12.dp))
        Type(model.code.ifBlank { if (model.message.isBlank()) "Requesting a code" else "Get a new code to try again" }, mast.copy(color = Accent, fontSize = if (model.code.isBlank()) 28.sp else 64.sp), Modifier.padding(vertical = 16.dp).testTag("code-value"))
        listOf("Check now", "Cancel", "Get a new code").forEachIndexed { index, label ->
            RemoteChoice(label, model.gateIndex == index, Modifier.testTag(if (model.gateIndex == index) "welcome-selected" else "activation-$index"))
        }
        if (model.message.isNotEmpty()) Type(model.message, meta.copy(color = Color(0xFFFF8A80)), Modifier.padding(top = 12.dp))
    }
}

@Composable
private fun PasswordScreen(model: AppModel) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val emailFocus = remember { FocusRequester() }
    val passwordFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(model.submitTick) {
        if (model.submitTick > 0) {
            val secret = password
            password = ""
            model.submitPassword(email.trim(), secret)
        }
    }
    LaunchedEffect(model.keyboard) {
        if (model.keyboard == 0) return@LaunchedEffect
        if (model.gateIndex == 0) emailFocus.requestFocus() else if (model.gateIndex == 1) passwordFocus.requestFocus()
        keyboard?.show()
    }
    Column(Modifier.fillMaxSize().padding(48.dp, 28.dp), verticalArrangement = Arrangement.Center) {
        Type("EMAIL", mast)
        Field(email, { email = it }, "Email", model.gateIndex == 0, emailFocus, KeyboardType.Email, false)
        Field(password, { password = it }, "Password", model.gateIndex == 1, passwordFocus, KeyboardType.Password, true)
        RemoteChoice("Sign in", model.gateIndex == 2, Modifier.testTag(if (model.gateIndex == 2) "welcome-selected" else "sign-in"))
        RemoteChoice("Cancel", model.gateIndex == 3)
        if (model.message.isNotEmpty()) Type(model.message, meta.copy(color = Color(0xFFFF8A80)), Modifier.padding(top = 12.dp))
    }
}

@Composable
private fun Field(value: String, onValue: (String) -> Unit, hint: String, selected: Boolean, focus: FocusRequester, type: KeyboardType, secret: Boolean) {
    BasicTextField(
        value = value,
        onValueChange = onValue,
        textStyle = tileType,
        singleLine = true,
        cursorBrush = SolidColor(Accent),
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = type),
        modifier = Modifier.padding(top = 14.dp).fillMaxWidth(0.5f).focusRequester(focus)
            .background(if (selected) Color(0xFF2A2418) else Tile).border(if (selected) 3.dp else 0.dp, FocusLine).padding(16.dp)
            .testTag(if (selected) "welcome-selected" else hint),
        decorationBox = { inner ->
            if (value.isEmpty()) Type(hint, meta.copy(color = Muted))
            inner()
        },
    )
}

@Composable
private fun ChoiceList(model: AppModel, title: String, rows: List<Entry>) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(48.dp, 28.dp)) {
        Type(title.uppercase(), mast, Modifier.testTag("page-title"))
        rows.forEachIndexed { index, entry ->
            val selected = model.gateIndex == index
            val reveal = remember { BringIntoViewRequester() }
            LaunchedEffect(selected) { if (selected) reveal.bringIntoView() }
            CoverTile(entry.title, entry.detail, selected, Modifier.bringIntoViewRequester(reveal).padding(top = 12.dp).testTag(if (selected) "selected-row" else "row-$index"), entry.image)
        }
        if (model.message.isNotBlank()) Type(model.message, meta, Modifier.padding(top = 12.dp))
    }
}

@Composable
private fun PinScreen(model: AppModel) {
    var pin by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(model.keyboard) { if (model.keyboard > 0) { focus.requestFocus(); keyboard?.show() } }
    LaunchedEffect(model.pinSubmitTick) { if (model.pinSubmitTick > 0) { val value = pin; pin = ""; model.submitPin(value) } }
    Column(Modifier.fillMaxSize().padding(48.dp)) {
        Type("PROFILE PIN", mast)
        Type("Paramount+ requires your parental-control PIN to switch profiles.", meta, Modifier.padding(vertical = 16.dp))
        Field(pin, { pin = it.filter(Char::isDigit).take(4) }, "PIN", model.gateIndex == 0, focus, KeyboardType.NumberPassword, true)
        RemoteChoice("Verify PIN", model.gateIndex == 1)
        RemoteChoice("Cancel", model.gateIndex == 2)
        if (model.message.isNotBlank()) Type(model.message, meta, Modifier.padding(top = 18.dp))
    }
}

@Composable
private fun Magazine(model: AppModel) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 24.dp)) {
            Masthead(model)
            Row(Modifier.fillMaxWidth().height(30.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Type(model.pageTitle, mast.copy(fontSize = 20.sp), Modifier.testTag("page-title"))
                    val count = model.rows.count { it.ref.isNotBlank() }
                    if (count > 0) Type("$count titles", meta.copy(fontSize = 12.sp, color = Muted))
                }
                Type("Account · ${model.browse.profileName.ifBlank { if (model.browse.signedIn) "Profile" else "Sign in" }}", meta.copy(fontSize = 12.sp, color = Muted), Modifier.testTag("account-header"), maxLines = 1)
            }
            val selected = model.selected()
            if (!linearKind(model.pageKind) && model.pageKind != "search" && selected != null && (selected.ref.isNotBlank() || selected.image.isNotBlank())) Hero(model)
            val notice = if (model.pageKind == "mine" && model.browse.libraryNotice.isNotBlank()) model.browse.libraryNotice
                else if (model.pageKind in setOf("progress", "history") && model.browse.accountViewingNotice.isNotBlank()) model.browse.accountViewingNotice
                else model.status.takeUnless { it.matches(Regex("[0-9]+ titles")) }.orEmpty()
            if (notice.isNotBlank()) Type(notice, meta.copy(fontSize = 12.sp, color = Muted), Modifier.padding(bottom = 5.dp).testTag("page-status"), maxLines = 1)
            key(model.pageId) { Spread(model, Modifier.weight(1f)) }
        }
        if (model.pane == Pane.Inspector) Details(model)
    }
}

@Composable
private fun Details(model: AppModel) {
    val entry = model.selected() ?: return
    Box(Modifier.fillMaxSize().background(Ink).testTag("screen-details")) {
        val image = entry.backdrop.ifBlank { entry.image }
        if (image.isNotEmpty()) Still(image, Modifier.align(Alignment.CenterEnd).fillMaxWidth(0.58f).fillMaxSize(), ContentScale.Fit)
        Column(Modifier.fillMaxWidth(0.43f).fillMaxSize().background(Color.Black).verticalScroll(rememberScrollState()).padding(48.dp, 28.dp)) {
            if (entry.logo.isNotEmpty()) Still(entry.logo, Modifier.fillMaxWidth().height(58.dp), ContentScale.Fit)
            else Type(entry.title, mast.copy(fontSize = 26.sp))
            Type(entry.detail, meta, Modifier.padding(top = 12.dp, bottom = 24.dp))
            Type(model.browse.viewing(entry).label, meta.copy(color = Muted))
            model.browse.seriesCurrent(entry)?.let { current ->
                Type("${if (model.browse.viewing(current).completed) "Last watched" else "Continue"}: ${episodeLabel(current)}", meta.copy(color = Accent), Modifier.padding(top = 8.dp))
                Type(model.browse.viewing(current).label, meta.copy(color = Muted))
            }
            model.actionsFor(entry).forEachIndexed { index, action ->
                val selected = model.inspector == index
                val reveal = remember { BringIntoViewRequester() }
                LaunchedEffect(selected) { if (selected) reveal.bringIntoView() }
                Type(action, tileType.copy(color = if (selected) Accent else Paper), Modifier.bringIntoViewRequester(reveal).fillMaxWidth().padding(vertical = 3.dp).background(if (selected) Color(0xFF12233D) else Color.Transparent).border(if (selected) 1.dp else 0.dp, Accent).padding(10.dp).testTag(if (selected) "selected-row" else "detail-$index"))
            }
            Type("Back to return", meta.copy(color = Muted), Modifier.padding(top = 12.dp))
            if (model.status.isNotEmpty()) Type(model.status, meta, Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun Masthead(model: AppModel) {
    val state = rememberLazyListState()
    LaunchedEffect(model.spine) {
        val item = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == model.spine }
        if (item == null || item.offset < state.layoutInfo.viewportStartOffset || item.offset + item.size > state.layoutInfo.viewportEndOffset)
            state.animateScrollToItem(model.spine)
    }
    LazyRow(state = state, modifier = Modifier.fillMaxWidth().height(34.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items(Section.entries.size) { index ->
            val section = Section.entries[index]
            val selected = model.spine == index
            val focused = selected && model.pane == Pane.Spine
            Column(Modifier.focusProperties { canFocus = false }.clickable { model.chooseSection(index) }.padding(vertical = 4.dp)) {
                Type(section.label, navType.copy(fontSize = 14.sp, color = if (focused) Accent else if (selected) Paper else Muted), Modifier.testTag(if (focused) "selected-spine" else "spine-${section.name}"))
                Box(Modifier.padding(top = 4.dp).height(2.dp).width(if (selected) 22.dp else 0.dp).background(if (focused) Accent else Paper))
            }
        }
    }
}

@Composable
private fun Hero(model: AppModel) {
    val entry = model.selected() ?: return
    val image = entry.backdrop.ifBlank { entry.image }
    Row(Modifier.fillMaxWidth().height(68.dp).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
            Type(entry.title, tileType.copy(fontSize = 21.sp), maxLines = 1)
            val description = entry.detail.lineSequence().lastOrNull().orEmpty().let(::friendly)
            Type(description, meta.copy(fontSize = 13.sp, color = Muted), Modifier.padding(top = 3.dp), maxLines = 1)
            val mark = model.browse.viewing(entry)
            if (mark.known) Type(mark.label, meta.copy(fontSize = 12.sp, color = Muted), maxLines = 1)
            model.browse.seriesCurrent(entry)?.let { current ->
                Type("${if (model.browse.viewing(current).completed) "Last watched" else "Continue"}: ${episodeLabel(current)} · ${model.browse.viewing(current).shortLabel}", meta.copy(fontSize = 12.sp, color = Accent), maxLines = 1)
            }
        }
        if (entry.logo.isNotBlank()) Still(entry.logo, Modifier.width(130.dp).height(44.dp).align(Alignment.CenterVertically), ContentScale.Fit)
        PreviewPanel(model, entry, Modifier.width(122.dp).fillMaxHeight().clip(RoundedCornerShape(4.dp))) {
            if (image.isNotBlank()) Still(image, Modifier.fillMaxSize(), ContentScale.Fit)
        }
    }
}

@Composable
private fun Spread(model: AppModel, modifier: Modifier) {
    val field = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val linear = linearKind(model.pageKind)
    if (linear) {
        val state = rememberLazyListState(model.scrollIndex, model.scrollOffset)
        val pageId = model.pageId
        LaunchedEffect(state, pageId) {
            snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }
                .collect { (index, offset) -> model.rememberScroll(pageId, index, offset) }
        }
        LaunchedEffect(state, pageId, model.rows, model.player, model.gate) {
            snapshotFlow { state.layoutInfo.visibleItemsInfo.map { it.index } }.collectLatest { indices ->
                if (model.gate == Gate.App && model.player == null) {
                    kotlinx.coroutines.delay(600)
                    model.browse.refreshViewing(indices.mapNotNull { model.rows.getOrNull(it) })
                }
            }
        }
        LaunchedEffect(model.menuFocusRevision) {
            if (model.pane == Pane.Spine && model.menuFocusRevision > 0) state.scrollToItem(0)
        }
        LaunchedEffect(model.listIndex, model.pane, model.keyboard) {
            if (model.pane == Pane.List) {
                val visible = state.layoutInfo.visibleItemsInfo
                if (visible.none { it.index == model.listIndex }) state.scrollToItem(model.listIndex.coerceAtLeast(0))
            }
            if (model.pane == Pane.List && model.selected()?.action == "query" && model.keyboard > 0) {
                field.requestFocus(); if (model.keyboard > 0) keyboard?.show()
            }
        }
        LazyColumn(state = state, modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(model.rows.size) { index -> MenuRow(model, index, field) }
        }
        return
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val columns = (maxWidth / 156.dp).toInt().coerceIn(4, 6)
        SideEffect { if (model.gridColumns != columns) model.gridColumns = columns }
        val state = rememberLazyGridState(model.scrollIndex, model.scrollOffset)
        val pageId = model.pageId
        LaunchedEffect(state, pageId) {
            snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }
                .collect { (index, offset) -> model.rememberScroll(pageId, index, offset) }
        }
        LaunchedEffect(state, pageId, model.rows, model.player, model.gate) {
            snapshotFlow { state.layoutInfo.visibleItemsInfo.map { it.index } }.collectLatest { indices ->
                if (model.gate == Gate.App && model.player == null) {
                    kotlinx.coroutines.delay(600)
                    model.browse.refreshViewing(indices.mapNotNull { model.rows.getOrNull(it) })
                }
            }
        }
        LaunchedEffect(model.menuFocusRevision) {
            if (model.pane == Pane.Spine && model.menuFocusRevision > 0) state.scrollToItem(0)
        }
        val visibleRows = (maxHeight / 118.dp).toInt().coerceIn(3, 5)
        val cardHeight = (maxHeight - (8 * (visibleRows - 1)).dp) / visibleRows
        LaunchedEffect(model.listIndex / columns, model.rows.size, model.pane) {
            if (model.pane == Pane.List && model.rows.isNotEmpty()) {
                val item = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == model.listIndex }
                if (item == null || item.offset.y < state.layoutInfo.viewportStartOffset || item.offset.y + item.size.height > state.layoutInfo.viewportEndOffset) {
                    state.scrollToItem(((model.listIndex / columns - visibleRows + 1).coerceAtLeast(0)) * columns)
                }
            }
            prefetch(model.rows.drop((model.listIndex / columns) * columns).take(columns * (visibleRows + 1)))
        }
        if (model.rows.isEmpty()) {
            LazyVerticalGrid(columns = GridCells.Fixed(columns), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
                items(columns * visibleRows) { Box(Modifier.fillMaxWidth().height(cardHeight).background(Tile, RoundedCornerShape(5.dp))) }
            }
        } else if (model.rows.size == 1 && model.rows[0].action == "none" && model.rows[0].image.isBlank()) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Type(model.rows[0].title, tileType.copy(fontSize = 24.sp))
                Type(model.rows[0].detail, meta.copy(color = Muted), Modifier.padding(top = 10.dp))
            }
        } else {
            LazyVerticalGrid(columns = GridCells.Fixed(columns), state = state, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
                items(model.rows.size) { index -> CatalogCard(model, index, cardHeight) }
            }
        }
    }
}

@Composable
private fun MenuRow(model: AppModel, index: Int, field: FocusRequester) {
    val entry = model.rows[index]
    val selected = model.pane == Pane.List && model.listIndex == index
    val shape = RoundedCornerShape(5.dp)
    Row(Modifier.fillMaxWidth().height(57.dp).background(if (selected) Color(0xFF18335D) else Tile, shape).border(if (selected) 1.5.dp else 0.dp, Accent, shape).focusProperties { canFocus = false }.clickable { model.chooseRow(index) }.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (entry.action == "query") {
            BasicTextField(value = model.query, onValueChange = { model.query = it }, singleLine = true, textStyle = tileType.copy(fontSize = 18.sp), cursorBrush = SolidColor(Accent), modifier = Modifier.weight(1f).focusRequester(field).testTag("search-field"), decorationBox = { inner -> if (model.query.isEmpty()) Type("Search titles", meta.copy(color = Muted)); inner() })
        } else {
            Column(Modifier.weight(1f).testTag(if (selected) "selected-row" else "row-$index")) {
                Type(entry.title, tileType.copy(fontSize = 17.sp), maxLines = 1)
                if (entry.detail.isNotBlank()) Type(entry.detail.lineSequence().first(), meta.copy(fontSize = 12.sp, color = Muted), maxLines = 1)
            }
            if (entry.action != "none") Type("›", tileType.copy(fontSize = 24.sp, color = if (selected) Paper else Muted))
        }
    }
}

@Composable
private fun CatalogCard(model: AppModel, index: Int, height: Dp) {
    val entry = model.rows[index]
    val selected = model.pane == Pane.List && model.listIndex == index
    val image = entry.backdrop.ifBlank { entry.image }
    val shape = RoundedCornerShape(5.dp)
    val savedId = if (entry.episodeNumber > 0 && entry.seriesId.isNotBlank()) entry.seriesId else entry.ref
    val saved = model.browse.isSaved(savedId)
    val current = model.browse.seriesCurrent(entry)
    val progress = model.browse.viewing(current ?: entry)
    val playable = entry.action == "play" && entry.extra != "live"
    Column(Modifier.fillMaxWidth().height(height).background(Tile, shape).border(if (selected) 2.dp else 0.5.dp, if (selected) Accent else Color(0xFF223047), shape).clip(shape).focusProperties { canFocus = false }.clickable { model.chooseRow(index) }.semantics(mergeDescendants = true) {}.testTag(if (selected) "selected-row" else "row-$index")) {
        Box(Modifier.fillMaxWidth().weight(1f).background(Color.Black)) {
            if (image.isNotBlank()) Still(image, Modifier.fillMaxSize(), ContentScale.Fit)
            else Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF17294B), Tile)))) {
                Type(if (entry.action == "retry") "↻" else if (entry.action == "group" || entry.action == "movies") "▦" else "+", tileType.copy(fontSize = 28.sp, color = Muted), Modifier.align(Alignment.Center))
            }
            if (saved) Type("✓", meta.copy(fontSize = 13.sp, color = Paper), Modifier.align(Alignment.TopEnd).padding(5.dp).background(Color(0xD0162949), RoundedCornerShape(3.dp)).padding(horizontal = 4.dp, vertical = 1.dp))
            val badge = if (current != null) "${if (progress.completed) "Last watched" else "Continue"} · S${current.seasonNumber} E${current.episodeNumber}" else if (playable) progress.badge else ""
            if (badge.isNotBlank()) Type(badge, meta.copy(fontSize = 10.sp, color = if (progress.completed || progress.watchedBefore) Color(0xFFBCE9CE) else Paper), Modifier.align(Alignment.TopStart).padding(4.dp).background(Color(0xE008101E), RoundedCornerShape(3.dp)).padding(horizontal = 4.dp, vertical = 2.dp), maxLines = 1)
            if (progress.known && progress.durationMs > 0) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(progress.fraction).height(3.dp).background(Accent))
        }
        val title = if (entry.episodeNumber > 0) "S${entry.seasonNumber} E${entry.episodeNumber} · ${entry.title}" else entry.title
        Type(title, tileType.copy(fontSize = 14.sp, color = if (selected) Paper else Color(0xFFDCE5F5)), Modifier.fillMaxWidth().height(24.dp).padding(horizontal = 7.dp, vertical = 3.dp), maxLines = 1)
        if (playable || current != null) Type(progress.shortLabel, meta.copy(fontSize = 11.sp, color = if (progress.completed) Color(0xFFBCE9CE) else Muted), Modifier.fillMaxWidth().height(18.dp).padding(horizontal = 7.dp), maxLines = 1)
    }
}

@Composable
private fun RemoteChoice(label: String, focused: Boolean, modifier: Modifier = Modifier) {
    val reveal = remember { BringIntoViewRequester() }
    LaunchedEffect(focused) { if (focused) reveal.bringIntoView() }
    Type(label, tileType.copy(color = if (focused) Accent else Paper),
        modifier.bringIntoViewRequester(reveal).fillMaxWidth().padding(vertical = 3.dp)
            .background(if (focused) Color(0xFF12233D) else Color.Transparent)
            .border(if (focused) 1.dp else 0.dp, Accent).padding(9.dp)
            .semantics { selected = focused })
}

private fun episodeLabel(entry: com.scotty.paramounttv.catalog.Entry): String =
    if (entry.episodeNumber > 0) "S${entry.seasonNumber} E${entry.episodeNumber} · ${entry.title}" else entry.title

@Composable
private fun Still(url: String, modifier: Modifier, scale: ContentScale) {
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

private suspend fun prefetch(rows: List<Entry>) {
    val urls = rows.map { it.backdrop.ifBlank { it.image } }.filter { it.startsWith("https://") }.distinct()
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
