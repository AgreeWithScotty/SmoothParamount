package com.scotty.paramounttv

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scotty.paramounttv.catalog.Entry
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.delay

private val white = TvPalette.White
private val ink = TvPalette.Ink
private val subdued = TvPalette.Muted
private val small = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 13.sp, color = subdued)
private val heading = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = white)

@Composable
internal fun NavigationRail(model: AppModel) {
    val expanded = model.pane == Pane.Spine
    val width by animateDpAsState(if(expanded) 238.dp else 66.dp, tween(180), label = "drawer-width")
    val state = rememberLazyListState()
    LaunchedEffect(model.spine) {
        val item = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == model.spine }
        if(item == null || item.offset < 0 || item.offset + item.size > state.layoutInfo.viewportEndOffset) state.animateScrollToItem(model.spine)
    }
    if(expanded) Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color(0xB8000000), 0.45f to Color(0x50000000), 1f to Color.Transparent)))
    Column(Modifier.width(width).fillMaxHeight().background(Brush.horizontalGradient(listOf(Color(0xFF060B14), Color(0xFA060B14)))).padding(horizontal = 12.dp, vertical = 20.dp)) {
        Box(Modifier.fillMaxWidth().height(58.dp), contentAlignment = Alignment.CenterStart) {
            if(expanded) BrandMark(Modifier.padding(start = 5.dp).width(195.dp))
            else MountainSymbol(38.dp)
        }
        LazyColumn(state = state, modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
            itemsIndexed(Section.entries) { index, section ->
                val focused = model.spine == index && expanded
                val active = model.spine == index
                val shape = RoundedCornerShape(8.dp)
                Row(Modifier.fillMaxWidth().height(33.dp).background(if(focused) white else if(active) Color(0xFF17385B) else Color.Transparent, shape)
                    .focusProperties { canFocus = false }.clickable { model.chooseSection(index) }
                    .semantics { selected = active; contentDescription = section.label }.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(17.dp)) {
                    Glyph(section.name, if(focused) ink else if(active) TvPalette.Cyan else subdued, 20.dp)
                    if(expanded) Type(when(section) { Section.Tv -> "Shows"; Section.Live -> "Live TV"; Section.Progress -> "Keep Watching"; else -> section.label }, heading.copy(fontSize = 15.sp, fontWeight = if(active) FontWeight.Bold else FontWeight.Medium, color = if(focused) ink else white), Modifier.testTag(if(focused) "selected-spine" else "spine-${section.name}"), maxLines = 1)
                }
            }
        }
        if(expanded) Type("Right to explore", small.copy(fontSize = 11.sp), Modifier.padding(start = 10.dp, top = 8.dp))
    }
}

