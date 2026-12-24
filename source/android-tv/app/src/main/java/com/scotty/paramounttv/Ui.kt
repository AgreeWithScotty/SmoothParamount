package com.scotty.paramounttv

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.Crossfade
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.ui.text.font.FontStyle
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

private val Ink = TvPalette.Ink
private val Accent = TvPalette.Blue
private val Paper = TvPalette.White
private val Muted = TvPalette.Muted
private val Tile = TvPalette.Surface
private val FocusLine = Color(0xFFFFFFFF)

private val mast = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 38.sp, color = Paper, letterSpacing = (-0.5).sp)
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
    "Genre" -> "Explore this genre"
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
    LaunchedEffect(Unit) { browse.playbackEvent("ui_design", "cinema_v1"); model.start() }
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
    Box(Modifier.fillMaxSize()) {
        Atmosphere(Modifier.fillMaxSize())
        Row(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 36.dp), horizontalArrangement = Arrangement.spacedBy(48.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                BrandMark(large = true)
                Type("A mountain of\nentertainment.", mast.copy(fontSize = 43.sp, lineHeight = 47.sp), Modifier.padding(top = 35.dp))
                Type("Your favorite stories. Live sports.\nA world worth watching.", meta.copy(color = Muted, lineHeight = 24.sp), Modifier.padding(top = 18.dp))
                Row(Modifier.padding(top = 32.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LabelPill("SHOWS"); LabelPill("MOVIES"); LabelPill("LIVE")
                }
            }
            Column(Modifier.weight(1f).widthIn(max = 390.dp).background(Color(0xB30D192B), RoundedCornerShape(18.dp)).border(1.dp, Color(0xFF243A56), RoundedCornerShape(18.dp)).padding(24.dp)) {
                Type("Welcome in.", mast.copy(fontSize = 27.sp))
                Type("Sign in to start watching.", meta.copy(color = Muted), Modifier.padding(top = 7.dp, bottom = 18.dp))
                listOf("Activate on another device", "Sign in with email", "Explore the catalog", "Create account", "Reset password").forEachIndexed { index, label ->
                    val selected = model.gateIndex == index
                    RemoteChoice(label, selected, Modifier.testTag(if (selected) "welcome-selected" else "welcome-$index"))
                }
                if (model.message.isNotEmpty()) Type(model.message, meta.copy(fontSize = 13.sp, color = Color(0xFFFFA99D)), Modifier.padding(top = 12.dp))
            }
        }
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
    AuthLayout(form.title, form.description) {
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
    val shape = RoundedCornerShape(12.dp)
    Row(modifier.fillMaxWidth().height(84.dp).background(if (selected) Paper else Tile, shape)
        .border(if (selected) 2.dp else 1.dp, if (selected) Accent else Color(0xFF24344C), shape)
        .semantics(mergeDescendants = true) {}.padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(26.dp)).background(if(selected) Color(0xFFDAE9FA) else Color(0xFF1B304D)), contentAlignment = Alignment.Center) {
            if (icon.isNotBlank()) Still(icon, Modifier.fillMaxSize(), ContentScale.Crop)
            else Glyph("account", if(selected) Ink else Paper, 28.dp)
        }
        Column(Modifier.weight(1f)) {
            Type(title, tileType.copy(fontSize = 22.sp, color = if(selected) Ink else Paper))
            if (line.isNotBlank()) Type(line, meta.copy(fontSize = 14.sp, color = if(selected) Color(0xFF41526C) else Muted))
        }
        if(selected) Glyph("arrow", Ink)
    }
}

