package com.scotty.paramounttv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import com.scotty.paramounttv.catalog.Entry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Ink = Color(0xFF12110E)
private val Panel = Color(0xFF1C1A16)
private val Raised = Color(0xFF2A261F)
private val Paper = Color(0xFFF3EEE4)
private val Muted = Color(0xFFA89B8C)
private val Amber = Color(0xFFE2A23A)
private val Rule = Color(0xFF3A342C)

private val display = TextStyle(fontFamily = FontFamily.Serif, fontSize = 34.sp, color = Paper, lineHeight = 40.sp)
private val rowTitle = TextStyle(fontFamily = FontFamily.Serif, fontSize = 22.sp, color = Paper)
private val body = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 18.sp, color = Paper, lineHeight = 26.sp)
private val meta = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, color = Muted)

private fun friendly(detail: String): String {
    val mapped = when (detail) {
        "showMovieHybrid" -> "Shows and movies"
        "promotion" -> "Collection"
        "brands" -> "Brands"
        "schedule" -> "Schedule"
        "videoConfig" -> "Videos"
        "onnow" -> "On now"
        else -> null
    }
    return mapped ?: detail
}

@Composable
internal fun LedgerText(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    BasicText(text = text, modifier = modifier, style = style)
}

@Composable
fun TvApp(browse: Browse) {
    val scope = rememberCoroutineScope()
    val model = remember { AppModel(browse, scope) }
    LaunchedEffect(Unit) { model.start() }
    DisposableEffect(model) {
        MainActivity.onRemoteBack = { model.back() }
        onDispose { MainActivity.onRemoteBack = null }
    }
    BackHandler { model.back() }
    val rootFocus = remember { FocusRequester() }
    LaunchedEffect(model.gate, model.player, model.keyboard) {
        val typing = model.keyboard > 0 && (model.gate == Gate.Password || model.selected()?.action == "query")
        if (model.player == null && !typing) rootFocus.requestFocus()
    }
    MaterialTheme {
        Box(
            Modifier
                .fillMaxSize()
                .background(Ink)
                .focusRequester(rootFocus)
                .focusable()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown || model.player != null) false
                    else {
                        val code = event.nativeKeyEvent.keyCode
                        if (code == android.view.KeyEvent.KEYCODE_BACK) {
                            model.back()
                            true
                        } else model.onKey(event.key, event.nativeKeyEvent.repeatCount)
                    }
                },
        ) {
            when {
                model.player != null -> PlayerScreen(model)
                model.gate == Gate.App -> Ledger(model)
                model.gate == Gate.Profiles -> ChoiceList(model, "Who’s watching", model.rows)
                model.gate == Gate.Code -> CodeScreen(model)
                model.gate == Gate.Password -> PasswordScreen(model)
                else -> Welcome(model)
            }
        }
    }
}

@Composable
private fun Welcome(model: AppModel) {
    Column(Modifier.fillMaxSize().padding(48.dp, 28.dp), verticalArrangement = Arrangement.Center) {
        LedgerText("Smooth Paramount", display)
        LedgerText("A ledger for your Paramount+ subscription.", body.copy(color = Muted), Modifier.padding(top = 8.dp, bottom = 28.dp))
        listOf("Activation code", "Email and password", "Browse the catalog").forEachIndexed { index, label ->
            val selected = model.gateIndex == index
            LedgerText(
                label,
                rowTitle.copy(color = if (selected) Amber else Paper),
                Modifier.padding(vertical = 10.dp).testTag(if (selected) "welcome-selected" else "welcome-$index"),
            )
        }
        if (model.message.isNotEmpty()) LedgerText(model.message, body.copy(color = Color(0xFFD46A6A)), Modifier.padding(top = 16.dp))
    }
}

