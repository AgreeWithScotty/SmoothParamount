package com.scotty.paramounttv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scotty.paramounttv.catalog.Entry

@Composable
internal fun AuthLayout(title: String, description: String, label: String = "Your Paramount+ account", content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Atmosphere(Modifier.fillMaxSize())
        Box(Modifier.align(Alignment.CenterStart).width(480.dp).fillMaxHeight().background(Brush.radialGradient(listOf(Color(0x332F85E8), Color.Transparent), radius = 650f)))
        BrandMark(Modifier.padding(start = 47.dp, top = 27.dp))
        Row(Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 104.dp, bottom = 36.dp), horizontalArrangement = Arrangement.spacedBy(55.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Eyebrow(label)
                Type(title, ScreenTitle.copy(fontSize = 43.sp, lineHeight = 47.sp, fontWeight = FontWeight.Black, letterSpacing = (-1).sp), Modifier.padding(top = 18.dp), maxLines = 3)
                Box(Modifier.width(52.dp).height(3.dp).padding(top = 0.dp).background(TvPalette.Blue).padding(top = 0.dp))
                Type(description, ScreenBody.copy(fontSize = 15.sp, lineHeight = 23.sp), Modifier.padding(top = 20.dp), maxLines = 5)
                Row(Modifier.padding(top = 31.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Glyph("tv", TvPalette.Cyan, 22.dp)
                    Glyph("movies", TvPalette.Muted, 22.dp)
                    Glyph("sports", TvPalette.Muted, 22.dp)
                }
            }
            Column(Modifier.weight(1.03f).heightIn(max = 390.dp).verticalScroll(rememberScrollState()).padding(5.dp), content = content)
        }
        Type("Back to return", ScreenBody.copy(fontSize = 10.sp), Modifier.align(Alignment.BottomStart).padding(start = 48.dp, bottom = 18.dp))
    }
}

@Composable
internal fun Welcome(model: AppModel) {
    AuthLayout("A mountain of\nentertainment.", "Your favorite stories. Live sports.\nA world worth watching.", "Welcome to Smooth Paramount+") {
        Eyebrow("Start watching", Modifier.padding(bottom = 16.dp))
        listOf("Activate on another device", "Sign in with email", "Explore the catalog", "Create account", "Reset password").forEachIndexed { index, label ->
            RemoteChoice(label, model.gateIndex == index, Modifier.testTag(if(model.gateIndex == index) "welcome-selected" else "welcome-$index")) { model.chooseGate(index) }
        }
        if(model.message.isNotBlank()) SurfaceNotice(model.message, Modifier.padding(top = 13.dp))
    }
}

@Composable
internal fun CodeScreen(model: AppModel) {
    AuthLayout("One step\naway.", "Connect your Paramount+ account and start watching on this TV.", "Sign in with a code") {
        Eyebrow("On your phone or computer")
        Type("paramountplus.com/androidtv", CardTitle.copy(fontSize = 20.sp, lineHeight = 26.sp), Modifier.padding(top = 10.dp), maxLines = 2)
        Type("Enter this code", ScreenBody, Modifier.padding(top = 21.dp, bottom = 10.dp))
        Box(Modifier.fillMaxWidth().height(79.dp).tvPanel().testTag("code-value"), contentAlignment = Alignment.Center) {
            Type(model.code.ifBlank { if(model.message.isBlank()) "Getting your code…" else "Request a fresh code" }, ScreenTitle.copy(fontSize = if(model.code.isBlank()) 22.sp else 44.sp, letterSpacing = if(model.code.isBlank()) 0.sp else 5.sp, color = TvPalette.Cyan), maxLines = 1)
        }
        Spacer(Modifier.height(19.dp))
        listOf("Check activation", "Cancel", "Get a new code").forEachIndexed { index, label -> RemoteChoice(label, model.gateIndex == index, Modifier.testTag(if(model.gateIndex == index) "welcome-selected" else "activation-$index")) { model.chooseGate(index) } }
        if(model.message.isNotBlank()) SurfaceNotice(model.message, Modifier.padding(top = 12.dp))
    }
}