@Composable
private fun CodeScreen(model: AppModel) {
    Box(Modifier.fillMaxSize()) {
        Atmosphere(Modifier.fillMaxSize())
        Row(Modifier.fillMaxSize().padding(48.dp, 32.dp), horizontalArrangement = Arrangement.spacedBy(60.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                BrandMark(large = true)
                Type("Your screen.\nYour stories.", mast.copy(fontSize = 40.sp, lineHeight = 45.sp), Modifier.padding(top = 32.dp))
                Type("Connect your Paramount+ account to start watching on this TV.", meta.copy(color = Muted, lineHeight = 24.sp), Modifier.padding(top = 16.dp))
            }
            Column(Modifier.weight(1.1f).verticalScroll(rememberScrollState()).background(Color(0xCA101C2E), RoundedCornerShape(18.dp)).border(1.dp, Color(0xFF28415F), RoundedCornerShape(18.dp)).padding(24.dp)) {
                LabelPill("SIGN IN WITH A CODE")
                Type("On your phone or computer, open", meta.copy(color = Muted), Modifier.padding(top = 20.dp))
                Type("paramountplus.com/androidtv", tileType.copy(fontSize = 21.sp), Modifier.padding(top = 6.dp))
                Type("Enter the code below", meta.copy(color = Muted), Modifier.padding(top = 18.dp))
                Type(model.code.ifBlank { if(model.message.isBlank()) "Getting your code…" else "Request a fresh code" }, mast.copy(color = TvPalette.Cyan, fontSize = if(model.code.isBlank()) 26.sp else 52.sp, letterSpacing = if(model.code.isBlank()) 0.sp else 5.sp), Modifier.padding(vertical = 15.dp).testTag("code-value"))
                listOf("Check activation", "Cancel", "Get a new code").forEachIndexed { index, label ->
                    RemoteChoice(label, model.gateIndex == index, Modifier.testTag(if(model.gateIndex == index) "welcome-selected" else "activation-$index"))
                }
                if(model.message.isNotBlank()) Type(model.message, meta.copy(fontSize = 13.sp, color = Color(0xFFFFA99D)), Modifier.padding(top = 12.dp))
            }
        }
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
    AuthLayout("Welcome back.", "Sign in with your Paramount+ email and password.") {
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
        modifier = Modifier.padding(top = 10.dp, bottom = 8.dp).fillMaxWidth().focusRequester(focus)
            .background(if (selected) Color(0xFF173557) else Tile, RoundedCornerShape(8.dp)).border(if (selected) 2.dp else 1.dp, if(selected) Accent else Color(0xFF2A3B54), RoundedCornerShape(8.dp)).padding(16.dp)
            .testTag(if (selected) "welcome-selected" else hint),
        decorationBox = { inner ->
            if (value.isEmpty()) Type(hint, meta.copy(color = Muted))
            inner()
        },
    )
}


@Composable
private fun AuthLayout(title: String, description: String, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Atmosphere(Modifier.fillMaxSize())
        Row(Modifier.fillMaxSize().padding(48.dp, 28.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(48.dp)) {
            Column(Modifier.weight(0.85f)) {
                BrandMark(large = true)
                Type(title, mast.copy(fontSize = 35.sp, lineHeight = 40.sp), Modifier.padding(top = 32.dp))
                Type(description, meta.copy(fontSize = 15.sp, color = Muted, lineHeight = 23.sp), Modifier.padding(top = 16.dp))
            }
            Column(Modifier.weight(1.15f).verticalScroll(rememberScrollState()).background(Color(0xBF101C2E), RoundedCornerShape(16.dp)).border(1.dp, Color(0xFF263D59), RoundedCornerShape(16.dp)).padding(22.dp), content = content)
        }
    }
}

@Composable
private fun ChoiceList(model: AppModel, title: String, rows: List<Entry>) {
    Box(Modifier.fillMaxSize()) {
        Atmosphere(Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(48.dp, 28.dp)) {
            BrandMark()
            Type(title, mast.copy(fontSize = 34.sp), Modifier.padding(top = 25.dp, bottom = 8.dp).testTag("page-title"))
            Type("Choose your profile and make yourself at home.", meta.copy(color = Muted), Modifier.padding(bottom = 20.dp))
            rows.forEachIndexed { index, entry ->
                val selected = model.gateIndex == index
                val reveal = remember { BringIntoViewRequester() }
                LaunchedEffect(selected) { if(selected) reveal.bringIntoView() }
                CoverTile(entry.title, entry.detail, selected, Modifier.widthIn(max = 620.dp).bringIntoViewRequester(reveal).padding(top = 8.dp).testTag(if(selected) "selected-row" else "row-$index"), entry.image)
            }
            if(model.message.isNotBlank()) Type(model.message, meta, Modifier.padding(top = 12.dp))
        }
    }
}

@Composable
private fun PinScreen(model: AppModel) {
    var pin by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(model.keyboard) { if(model.keyboard > 0) { focus.requestFocus(); keyboard?.show() } }
    LaunchedEffect(model.pinSubmitTick) { if(model.pinSubmitTick > 0) { val value = pin; pin = ""; model.submitPin(value) } }
    AuthLayout("A little protection.", "Enter your Paramount+ parental-control PIN to switch profiles.") {
        Glyph("lock", Accent, 32.dp)
        Type("Profile PIN", tileType.copy(fontSize = 23.sp), Modifier.padding(top = 14.dp, bottom = 10.dp))
        Field(pin, { pin = it.filter(Char::isDigit).take(4) }, "PIN", model.gateIndex == 0, focus, KeyboardType.NumberPassword, true)
        RemoteChoice("Verify PIN", model.gateIndex == 1)
        RemoteChoice("Cancel", model.gateIndex == 2)
        if(model.message.isNotBlank()) Type(model.message, meta.copy(color = Color(0xFFFFA99D)), Modifier.padding(top = 14.dp))
    }
}

@Composable
private fun Magazine(model: AppModel) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxHeight < 600.dp
        val utility = linearKind(model.pageKind)
        val selected = model.selected()
        Atmosphere(Modifier.fillMaxSize())
        if(!utility && selected != null) {
            val image = selected.backdrop.ifBlank { selected.image }
            if(image.isNotBlank()) Crossfade(image, animationSpec = tween(320), label = "backdrop", modifier = Modifier.align(Alignment.TopEnd).fillMaxWidth(0.72f).height(if(compact) 305.dp else 425.dp).padding(top = 46.dp)) { url ->
                Still(url, Modifier.fillMaxSize(), if(selected.backdrop.isNotBlank()) ContentScale.Crop else ContentScale.Fit)
            }
            Box(Modifier.fillMaxWidth().height(if(compact) 330.dp else 450.dp).background(Brush.horizontalGradient(0f to Ink, 0.38f to Ink.copy(alpha = 0.94f), 0.67f to Ink.copy(alpha = 0.20f), 1f to Ink.copy(alpha = 0.05f))))
            Box(Modifier.fillMaxWidth().height(if(compact) 330.dp else 450.dp).background(Brush.verticalGradient(0f to Ink, 0.15f to Ink.copy(alpha = 0.94f), 0.40f to Color.Transparent, 0.96f to Ink)))
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 32.dp).padding(top = 12.dp, bottom = 12.dp)) {
            Masthead(model)
            Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Box(Modifier.width(3.dp).height(13.dp).background(Accent, RoundedCornerShape(2.dp)))
                    Type(model.pageTitle, mast.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold), Modifier.testTag("page-title"), maxLines = 1)
                }
                if(model.rows.isNotEmpty() && !utility) Type("${model.listIndex + 1} / ${model.rows.size}", meta.copy(fontSize = 12.sp, color = Muted), maxLines = 1)
            }
            if(!utility && selected != null) Hero(model, if(compact) 104.dp else 150.dp)
            val notice = if(model.pageKind == "mine" && model.browse.libraryNotice.isNotBlank()) model.browse.libraryNotice
                else if(model.pageKind in setOf("progress", "history") && model.browse.accountViewingNotice.isNotBlank()) model.browse.accountViewingNotice
                else model.status.takeUnless { it.matches(Regex("[0-9]+ titles")) }.orEmpty()
            if(notice.isNotBlank()) Type(notice, meta.copy(fontSize = 12.sp, color = Muted), Modifier.padding(bottom = 5.dp).testTag("page-status"), maxLines = 1)
            if(utility) {
                Row(Modifier.weight(1f).fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                    UtilityIntroduction(model, Modifier.weight(0.8f))
                    key(model.pageId) { Spread(model, Modifier.weight(2f)) }
                }
            } else key(model.pageId) { Spread(model, Modifier.weight(1f)) }
            Row(Modifier.fillMaxWidth().height(22.dp).padding(top = 5.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Type(if(model.pane == Pane.Spine) "Choose a section  ·  ↓ Browse" else if(model.selected()?.action in setOf("play", "show")) "OK  Open  ·  Hold OK  Actions" else "OK  Open", meta.copy(fontSize = 11.sp, color = Muted))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Glyph("back", Muted, 12.dp)
                    Type("Back", meta.copy(fontSize = 11.sp, color = Muted))
                }
            }
        }
        if(model.pane == Pane.Inspector) Details(model)
    }
}