@Composable
private fun CodeScreen(model: AppModel) {
    Column(Modifier.fillMaxSize().padding(48.dp, 28.dp), verticalArrangement = Arrangement.Center) {
        LedgerText("Sign in on another device", display)
        LedgerText("Open paramountplus.com/androidtv and enter this code.", body, Modifier.padding(top = 12.dp))
        LedgerText(
            model.code.ifBlank { "Requesting a code" },
            display.copy(color = Amber, fontSize = 56.sp),
            Modifier.padding(vertical = 24.dp).testTag("code-value"),
        )
        LedgerText("Cancel", rowTitle.copy(color = Amber), Modifier.testTag("welcome-selected"))
        if (model.message.isNotEmpty()) LedgerText(model.message, body.copy(color = Color(0xFFD46A6A)), Modifier.padding(top = 16.dp))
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
        when (model.gateIndex) {
            0 -> emailFocus.requestFocus()
            1 -> passwordFocus.requestFocus()
        }
        keyboard?.show()
    }
    Column(Modifier.fillMaxSize().padding(48.dp, 28.dp), verticalArrangement = Arrangement.Center) {
        LedgerText("Email and password", display)
        Field(email, { email = it }, "Email", model.gateIndex == 0, emailFocus, KeyboardType.Email, false)
        Field(password, { password = it }, "Password", model.gateIndex == 1, passwordFocus, KeyboardType.Password, true)
        LedgerText("Sign in", rowTitle.copy(color = if (model.gateIndex == 2) Amber else Paper), Modifier.padding(top = 18.dp).testTag(if (model.gateIndex == 2) "welcome-selected" else "sign-in"))
        LedgerText("Cancel", rowTitle.copy(color = if (model.gateIndex == 3) Amber else Paper), Modifier.padding(top = 12.dp))
        if (model.message.isNotEmpty()) LedgerText(model.message, body.copy(color = Color(0xFFD46A6A)), Modifier.padding(top = 16.dp))
    }
}

@Composable
private fun Field(
    value: String,
    onValue: (String) -> Unit,
    hint: String,
    selected: Boolean,
    focus: FocusRequester,
    type: KeyboardType,
    secret: Boolean,
) {
    BasicTextField(
        value = value,
        onValueChange = onValue,
        textStyle = body,
        singleLine = true,
        cursorBrush = SolidColor(Amber),
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = type),
        modifier = Modifier.padding(top = 16.dp).fillMaxWidth(0.46f).focusRequester(focus)
            .background(if (selected) Raised else Panel).padding(12.dp)
            .testTag(if (selected) "welcome-selected" else hint),
        decorationBox = { inner ->
            if (value.isEmpty()) LedgerText(hint, meta)
            inner()
        },
    )
}

@Composable
private fun ChoiceList(model: AppModel, title: String, rows: List<Entry>) {
    Column(Modifier.fillMaxSize().padding(48.dp, 28.dp)) {
        LedgerText(title, display, Modifier.testTag("page-title"))
        rows.forEachIndexed { index, entry ->
            val selected = model.gateIndex == index
            LedgerText(
                entry.title + if (entry.detail.isNotBlank()) "  ·  " + entry.detail else "",
                rowTitle.copy(color = if (selected) Amber else Paper),
                Modifier.padding(vertical = 10.dp).testTag(if (selected) "selected-row" else "row-$index"),
            )
        }
        if (model.message.isNotEmpty()) LedgerText(model.message, body.copy(color = Color(0xFFD46A6A)))
    }
}

