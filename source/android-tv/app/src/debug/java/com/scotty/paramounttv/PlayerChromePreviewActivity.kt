package com.scotty.paramounttv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scotty.paramounttv.catalog.Entry
import com.scotty.paramounttv.catalog.Plan

/** Silent developer layout preview. No catalog, account, player, stream or DRM is opened. */
class PlayerChromePreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mode = intent.getStringExtra("mode") ?: "transport"
        setContent {
            var selected by remember { mutableIntStateOf(if(mode == "transport") 1 else 0) }
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF12273C), Color(0xFF263A49), Color(0xFF101721))))) {
                Type("Silent control layout preview", TextStyle(color = Color(0xFF8296A8), fontSize = 12.sp), Modifier.align(Alignment.Center))
                val plan = Plan("", "", "", "", "Episode title", 19_000, false, false, durationMs = 2_541_000, seasonNumber = 1, episodeNumber = 2)
                val next = Entry("Next episode", action = "none", seasonNumber = 1, episodeNumber = 3)
                when(mode) {
                    "next" -> PlayerNextCard(next, false, selected, true, "", { selected = it }, Modifier.align(Alignment.BottomEnd).padding(28.dp))
                    "end" -> PlayerEndCard(next, "", listOf("next", "replay", "return"), selected, { selected = it }, Modifier.align(Alignment.BottomEnd).padding(28.dp))
                    "tracks" -> PlayerTracks(listOf("✓ Audio · English", "Audio · Spanish", "✓ Subtitles off", "Subtitles · English"), selected, { selected = it }, Modifier.align(Alignment.CenterEnd).padding(28.dp))
                    else -> PlayerTransport(plan, 19_000, 2_541_000,
                        listOf(TransportAction("rewind", "Rewind 10 seconds", "rewind"), TransportAction("toggle", "Play", "play"), TransportAction("forward", "Forward 10 seconds", "forward"), TransportAction("next", "Next episode", "next"), TransportAction("tracks", "Audio and subtitles", "captions")),
                        selected, PlayerFocus.Transport, { selected = it }, {})
                }
            }
        }
    }
}
