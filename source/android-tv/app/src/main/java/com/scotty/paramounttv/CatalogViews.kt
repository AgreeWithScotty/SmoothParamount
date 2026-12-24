package com.scotty.paramounttv

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scotty.paramounttv.catalog.Entry
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

@Composable
internal fun ApplicationPage(model: AppModel) {
    val entry = model.selected()
    val plain = utilityKind(model.pageKind) || profileKind(model.pageKind) || model.pageKind == "search"
    val stateOnly = model.rows.size == 1 && model.rows[0].action in setOf("none", "retry", "sign-in", "retry-account") && model.rows[0].image.isBlank() && model.rows[0].backdrop.isBlank()
    Box(Modifier.fillMaxSize()) {
        Atmosphere(Modifier.fillMaxSize())
        if(!plain && entry != null) {
            val image = entry.backdrop.ifBlank { entry.image }
            if(image.isNotBlank()) Crossfade(image, animationSpec = tween(280), label = "catalog-backdrop", modifier = Modifier.align(Alignment.TopEnd).fillMaxWidth(0.83f).fillMaxHeight(0.8f)) { url ->
                PreviewPanel(model, entry, Modifier.fillMaxSize()) { Still(url, Modifier.fillMaxSize(), if(entry.backdrop.isNotBlank()) ContentScale.Crop else ContentScale.Fit) }
            }
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to TvPalette.Ink, 0.36f to TvPalette.Ink.copy(alpha = 0.94f), 1f to TvPalette.Ink.copy(alpha = 0.25f))))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Transparent, 0.65f to TvPalette.Ink.copy(alpha = 0.94f), 1f to TvPalette.Ink)))
        }
        Column(Modifier.fillMaxSize().padding(start = 94.dp, end = 28.dp, top = 18.dp, bottom = 12.dp)) {
            Row(Modifier.fillMaxWidth().height(38.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Eyebrow(model.pageTitle, Modifier.weight(1f).testTag("page-title"))
                if(model.loading) Type("Loading…", ScreenBody.copy(fontSize = 10.sp, color = TvPalette.Cyan), Modifier.padding(end = 15.dp))
                BrandMark(Modifier.width(163.dp))
            }
            when {
                model.pageKind == "search" -> SearchPage(model, Modifier.weight(1f))
                profileKind(model.pageKind) -> ProfilePage(model, Modifier.weight(1f))
                utilityKind(model.pageKind) -> UtilityPage(model, Modifier.weight(1f))
                else -> {
                    if(!stateOnly) CatalogHeading(model) else Spacer(Modifier.height(12.dp))
                    val notice = when(model.pageKind) {
                        "mine" -> model.browse.libraryNotice
                        "history", "progress" -> model.browse.accountViewingNotice
                        else -> model.status.takeUnless { it.matches(Regex("[0-9]+ titles")) }.orEmpty()
                    }
                    if(notice.isNotBlank()) SurfaceNotice(notice, Modifier.padding(bottom = 8.dp).testTag("page-status"))
                    CatalogGrid(model, Modifier.weight(1f))
                }
            }
            val hint = when {
                model.pageKind == "diagnostics" -> "Up / Down Browse events  ·  Back to return"
                stateOnly && entry?.action == "none" || model.rows.isEmpty() -> "Left for menu  ·  Back to return"
                entry?.action in setOf("show", "play") -> "OK Open  ·  Hold OK for options  ·  Back to return"
                else -> "OK Select  ·  Left for menu  ·  Back to return"
            }
            Type(hint, ScreenBody.copy(fontSize = 10.sp), Modifier.padding(top = 7.dp))
        }
    }
}