@Composable
internal fun PasswordScreen(model: AppModel) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val emailFocus = remember { FocusRequester() }
    val passwordFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(model.submitTick) { if(model.submitTick > 0) { val secret = password; password = ""; model.submitPassword(email.trim(), secret) } }
    LaunchedEffect(model.keyboard) { if(model.keyboard > 0) { if(model.gateIndex == 0) emailFocus.requestFocus() else if(model.gateIndex == 1) passwordFocus.requestFocus(); keyboard?.show() } }
    AuthLayout("Welcome\nback.", "Sign in with your Paramount+ email and password.", "Sign in with email") {
        AccountField(model, 0, email, { email = it }, "Email address", emailFocus, KeyboardType.Email)
        AccountField(model, 1, password, { password = it }, "Password", passwordFocus, KeyboardType.Password, secret = true)
        Spacer(Modifier.height(12.dp))
        RemoteChoice("Sign in", model.gateIndex == 2, Modifier.testTag(if(model.gateIndex == 2) "welcome-selected" else "sign-in")) { model.chooseGate(2) }
        RemoteChoice("Cancel", model.gateIndex == 3) { model.chooseGate(3) }
        if(model.message.isNotBlank()) SurfaceNotice(model.message, Modifier.padding(top = 12.dp))
    }
}

@Composable
internal fun AccountField(model: AppModel, index: Int, value: String, onValue: (String) -> Unit, label: String, focus: FocusRequester, keyboard: KeyboardType, secret: Boolean = false) {
    val selected = model.gateIndex == index
    val reveal = remember { BringIntoViewRequester() }
    LaunchedEffect(selected) { if(selected) reveal.bringIntoView() }
    Column(Modifier.bringIntoViewRequester(reveal).padding(bottom = 12.dp)) {
        Type(label, ScreenBody.copy(fontSize = 11.sp, color = if(selected) TvPalette.Cyan else TvPalette.Muted), Modifier.padding(bottom = 7.dp))
        Row(Modifier.fillMaxWidth().height(49.dp).background(Brush.horizontalGradient(if(selected) listOf(Color(0xFF193A61), Color(0xFF12243C)) else listOf(Color(0xFF102036), Color(0xFF0A1525))), RoundedCornerShape(8.dp))
            .border(if(selected) 1.5.dp else 0.7.dp, if(selected) TvPalette.Cyan else Color(0xFF2B405C), RoundedCornerShape(8.dp)).padding(horizontal = 13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Glyph(if(secret) "lock" else if(keyboard == KeyboardType.Email) "mail" else "account", TvPalette.Muted, 18.dp)
            BasicTextField(value, onValue, modifier = Modifier.weight(1f).focusRequester(focus).onFocusChanged { if(it.isFocused) { model.gateIndex = index; model.keyboard = 1 } }.testTag(if(selected) "welcome-selected" else label),
                enabled = model.gate != Gate.Form || model.form?.busy != true,
                textStyle = CardTitle.copy(fontSize = 17.sp), cursorBrush = SolidColor(TvPalette.Cyan), singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = keyboard), visualTransformation = if(secret) PasswordVisualTransformation() else VisualTransformation.None,
                decorationBox = { inner -> if(value.isEmpty()) Type(label, ScreenBody.copy(fontSize = 14.sp)); inner() })
        }
    }
}

@Composable
internal fun PinScreen(model: AppModel) {
    var pin by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(model.keyboard) { if(model.keyboard > 0) { focus.requestFocus(); keyboard?.show() } }
    LaunchedEffect(model.pinSubmitTick) { if(model.pinSubmitTick > 0) { val value = pin; pin = ""; model.submitPin(value) } }
    AuthLayout("Protected for\nyour family.", "Enter your Paramount+ parental-control PIN to continue.", "Parental controls") {
        Box(Modifier.padding(bottom = 20.dp)) { Glyph("lock", TvPalette.Cyan, 34.dp) }
        AccountField(model, 0, pin, { pin = it.filter(Char::isDigit).take(4) }, "Profile PIN", focus, KeyboardType.NumberPassword, secret = true)
        RemoteChoice("Verify PIN", model.gateIndex == 1) { model.chooseGate(1) }
        RemoteChoice("Cancel", model.gateIndex == 2) { model.chooseGate(2) }
        if(model.message.isNotBlank()) SurfaceNotice(model.message, Modifier.padding(top = 12.dp))
    }
}

