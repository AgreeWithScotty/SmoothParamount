package com.scotty.paramounttv

import androidx.compose.foundation.text.BasicText
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal object TvPalette {
    val Ink = Color(0xFF050912)
    val Surface = Color(0xFF101B2D)
    val Blue = Color(0xFF4EABFF)
    val Cyan = Color(0xFF85D9FF)
    val White = Color(0xFFF4F7FC)
    val Muted = Color(0xFFA3B1C8)
    val Watched = Color(0xFF9CE6C1)
}

@Composable
internal fun BrandedAction(label: String, focused: Boolean, icon: String = "play", modifier: Modifier = Modifier, compact: Boolean = false, onClick: () -> Unit = {}) {
    val shape = RoundedCornerShape(if(compact) 6.dp else 8.dp)
    val scale by animateFloatAsState(if(focused) 1.035f else 1f, tween(130), label = "action-focus")
    Row(modifier.height(if(compact) 34.dp else 45.dp).graphicsLayer {
        scaleX = scale; scaleY = scale; shadowElevation = if(focused) 9.dp.toPx() else 0f; this.shape = shape; clip = false
    }.background(Brush.verticalGradient(if(focused) listOf(Color(0xFF328FFF), Color(0xFF155ACC)) else listOf(Color(0xDF1D314D), Color(0xDF101E32))), shape)
        .border(if(focused) 1.2.dp else 0.7.dp, if(focused) TvPalette.Cyan else Color(0xFF425D80), shape)
        .focusProperties { canFocus = false }.clickable(onClick = onClick).semantics { selected = focused }
        .padding(horizontal = if(compact) 11.dp else 17.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if(compact) 7.dp else 10.dp)) {
        if(icon.isNotBlank()) Glyph(icon, TvPalette.White, if(compact) 14.dp else 17.dp)
        Type(label, TextStyle(fontFamily = FontFamily.SansSerif, fontSize = if(compact) 12.sp else 15.sp, fontWeight = FontWeight.Bold, color = TvPalette.White), maxLines = 1)
    }
}

/** The in-app mark is native vector/type, so it stays sharp at television sizes. */
@Composable
internal fun BrandMark(modifier: Modifier = Modifier, large: Boolean = false) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (large) 12.dp else 7.dp)) {
        MountainSymbol(if(large) 58.dp else 32.dp)
        Column {
            Type("Smooth", TextStyle(fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic, fontSize = if (large) 22.sp else 13.sp, color = TvPalette.White))
            BasicText(
                text = buildAnnotatedString {
                    append("Paramount")
                    withStyle(SpanStyle(color = TvPalette.Blue, fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Light)) { append("+") }
                },
                style = TextStyle(fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Bold, fontSize = if(large) 37.sp else 20.sp, letterSpacing = (-0.5).sp, color = TvPalette.White),
                maxLines = 1, softWrap = false,
            )
        }
    }
}

@Composable
internal fun Atmosphere(modifier: Modifier = Modifier) {
    Box(modifier.background(TvPalette.Ink)) {
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0xFF102B50), Color.Transparent), radius = 1300f)))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, TvPalette.Ink))))
    }
}