@Composable
private fun UtilityIntroduction(model: AppModel, modifier: Modifier) {
    val copy = when(model.pageKind) {
        "search" -> "Find your\nnext favorite." to "Search shows, movies and more."
        "settings" -> "Make it\nyours." to "Playback and viewing preferences."
        "account", "subscription", "devices" -> "Your account." to "Manage your Paramount+ experience."
        "profiles", "manage-profiles" -> "Everyone has\na favorite." to "A space for every viewer."
        "help" -> "Here to help." to "Find answers and get back to watching."
        else -> model.pageTitle to "Smooth Paramount+"
    }
    Column(modifier.padding(top = 14.dp)) {
        Glyph(if(model.pageKind == "search") "search" else if(model.pageKind in setOf("account","subscription","devices","profiles","manage-profiles")) "account" else "settings", Accent, 34.dp)
        Type(copy.first, mast.copy(fontSize = 29.sp, lineHeight = 34.sp), Modifier.padding(top = 24.dp))
        Type(copy.second, meta.copy(fontSize = 14.sp, color = Muted, lineHeight = 21.sp), Modifier.padding(top = 14.dp))
    }
}

@Composable
private fun Details(model: AppModel) {
    val entry = model.selected() ?: return
    Box(Modifier.fillMaxSize().background(Ink).testTag("screen-details")) {
        val image = entry.backdrop.ifBlank { entry.image }
        if(image.isNotEmpty()) Still(image, Modifier.align(Alignment.CenterEnd).fillMaxWidth(0.78f).fillMaxHeight(), if(entry.backdrop.isNotBlank()) ContentScale.Crop else ContentScale.Fit)
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Ink, 0.35f to Ink.copy(alpha = 0.97f), 0.60f to Ink.copy(alpha = 0.58f), 1f to Ink.copy(alpha = 0.05f))))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Ink.copy(alpha = 0.2f), 0.4f to Color.Transparent, 1f to Ink)))
        Row(Modifier.fillMaxSize().padding(36.dp, 24.dp), horizontalArrangement = Arrangement.spacedBy(36.dp)) {
            Column(Modifier.weight(1.12f).verticalScroll(rememberScrollState())) {
                BrandMark()
                Row(Modifier.padding(top = 28.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    LabelPill(if(entry.extra == "live") "LIVE" else if(entry.episodeNumber > 0) "S${entry.seasonNumber} · E${entry.episodeNumber}" else if(entry.action == "show") "SERIES" else "ON DEMAND")
                    val mark = model.browse.viewing(entry)
                    if(mark.completed) LabelPill("WATCHED", TvPalette.Watched)
                }
                if(entry.logo.isNotEmpty()) Still(entry.logo, Modifier.fillMaxWidth(0.8f).height(82.dp).padding(top = 14.dp), ContentScale.Fit)
                else Type(entry.title, mast.copy(fontSize = 35.sp, lineHeight = 39.sp), Modifier.padding(top = 18.dp), maxLines = 3)
                Type(entry.detail, meta.copy(fontSize = 15.sp, color = Color(0xFFCFD8E7), lineHeight = 23.sp), Modifier.padding(top = 16.dp), maxLines = 7)
                val mark = model.browse.viewing(entry)
                if(mark.label.isNotBlank()) Type(mark.label, meta.copy(fontSize = 13.sp, color = if(mark.completed) TvPalette.Watched else TvPalette.Cyan), Modifier.padding(top = 16.dp))
                model.browse.seriesCurrent(entry)?.let { current ->
                    Type("${if(model.browse.viewing(current).completed) "Last watched" else "Continue"} · ${episodeLabel(current)}", meta.copy(fontSize = 14.sp, color = TvPalette.Cyan), Modifier.padding(top = 12.dp))
                    Type(model.browse.viewing(current).label, meta.copy(fontSize = 12.sp, color = Muted), Modifier.padding(top = 4.dp))
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom) {
                Column(Modifier.weight(1f, fill = false).widthIn(max = 330.dp).fillMaxWidth().background(Color(0xDE0A1422), RoundedCornerShape(16.dp)).border(1.dp, Color(0xFF31415B), RoundedCornerShape(16.dp)).verticalScroll(rememberScrollState()).padding(18.dp)) {
                    Type("Start watching", tileType.copy(fontSize = 18.sp), Modifier.padding(bottom = 10.dp))
                    model.actionsFor(entry).forEachIndexed { index, action ->
                        val selected = model.inspector == index
                        RemoteChoice(action, selected, Modifier.focusProperties { canFocus = false }.clickable { model.chooseInspector(index) }.testTag(if(selected) "selected-row" else "detail-$index"))
                    }
                    if(model.status.isNotEmpty()) Type(model.status, meta.copy(fontSize = 12.sp, color = Muted), Modifier.padding(top = 10.dp))
                }
                Type("Back to return", meta.copy(fontSize = 12.sp, color = Muted), Modifier.padding(top = 12.dp))
            }
        }
    }
}

