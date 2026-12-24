package com.scotty.paramounttv

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val ScreenTitle = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.7).sp, color = TvPalette.White)
internal val CardTitle = ScreenTitle.copy(fontSize = 16.sp, lineHeight = 20.sp, letterSpacing = 0.sp, fontWeight = FontWeight.SemiBold)
internal val ScreenBody = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 13.sp, lineHeight = 19.sp, color = TvPalette.Muted)

internal fun Modifier.tvPanel() = background(Brush.linearGradient(listOf(Color(0xF013253E), Color(0xF0091424))), RoundedCornerShape(12.dp))
    .border(0.7.dp, Color(0xFF2B4260), RoundedCornerShape(12.dp))

@Composable
internal fun FocusTile(focused: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit = {}, content: @Composable BoxScope.() -> Unit) {
    val lift by animateFloatAsState(if(focused) 1.025f else 1f, tween(140), label = "surface-focus")
    val shape = RoundedCornerShape(10.dp)
    Box(modifier.graphicsLayer { scaleX = lift; scaleY = lift; shadowElevation = if(focused) 12.dp.toPx() else 0f; this.shape = shape }
        .background(Brush.linearGradient(if(focused) listOf(Color(0xF0224772), Color(0xF0112845)) else listOf(Color(0xD4142236), Color(0xE30B1525))), shape)
        .border(if(focused) 1.5.dp else 0.6.dp, if(focused) TvPalette.Cyan else Color(0xFF263A53), shape)
        .focusProperties { canFocus = false }.clickable(onClick = onClick).semantics { selected = focused }, content = content)
}

@Composable
internal fun Eyebrow(text: String, modifier: Modifier = Modifier) {
    Type(text.uppercase(), ScreenBody.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp, color = TvPalette.Cyan), modifier, maxLines = 1)
}

@Composable
internal fun StatusChip(text: String, color: Color = TvPalette.Cyan, modifier: Modifier = Modifier) {
    Type(text, ScreenBody.copy(fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold, color = color),
        modifier.background(Color(0xEB07111E), RoundedCornerShape(4.dp)).border(0.5.dp, color.copy(alpha = 0.3f), RoundedCornerShape(4.dp)).padding(7.dp, 4.dp), maxLines = 1)
}

@Composable
internal fun SurfaceNotice(text: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().background(Color(0xB812263E), RoundedCornerShape(7.dp)).padding(11.dp, 7.dp), horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
        Glyph("information", TvPalette.Cyan, 15.dp)
        Type(text, ScreenBody.copy(fontSize = 11.sp, lineHeight = 15.sp), Modifier.weight(1f), maxLines = 2)
    }
}

@Composable
internal fun EmptySurface(title: String, description: String, icon: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(72.dp).background(Brush.radialGradient(listOf(Color(0xFF224A73), Color(0xFF102039))), CircleShape), contentAlignment = Alignment.Center) { Glyph(icon, TvPalette.Cyan, 31.dp) }
        Type(title, ScreenTitle.copy(fontSize = 25.sp), Modifier.padding(top = 18.dp), maxLines = 2)
        Type(description, ScreenBody, Modifier.widthIn(max = 470.dp).padding(top = 9.dp), maxLines = 4)
    }
}

internal fun utilityKind(kind: String) = kind in setOf("settings", "account", "subscription", "devices", "help", "diagnostics")
internal fun profileKind(kind: String) = kind in setOf("profiles", "manage-profiles")
internal fun episodeKind(kind: String) = kind in setOf("episodes", "history", "progress", "guide")

internal fun actionIcon(action: String): String = when {
    action.contains("profile") -> "profiles"
    action.contains("subtitle") -> "captions"
    action.contains("autoplay") -> "next"
    action.contains("preview") -> "play"
    action.contains("history") || action.contains("progress") -> "history"
    action.contains("refresh") || action.contains("retry") -> "retry"
    action.contains("subscription") || action.contains("billing") -> "card"
    action.contains("device") -> "tv"
    action == "guide" -> "live"
    action.contains("report") || action.contains("diagnostic") -> "document"
    action.contains("sign") || action.contains("recover") -> "lock"
    action.contains("help") || action.contains("information") -> "information"
    action.contains("save") -> "save"
    action == "show" || action == "season" || action == "episodes" -> "tv"
    else -> "arrow"
}
