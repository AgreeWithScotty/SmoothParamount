package com.scotty.paramounttv

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scotty.paramounttv.catalog.Entry
import com.scotty.paramounttv.catalog.Plan
import kotlinx.coroutines.delay

internal enum class PlayerFocus { Transport, Timeline, Next }
internal data class TransportAction(val id: String, val label: String, val icon: String)

private val playerType = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, color = TvPalette.White)

@Composable
internal fun PlayerTransport(plan: Plan, position: Long, duration: Long, actions: List<TransportAction>, selected: Int, focus: PlayerFocus, onAction: (Int) -> Unit, onTimeline: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(78.dp).background(Brush.verticalGradient(listOf(Color(0xA6000000), Color.Transparent))))
        Type(if(plan.episodeNumber > 0) "S${plan.seasonNumber} E${plan.episodeNumber} · ${plan.title}" else plan.title,
            playerType.copy(fontSize = 19.sp, fontWeight = FontWeight.SemiBold), Modifier.align(Alignment.TopStart).padding(start = 34.dp, top = 25.dp).fillMaxWidth(0.85f), maxLines = 1)
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(158.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xC9000000), Color(0xED000000)))))
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 34.dp).padding(bottom = 18.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 7.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Type(if(plan.live) clock(position) else "${clock(position)} / ${if(duration > 0) clock(duration) else "--:--"}", playerType.copy(fontSize = 12.sp), Modifier.testTag("player-time"))
                Type(if(plan.live) "LIVE" else if(duration > 0) "−${clock((duration - position).coerceAtLeast(0))}" else "--:--", playerType.copy(fontSize = 12.sp, color = Color(0xFFCFD7E4)))
            }
            if(!plan.live) Box(Modifier.fillMaxWidth().height(15.dp).focusProperties { canFocus = false }.clickable(onClick = onTimeline).semantics { contentDescription = "Playback timeline"; this.selected = focus == PlayerFocus.Timeline }, contentAlignment = Alignment.CenterStart) {
                Box(Modifier.fillMaxWidth().height(3.dp).background(Color(0x806D7684), CircleShape))
                val fraction = if(duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
                if(fraction > 0f) Box(Modifier.fillMaxWidth(fraction).height(if(focus == PlayerFocus.Timeline) 4.dp else 3.dp).background(TvPalette.Blue, CircleShape))
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    Box(Modifier.offset(x = ((maxWidth - 10.dp) * fraction)).size(if(focus == PlayerFocus.Timeline) 11.dp else 7.dp).background(TvPalette.White, CircleShape))
                }
            }
            Row(Modifier.fillMaxWidth().height(54.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    actions.forEachIndexed { index, action ->
                        if(action.id != "tracks") TransportButton(action, focus == PlayerFocus.Transport && selected == index) { onAction(index) }
                    }
                }
                val captions = actions.indexOfFirst { it.id == "tracks" }
                if(captions >= 0) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    if(focus == PlayerFocus.Transport && selected == captions) Type("Audio & subtitles", playerType.copy(fontSize = 12.sp))
                    TransportButton(actions[captions], focus == PlayerFocus.Transport && selected == captions) { onAction(captions) }
                }
            }
        }
    }
}

@Composable
private fun TransportButton(action: TransportAction, focused: Boolean, onClick: () -> Unit) {
    val scale by animateFloatAsState(if(focused) 1.08f else 1f, tween(120), label = "transport-focus")
    Box(Modifier.size(42.dp).graphicsLayer { scaleX = scale; scaleY = scale }
        .background(if(focused) TvPalette.White else Color.Transparent, CircleShape)
        .border(if(focused) 1.5.dp else 0.dp, if(focused) TvPalette.Cyan else Color.Transparent, CircleShape)
        .focusProperties { canFocus = false }.clickable(onClick = onClick)
        .semantics { contentDescription = action.label; selected = focused }
        .testTag(if(focused) "selected-row" else "transport-${action.id}"), contentAlignment = Alignment.Center) {
        PlaybackIcon(action.icon, if(focused) TvPalette.Ink else TvPalette.White)
    }
}