@Composable
private fun Masthead(model: AppModel) {
    val state = rememberLazyListState()
    LaunchedEffect(model.spine) {
        val item = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == model.spine }
        if(item == null || item.offset < state.layoutInfo.viewportStartOffset || item.offset + item.size > state.layoutInfo.viewportEndOffset)
            state.animateScrollToItem(model.spine)
    }
    Row(Modifier.fillMaxWidth().height(53.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        BrandMark(Modifier.width(170.dp))
        LazyRow(state = state, modifier = Modifier.weight(1f).height(45.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            items(Section.entries.size) { index ->
                val section = Section.entries[index]
                val selected = model.spine == index
                val focused = selected && model.pane == Pane.Spine
                val utility = section in setOf(Section.Search, Section.Settings, Section.Account)
                val shape = RoundedCornerShape(8.dp)
                val color = if(focused) Ink else if(selected) Paper else Muted
                Row(Modifier.height(35.dp).background(if(focused) Paper else if(selected) Color(0xE51A2B45) else Color.Transparent, shape)
                    .border(if(focused) 1.5.dp else 0.dp, if(focused) Accent else Color.Transparent, shape).focusProperties { canFocus = false }.clickable { model.chooseSection(index) }
                    .padding(horizontal = if(utility) 11.dp else 12.dp).semantics { this.selected = selected },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    if(utility) Glyph(section.name, color, 17.dp)
                    Type(when(section) { Section.Tv -> "Shows"; Section.Progress -> "Watching"; Section.Live -> "Live TV"; else -> section.label }, navType.copy(fontSize = 14.sp, fontWeight = if(selected) FontWeight.Bold else FontWeight.Medium, color = color), Modifier.testTag(if(focused) "selected-spine" else "spine-${section.name}"))
                }
            }
        }
    }
}

@Composable
private fun Hero(model: AppModel, height: Dp) {
    val entry = model.selected() ?: return
    val mark = model.browse.viewing(entry)
    val current = model.browse.seriesCurrent(entry)
    Row(Modifier.fillMaxWidth().height(height).padding(top = 5.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        Column(Modifier.weight(1.2f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
            if(entry.logo.isNotBlank() && entry.action in setOf("show", "play")) Still(entry.logo, Modifier.widthIn(max = 250.dp).fillMaxWidth(0.7f).height(43.dp), ContentScale.Fit)
            else Type(entry.title, mast.copy(fontSize = 29.sp, lineHeight = 32.sp), maxLines = 1)
            val description = entry.detail.lineSequence().lastOrNull().orEmpty().let(::friendly)
            if(description.isNotBlank()) Type(description, meta.copy(fontSize = 13.sp, lineHeight = 18.sp, color = Color(0xFFBECCDE)), Modifier.padding(top = 6.dp), maxLines = 2)
            if(current != null) Type("${if(model.browse.viewing(current).completed) "Last watched" else "Continue"} · ${episodeLabel(current)} · ${model.browse.viewing(current).shortLabel}", meta.copy(fontSize = 12.sp, color = TvPalette.Cyan), Modifier.padding(top = 5.dp), maxLines = 1)
            else if(mark.known) Type(mark.label, meta.copy(fontSize = 12.sp, color = if(mark.completed) TvPalette.Watched else TvPalette.Cyan), Modifier.padding(top = 5.dp), maxLines = 1)
        }
        Box(Modifier.weight(0.85f).fillMaxHeight()) {
            // Preview is rendered over the backdrop without shrinking the artwork into a thumbnail.
            if(entry.previewRef.isNotBlank() || entry.previewUrl.isNotBlank()) PreviewPanel(model, entry, Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp))) {}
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
        val columns = (maxWidth / 136.dp).toInt().coerceIn(4, 6)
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
        val visibleRows = (maxHeight / 98.dp).toInt().coerceIn(3, 5)
        val cardHeight = (maxHeight - (10 * (visibleRows - 1)).dp) / visibleRows
        LaunchedEffect(pageId, columns, visibleRows) { model.browse.playbackEvent("ui_grid", "columns=$columns rows=$visibleRows") }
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
            LazyVerticalGrid(columns = GridCells.Fixed(columns), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                items(columns * visibleRows) { Box(Modifier.fillMaxWidth().height(cardHeight).background(Tile, RoundedCornerShape(5.dp))) }
            }
        } else if (model.rows.size == 1 && model.rows[0].action == "none" && model.rows[0].image.isBlank()) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Type(model.rows[0].title, tileType.copy(fontSize = 24.sp))
                Type(model.rows[0].detail, meta.copy(color = Muted), Modifier.padding(top = 10.dp))
            }
        } else {
            LazyVerticalGrid(columns = GridCells.Fixed(columns), state = state, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                items(model.rows.size, key = { index -> "${model.rows[index].action}:${model.rows[index].ref}:$index" }) { index -> CatalogCard(model, index, cardHeight) }
            }
        }
    }
}