@Composable
private fun CatalogHeading(model: AppModel) {
    val entry = model.selected()
    val seasons = model.pageKind == "show"
    val current = entry?.let { model.browse.seriesCurrent(it) }
    val mark = entry?.let { model.browse.viewing(current ?: it) }
    Row(Modifier.fillMaxWidth().height(if(seasons) 125.dp else 79.dp).padding(top = 6.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp)) {
        Column(Modifier.weight(1f)) {
            val title = if(seasons) model.pageTitle else entry?.title ?: model.pageTitle
            if(seasons && entry?.logo?.isNotBlank() == true) Still(entry.logo, Modifier.width(280.dp).height(58.dp), ContentScale.Fit)
            else Type(title, ScreenTitle.copy(fontSize = if(seasons) 36.sp else 27.sp, lineHeight = 32.sp), maxLines = 1)
            val sub = when {
                seasons -> entry?.detail.orEmpty()
                current != null -> "Continue · ${episodeLabel(current)} · ${mark?.shortLabel.orEmpty()}"
                episodeKind(model.pageKind) && entry != null -> listOf(model.seriesTitle.ifBlank { model.pageTitle }, mark?.label.orEmpty()).filter { it.isNotBlank() }.joinToString("  ·  ")
                else -> entry?.detail?.lineSequence()?.firstOrNull().orEmpty()
            }
            if(sub.isNotBlank()) Type(sub, ScreenBody.copy(fontSize = 12.sp, color = if(current != null) TvPalette.Cyan else TvPalette.Muted), Modifier.padding(top = 7.dp), maxLines = if(seasons) 2 else 1)
        }
        if(seasons) StatusChip("SEASONS & EXTRAS")
        else if(model.rows.isNotEmpty()) Type("${model.listIndex + 1} / ${model.rows.size}", ScreenBody.copy(fontSize = 11.sp))
    }
}

@Composable
private fun CatalogGrid(model: AppModel, modifier: Modifier, start: Int = 0) {
    val rows = model.rows.drop(start)
    val episodes = episodeKind(model.pageKind)
    val seasons = model.pageKind == "show"
    val portrait = !episodes && !seasons && model.pageKind !in setOf("channels", "sports") && rows.any { it.action in setOf("show", "play") }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val columns = when {
            model.pageKind == "guide" -> 2
            episodes -> 4
            seasons -> 4
            portrait -> (maxWidth / 115.dp).toInt().coerceIn(4, 7)
            else -> (maxWidth / 190.dp).toInt().coerceIn(3, 4)
        }
        SideEffect { model.gridColumns = columns }
        val height = when {
            model.pageKind == "guide" -> 105.dp
            episodes -> 206.dp
            seasons -> 123.dp
            portrait -> ((maxHeight - 22.dp) / 2).coerceIn(128.dp, 192.dp)
            else -> 118.dp
        }
        val state = rememberLazyGridState(model.scrollIndex, model.scrollOffset)
        val page = model.pageId
        LaunchedEffect(state, page) { snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }.collect { (index, offset) -> model.rememberScroll(page, index, offset) } }
        LaunchedEffect(model.listIndex, model.pane, rows.size, columns) {
            if(model.pane == Pane.List && model.listIndex >= start && rows.isNotEmpty()) {
                val at = model.listIndex - start
                val item = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == at }
                if(item == null || item.offset.y < state.layoutInfo.viewportStartOffset || item.offset.y + item.size.height > state.layoutInfo.viewportEndOffset) state.animateScrollToItem((at / columns * columns).coerceAtMost(rows.lastIndex))
            }
        }
        LaunchedEffect(state, rows, model.player, model.gate) {
            snapshotFlow { state.layoutInfo.visibleItemsInfo.map { it.index } }.collectLatest { visible ->
                if(model.player == null && model.gate == Gate.App) {
                    delay(600)
                    model.browse.refreshViewing(visible.mapNotNull { rows.getOrNull(it) })
                    prefetch(visible.mapNotNull { rows.getOrNull(it) })
                }
            }
        }
        if(rows.size == 1 && rows[0].action == "none" && rows[0].image.isBlank()) {
            EmptySurface(rows[0].title, rows[0].detail, if(rows[0].title.contains("subscription", true) || rows[0].title.contains("unavailable", true)) "lock" else if(model.pageKind == "mine") "save" else if(episodes) "history" else "search")
        } else if(rows.size == 1 && rows[0].action in setOf("retry", "sign-in", "retry-account")) {
            val entry = rows[0]
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Glyph(actionIcon(entry.action), TvPalette.Cyan, 38.dp)
                Type(entry.title, ScreenTitle.copy(fontSize = 27.sp), Modifier.padding(top = 19.dp), maxLines = 2)
                Type(entry.detail, ScreenBody, Modifier.widthIn(max = 490.dp).padding(top = 11.dp), maxLines = 4)
                BrandedAction(if(entry.action == "sign-in") "Sign in" else "Try again", model.pane == Pane.List && model.listIndex == start, actionIcon(entry.action), Modifier.padding(top = 23.dp).testTag(if(model.listIndex == start) "selected-row" else "state-action")) { model.chooseRow(start) }
            }
        } else LazyVerticalGrid(columns = GridCells.Fixed(columns), state = state, modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(13.dp), verticalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(4.dp)) {
            if(rows.isEmpty()) items(columns * 2) { Box(Modifier.fillMaxWidth().height(height).tvPanel()) }
            else items(rows.size, key = { at -> "${rows[at].action}:${rows[at].ref}:$at" }) { at ->
                val entry = rows[at]
                val index = at + start
                val selected = model.pane == Pane.List && model.listIndex == index
                val tag = Modifier.testTag(if(selected) "selected-row" else "row-$index")
                when {
                    episodes && model.pageKind != "guide" && entry.action == "play" -> EpisodeShelfCard(model, entry, selected, tag.height(height)) { model.chooseRow(index) }
                    model.pageKind == "guide" && entry.action in setOf("play", "guide") -> EpisodeCard(model, entry, selected, tag.height(height)) { model.chooseRow(index) }
                    portrait && entry.action in setOf("show", "play") -> LibraryPoster(model, entry, selected, tag.height(height)) { model.chooseRow(index) }
                    else -> CollectionCard(entry, selected, seasons, tag.height(height)) { model.chooseRow(index) }
                }
            }
        }
    }
}