@Composable
internal fun DiscoveryContent(model: AppModel) {
    val entry = model.selected()
    val feature = model.pane == Pane.List && model.discoveryFeature
    val heroHeight by animateDpAsState(if(model.discoveryFeature || model.pane == Pane.Spine) 222.dp else if(model.listIndex == 0) 144.dp else 82.dp, tween(210), label = "feature-height")
    val image = entry?.backdrop.orEmpty().ifBlank { entry?.image.orEmpty() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if(image.isNotBlank()) Crossfade(image, animationSpec = tween(350), label = "spotlight-art", modifier = Modifier.align(Alignment.TopEnd).fillMaxWidth(0.86f).height(maxHeight * 0.82f)) { url ->
            Still(url, Modifier.fillMaxSize(), if(entry?.backdrop?.isNotBlank() == true) ContentScale.Crop else ContentScale.Fit)
        }
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to ink, 0.27f to ink.copy(alpha = 0.96f), 0.58f to ink.copy(alpha = 0.22f), 1f to Color.Transparent)))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to ink.copy(alpha = 0.20f), 0.35f to Color.Transparent, 0.82f to ink, 1f to ink)))
        Column(Modifier.fillMaxSize().padding(start = 94.dp, top = 18.dp, bottom = 10.dp)) {
            Row(Modifier.fillMaxWidth().height(38.dp).padding(end = 28.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Type("HOME", small.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp, color = white), Modifier.testTag("page-title"))
                BrandMark(Modifier.width(170.dp))
            }
            Spotlight(model, entry, feature, heroHeight)
            DiscoveryRows(model, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Spotlight(model: AppModel, entry: Entry?, focused: Boolean, height: Dp) {
    val show = entry?.action in setOf("show", "play")
    Column(Modifier.fillMaxWidth(0.62f).height(height).padding(top = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.Center) {
        if(entry == null) {
            Type("Discover something great.", heading.copy(fontSize = 34.sp))
            return@Column
        }
        if(height > 105.dp) Type(when { entry.extra == "live" -> "LIVE NOW"; entry.episodeNumber > 0 -> "S${entry.seasonNumber} · EPISODE ${entry.episodeNumber}"; entry.action == "show" -> "SERIES"; entry.action == "play" -> "ON DEMAND"; else -> "EXPLORE" }, small.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp, color = TvPalette.Cyan), Modifier.padding(bottom = 8.dp))
        if(entry.logo.isNotBlank() && height > 105.dp) Still(entry.logo, Modifier.widthIn(max = 310.dp).fillMaxWidth(0.88f).height(if(height > 180.dp) 66.dp else 43.dp), ContentScale.Fit)
        else Type(entry.title, heading.copy(fontSize = if(height > 180.dp) 39.sp else if(height > 105.dp) 29.sp else 24.sp, lineHeight = if(height > 180.dp) 42.sp else 31.sp, fontWeight = FontWeight.Black, letterSpacing = (-0.9).sp), maxLines = if(height > 180.dp) 2 else 1)
        if(height > 180.dp && entry.detail.isNotBlank()) Type(entry.detail.lineSequence().lastOrNull().orEmpty(), small.copy(fontSize = 14.sp, lineHeight = 20.sp, color = Color(0xFFD0D9E8)), Modifier.padding(top = 10.dp), maxLines = 2)
        val current = model.browse.seriesCurrent(entry)
        if(current != null) Type("Continue · S${current.seasonNumber} E${current.episodeNumber} · ${model.browse.viewing(current).shortLabel}", small.copy(color = TvPalette.Cyan, fontSize = 12.sp), Modifier.padding(top = 7.dp), maxLines = 1)
        else if(entry.action == "play") Type(model.browse.viewing(entry).badge.ifBlank { "Watch status unavailable" }, small.copy(color = TvPalette.Cyan, fontSize = 12.sp), Modifier.padding(top = 7.dp), maxLines = 1)
        if(height > 105.dp) {
            Row(Modifier.padding(top = if(height > 180.dp) 16.dp else 10.dp).widthIn(min = 135.dp).height(37.dp)
                .background(if(focused) white else Color(0xB51B2C43), RoundedCornerShape(5.dp))
                .border(1.dp, if(focused) TvPalette.Cyan else Color(0xFF617389), RoundedCornerShape(5.dp))
                .focusProperties { canFocus = false }.clickable { model.chooseDiscovery(model.listIndex, model.discoveryColumn, true) }
                .testTag(if(focused) "selected-row" else "feature-action").semantics { selected = focused }
                .padding(horizontal = 15.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Glyph(if(show) "play" else "arrow", if(focused) ink else white, 15.dp)
                Type(if(show) "View details" else "Explore collection", heading.copy(fontSize = 14.sp, color = if(focused) ink else white))
            }
        }
    }
}

@Composable
private fun DiscoveryRows(model: AppModel, modifier: Modifier) {
    val state = rememberLazyListState(model.scrollIndex, model.scrollOffset)
    val page = model.pageId
    LaunchedEffect(page, state) {
        snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }.collect { (index, offset) -> model.rememberScroll(page, index, offset) }
    }
    LaunchedEffect(model.listIndex, model.discoveryFeature, model.pane) {
        if(model.discoveryFeature) state.animateScrollToItem(0)
        else {
            val item = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == model.listIndex }
            if(item == null || item.offset < state.layoutInfo.viewportStartOffset || item.offset + item.size > state.layoutInfo.viewportEndOffset) state.animateScrollToItem(model.listIndex)
        }
        model.prepareDiscovery()
    }
    LazyColumn(state = state, modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp), contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp)) {
        itemsIndexed(model.discoveryRails, key = { index, rail -> "$index:${rail.category.ref}" }) { index, rail -> DiscoveryRow(model, index, rail) }
    }
}

@Composable
private fun DiscoveryRow(model: AppModel, index: Int, rail: DiscoveryRail) {
    val active = model.listIndex == index
    val portrait = rail.items.count { it.action == "show" } > rail.items.size / 2
    val width = if(portrait) 112.dp else 185.dp
    val height = if(portrait) 162.dp else 108.dp
    val viewport = model.discoveryViewport(rail.category.ref)
    val state = rememberLazyListState(viewport.first, viewport.second)
    val page = model.pageId
    LaunchedEffect(state, page) {
        snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }.collect { (item, offset) -> model.rememberDiscoveryScroll(page, rail.category.ref, item, offset) }
    }
    LaunchedEffect(active, model.discoveryColumn, model.discoveryFeature, rail.items) {
        if(active && !model.discoveryFeature && rail.items.isNotEmpty()) {
            val item = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == model.discoveryColumn }
            if(item == null || item.offset < 0 || item.offset + item.size > state.layoutInfo.viewportEndOffset) state.animateScrollToItem(model.discoveryColumn)
        }
    }
    LaunchedEffect(state, rail.items, model.player, model.gate) {
        snapshotFlow { state.layoutInfo.visibleItemsInfo.map { it.index } }.collectLatest { visible ->
            if(model.gate == Gate.App && model.player == null) {
                delay(600)
                model.browse.refreshViewing(visible.mapNotNull { rail.items.getOrNull(it) })
            }
        }
    }
    Column {
        Row(Modifier.fillMaxWidth().padding(end = 30.dp, bottom = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Type(rail.category.title, heading.copy(fontSize = 18.sp), Modifier.weight(1f), maxLines = 1)
            if(active && rail.items.isNotEmpty()) Type("${model.discoveryColumn + 1} / ${rail.items.size}", small.copy(fontSize = 11.sp), Modifier.padding(start = 12.dp))
        }
        LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(start = 4.dp, end = 30.dp, top = 4.dp, bottom = 5.dp)) {
            if(rail.items.isEmpty()) items(7) {
                Box(Modifier.width(width).height(height).background(Brush.linearGradient(listOf(Color(0xFF14253C), Color(0xFF0B1421))), RoundedCornerShape(5.dp)))
            }
            else itemsIndexed(rail.items) { column, entry ->
                val selected = active && model.discoveryColumn == column && !model.discoveryFeature && model.pane == Pane.List
                PosterCard(model, entry, selected, portrait, width, height) { model.chooseDiscovery(index, column) }
            }
        }
    }
}