@Composable
private fun PlaybackIcon(kind: String, color: Color) {
    Box(Modifier.size(25.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val unit = size.width / 24f
            val stroke = Stroke(1.6f * unit, cap = StrokeCap.Round)
            when(kind) {
                "pause" -> {
                    drawRoundRect(color, Offset(6*unit,4*unit),Size(4*unit,16*unit),CornerRadius(unit))
                    drawRoundRect(color, Offset(14*unit,4*unit),Size(4*unit,16*unit),CornerRadius(unit))
                }
                "play", "next" -> {
                    drawPath(Path().apply { moveTo(6*unit,4*unit); lineTo(19*unit,12*unit); lineTo(6*unit,20*unit); close() }, color)
                    if(kind == "next") drawLine(color,Offset(21*unit,4*unit),Offset(21*unit,20*unit),2*unit,StrokeCap.Round)
                }
                "captions" -> drawRoundRect(color,Offset(unit,4*unit),Size(22*unit,16*unit),CornerRadius(2*unit),style=stroke)
                "rewind", "forward" -> {
                    val forward = kind == "forward"
                    drawArc(color, if(forward) -55f else -125f, if(forward) 285f else -285f, false,Offset(3*unit,4*unit),Size(18*unit,18*unit),style=stroke)
                    drawPath(Path().apply { if(forward) {moveTo(16*unit,unit);lineTo(21*unit,5*unit);lineTo(15*unit,7*unit)} else {moveTo(8*unit,unit);lineTo(3*unit,5*unit);lineTo(9*unit,7*unit)} },color,style=stroke)
                }
            }
        }
        if(kind in setOf("rewind", "forward", "captions")) Type(if(kind == "captions") "CC" else "10", playerType.copy(fontSize = if(kind == "captions") 9.sp else 9.sp, fontWeight = FontWeight.Bold, color = color), Modifier.padding(top = if(kind == "captions") 0.dp else 3.dp))
    }
}

@Composable
internal fun PlayerNextCard(next: Entry?, finished: Boolean, selected: Int, focused: Boolean, state: String, onAction: (Int) -> Unit, modifier: Modifier) {
    Column(modifier.width(286.dp).background(Color(0xED07111F), RoundedCornerShape(10.dp)).border(0.8.dp, Color(0xFF3B587B), RoundedCornerShape(10.dp)).padding(14.dp).testTag("next-episode-card")) {
        NextProgram(next, if(finished) "UP NEXT" else "NEXT EPISODE")
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BrandedAction("Next episode", focused && selected == 0, "next", compact = true, onClick = { onAction(0) })
            BrandedAction("Watch credits", focused && selected == 1, "", compact = true, onClick = { onAction(1) })
        }
    }
}

@Composable
internal fun PlayerEndCard(next: Entry?, state: String, actions: List<String>, selected: Int, onAction: (Int) -> Unit, modifier: Modifier) {
    Column(modifier.width(if(next != null) 350.dp else 310.dp).background(Color(0xF007111F), RoundedCornerShape(10.dp)).border(0.8.dp, Color(0xFF3B587B), RoundedCornerShape(10.dp)).padding(16.dp).testTag("playback-finished-card")) {
        if(next != null) NextProgram(next, "UP NEXT")
        else {
            Type("Playback finished", playerType.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold))
            val label = when(state) { "loading" -> "Finding the next episode…"; "failed" -> "Next episode couldn't be loaded."; "end" -> "End of available episodes"; else -> "" }
            if(label.isNotBlank()) Type(label, playerType.copy(fontSize = 12.sp, color = TvPalette.Muted), Modifier.padding(top = 7.dp))
        }
        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            actions.forEachIndexed { index, action ->
                BrandedAction(when(action) { "next" -> "Next episode"; "retry-next" -> "Retry next"; "replay" -> "Replay"; else -> "Back" }, index == selected,
                    when(action) { "next" -> "next"; "replay", "retry-next" -> "retry"; else -> "back" }, compact = true, onClick = { onAction(index) })
            }
        }
    }
}