@Composable
internal fun AccountForm(model: AppModel) {
    val form = model.form ?: return
    if(form.fields.isEmpty()) { ActionDialog(model, form); return }
    val requesters = remember(form) { form.fields.map { FocusRequester() } }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(model.keyboard, model.gateIndex) {
        if(model.keyboard > 0 && form.fields.getOrNull(model.gateIndex)?.options?.isEmpty() == true) { requesters[model.gateIndex].requestFocus(); keyboard?.show() }
        else keyboard?.hide()
    }
    AuthLayout(form.title, form.description) {
        form.fields.forEachIndexed { index, field ->
            if(field.options.isEmpty()) AccountField(model, index, form.values[field.key].orEmpty(), { if(!form.busy) form.values[field.key] = if(field.key == "pin") it.filter(Char::isDigit).take(4) else it }, field.label, requesters[index], when { field.secret -> KeyboardType.Password; field.key == "email" -> KeyboardType.Email; field.key == "zip" -> KeyboardType.Number; else -> KeyboardType.Text }, field.secret)
            else {
                Type(field.label, ScreenBody.copy(fontSize = 11.sp), Modifier.padding(top = 5.dp, bottom = 5.dp))
                RemoteChoice(form.values[field.key].orEmpty(), model.gateIndex == index, Modifier.padding(bottom = 10.dp)) { model.chooseGate(index) }
            }
        }
        listOf(if(form.busy) "Please wait…" else form.submit, "Cancel").forEachIndexed { at, label ->
            val index = form.fields.size + at
            RemoteChoice(label, model.gateIndex == index) { model.chooseGate(index) }
        }
        if(form.notice.isNotBlank()) SurfaceNotice(form.notice, Modifier.padding(top = 12.dp))
    }
}

@Composable
private fun ActionDialog(model: AppModel, form: NativeForm) {
    Box(Modifier.fillMaxSize()) {
        Atmosphere(Modifier.fillMaxSize())
        BrandMark(Modifier.padding(47.dp, 27.dp))
        Column(Modifier.align(Alignment.Center).widthIn(max = 650.dp).fillMaxWidth().tvPanel().padding(28.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Glyph(actionIcon(form.action), TvPalette.Cyan, 24.dp)
                Eyebrow(if(form.action == "information") "Help & information" else "Confirm your choice")
            }
            Type(form.title, ScreenTitle.copy(fontSize = 29.sp), Modifier.padding(top = 17.dp), maxLines = 2)
            Type(form.description, ScreenBody.copy(fontSize = 14.sp, lineHeight = 22.sp), Modifier.padding(top = 13.dp, bottom = 17.dp))
            Column(Modifier.align(Alignment.End).width(310.dp)) {
                RemoteChoice(if(form.busy) "Please wait…" else form.submit, model.gateIndex == 0) { model.chooseGate(0) }
                RemoteChoice(if(form.action == "information") "Back" else "Cancel", model.gateIndex == 1) { model.chooseGate(1) }
            }
            if(form.notice.isNotBlank()) SurfaceNotice(form.notice, Modifier.padding(top = 10.dp))
        }
    }
}

@Composable
internal fun ChoiceList(model: AppModel, title: String, rows: List<Entry>) {
    val state = rememberLazyListState()
    LaunchedEffect(model.gateIndex, rows.size) {
        if(rows.isEmpty()) return@LaunchedEffect
        val item = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == model.gateIndex }
        if(item == null || item.offset < 0 || item.offset + item.size > state.layoutInfo.viewportEndOffset) state.animateScrollToItem(model.gateIndex)
    }
    Box(Modifier.fillMaxSize()) {
        Atmosphere(Modifier.fillMaxSize())
        BrandMark(Modifier.padding(47.dp, 27.dp))
        Column(Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 50.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Eyebrow("A space for every viewer")
            Type(title + "?", ScreenTitle.copy(fontSize = 39.sp), Modifier.padding(top = 12.dp, bottom = 36.dp).testTag("page-title"))
            if(model.profilesFailed && rows.isEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(15.dp)) {
                BrandedAction("Try again", model.gateIndex == 0, "retry", Modifier.testTag(if(model.gateIndex == 0) "selected-row" else "profile-retry")) { model.chooseGate(0) }
                BrandedAction("Back", model.gateIndex == 1, "back", Modifier.testTag(if(model.gateIndex == 1) "selected-row" else "profile-back")) { model.chooseGate(1) }
            }
            else LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(30.dp), contentPadding = PaddingValues(5.dp)) {
                items(rows.size) { index -> ProfileAvatar(rows[index], model.gateIndex == index, Modifier.width(130.dp).height(166.dp).testTag(if(model.gateIndex == index) "selected-row" else "row-$index")) { model.chooseGate(index) } }
            }
            if(model.message.isNotBlank()) SurfaceNotice(model.message, Modifier.widthIn(max = 620.dp).padding(top = 18.dp))
        }
        Type("Left / Right to choose  ·  OK Continue  ·  Back Return", ScreenBody.copy(fontSize = 11.sp), Modifier.align(Alignment.BottomCenter).padding(bottom = 25.dp))
    }
}