@Composable
private fun PosterCard(model: AppModel, entry: Entry, selected: Boolean, portrait: Boolean, width: Dp, height: Dp, onClick: () -> Unit) {
    val scale by animateFloatAsState(if(selected) 1.055f else 1f, tween(150), label = "poster-lift")
    val shape = RoundedCornerShape(5.dp)
    val program = entry.action == "play" && entry.extra != "live"
    val mark = model.browse.viewing(entry)
    val current = model.browse.seriesCurrent(entry)
    val more = entry.action == "home"
    val image = if(portrait) entry.image.ifBlank { entry.backdrop } else entry.backdrop.ifBlank { entry.image }
    Column(Modifier.width(width).focusProperties { canFocus = false }.clickable(onClick = onClick).semantics(mergeDescendants = true) { this.selected = selected }.testTag(if(selected) "selected-row" else "discovery-card")) {
        Box(Modifier.fillMaxWidth().height(height).graphicsLayer { scaleX = scale; scaleY = scale; shadowElevation = if(selected) 14.dp.toPx() else 0f; this.shape = shape; clip = false }
            .border(if(selected) 2.dp else 0.dp, if(selected) white else Color.Transparent, shape).padding(3.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF102036))) {
            if(!more && image.isNotBlank()) Still(image, Modifier.fillMaxSize(), ContentScale.Crop)
            if(more || image.isBlank()) Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Glyph(if(more) "arrow" else if(entry.action.contains("retry")) "retry" else "lock", TvPalette.Cyan, 29.dp)
                Type(entry.title, heading.copy(fontSize = 16.sp), Modifier.padding(top = 12.dp), maxLines = 3)
            }
            if(program && mark.badge.isNotBlank()) Type(mark.badge, small.copy(fontSize = 9.sp, color = if(mark.completed) TvPalette.Watched else white, fontWeight = FontWeight.Bold), Modifier.align(Alignment.TopStart).padding(5.dp).background(Color(0xE608101B), RoundedCornerShape(3.dp)).padding(5.dp, 3.dp), maxLines = 2)
            if(entry.extra == "live") Type("LIVE", small.copy(fontSize = 10.sp, color = white, fontWeight = FontWeight.Bold), Modifier.align(Alignment.TopStart).padding(5.dp).background(Color(0xFFD92F44), RoundedCornerShape(3.dp)).padding(6.dp, 3.dp))
            val progress = if(current != null) model.browse.viewing(current) else mark
            if(progress.known && progress.durationMs > 0 && progress.fraction > 0f) {
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color(0xAA12243A)))
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(progress.fraction).height(3.dp).background(if(progress.completed) TvPalette.Watched else TvPalette.Blue))
            }
            if(model.browse.isSaved(if(entry.episodeNumber > 0) entry.seriesId.ifBlank { entry.ref } else entry.ref)) Box(Modifier.align(Alignment.TopEnd).padding(5.dp).background(Color(0xD9050912), RoundedCornerShape(3.dp)).padding(4.dp)) { Glyph("save", white, 11.dp) }
        }
        if(!more) {
            Type(entry.title, heading.copy(fontSize = 13.sp, fontWeight = if(selected) FontWeight.Bold else FontWeight.Medium, color = if(selected) white else Color(0xFFCFD7E5)), Modifier.padding(top = 8.dp), maxLines = 1)
            if(current != null) Type("S${current.seasonNumber} E${current.episodeNumber} · ${model.browse.viewing(current).shortLabel}", small.copy(fontSize = 10.sp, color = TvPalette.Cyan), Modifier.padding(top = 3.dp), maxLines = 1)
            else if(program) Type(if(mark.badge.isBlank()) "Status unavailable" else mark.shortLabel, small.copy(fontSize = 10.sp), Modifier.padding(top = 3.dp), maxLines = 1)
        }
    }
}
