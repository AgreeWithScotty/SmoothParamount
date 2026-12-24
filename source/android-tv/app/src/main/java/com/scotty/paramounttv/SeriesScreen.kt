package com.scotty.paramounttv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scotty.paramounttv.catalog.Entry
import com.scotty.paramounttv.catalog.Viewing
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** A content page: quiet actions, compact season tabs, real episode stills, recommendations. */
@Composable
internal fun SeriesScreen(model: AppModel) {
    val view = model.seriesView ?: return
    val scroll = rememberLazyListState(model.scrollIndex, model.scrollOffset)
    val id = model.pageId
    LaunchedEffect(id) { model.ensureSeriesData() }
    LaunchedEffect(scroll, id) { snapshotFlow { scroll.firstVisibleItemIndex to scroll.firstVisibleItemScrollOffset }.collect { (i, o) -> model.rememberScroll(id, i, o) } }
    var previous by remember { mutableStateOf(view.area) }
    LaunchedEffect(view.area, model.pane, view.episodes.rows.size, view.related.size) {
        val changed = previous != view.area
        previous = view.area
        if(model.pane != Pane.List) return@LaunchedEffect
        val itemIndex = when(view.area) { SeriesArea.Actions -> 0; SeriesArea.Tabs -> 1; SeriesArea.Episodes -> 2; SeriesArea.Related -> 3 }
        val item = scroll.layoutInfo.visibleItemsInfo.firstOrNull { it.index == itemIndex }
        if(changed || item == null || item.offset < scroll.layoutInfo.viewportStartOffset || item.offset + item.size > scroll.layoutInfo.viewportEndOffset) {
            scroll.animateScrollToItem(when(view.area) { SeriesArea.Actions, SeriesArea.Tabs -> 0; SeriesArea.Episodes -> 1; SeriesArea.Related -> 3 })
        }
    }
    Box(Modifier.fillMaxSize().background(Color(0xFF07090D)).testTag("series-page")) {
        val art = view.show.backdrop.ifBlank { view.show.image }
        if(art.isNotBlank()) Still(art, Modifier.align(Alignment.TopEnd).fillMaxWidth(.86f).fillMaxHeight(.86f), ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color(0xFF07090D), .3f to Color(0xE607090D), .7f to Color(0x5507090D), 1f to Color(0x3007090D))))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x4007090D), .43f to Color(0x6007090D), .82f to Color(0xF707090D), 1f to Color(0xFF07090D))))
        Type(view.show.title, ScreenBody.copy(fontSize = 10.sp, letterSpacing = 1.8.sp, color = TvPalette.Muted), Modifier.padding(start = 98.dp, top = 16.dp).testTag("page-title"), maxLines = 1)
        LazyColumn(state = scroll, modifier = Modifier.fillMaxSize().padding(start = 94.dp, top = 38.dp, bottom = 17.dp), contentPadding = PaddingValues(end = 27.dp, bottom = 68.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { SeriesHeader(model, view) }
            item { SeasonSelector(model, view) }
            item { key(view.key) { SeriesEpisodeRail(model, view) } }
            item {
                if(view.relatedSource != null) RecommendationRail(model, view)
                else Spacer(Modifier.height(1.dp))
            }
        }
    }
}