@Composable
private fun LibraryPoster(model: AppModel, entry: Entry, focused: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val current = model.browse.seriesCurrent(entry)
    val mark = model.browse.viewing(current ?: entry)
    FocusTile(focused, modifier.fillMaxWidth(), onClick) {
        Column(Modifier.fillMaxSize().padding(4.dp)) {
            Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(7.dp))) {
                ProgramArtwork(entry, Modifier.fillMaxSize(), portrait = true)
                if(entry.action == "play" && mark.badge.isNotBlank()) StatusChip(mark.badge, if(mark.watchedBefore || mark.completed) TvPalette.Watched else TvPalette.Cyan, Modifier.align(Alignment.TopStart).padding(5.dp))
                if(model.browse.isSaved(entry.ref)) Box(Modifier.align(Alignment.TopEnd).padding(5.dp).background(Color(0xDD07111E), CircleShape).padding(5.dp)) { Glyph("save", TvPalette.White, 12.dp) }
                ProgressLine(mark.fraction, mark.known && mark.durationMs > 0, mark.completed, Modifier.align(Alignment.BottomStart))
            }
            Type(entry.title, CardTitle.copy(fontSize = 12.sp, lineHeight = 15.sp), Modifier.padding(start = 4.dp, top = 7.dp), maxLines = 1)
            val caption = if(current != null) "S${current.seasonNumber} E${current.episodeNumber} · ${mark.shortLabel}" else if(entry.action == "play") mark.shortLabel else "Series"
            if(caption.isNotBlank()) Type(caption, ScreenBody.copy(fontSize = 10.sp, lineHeight = 13.sp, color = if(mark.completed) TvPalette.Watched else TvPalette.Muted), Modifier.padding(start = 4.dp, top = 2.dp, bottom = 3.dp), maxLines = 1)
        }
    }
}

