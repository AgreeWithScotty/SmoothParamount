package com.scotty.paramounttv

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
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
import kotlinx.coroutines.withContext

private val Ink = Color(0xFF0E0E10)
private val Paper = Color(0xFFF7F7F5)
private val Muted = Color(0xFFB7B7B2)
private val Tile = Color(0xFF1A1A1E)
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

@Composable
fun TvApp(browse: Browse) {
    val context = LocalContext.current
    artDir = context.cacheDir.resolve("stills").apply { mkdirs() }
    val scope = rememberCoroutineScope()
    val model = remember { AppModel(browse, scope, { (context as? android.app.Activity)?.finish() }).also { it.prime() } }
    ReportActions(model)
    LaunchedEffect(Unit) { model.start() }
    LaunchedEffect(model.gate, model.selected()?.ref, model.pageKind, model.player) {
        if (model.gate == Gate.App && model.player == null) {
            kotlinx.coroutines.delay(700)
            model.browse.refreshViewing(model.rows.drop(model.listIndex).take(6))
        }
    }
    DisposableEffect(model) { onDispose { browse.cancelAuthentication() } }
    BackHandler { model.back() }
    val rootFocus = remember { FocusRequester() }
    LaunchedEffect(model.gate, model.player, model.keyboard, model.pane, model.listIndex) {
        val query = model.pane == Pane.List && model.selected()?.action == "query"
        val typing = model.keyboard > 0 && (model.gate == Gate.Password || model.gate == Gate.Pin || model.gate == Gate.Form || query)
        if (model.player == null && !typing && !query) rootFocus.requestFocus()
    }
    MaterialTheme {
        Box(
            Modifier.fillMaxSize().background(Ink).focusRequester(rootFocus).focusable()
                .onPreviewKeyEvent { event ->
                    if (event.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_BACK) false
                    else if (model.player != null) false
                    else model.remoteKey(event.nativeKeyEvent, event.key)
                },
        ) {
            when {
                model.player != null -> PlayerScreen(model)
                model.gate == Gate.App -> Magazine(model)
                model.gate == Gate.Profiles -> ChoiceList(model, "Who’s watching", model.rows)
                model.gate == Gate.Code -> CodeScreen(model)
                model.gate == Gate.Password -> PasswordScreen(model)
                model.gate == Gate.Pin -> PinScreen(model)
                model.gate == Gate.Form -> AccountForm(model)
                else -> Welcome(model)
            }
            if (model.exitNotice.isNotEmpty()) Type(model.exitNotice, tileType, Modifier.align(Alignment.BottomCenter).background(Ink).padding(20.dp).testTag("exit-notice"))
        }
    }
}