@Composable
private fun SeriesHeader(model: AppModel, view: SeriesView) {
    val primary = model.seriesPrimary()
    val episode = if(view.area == SeriesArea.Episodes || view.area == SeriesArea.Related) view.episodes.rows.getOrNull(view.episodes.index)?.takeIf { it.action == "play" } else primary
    val mark = episode?.let { model.browse.viewing(it) }
    Row(Modifier.fillMaxWidth().height(175.dp).padding(start = 4.dp, bottom = 7.dp), horizontalArrangement = Arrangement.spacedBy(34.dp), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.width(257.dp)) {
            if(view.show.logo.isNotBlank()) Still(view.show.logo, Modifier.width(225.dp).height(67.dp), ContentScale.Fit)
            else Type(view.show.title, ScreenTitle.copy(fontSize = 34.sp, lineHeight = 37.sp), maxLines = 2)
            val context = view.tabs.getOrNull(view.tab)?.detail.orEmpty()
            if(context.isNotBlank()) Type(context, ScreenBody.copy(fontSize = 11.sp), Modifier.padding(top = 6.dp), maxLines = 1)
            Row(Modifier.padding(top = 17.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                val resume = primary?.let { model.browse.viewing(it) }?.let { !it.completed && it.positionMs > 0 } == true
                SeriesButton(if(resume) "Resume" else "Watch now", "play", model.pane == Pane.List && view.area == SeriesArea.Actions && view.action == 0,
                    Modifier.width(158.dp).testTag(if(model.pane == Pane.List && view.area == SeriesArea.Actions && view.action == 0) "selected-row" else "series-watch"), primary = true) { model.chooseSeriesAction(0) }
                val saved = model.browse.isSaved(view.show.ref)
                SeriesButton("", if(saved) "check" else "add", model.pane == Pane.List && view.area == SeriesArea.Actions && view.action == 1,
                    Modifier.width(37.dp).semantics { contentDescription = if(saved) "Remove from My List" else "Add to My List" }.testTag(if(model.pane == Pane.List && view.area == SeriesArea.Actions && view.action == 1) "selected-row" else "series-save")) { model.chooseSeriesAction(1) }
                SeriesButton("", "information", model.pane == Pane.List && view.area == SeriesArea.Actions && view.action == 2,
                    Modifier.width(37.dp).semantics { contentDescription = "About the series" }.testTag(if(model.pane == Pane.List && view.area == SeriesArea.Actions && view.action == 2) "selected-row" else "series-about")) { model.chooseSeriesAction(2) }
            }
            if(model.status.isNotBlank() && !model.status.matches(Regex("[0-9]+ titles")) && model.pane != Pane.Inspector) Type(model.status, ScreenBody.copy(fontSize = 10.sp), Modifier.padding(top = 7.dp), maxLines = 1)
        }
        Column(Modifier.weight(1f).padding(bottom = 1.dp)) {
            val facts = episode?.facts().orEmpty()
            if(facts.isNotEmpty()) Type(facts.joinToString("   ·   "), ScreenBody.copy(fontSize = 10.sp, color = Color(0xFFCBD0DA)), Modifier.padding(bottom = 9.dp), maxLines = 1)
            if(episode != null) Type(episodeLabel(episode), CardTitle.copy(fontSize = 19.sp, lineHeight = 24.sp), Modifier.padding(bottom = 7.dp), maxLines = 1)
            val description = episode?.description().orEmpty().ifBlank { view.show.description() }
            if(description.isNotBlank()) Type(description, ScreenBody.copy(fontSize = 13.sp, lineHeight = 19.sp, color = Color(0xFFE0E3E9)), maxLines = 3)
            if(mark != null && !mark.completed && mark.positionMs > 0) Type(mark.label, ScreenBody.copy(fontSize = 11.sp, color = TvPalette.White), Modifier.padding(top = 8.dp), maxLines = 1)
        }
    }
}

@Composable
private fun SeasonSelector(model: AppModel, view: SeriesView) {
    val state = rememberLazyListState(view.tabScroll.first, view.tabScroll.second)
    LaunchedEffect(state, model.pageId) { snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }.collect { (i,o) -> model.rememberSeriesRail(model.pageId, SeriesArea.Tabs, view.key, i, o) } }
    RevealRailSelection(state, view.tab, model.pane == Pane.List && view.area == SeriesArea.Tabs)
    LazyRow(state = state, modifier = Modifier.fillMaxWidth().height(43.dp).testTag("series-season-selector"), horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(4.dp)) {
        if(view.tabs.isEmpty()) item {
            val retry = model.rows.any { it.action in setOf("retry", "sign-in") }
            Type(if(model.loading) "Loading seasons…" else if(retry) "Could not load this series. Press OK to try again." else "No seasons available", ScreenBody.copy(fontSize = 13.sp), Modifier.padding(7.dp).testTag(if(model.pane == Pane.List && view.area == SeriesArea.Tabs) "selected-row" else "series-state"))
        }
        itemsIndexed(view.tabs) { index, tab ->
            val focused = model.pane == Pane.List && view.area == SeriesArea.Tabs && index == view.tab
            val active = index == view.tab
            val count = tab.detail.substringBefore(' ').toIntOrNull()
            val label = if(active && count != null) "${tab.title}  ($count)" else tab.title
            Box(Modifier.height(35.dp).background(if(focused) TvPalette.White else if(active) Color(0xD02C3039) else Color(0x600E1117), RoundedCornerShape(4.dp))
                .border(if(focused) 1.5.dp else 0.dp, if(focused) TvPalette.White else Color.Transparent, RoundedCornerShape(4.dp))
                .focusProperties { canFocus = false }.clickable { model.chooseSeriesTab(index) }.semantics { selected = focused }
                .padding(horizontal = 16.dp).testTag(if(focused) "selected-row" else "season-tab-$index"), contentAlignment = Alignment.Center) {
                Type(label, CardTitle.copy(fontSize = 13.sp, color = if(focused) Color(0xFF090C12) else if(active) TvPalette.White else TvPalette.Muted), maxLines = 1)
            }
        }
    }
}