@Composable
private fun EpisodeCard(model: AppModel, entry: Entry, focused: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val mark = model.browse.viewing(entry)
    FocusTile(focused, modifier.fillMaxWidth(), onClick) {
        Row(Modifier.fillMaxSize().padding(9.dp), horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(137.dp).fillMaxHeight().clip(RoundedCornerShape(6.dp))) {
                ProgramArtwork(entry, Modifier.fillMaxSize())
                if(entry.extra == "live" || entry.action == "guide") StatusChip("LIVE", TvPalette.Cyan, Modifier.align(Alignment.TopStart).padding(5.dp))
                else if(mark.completed || mark.watchedBefore) Box(Modifier.align(Alignment.TopStart).padding(5.dp).background(Color(0xED07111E), CircleShape).padding(5.dp)) { Glyph("check", TvPalette.Watched, 14.dp) }
                ProgressLine(mark.fraction, mark.known && mark.durationMs > 0, mark.completed, Modifier.align(Alignment.BottomStart))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                Eyebrow(if(entry.episodeNumber > 0) "S${entry.seasonNumber} · Episode ${entry.episodeNumber}" else if(entry.extra == "live") "Live now" else "On demand")
                Type(entry.title, CardTitle.copy(fontSize = 15.sp, lineHeight = 18.sp), Modifier.padding(top = 4.dp), maxLines = 2)
                if(mark.badge.isNotBlank()) Type(mark.badge, ScreenBody.copy(fontSize = 10.sp, lineHeight = 13.sp, color = if(mark.completed || mark.watchedBefore) TvPalette.Watched else TvPalette.Cyan), Modifier.padding(top = 4.dp), maxLines = 1)
                val caption = (if(mark.completed && mark.durationMs > 0) "${com.scotty.paramounttv.catalog.Viewing.clock(mark.durationMs)} total" else mark.shortLabel).ifBlank { entry.detail.lineSequence().firstOrNull().orEmpty() }
                if(caption.isNotBlank()) Type(caption, ScreenBody.copy(fontSize = 10.sp, lineHeight = 13.sp), Modifier.padding(top = 2.dp), maxLines = 1)
            }
        }
    }
}

@Composable
private fun CollectionCard(entry: Entry, focused: Boolean, seasons: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val season = entry.action in setOf("season", "episodes")
    FocusTile(focused, modifier.fillMaxWidth(), onClick) {
        val image = entry.backdrop.ifBlank { entry.image }
        if(image.isNotBlank()) {
            Still(image, Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)), ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x66102136), Color(0xF0081425)))))
        }
        if(season && entry.extra.isNotBlank()) Type(entry.extra.padStart(2, '0'), ScreenTitle.copy(fontSize = 65.sp, lineHeight = 70.sp, fontWeight = FontWeight.Black, color = TvPalette.Cyan.copy(alpha = 0.3f)), Modifier.align(Alignment.TopEnd).padding(end = 12.dp))
        if(entry.extra == "live" || entry.action == "guide") StatusChip("LIVE", modifier = Modifier.align(Alignment.TopEnd).padding(10.dp))
        Column(Modifier.fillMaxSize().padding(15.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Glyph(if(season) "tv" else actionIcon(entry.action), if(focused) TvPalette.Cyan else TvPalette.Muted, 22.dp)
            Column {
                Type(entry.title, CardTitle.copy(fontSize = if(seasons) 18.sp else 16.sp), maxLines = 2)
                if(entry.detail.isNotBlank()) Type(entry.detail.lineSequence().first(), ScreenBody.copy(fontSize = 11.sp), Modifier.padding(top = 5.dp), maxLines = 1)
            }
        }
    }
}

@Composable
private fun ProgramArtwork(entry: Entry, modifier: Modifier, portrait: Boolean = false) {
    val image = if(portrait) entry.image.ifBlank { entry.backdrop } else entry.backdrop.ifBlank { entry.image }
    Box(modifier.background(Brush.linearGradient(listOf(Color(0xFF1B3656), Color(0xFF0A1729)))), contentAlignment = Alignment.Center) {
        if(image.isNotBlank()) Still(image, Modifier.fillMaxSize(), ContentScale.Crop)
        else MountainSymbol(47.dp)
    }
}

@Composable
private fun ProgressLine(fraction: Float, known: Boolean, completed: Boolean, modifier: Modifier) {
    if(known && fraction > 0f) Box(modifier.fillMaxWidth().height(3.dp).background(Color(0xBB152A42))) {
        Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(if(completed) TvPalette.Watched else TvPalette.Blue))
    }
}