@Composable
private fun Welcome(model: AppModel) {
    Column(Modifier.fillMaxSize().padding(48.dp, 28.dp)) {
        Type("SMOOTH PARAMOUNT", mast)
        Type("Paramount+", navType.copy(color = Muted), Modifier.padding(top = 4.dp, bottom = 20.dp))
        listOf("Activation code", "Email and password", "Browse the catalog", "Create account", "Reset password").forEachIndexed { index, label ->
            val selected = model.gateIndex == index
            Type(label, tileType.copy(fontSize = 26.sp, color = if (selected) Color(0xFFFFC14D) else Paper), Modifier.padding(vertical = 12.dp).testTag(if (selected) "welcome-selected" else "welcome-$index"))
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
    Column(Modifier.fillMaxSize().background(Ink).verticalScroll(rememberScrollState()).padding(36.dp)) {
        Type(form.title.uppercase(), mast.copy(fontSize = 30.sp))
        Type(form.description, meta, Modifier.padding(top = 12.dp, bottom = 16.dp).fillMaxWidth(0.85f))
        form.fields.forEachIndexed { index, field ->
            val selected = model.gateIndex == index
            val reveal = remember { BringIntoViewRequester() }
            LaunchedEffect(selected) { if (selected) reveal.bringIntoView() }
            Column(Modifier.bringIntoViewRequester(reveal).padding(bottom = 6.dp)) {
                Type(field.label, meta.copy(color = if (selected) Color(0xFFFFC14D) else Muted))
                if (field.options.isEmpty()) Field(form.values[field.key].orEmpty(), { if (!form.busy) form.values[field.key] = if (field.key == "pin") it.filter(Char::isDigit).take(4) else it }, field.label, selected, requesters[index], when { field.secret -> KeyboardType.Password; field.key == "email" -> KeyboardType.Email; field.key == "zip" -> KeyboardType.Number; else -> KeyboardType.Text }, field.secret)
                else Type("‹  ${form.values[field.key].orEmpty()}  ›", tileType.copy(color = if (selected) Color(0xFFFFC14D) else Paper), Modifier.padding(vertical = 10.dp))
            }
        }
        listOf(form.submit, "Cancel").forEachIndexed { index, label ->
            val selected = model.gateIndex == form.fields.size + index
            val reveal = remember { BringIntoViewRequester() }
            LaunchedEffect(selected) { if (selected) reveal.bringIntoView() }
            Type(label, tileType.copy(color = if (selected) Color(0xFFFFC14D) else Paper), Modifier.bringIntoViewRequester(reveal).padding(vertical = 12.dp))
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
                Type(title, tileType.copy(fontSize = 28.sp, color = if (selected) Color(0xFFFFC14D) else Paper))
                Type(line, meta.copy(color = Muted))
            }
        }
    }
}

@Composable
private fun CodeScreen(model: AppModel) {
    Column(Modifier.fillMaxSize().padding(48.dp, 28.dp), verticalArrangement = Arrangement.Center) {
        Type("SIGN IN", mast)
        Type("Open paramountplus.com/androidtv and enter this code.", meta, Modifier.padding(top = 12.dp))
        Type(model.code.ifBlank { if (model.message.isBlank()) "Requesting a code" else "Get a new code to try again" }, mast.copy(color = Color(0xFFFFC14D), fontSize = if (model.code.isBlank()) 28.sp else 64.sp), Modifier.padding(vertical = 16.dp).testTag("code-value"))
        listOf("Check now", "Cancel", "Get a new code").forEachIndexed { index, label ->
            Type(label, tileType.copy(color = if (model.gateIndex == index) Color(0xFFFFC14D) else Paper), Modifier.padding(top = 8.dp).testTag(if (model.gateIndex == index) "welcome-selected" else "activation-$index"))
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
        Type("Sign in", tileType.copy(color = if (model.gateIndex == 2) Color(0xFFFFC14D) else Paper), Modifier.padding(top = 16.dp).testTag(if (model.gateIndex == 2) "welcome-selected" else "sign-in"))
        Type("Cancel", tileType.copy(color = if (model.gateIndex == 3) Color(0xFFFFC14D) else Paper), Modifier.padding(top = 10.dp))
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
        cursorBrush = SolidColor(Color(0xFFFFC14D)),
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
        Type("Verify PIN", tileType.copy(color = if (model.gateIndex == 1) Color(0xFFFFC14D) else Paper), Modifier.padding(top = 18.dp))
        Type("Cancel", tileType.copy(color = if (model.gateIndex == 2) Color(0xFFFFC14D) else Paper), Modifier.padding(top = 18.dp))
        if (model.message.isNotBlank()) Type(model.message, meta, Modifier.padding(top = 18.dp))
    }
}

@Composable
private fun Magazine(model: AppModel) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 24.dp)) {
            Masthead(model)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Type(model.pageTitle.uppercase(), mast.copy(fontSize = 28.sp), Modifier.padding(top = 6.dp).testTag("page-title"))
                Type("Account · ${model.browse.profileName.ifBlank { if (model.browse.signedIn) "Profile" else "Sign in" }}${if (!model.browse.signedIn && model.browse.profileName.isNotBlank()) " · checking" else ""}", meta, Modifier.padding(top = 8.dp).testTag("account-header"))
            }
            Type(model.status, meta.copy(color = Muted), Modifier.padding(bottom = 8.dp).testTag("page-status"))
            if (!linearKind(model.pageKind)) Hero(model)
            Spread(model, Modifier.weight(1f))
            LaunchedEffect(model.rows) { prefetch(model.rows) }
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
        Column(Modifier.fillMaxWidth(0.43f).fillMaxSize().background(Color.Black).verticalScroll(rememberScrollState()).padding(28.dp)) {
            if (entry.logo.isNotEmpty()) Still(entry.logo, Modifier.fillMaxWidth().height(58.dp), ContentScale.Fit)
            else Type(entry.title, mast.copy(fontSize = 26.sp))
            Type(entry.detail, meta, Modifier.padding(top = 12.dp, bottom = 24.dp))
            Type(model.browse.viewing(entry).label, meta.copy(color = Muted))
            model.actionsFor(entry).forEachIndexed { index, action ->
                val selected = model.inspector == index
                val reveal = remember { BringIntoViewRequester() }
                LaunchedEffect(selected) { if (selected) reveal.bringIntoView() }
                Type(action, tileType.copy(color = if (selected) Color(0xFFFFC14D) else Paper), Modifier.bringIntoViewRequester(reveal).padding(vertical = 10.dp).testTag(if (selected) "selected-row" else "detail-$index"))
            }
            Type("Back to return", meta.copy(color = Muted), Modifier.padding(top = 12.dp))
            if (model.status.isNotEmpty()) Type(model.status, meta, Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun Masthead(model: AppModel) {
    Row(Modifier.fillMaxWidth().height(36.dp), verticalAlignment = Alignment.CenterVertically) {
        Section.entries.forEachIndexed { index, section ->
            val selected = model.spine == index
            val focused = selected && model.pane == Pane.Spine
            Type(
                section.label.uppercase(),
                navType.copy(fontSize = 14.sp, color = if (focused) Color(0xFFFFC14D) else if (selected) Paper else Muted),
                Modifier.padding(end = 10.dp).testTag(if (focused) "selected-spine" else "spine-${section.name}"),
            )
        }
    }
}

@Composable
private fun Hero(model: AppModel) {
    val entry = model.selected() ?: return
    val image = entry.backdrop.ifBlank { entry.image }
    Row(Modifier.fillMaxWidth().height(190.dp).padding(bottom = 10.dp)) {
        Column(Modifier.weight(0.42f).fillMaxSize().background(Color.Black).padding(14.dp)) {
            if (entry.logo.isNotBlank()) Still(entry.logo, Modifier.fillMaxWidth().height(44.dp), ContentScale.Fit)
            else Type(entry.title, tileType.copy(fontSize = 24.sp))
            Type(entry.detail.lineSequence().firstOrNull().orEmpty(), meta.copy(color = Muted), Modifier.padding(top = 8.dp))
            val mark = model.browse.viewing(entry)
            if (mark.known) Type(mark.label, meta.copy(fontSize = 14.sp), Modifier.padding(top = 6.dp))
        }
        PreviewPanel(model, entry, Modifier.weight(0.58f).fillMaxSize()) {
            if (image.isNotBlank()) Still(image, Modifier.fillMaxSize(), ContentScale.Fit)
        }
    }
}

@Composable
private fun Spread(model: AppModel, modifier: Modifier) {
    val state = rememberLazyListState()
    val field = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val linear = linearKind(model.pageKind)
    LaunchedEffect(model.listIndex, model.rows.size, model.pane) {
        if (model.rows.isNotEmpty() && model.pane == Pane.List) {
            val band = if (linear) model.listIndex else model.listIndex / 3
            state.animateScrollToItem(band.coerceAtLeast(0))
        }
        if (model.pane == Pane.List && model.selected()?.action == "query") {
            field.requestFocus()
            if (model.keyboard > 0) keyboard?.show()
        }
    }
    if (model.rows.isEmpty()) {
        Skeleton(modifier)
        return
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
    val bandHeight = maxHeight.coerceIn(128.dp, 240.dp)
    LazyColumn(state = state, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (linear) {
            items(model.rows.size) { index ->
                ArtTile(model, index, wide = true, modifier = Modifier.fillMaxWidth().height(96.dp), field = field)
            }
        } else {
            val count = model.rows.size
            var index = 0
            val bands = ArrayList<List<Int>>()
            while (index < count) {
                bands.add((index until minOf(index + 3, count)).toList())
                index += 3
            }
            items(bands.size) { band ->
                val ids = bands[band]
                if (band % 2 == 0) {
                    Row(Modifier.fillMaxWidth().height(bandHeight), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ArtTile(model, ids[0], wide = true, modifier = Modifier.weight(2f).fillMaxHeight(), field = field)
                        if (ids.size > 1) {
                            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                ArtTile(model, ids[1], wide = true, modifier = Modifier.fillMaxWidth().weight(1f), field = field, compact = true)
                                if (ids.size > 2) ArtTile(model, ids[2], wide = true, modifier = Modifier.fillMaxWidth().weight(1f), field = field, compact = true)
                            }
                        }
                    }
                } else {
                    Row(Modifier.fillMaxWidth().height(bandHeight), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ids.forEach { id ->
                            ArtTile(model, id, wide = false, modifier = Modifier.weight(1f).fillMaxHeight(), field = field)
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun Skeleton(modifier: Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.weight(2f).aspectRatio(16f / 9f).background(Tile))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Tile))
                Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Tile))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(3) { Box(Modifier.weight(1f).aspectRatio(2f / 3f).background(Tile)) }
        }
    }
}

@Composable
private fun ArtTile(model: AppModel, index: Int, wide: Boolean, modifier: Modifier, field: FocusRequester, compact: Boolean = false) {
    val entry = model.rows.getOrNull(index) ?: return
    val selected = model.pane == Pane.List && model.listIndex == index
    val scale by animateFloatAsState(if (selected) 1.04f else 1f, tween(120), label = "tile")
    val art = if (wide) entry.backdrop.ifEmpty { entry.image } else entry.image.ifEmpty { entry.backdrop }
    val mark = if (wide) entry.logo else ""
    Box(
        modifier.graphicsLayer { scaleX = scale; scaleY = scale; clip = true }
            .background(Tile)
            .border(if (selected) 3.dp else 0.dp, if (selected) FocusLine else Color.Transparent)
            .semantics(mergeDescendants = true) {}
            .testTag(if (selected) "selected-row" else "row-$index"),
    ) {
        if (entry.action == "query") {
            BasicTextField(
                value = model.query,
                onValueChange = { model.query = it },
                textStyle = tileType,
                singleLine = true,
                cursorBrush = SolidColor(Color(0xFFFFC14D)),
                modifier = Modifier.fillMaxSize().padding(16.dp).focusRequester(field).testTag("search-field"),
                decorationBox = { inner ->
                    if (model.query.isEmpty()) Type("Title", meta.copy(color = Muted))
                    inner()
                },
            )
        } else {
            if (art.isNotEmpty()) Still(art, Modifier.fillMaxSize().padding(if (entry.action == "guide") 18.dp else 0.dp), ContentScale.Fit)
            if (mark.isNotEmpty()) Still(mark, Modifier.align(Alignment.TopStart).padding(12.dp).height(36.dp), ContentScale.Fit)
            Box(Modifier.fillMaxWidth().height(72.dp).align(Alignment.BottomCenter).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE60E0E10)))))
            Column(Modifier.align(Alignment.BottomStart).padding(if (compact) 7.dp else 12.dp)) {
                Type(entry.title, tileType.copy(fontSize = if (compact) 16.sp else 22.sp), maxLines = 2)
                val line = friendly(entry.detail).lineSequence().firstOrNull().orEmpty()
                if (selected && line.isNotBlank()) Type(line, meta.copy(color = Muted, fontSize = if (compact) 12.sp else 16.sp), maxLines = 1)
                val viewing = model.browse.viewing(entry)
                if (viewing.known) Type(viewing.label, meta.copy(fontSize = 13.sp, color = Muted))
            }
            val mark = model.browse.viewing(entry)
            if (mark.known && mark.durationMs > 0) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(mark.fraction).height(4.dp).background(Color(0xFF009DFF)))
        }
    }
}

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
    val urls = rows.take(12).flatMap { listOf(it.backdrop, it.image, it.logo) }.filter { it.startsWith("https://") }.distinct()
    withContext(Dispatchers.IO) {
        for (url in urls) {
            if (stills.get(url) == null) loadStill(url)?.let { stills.put(url, it) }
        }
    }
}