@Composable
private fun SeriesEpisodeRail(model: AppModel, view: SeriesView) {
    val page = view.episodes
    val state = rememberLazyListState(page.scroll.first, page.scroll.second)
    LaunchedEffect(state, model.pageId, view.key) { snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }.collect { (i,o) -> model.rememberSeriesRail(model.pageId, SeriesArea.Episodes, view.key, i, o) } }
    RevealRailSelection(state, page.index, model.pane == Pane.List && view.area == SeriesArea.Episodes)
    LaunchedEffect(state, page.rows, model.player) {
        snapshotFlow { state.layoutInfo.visibleItemsInfo.map { it.index } }.collectLatest { indices ->
            if(model.player == null) { delay(500); model.browse.refreshViewing(indices.mapNotNull { page.rows.getOrNull(it) }); prefetch(indices.mapNotNull { page.rows.getOrNull(it) }) }
        }
    }
    if(page.rows.isEmpty()) {
        Box(Modifier.fillMaxWidth().height(222.dp).padding(4.dp), contentAlignment = Alignment.CenterStart) {
            if(page.loading || !page.loaded) Row(horizontalArrangement = Arrangement.spacedBy(15.dp)) { repeat(3) { Box(Modifier.width(246.dp).height(139.dp).background(Color(0xB01B2029), RoundedCornerShape(4.dp))) } }
            else Column(Modifier.padding(16.dp)) {
                Type(if(page.error.isNotBlank()) page.error else "No episodes available in this collection.", ScreenBody, maxLines = 2)
                if(page.error.isNotBlank()) SeriesButton(if(page.signIn) "Sign in" else "Try again", "retry", model.pane == Pane.List && view.area == SeriesArea.Episodes, Modifier.padding(top = 13.dp).width(164.dp).testTag(if(model.pane == Pane.List && view.area == SeriesArea.Episodes) "selected-row" else "series-retry")) { model.chooseSeriesEpisode(0) }
            }
        }
    } else LazyRow(state = state, modifier = Modifier.fillMaxWidth().height(222.dp).testTag("series-episode-rail"), horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(4.dp)) {
        itemsIndexed(page.rows, key = { i,e -> "${e.action}:${e.ref}:$i" }) { index, entry ->
            val focused = model.pane == Pane.List && view.area == SeriesArea.Episodes && page.index == index
            if(entry.action == "play") EpisodeShelfCard(model, entry, focused, Modifier.width(246.dp).height(212.dp).testTag(if(focused) "selected-row" else "series-episode-$index")) { model.chooseSeriesEpisode(index) }
            else Box(Modifier.width(246.dp).height(212.dp), contentAlignment = Alignment.Center) {
                SeriesButton(entry.title, "retry", focused, Modifier.testTag(if(focused) "selected-row" else "series-episode-$index")) { model.chooseSeriesEpisode(index) }
            }
        }
    }
}

@Composable
internal fun EpisodeShelfCard(model: AppModel, entry: Entry, focused: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val mark = model.browse.viewing(entry)
    Column(modifier.focusProperties { canFocus = false }.clickable(onClick = onClick).semantics { selected = focused }, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f/9f).border(if(focused) 2.dp else .5.dp, if(focused) TvPalette.White else Color(0x40444B59), RoundedCornerShape(5.dp)).padding(if(focused) 3.dp else 1.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF161B24))) {
            if(entry.episodeImage.isNotBlank()) Still(entry.episodeImage, Modifier.fillMaxSize(), ContentScale.Crop)
            else Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF232B38), Color(0xFF111720)))), contentAlignment = Alignment.Center) {
                Type(if(entry.episodeNumber > 0) "EPISODE ${entry.episodeNumber}" else "Preview unavailable", ScreenBody.copy(fontSize = 11.sp, letterSpacing = 1.5.sp, color = TvPalette.Muted))
            }
            if(!mark.completed && mark.known && mark.positionMs > 0 && mark.durationMs > 0) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color(0x80565E6F))) {
                Box(Modifier.fillMaxWidth(mark.fraction).fillMaxHeight().background(TvPalette.White))
            }
        }
        Type(if(entry.episodeNumber > 0) "${entry.episodeNumber}. ${entry.title}" else entry.title, CardTitle.copy(fontSize = 13.sp, lineHeight = 17.sp, color = if(focused) TvPalette.White else Color(0xFFE4E7EF)), maxLines = 1)
        val description = entry.description()
        if(description.isNotBlank()) Type(description, ScreenBody.copy(fontSize = 11.sp, lineHeight = 15.sp, color = Color(0xFFC2C7D1)), Modifier.weight(1f, fill = false), maxLines = 2)
        val facts = entry.facts().ifEmpty { if(entry.durationMs > 0) listOf("${(entry.durationMs / 60_000).coerceAtLeast(1)}m") else emptyList() }.take(4)
        val status = when { mark.completed || mark.watchedBefore -> "✓ Watched"; mark.known && mark.positionMs > 0 -> mark.shortLabel; mark.completionKnown -> "Unwatched"; else -> "" }
        Type((facts + status).filter { it.isNotBlank() }.joinToString("  ·  "), ScreenBody.copy(fontSize = 9.sp, lineHeight = 13.sp, color = if(focused) Color(0xFFE0E5EE) else TvPalette.Muted), maxLines = 1)
    }
}