@Composable
private fun Ledger(model: AppModel) {
    val listState = rememberLazyListState()
    val spineState = rememberLazyListState()
    val keyboard = LocalSoftwareKeyboardController.current
    val field = remember { FocusRequester() }
    LaunchedEffect(model.spine) { spineState.animateScrollToItem(model.spine) }
    LaunchedEffect(model.listIndex, model.rows.size, model.pane) {
        if (model.rows.isNotEmpty() && model.pane != Pane.Spine) listState.animateScrollToItem(model.listIndex)
        if (model.pane == Pane.List && model.selected()?.action == "query" && model.keyboard > 0) {
            field.requestFocus()
            keyboard?.show()
        }
    }
    Row(Modifier.fillMaxSize().padding(48.dp, 28.dp)) {
        LazyColumn(state = spineState, modifier = Modifier.width(220.dp).fillMaxHeight()) {
            itemsIndexed(Section.entries) { index, section ->
                val selected = model.spine == index
                val focused = selected && model.pane == Pane.Spine
                LedgerText(
                    section.label,
                    rowTitle.copy(color = if (focused) Amber else if (selected) Paper else Muted, fontSize = 20.sp),
                    Modifier.padding(vertical = 8.dp).testTag(if (focused) "selected-spine" else "spine-${section.name}"),
                )
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 20.dp)) {
            LedgerText(model.pageTitle, display.copy(fontSize = 28.sp), Modifier.testTag("page-title"))
            LedgerText(model.status, meta, Modifier.padding(bottom = 8.dp).testTag("page-status"))
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                itemsIndexed(model.rows, key = { index, entry -> "$index:${entry.action}:${entry.ref}:${entry.title}" }) { index, entry ->
                    val selected = model.listIndex == index && model.pane != Pane.Spine
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp)
                            .background(if (selected && model.pane == Pane.List) Raised else Color.Transparent)
                            .padding(start = 10.dp, top = 8.dp, bottom = 8.dp)
                            .semantics(mergeDescendants = true) {}
                            .testTag(if (selected && model.pane == Pane.List) "selected-row" else "row-$index"),
                    ) {
                        Box(Modifier.width(4.dp).height(36.dp).background(if (selected && model.pane == Pane.List) Amber else Color.Transparent))
                        Column(Modifier.padding(start = 12.dp)) {
                            if (entry.action == "query") {
                                BasicTextField(
                                    value = model.query,
                                    onValueChange = { model.query = it },
                                    textStyle = rowTitle,
                                    singleLine = true,
                                    cursorBrush = SolidColor(Amber),
                                    modifier = Modifier.fillMaxWidth().focusRequester(field).testTag("search-field"),
                                    decorationBox = { inner ->
                                        if (model.query.isEmpty()) LedgerText("Title", meta)
                                        inner()
                                    },
                                )
                            } else {
                                LedgerText(entry.title, rowTitle.copy(color = if (selected && model.pane == Pane.List) Amber else Paper))
                            }
                            val line = friendly(entry.detail).lineSequence().firstOrNull().orEmpty()
                            if (line.isNotBlank() && entry.action != "query") LedgerText(line, meta)
                        }
                    }
                }
            }
        }
        Inspector(model, Modifier.width(360.dp).fillMaxHeight().background(Panel).padding(20.dp))
    }
}

@Composable
private fun Inspector(model: AppModel, modifier: Modifier) {
    val entry = model.selected()
    val actions = model.actionsFor(entry)
    Column(modifier) {
        Still(entry?.image.orEmpty())
        LedgerText(entry?.title ?: model.section.label, display.copy(fontSize = 30.sp), Modifier.padding(top = 12.dp))
        actions.forEachIndexed { index, name ->
            val selected = model.pane == Pane.Inspector && model.inspector == index
            Button(
                onClick = { model.chooseInspector(index) },
                modifier = Modifier.padding(top = 10.dp).testTag(if (selected) "selected-action" else "action-$name"),
                scale = ButtonDefaults.scale(focusedScale = 1f),
                colors = ButtonDefaults.colors(
                    containerColor = if (selected) Amber else Rule,
                    contentColor = if (selected) Ink else Paper,
                    focusedContainerColor = Amber,
                    focusedContentColor = Ink,
                ),
            ) { LedgerText(name, body.copy(color = if (selected) Ink else Paper)) }
        }
        LedgerText(friendly(entry?.detail.orEmpty()), body, Modifier.padding(top = 12.dp))
    }
}

@Composable
private fun Still(url: String) {
    var bitmap by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url) {
        bitmap = if (url.startsWith("https://")) withContext(Dispatchers.IO) { loadStill(url) } else null
    }
    val image = bitmap
    if (image != null) {
        Image(bitmap = image, contentDescription = "", modifier = Modifier.fillMaxWidth().height(180.dp), contentScale = ContentScale.Crop)
    }
}

private fun loadStill(url: String): ImageBitmap? {
    val host = java.net.URI(url).host ?: return null
    val allowed = host == "www.paramountplus.com" || host.endsWith(".paramountplus.com") || host.endsWith(".cbsig.net") || host.endsWith(".paramount.tech")
    if (!allowed || !com.scotty.paramounttv.catalog.ParamountClient.https(url)) return null
    return try {
        val connection = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 10000
        connection.readTimeout = 15000
        connection.setRequestProperty("User-Agent", "SmoothParamount/${BuildConfig.VERSION_NAME} (Android TV)")
        if (connection.responseCode != 200) return null
        val type = connection.contentType ?: return null
        if (!type.startsWith("image/")) return null
        val bytes = com.scotty.paramounttv.catalog.ParamountClient.readBounded(connection.inputStream, 4 * 1024 * 1024)
        val decoded = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        decoded.asImageBitmap()
    } catch (_: Exception) {
        null
    }
}