private fun artFile(url: String): java.io.File? {
    val root = artDir ?: return null
    val name = url.hashCode().toUInt().toString(16) + ".img"
    return java.io.File(root, name)
}

private fun loadStill(url: String): ImageBitmap? {
    val host = java.net.URI(url).host ?: return null
    val allowed = host == "www.paramountplus.com" || host.endsWith(".paramountplus.com") || host.endsWith(".cbsig.net") || host.endsWith(".paramount.tech")
    if (!allowed || !com.scotty.paramounttv.catalog.ParamountClient.https(url)) return null
    val cached = artFile(url)
    if (cached != null && cached.isFile && cached.length() > 0) {
        val decoded = android.graphics.BitmapFactory.decodeFile(cached.absolutePath)
        if (decoded != null) return decoded.asImageBitmap()
    }
    return try {
        val connection = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 8000
        connection.readTimeout = 12000
        connection.setRequestProperty("User-Agent", "SmoothParamount/${BuildConfig.VERSION_NAME} (Android TV)")
        if (connection.responseCode != 200) return null
        if (connection.contentType?.startsWith("image/") != true) return null
        val bytes = com.scotty.paramounttv.catalog.ParamountClient.readBounded(connection.inputStream, 2 * 1024 * 1024)
        cached?.writeBytes(bytes)
        val decoded = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        decoded.asImageBitmap()
    } catch (_: Exception) {
        null
    }
}