@Composable
private fun NextProgram(next: Entry?, label: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
        val image = next?.backdrop.orEmpty().ifBlank { next?.image.orEmpty() }
        if(image.isNotBlank()) Still(image, Modifier.width(74.dp).height(43.dp).clip(RoundedCornerShape(4.dp)), ContentScale.Crop)
        Column(Modifier.weight(1f)) {
            Type(label, playerType.copy(fontSize = 9.sp, letterSpacing = 1.3.sp, fontWeight = FontWeight.Bold, color = TvPalette.Cyan))
            Type(next?.title ?: "Next episode", playerType.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 18.sp), Modifier.padding(top = 4.dp), maxLines = 2)
            if(next != null && next.episodeNumber > 0) Type("S${next.seasonNumber} E${next.episodeNumber}", playerType.copy(fontSize = 11.sp, color = TvPalette.Muted), Modifier.padding(top = 3.dp))
        }
    }
}

@Composable
internal fun PlayerFailure(note: String, selected: Int, onAction: (Int) -> Unit, modifier: Modifier) {
    Column(modifier.width(400.dp).background(Color(0xF0050B14), RoundedCornerShape(12.dp)).padding(24.dp).testTag("player-error")) {
        Type("Unable to play right now", playerType.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold))
        val message = if(note.startsWith("ERROR_OUTPUT_PROTECTION:")) note.substringAfter(":").trim()
            else "Check your connection, then try again."
        Type(message, playerType.copy(fontSize = 14.sp, color = TvPalette.Muted, lineHeight = 21.sp), Modifier.padding(top = 12.dp), maxLines = 4)
        Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BrandedAction("Try again", selected == 0, "retry", onClick = { onAction(0) })
            BrandedAction("Back", selected == 1, "back", onClick = { onAction(1) })
        }
    }
}

@Composable
internal fun PlayerTracks(labels: List<String>, selected: Int, onChoose: (Int) -> Unit, modifier: Modifier) {
    val state = rememberLazyListState()
    LaunchedEffect(selected) {
        val item = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == selected }
        if(item == null || item.offset < 0 || item.offset + item.size > state.layoutInfo.viewportEndOffset) state.animateScrollToItem(selected)
    }
    Column(modifier.width(320.dp).background(Color(0xF207111F), RoundedCornerShape(12.dp)).padding(18.dp).testTag("player-track-picker")) {
        Type("Audio & subtitles", playerType.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold))
        Type("Back to close", playerType.copy(fontSize = 11.sp, color = TvPalette.Muted), Modifier.padding(top = 6.dp, bottom = 14.dp))
        if(labels.isEmpty()) Type("No alternate tracks available.", playerType.copy(fontSize = 13.sp))
        else LazyColumn(state = state, modifier = Modifier.heightIn(max = 270.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            itemsIndexed(labels) { index, label ->
                BrandedAction(label.removePrefix("✓ "), index == selected, if(label.startsWith("✓")) "check" else "", Modifier.fillMaxWidth(), compact = true, onClick = { onChoose(index) })
            }
        }
    }
}

@Composable
internal fun PlayerBuffering() {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(350); visible = true }
    if(!visible) return
    val transition = rememberInfiniteTransition(label = "buffering")
    val angle by transition.animateFloat(0f,360f,infiniteRepeatable(tween(900,easing=LinearEasing)),label="buffer-angle")
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(34.dp).semantics { contentDescription = "Buffering" }.testTag("player-buffering")) {
            drawArc(TvPalette.White, angle, 260f, false, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
        }
    }
}

private fun clock(ms: Long): String {
    val total = ms.coerceAtLeast(0) / 1000
    return if(total >= 3600) "%d:%02d:%02d".format(total / 3600,total / 60 % 60,total % 60) else "%d:%02d".format(total / 60,total % 60)
}