@Composable
private fun SearchPage(model: AppModel, modifier: Modifier) {
    val field = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(model.keyboard, model.pane, model.listIndex) {
        if(model.keyboard > 0 && model.pane == Pane.List && model.listIndex == 0) { field.requestFocus(); keyboard?.show() }
    }
    Column(modifier.fillMaxWidth().padding(top = 13.dp)) {
        Type("Find your next favorite.", ScreenTitle.copy(fontSize = 31.sp), Modifier.padding(bottom = 16.dp))
        Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically) {
            FocusTile(model.pane == Pane.List && model.listIndex == 0, Modifier.weight(1f).height(49.dp), { model.chooseRow(0); model.keyboard += 1 }) {
                Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                    Glyph("search", TvPalette.Cyan, 21.dp)
                    BasicTextField(model.query, { model.query = it }, Modifier.weight(1f).focusRequester(field).testTag("search-field"), singleLine = true, textStyle = CardTitle.copy(fontSize = 17.sp), cursorBrush = SolidColor(TvPalette.Cyan),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { keyboard?.hide(); model.keyboard = 0; model.chooseRow(1) }),
                        decorationBox = { inner -> if(model.query.isEmpty()) Type("Search shows, movies and more", ScreenBody.copy(fontSize = 16.sp)); inner() })
                }
            }
            BrandedAction("Search", model.pane == Pane.List && model.listIndex == 1, "search", onClick = { model.chooseRow(1) })
        }
        if(model.status.isNotBlank() && !model.status.matches(Regex("[0-9]+ titles"))) SurfaceNotice(model.status, Modifier.padding(bottom = 8.dp))
        if(model.rows.size <= 2) EmptySurface(if(model.loading) "Searching Paramount+…" else if(model.query.isBlank()) "What would you like to watch?" else "No results found", if(model.query.isBlank()) "Enter a title to explore Paramount+." else if(model.loading) "" else "Try a different title or spelling.", "search", Modifier.weight(1f))
        else {
            Eyebrow("${model.rows.drop(2).count { it.action in setOf("play", "show") }} results", Modifier.padding(bottom = 7.dp))
            CatalogGrid(model, Modifier.weight(1f), start = 2)
        }
    }
}