@Composable
private fun RecommendationRail(model: AppModel, view: SeriesView) {
    val state = rememberLazyListState(view.relatedScroll.first, view.relatedScroll.second)
    LaunchedEffect(state, model.pageId) { snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }.collect { (i,o) -> model.rememberSeriesRail(model.pageId, SeriesArea.Related, view.key, i, o) } }
    RevealRailSelection(state, view.relatedIndex, model.pane == Pane.List && view.area == SeriesArea.Related)
    Column(Modifier.fillMaxWidth().height(183.dp)) {
        Type("You May Also Like", CardTitle.copy(fontSize = 17.sp), Modifier.padding(start = 4.dp, bottom = 10.dp))
        LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(4.dp)) {
            if(view.relatedLoading && view.related.isEmpty()) items(7) { Box(Modifier.width(96.dp).height(142.dp).background(Color(0xB01B2029), RoundedCornerShape(4.dp))) }
            itemsIndexed(view.related) { index, entry ->
                val focused = model.pane == Pane.List && view.area == SeriesArea.Related && view.relatedIndex == index
                if(entry.action == "series-related-retry") {
                    SeriesButton("Try again", "retry", focused, Modifier.width(150.dp).testTag(if(focused) "selected-row" else "related-retry")) { model.chooseSeriesRelated(index) }
                }
                else Box(Modifier.width(96.dp).height(142.dp).border(if(focused) 2.dp else .5.dp, if(focused) TvPalette.White else Color(0x40444B59), RoundedCornerShape(4.dp)).padding(if(focused) 3.dp else 1.dp).clip(RoundedCornerShape(3.dp))
                    .background(Color(0xFF171C25)).focusProperties { canFocus = false }.clickable { model.chooseSeriesRelated(index) }.semantics { selected = focused; contentDescription = entry.title }.testTag(if(focused) "selected-row" else "series-related-$index")) {
                    val image = entry.image.ifBlank { entry.backdrop }
                    if(image.isNotBlank()) Still(image, Modifier.fillMaxSize(), ContentScale.Crop)
                    else Type(entry.title, CardTitle.copy(fontSize = 12.sp), Modifier.align(Alignment.BottomStart).padding(9.dp), maxLines = 3)
                }
            }
        }
    }
}

@Composable
private fun RevealRailSelection(state: LazyListState, index: Int, active: Boolean) {
    LaunchedEffect(index, active) {
        if(!active) return@LaunchedEffect
        val item = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
        if(item == null || item.offset < state.layoutInfo.viewportStartOffset || item.offset + item.size > state.layoutInfo.viewportEndOffset) state.animateScrollToItem(index.coerceAtLeast(0))
    }
}

@Composable
internal fun SeriesButton(label: String, icon: String, focused: Boolean, modifier: Modifier = Modifier, primary: Boolean = false, onClick: () -> Unit) {
    Row(modifier.height(37.dp).background(if(primary) Color(0xFF1479DC) else if(focused) TvPalette.White else Color(0x5A252A33), RoundedCornerShape(4.dp))
        .border(if(focused) 1.8.dp else 0.dp, if(focused) TvPalette.White else Color.Transparent, RoundedCornerShape(4.dp)).focusProperties { canFocus = false }.clickable(onClick = onClick).semantics { selected = focused }
        .padding(horizontal = if(label.isBlank()) 9.dp else 15.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        val color = if(!primary && focused) Color(0xFF0C1017) else TvPalette.White
        Glyph(icon, color, 17.dp)
        if(label.isNotBlank()) Type(label, CardTitle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = color), maxLines = 1)
    }
}