@Composable
private fun MenuRow(model: AppModel, index: Int, field: FocusRequester) {
    val entry = model.rows[index]
    val selected = model.pane == Pane.List && model.listIndex == index
    val shape = RoundedCornerShape(10.dp)
    val color = if(selected) Ink else Paper
    val hasImage = entry.image.isNotBlank() || entry.backdrop.isNotBlank()
    Row(Modifier.fillMaxWidth().height(if(hasImage) 78.dp else 61.dp).background(if(selected) Paper else Color(0xC8101D30), shape)
        .border(if(selected) 2.dp else 1.dp, if(selected) Accent else Color(0xFF26364E), shape)
        .focusProperties { canFocus = false }.clickable { model.chooseRow(index) }.padding(horizontal = 15.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        if(entry.action == "query") {
            Glyph("search", if(selected) Ink else Muted, 22.dp)
            BasicTextField(value = model.query, onValueChange = { model.query = it }, singleLine = true, textStyle = tileType.copy(fontSize = 20.sp, color = color), cursorBrush = SolidColor(Accent), modifier = Modifier.weight(1f).focusRequester(field).testTag("search-field"), decorationBox = { inner -> if(model.query.isEmpty()) Type("Search shows and movies", meta.copy(color = if(selected) Color(0xFF53647B) else Muted)); inner() })
        } else {
            if(hasImage) Still(entry.backdrop.ifBlank { entry.image }, Modifier.width(90.dp).height(52.dp).clip(RoundedCornerShape(6.dp)), ContentScale.Crop)
            Column(Modifier.weight(1f).testTag(if(selected) "selected-row" else "row-$index")) {
                Type(entry.title, tileType.copy(fontSize = 17.sp, color = color), maxLines = 1)
                if(entry.detail.isNotBlank()) Type(entry.detail.lineSequence().first(), meta.copy(fontSize = 12.sp, color = if(selected) Color(0xFF53647B) else Muted), Modifier.padding(top = 3.dp), maxLines = 1)
            }
            if(entry.action != "none") Glyph("arrow", if(selected) Ink else Muted, 18.dp)
        }
    }
}

@Composable
private fun CatalogCard(model: AppModel, index: Int, height: Dp) {
    val entry = model.rows[index]
    val selected = model.pane == Pane.List && model.listIndex == index
    val image = entry.backdrop.ifBlank { entry.image }
    val shape = RoundedCornerShape(8.dp)
    val category = entry.action in setOf("home", "group", "movies", "collection", "hub", "season")
    val savedId = if(entry.episodeNumber > 0 && entry.seriesId.isNotBlank()) entry.seriesId else entry.ref
    val saved = model.browse.isSaved(savedId)
    val current = model.browse.seriesCurrent(entry)
    val progress = model.browse.viewing(current ?: entry)
    val playable = entry.action == "play" && entry.extra != "live"
    val focus by animateFloatAsState(if(selected) 1f else 0f, tween(150), label = "card-focus")
    Box(Modifier.fillMaxWidth().height(height).padding(2.dp).graphicsLayer { scaleX = 1f + focus * 0.018f; scaleY = 1f + focus * 0.018f; shadowElevation = focus * 10.dp.toPx(); this.shape = shape; clip = false }
        .background(Tile, shape).border(if(selected) 2.dp else 0.dp, if(selected) Paper else Color.Transparent, shape)
        .padding(3.dp).clip(RoundedCornerShape(5.dp)).focusProperties { canFocus = false }.clickable { model.chooseRow(index) }
        .semantics(mergeDescendants = true) { this.selected = selected }.testTag(if(selected) "selected-row" else "row-$index")) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().weight(1f).background(Brush.linearGradient(listOf(Color(0xFF1F3A5E), Color(0xFF101B2D))))) {
                if(image.isNotBlank()) Still(image, Modifier.fillMaxSize(), if(entry.backdrop.isNotBlank()) ContentScale.Crop else ContentScale.Fit)
                else Glyph(if(entry.action == "retry") "retry" else if(category) "grid" else if(entry.action == "signin") "lock" else "play", Color(0xFF7198C6), 30.dp, Modifier.align(Alignment.Center))
                if(category) {
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Transparent, 0.3f to Color.Transparent, 1f to Color(0xF0050B14))))
                    Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(9.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Type(entry.title, tileType.copy(fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold), Modifier.weight(1f), maxLines = 2)
                    }
                }
                if(saved) Box(Modifier.align(Alignment.TopEnd).padding(5.dp).background(Color(0xE6081424), RoundedCornerShape(5.dp)).padding(4.dp)) { Glyph("save", Paper, 12.dp) }
                val badge = when {
                    entry.extra == "live" -> "LIVE"
                    current != null -> "S${current.seasonNumber} E${current.episodeNumber}"
                    playable && (progress.completed || progress.watchedBefore) -> "✓ Watched"
                    entry.episodeNumber > 0 -> "S${entry.seasonNumber} E${entry.episodeNumber}"
                    else -> ""
                }
                if(badge.isNotBlank()) Type(badge, meta.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = if(progress.completed || progress.watchedBefore) TvPalette.Watched else Paper), Modifier.align(Alignment.TopStart).padding(5.dp).background(Color(0xE6081424), RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 3.dp), maxLines = 1)
                if(progress.known && progress.durationMs > 0 && progress.fraction > 0f) {
                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color(0xBB1B2B40)))
                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(progress.fraction).height(3.dp).background(if(progress.completed) TvPalette.Watched else Accent))
                }
            }
            if(!category) {
                Row(Modifier.fillMaxWidth().height(if(playable || current != null) 35.dp else 25.dp).background(if(selected) Color(0xFF1B3658) else Color(0xFF101B2D)).padding(horizontal = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Type(entry.title, tileType.copy(fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold), maxLines = 1)
                        if(playable || current != null) Type(progress.shortLabel, meta.copy(fontSize = 10.sp, lineHeight = 13.sp, color = if(progress.completed) TvPalette.Watched else Muted), maxLines = 1)
                    }
                }
            }
        }
    }
}