/** Consistent strokes avoid platform-dependent text symbols in the remote UI. */
@Composable
internal fun Glyph(name: String, color: Color = TvPalette.White, size: Dp = 20.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val u = this.size.width / 24f
        val stroke = Stroke(1.65f*u, cap = StrokeCap.Round)
        fun line(x: Float, y: Float, xx: Float, yy: Float) = drawLine(color, Offset(x*u, y*u), Offset(xx*u, yy*u), 1.65f*u, StrokeCap.Round)
        fun path(vararg points: Float) {
            val p = Path().apply { moveTo(points[0]*u, points[1]*u); for (i in 2 until points.size step 2) lineTo(points[i]*u, points[i+1]*u) }
            drawPath(p, color, style = stroke)
        }
        when (name.lowercase()) {
            "home" -> { path(3f,10f,12f,3f,21f,10f); path(5f,9f,5f,21f,10f,21f,10f,14f,14f,14f,14f,21f,19f,21f,19f,9f) }
            "search" -> { drawCircle(color, 6.5f*u, Offset(10.5f*u,10.5f*u), style=stroke); line(16f,16f,21f,21f) }
            "tv", "live" -> { drawRoundRect(color, Offset(3f*u,5f*u), Size(18f*u,13f*u), CornerRadius(2f*u), style=stroke); line(8f,21f,16f,21f); if(name=="live") drawCircle(TvPalette.Cyan,2f*u,Offset(12f*u,11.5f*u)) }
            "movies" -> { drawRoundRect(color, Offset(3f*u,4f*u),Size(18f*u,17f*u), CornerRadius(2f*u),style=stroke); line(3f,9f,21f,9f); line(8f,4f,5f,9f); line(15f,4f,12f,9f); line(21f,4f,19f,9f) }
            "collections", "grid" -> for(x in listOf(4f,14f)) for(y in listOf(4f,14f)) drawRoundRect(color,Offset(x*u,y*u),Size(6f*u,6f*u),CornerRadius(1.3f*u),style=stroke)
            "sports" -> { path(7f,4f,17f,4f,17f,11f,15f,15f,9f,15f,7f,11f,7f,4f); path(7f,6f,3f,6f,3f,10f,7f,12f); path(17f,6f,21f,6f,21f,10f,17f,12f); line(12f,15f,12f,20f); line(8f,21f,16f,21f) }
            "mine", "save" -> path(6f,3f,18f,3f,18f,22f,12f,17f,6f,22f,6f,3f)
            "progress", "history" -> { drawCircle(color,9f*u,Offset(12f*u,12f*u),style=stroke); path(12f,6f,12f,12f,16f,14f) }
            "settings" -> { drawCircle(color,4f*u,Offset(12f*u,12f*u),style=stroke); for(i in 0..7) { val a=i*Math.PI/4; line((12+7*kotlin.math.cos(a)).toFloat(),(12+7*kotlin.math.sin(a)).toFloat(),(12+10*kotlin.math.cos(a)).toFloat(),(12+10*kotlin.math.sin(a)).toFloat()) }; drawCircle(color,8f*u,Offset(12f*u,12f*u),style=stroke) }
            "account", "profiles" -> { drawCircle(color,4f*u,Offset(12f*u,7f*u),style=stroke); drawArc(color,180f,180f,false,Offset(4f*u,13f*u),Size(16f*u,14f*u),style=stroke) }
            "play" -> drawPath(Path().apply{moveTo(8f*u,4f*u);lineTo(21f*u,12f*u);lineTo(8f*u,20f*u);close()},color)
            "next" -> { drawPath(Path().apply{moveTo(5f*u,4f*u);lineTo(17f*u,12f*u);lineTo(5f*u,20f*u);close()},color); line(20f,4f,20f,20f) }
            "check" -> path(5f,12f,10f,17f,20f,7f)
            "captions" -> { drawRoundRect(color,Offset(2f*u,5f*u),Size(20f*u,14f*u),CornerRadius(2f*u),style=stroke); path(10f,9f,7f,9f,6f,12f,7f,15f,10f,15f); path(18f,9f,15f,9f,14f,12f,15f,15f,18f,15f) }
            "mail" -> { drawRoundRect(color,Offset(2f*u,5f*u),Size(20f*u,14f*u),CornerRadius(2f*u),style=stroke); path(3f,6f,12f,13f,21f,6f) }
            "document" -> { path(6f,2f,15f,2f,20f,7f,20f,22f,6f,22f,6f,2f); path(15f,2f,15f,8f,20f,8f); line(9f,12f,17f,12f); line(9f,16f,17f,16f) }
            "card" -> { drawRoundRect(color,Offset(2f*u,5f*u),Size(20f*u,14f*u),CornerRadius(2f*u),style=stroke); line(2f,10f,22f,10f); line(6f,15f,10f,15f) }
            "information" -> { drawCircle(color,9f*u,Offset(12f*u,12f*u),style=stroke); line(12f,11f,12f,17f); drawCircle(color,1f*u,Offset(12f*u,7f*u)) }
            "back" -> { path(14f,5f,7f,12f,14f,19f); line(7f,12f,21f,12f) }
            "retry" -> { drawArc(color,40f,280f,false,Offset(4f*u,4f*u),Size(16f*u,16f*u),style=stroke); path(21f,3f,21f,9f,15f,9f) }
            "lock" -> { drawRoundRect(color,Offset(5f*u,10f*u),Size(14f*u,11f*u),CornerRadius(2f*u),style=stroke); drawArc(color,180f,180f,false,Offset(8f*u,2f*u),Size(8f*u,14f*u),style=stroke) }
            "arrow" -> path(9f,5f,16f,12f,9f,19f)
            else -> { line(5f,12f,19f,12f); line(12f,5f,12f,19f) }
        }
    }
}

@Composable
internal fun MountainSymbol(size: Dp = 32.dp) {
    Canvas(Modifier.size(size)) {
            val s = this.size.width / 40f
            val mountain = Path().apply {
                moveTo(2*s, 32*s); lineTo(13*s, 23*s); lineTo(16*s, 24*s)
                lineTo(24*s, 12*s); lineTo(38*s, 32*s); lineTo(25*s, 22*s)
                lineTo(24*s, 16*s); lineTo(19*s, 27*s); lineTo(16*s, 26*s); close()
            }
            drawPath(mountain, Brush.linearGradient(listOf(TvPalette.White, TvPalette.Blue)))
            for (i in 0..8) {
                val angle = Math.toRadians(195.0 + i * 18.75)
                drawCircle(TvPalette.Cyan, 0.95f*s, Offset((20 + 18*kotlin.math.cos(angle)).toFloat()*s, (23 + 18*kotlin.math.sin(angle)).toFloat()*s))
            }
        }
}