@Composable
private fun UtilityPage(model: AppModel, modifier: Modifier) {
    val selected = model.selected()
    val diagnostic = model.pageKind == "diagnostics"
    Row(modifier.fillMaxWidth().padding(top = 25.dp), horizontalArrangement = Arrangement.spacedBy(30.dp)) {
        Column(Modifier.weight(0.78f).fillMaxHeight()) {
            Box(Modifier.size(54.dp).tvPanel(), contentAlignment = Alignment.Center) { Glyph(actionIcon(selected?.action ?: model.pageKind), TvPalette.Cyan, 26.dp) }
            Eyebrow(when(model.pageKind) { "settings" -> "Your experience"; "help" -> "Here to help"; "diagnostics" -> "Activity report"; else -> "Your account" }, Modifier.padding(top = 24.dp))
            Type(selected?.title ?: model.pageTitle, ScreenTitle.copy(fontSize = 28.sp, lineHeight = 33.sp), Modifier.padding(top = 10.dp), maxLines = if(diagnostic) 3 else 4)
            Type(if(diagnostic && selected?.action == "none") diagnosticText(selected.title) else selected?.detail.orEmpty(), ScreenBody.copy(fontSize = if(diagnostic) 10.sp else 14.sp, lineHeight = if(diagnostic) 15.sp else 22.sp, fontFamily = if(diagnostic) FontFamily.Monospace else FontFamily.SansSerif), Modifier.padding(top = 14.dp).weight(1f), maxLines = if(diagnostic) 18 else 12)
            if(model.status.isNotBlank() && !model.status.matches(Regex("[0-9]+ titles"))) SurfaceNotice(model.status, Modifier.padding(top = 12.dp))
        }
        if(diagnostic) DiagnosticList(model, Modifier.weight(1.9f))
        else {
            SideEffect { model.gridColumns = 2 }
            val state = rememberLazyGridState(model.scrollIndex, model.scrollOffset)
            val page = model.pageId
            LaunchedEffect(state, page) { snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }.collect { (index, offset) -> model.rememberScroll(page, index, offset) } }
            LaunchedEffect(model.listIndex, model.pane, model.rows.size) {
                if(model.pane != Pane.List || model.rows.isEmpty()) return@LaunchedEffect
                val item = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == model.listIndex }
                if(item == null || item.offset.y < state.layoutInfo.viewportStartOffset || item.offset.y + item.size.height > state.layoutInfo.viewportEndOffset) state.animateScrollToItem(model.listIndex / 2 * 2)
            }
            LazyVerticalGrid(columns = GridCells.Fixed(2), state = state, modifier = Modifier.weight(1.9f), horizontalArrangement = Arrangement.spacedBy(13.dp), verticalArrangement = Arrangement.spacedBy(13.dp), contentPadding = PaddingValues(4.dp)) {
                if(model.rows.isEmpty()) items(6) { Box(Modifier.height(96.dp).fillMaxWidth().tvPanel()) }
                else items(model.rows.size) { index ->
                    val entry = model.rows[index]
                    val focused = model.pane == Pane.List && model.listIndex == index
                    FocusTile(focused, Modifier.fillMaxWidth().height(96.dp).testTag(if(focused) "selected-row" else "row-$index"), { model.chooseRow(index) }) {
                        Column(Modifier.fillMaxSize().padding(13.dp), verticalArrangement = Arrangement.SpaceBetween) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Glyph(actionIcon(entry.action), if(focused) TvPalette.Cyan else TvPalette.Muted, 19.dp)
                                if(entry.action.startsWith("toggle-")) ToggleIndicator(entry.detail.startsWith("On")) else if(entry.action != "none") Glyph("arrow", TvPalette.Muted, 12.dp)
                            }
                            Column {
                                Type(entry.title, CardTitle.copy(fontSize = 13.sp, lineHeight = 16.sp), maxLines = 2)
                                if(entry.detail.isNotBlank()) Type(entry.detail, ScreenBody.copy(fontSize = 10.sp, lineHeight = 12.sp), Modifier.padding(top = 3.dp), maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleIndicator(on: Boolean) {
    Box(Modifier.width(30.dp).height(17.dp).background(if(on) TvPalette.Blue else Color(0xFF3A4960), CircleShape).padding(3.dp)) {
        Box(Modifier.align(if(on) Alignment.CenterEnd else Alignment.CenterStart).size(11.dp).background(TvPalette.White, CircleShape))
    }
}

private fun diagnosticText(value: String): String = runCatching {
    val row = org.json.JSONObject(value)
    listOf(row.optString("time"), "HTTP ${row.optInt("http")}", row.optString("outcome")).filter { it.isNotBlank() }.joinToString("\n\n")
}.getOrDefault(value)

@Composable
private fun DiagnosticList(model: AppModel, modifier: Modifier) {
    val state = rememberLazyListState(model.scrollIndex, model.scrollOffset)
    val page = model.pageId
    LaunchedEffect(state, page) { snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }.collect { (index, offset) -> model.rememberScroll(page, index, offset) } }
    LaunchedEffect(model.listIndex, model.pane, model.rows.size) {
        if(model.pane != Pane.List || model.rows.isEmpty()) return@LaunchedEffect
        val item = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == model.listIndex }
        if(item == null || item.offset < state.layoutInfo.viewportStartOffset || item.offset + item.size > state.layoutInfo.viewportEndOffset) state.animateScrollToItem(model.listIndex)
    }
    LazyColumn(state = state, modifier = modifier, verticalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(4.dp)) {
        items(model.rows.size) { index ->
            val entry = model.rows[index]
            val row = runCatching { org.json.JSONObject(entry.title) }.getOrNull()
            val focused = model.pane == Pane.List && model.listIndex == index
            FocusTile(focused, Modifier.fillMaxWidth().height(if(row == null) 61.dp else 75.dp).testTag(if(focused) "selected-row" else "row-$index"), { model.chooseRow(index) }) {
                Row(Modifier.fillMaxSize().padding(13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                    Glyph(if(row == null) "document" else "history", TvPalette.Cyan, 18.dp)
                    Column(Modifier.weight(1f)) {
                        Type(row?.optString("stage") ?: entry.title, CardTitle.copy(fontSize = 13.sp), maxLines = 1)
                        Type(row?.optString("outcome") ?: entry.detail, ScreenBody.copy(fontSize = 10.sp, fontFamily = if(row == null) FontFamily.SansSerif else FontFamily.Monospace), Modifier.padding(top = 3.dp), maxLines = 2)
                    }
                    if(row != null) StatusChip(if(row.optInt("http") == 0) "EVENT" else row.optInt("http").toString())
                }
            }
        }
    }
}

@Composable
private fun ProfilePage(model: AppModel, modifier: Modifier) {
    if(model.rows.size == 1 && model.rows[0].action in setOf("retry", "sign-in", "retry-account")) { CatalogGrid(model, modifier); return }
    SideEffect { model.gridColumns = 4 }
    Column(modifier.fillMaxWidth().padding(top = 29.dp)) {
        Type(if(model.pageKind == "manage-profiles") "Make room for everyone." else "Who's watching?", ScreenTitle.copy(fontSize = 35.sp))
        Type(if(model.pageKind == "manage-profiles") "Choose a profile to edit, or create a new one." else "Pick your profile to continue.", ScreenBody, Modifier.padding(top = 10.dp, bottom = 27.dp))
        val state = rememberLazyGridState(model.scrollIndex, model.scrollOffset)
        val page = model.pageId
        LaunchedEffect(state, page) { snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }.collect { (index, offset) -> model.rememberScroll(page, index, offset) } }
        LaunchedEffect(model.listIndex, model.pane, model.rows.size) {
            if(model.pane != Pane.List || model.rows.isEmpty()) return@LaunchedEffect
            val item = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == model.listIndex }
            if(item == null || item.offset.y < state.layoutInfo.viewportStartOffset || item.offset.y + item.size.height > state.layoutInfo.viewportEndOffset) state.animateScrollToItem(model.listIndex / 4 * 4)
        }
        LazyVerticalGrid(columns = GridCells.Fixed(4), state = state, horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(24.dp), modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(5.dp)) {
            items(model.rows.size) { index ->
                ProfileAvatar(model.rows[index], model.pane == Pane.List && model.listIndex == index, Modifier.fillMaxWidth().height(165.dp).testTag(if(model.pane == Pane.List && model.listIndex == index) "selected-row" else "row-$index")) { model.chooseRow(index) }
            }
        }
    }
}

@Composable
internal fun ProfileAvatar(entry: Entry, focused: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit = {}) {
    val color = listOf(Color(0xFF254F7C), Color(0xFF41387B), Color(0xFF21585C), Color(0xFF734A66))[entry.title.hashCode().and(Int.MAX_VALUE) % 4]
    Column(modifier.focusProperties { canFocus = false }.clickable(onClick = onClick).semantics { selected = focused }, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(108.dp).border(if(focused) 3.dp else 1.dp, if(focused) TvPalette.Cyan else color, CircleShape).padding(6.dp).clip(CircleShape).background(Brush.linearGradient(listOf(color, Color(0xFF0F2037)))), contentAlignment = Alignment.Center) {
            if(entry.image.isNotBlank()) Still(entry.image, Modifier.fillMaxSize(), ContentScale.Crop)
            else if(entry.action == "new-profile") Glyph("add", TvPalette.White, 35.dp)
            else Type(entry.title.take(1).uppercase(), ScreenTitle.copy(fontSize = 43.sp, color = TvPalette.White))
        }
        Type(entry.title, CardTitle.copy(fontSize = 16.sp, color = if(focused) TvPalette.Cyan else TvPalette.White), Modifier.padding(top = 12.dp), maxLines = 1)
        if(entry.detail.isNotBlank()) Type(entry.detail, ScreenBody.copy(fontSize = 11.sp), Modifier.padding(top = 4.dp), maxLines = 1)
    }
}