@Composable
private fun LabelPill(label: String, color: Color = TvPalette.Cyan) {
    Type(label, meta.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = color), Modifier.background(color.copy(alpha = 0.10f), RoundedCornerShape(4.dp)).border(0.5.dp, color.copy(alpha = 0.25f), RoundedCornerShape(4.dp)).padding(horizontal = 8.dp, vertical = 4.dp), maxLines = 1)
}

@Composable
private fun RemoteChoice(label: String, focused: Boolean, modifier: Modifier = Modifier) {
    val reveal = remember { BringIntoViewRequester() }
    LaunchedEffect(focused) { if(focused) reveal.bringIntoView() }
    val icon = when {
        label.startsWith("Play") || label.startsWith("Resume") -> "play"
        label.contains("My List") -> "save"
        label.startsWith("Cancel") || label.startsWith("Return") -> "back"
        label.contains("Retry") || label.contains("Check") -> "retry"
        else -> "arrow"
    }
    val color = if(focused) Ink else Paper
    Row(modifier.bringIntoViewRequester(reveal).fillMaxWidth().padding(vertical = 3.dp).heightIn(min = 43.dp)
        .background(if(focused) Paper else Color(0x661C2D45), RoundedCornerShape(8.dp))
        .border(if(focused) 1.5.dp else 1.dp, if(focused) Accent else Color(0xFF2A3B54), RoundedCornerShape(8.dp))
        .padding(horizontal = 13.dp, vertical = 10.dp).semantics { selected = focused },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Glyph(icon, color, 17.dp)
        Type(label, tileType.copy(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = if(focused) FontWeight.Bold else FontWeight.Medium, color = color), Modifier.weight(1f), maxLines = 2)
    }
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
