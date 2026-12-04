package com.scotty.paramounttv

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.focusable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.drm.DefaultDrmSessionManagerProvider
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.scotty.paramounttv.catalog.ParamountClient
import com.scotty.paramounttv.catalog.Plan

private val paper = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 20.sp, color = Color(0xFFF3EEE4))
private val amber = Color(0xFFE2A23A)

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(model: AppModel) {
    val plan = model.player ?: return
    val context = LocalContext.current
    val playable = ParamountClient.https(plan.manifest)
    var index by remember { mutableIntStateOf(0) }
    var paused by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf(if (playable) "" else "No playback session was returned.") }
    var tracks by remember { mutableStateOf<List<TrackChoice>>(emptyList()) }
    var picking by remember { mutableStateOf(false) }
    var trackIndex by remember { mutableIntStateOf(0) }
    val buttons = listOf("Play or pause", "Back 10 seconds", "Forward 10 seconds", "Subtitles and audio", "Close")
    val playerFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(Unit) { playerFocus.requestFocus() }
    val player = remember(plan.manifest) {
        if (!playable) null else buildPlayer(context, plan, model, { note = it }, { tracks = it })
    }
    DisposableEffect(player) {
        onDispose {
            if (player != null && player.currentPosition > 1000) {
                model.browse.noteProgress(plan.contentId, plan.title, "", player.currentPosition, player.playbackState == Player.STATE_ENDED, plan.live)
            }
            player?.release()
        }
    }
    Box(
        Modifier.fillMaxSize().background(Color.Black).testTag("screen-player")
            .focusRequester(playerFocus).focusable()
            .onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            val repeat = event.nativeKeyEvent.repeatCount
            if (picking) {
                when (event.key) {
                    Key.DirectionDown -> { if (tracks.isNotEmpty()) trackIndex = (trackIndex + 1).coerceAtMost(tracks.lastIndex); true }
                    Key.DirectionUp -> { trackIndex = (trackIndex - 1).coerceAtLeast(0); true }
                    Key.DirectionCenter, Key.Enter -> { tracks.getOrNull(trackIndex)?.let { chooseTrack(player, it) }; true }
                    Key.Back -> { picking = false; true }
                    else -> false
                }
            } else when (event.key) {
                Key.DirectionDown -> { index = (index + 1).coerceAtMost(buttons.lastIndex); true }
                Key.DirectionUp -> { index = (index - 1).coerceAtLeast(0); true }
                Key.DirectionCenter, Key.Enter -> {
                    when (buttons[index]) {
                        "Play or pause" -> toggle(player) { paused = it }
                        "Back 10 seconds" -> seek(player, plan, if (repeat > 0) -30_000 else -10_000)
                        "Forward 10 seconds" -> seek(player, plan, if (repeat > 0) 30_000 else 10_000)
                        "Subtitles and audio" -> picking = true
                        "Close" -> model.back()
                    }
                    true
                }
                Key.MediaPlayPause, Key.MediaPlay -> { toggle(player) { paused = it }; true }
                Key.MediaPause -> { player?.pause(); paused = true; true }
                Key.MediaFastForward -> { seek(player, plan, if (repeat > 0) 30_000 else 10_000); true }
                Key.MediaRewind -> { seek(player, plan, if (repeat > 0) -30_000 else -10_000); true }
                Key.Back -> { model.back(); true }
                else -> false
            }
        },
    ) {
        if (player != null) {
            AndroidView(
                factory = { viewContext ->
                    PlayerView(viewContext).apply {
                        this.player = player
                        useController = false
                        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        Column(Modifier.padding(48.dp, 28.dp)) {
            LedgerText(plan.title, paper.copy(fontFamily = FontFamily.Serif, fontSize = 32.sp))
            if (note.isNotEmpty()) LedgerText(note, paper, Modifier.padding(top = 8.dp).testTag("player-note"))
            if (paused) LedgerText("Paused", paper.copy(color = amber), Modifier.padding(top = 8.dp).testTag("player-paused"))
            if (!picking) buttons.forEachIndexed { at, label ->
                LedgerText(label, paper.copy(color = if (at == index) amber else Color(0xFFF3EEE4)), Modifier.padding(top = 10.dp).testTag(if (at == index) "selected-row" else "player-$at"))
            }
            if (picking) {
                if (tracks.isEmpty()) LedgerText("No extra audio or subtitle tracks yet.", paper, Modifier.padding(top = 12.dp).testTag("selected-row"))
                tracks.forEachIndexed { at, choice ->
                    LedgerText(choice.label, paper.copy(color = if (at == trackIndex) amber else Color(0xFFF3EEE4)), Modifier.padding(top = 6.dp).testTag(if (at == trackIndex) "selected-row" else "track-$at"))
                }
            }
        }
    }
}

private data class TrackChoice(val label: String, val group: Tracks.Group, val index: Int)

@OptIn(UnstableApi::class)
private fun buildPlayer(
    context: android.content.Context,
    plan: Plan,
    model: AppModel,
    note: (String) -> Unit,
    onTracks: (List<TrackChoice>) -> Unit,
): ExoPlayer {
    val streams = DataSource.Factory { SecureMediaDataSource(plan.manifest, plan.token, false) }
    val licenses = DataSource.Factory { SecureMediaDataSource(plan.license.ifBlank { plan.manifest }, plan.token, true) }
    val protection = DefaultDrmSessionManagerProvider().apply { setDrmHttpDataSourceFactory(licenses) }
    val player = ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(context).setDataSourceFactory(streams).setDrmSessionManagerProvider(protection))
        .build()
    player.setAudioAttributes(AudioAttributes.DEFAULT, true)
    var frame = false
    var last = 0L
    player.addListener(object : Player.Listener {
        override fun onRenderedFirstFrame() { frame = true }
        override fun onTracksChanged(tracks: Tracks) { onTracks(readTracks(tracks)) }
        override fun onPlayerError(error: PlaybackException) { note(error.errorCodeName) }
        override fun onIsPlayingChanged(playing: Boolean) {
            val position = player.currentPosition
            if (playing && frame && position > last + 1000) model.browse.noteProgress(plan.contentId, plan.title, "", position, false, plan.live)
            last = position
        }
        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_ENDED) {
                model.browse.noteProgress(plan.contentId, plan.title, "", player.currentPosition, true, plan.live)
                note("Playback finished")
            }
        }
    })
    player.addAnalyticsListener(object : AnalyticsListener {
        override fun onDrmKeysLoaded(eventTime: AnalyticsListener.EventTime) { note("License accepted") }
    })
    val item = MediaItem.Builder()
        .setUri(plan.manifest)
        .setMimeType(if (plan.manifest.lowercase().contains(".mpd")) MimeTypes.APPLICATION_MPD else MimeTypes.APPLICATION_M3U8)
    if (plan.widevine) {
        item.setDrmConfiguration(
            MediaItem.DrmConfiguration.Builder(C.WIDEVINE_UUID)
                .setLicenseUri(plan.license)
                .setForceDefaultLicenseUri(true)
                .setMultiSession(true)
                .build(),
        )
    }
    player.setMediaItem(item.build())
    if (plan.positionMs > 0 && !plan.live) player.seekTo(plan.positionMs)
    player.prepare()
    player.play()
    return player
}

private fun readTracks(tracks: Tracks): List<TrackChoice> {
    val out = ArrayList<TrackChoice>()
    for (group in tracks.groups) {
        if (group.type != C.TRACK_TYPE_AUDIO && group.type != C.TRACK_TYPE_TEXT) continue
        for (index in 0 until group.length) {
            val format = group.getTrackFormat(index)
            val kind = if (group.type == C.TRACK_TYPE_TEXT) "Subtitles" else "Audio"
            out.add(TrackChoice("$kind · ${format.label ?: format.language ?: kind}", group, index))
        }
    }
    return out
}

@OptIn(UnstableApi::class)
private fun chooseTrack(player: ExoPlayer?, choice: TrackChoice) {
    if (player == null) return
    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
        .setOverrideForType(TrackSelectionOverride(choice.group.mediaTrackGroup, choice.index))
        .build()
}

private fun toggle(player: ExoPlayer?, paused: (Boolean) -> Unit) {
    if (player == null) { paused(true); return }
    if (player.isPlaying) player.pause() else player.play()
    paused(!player.isPlaying)
}

private fun seek(player: ExoPlayer?, plan: Plan, delta: Long) {
    if (player == null || plan.live) return
    player.seekTo((player.currentPosition + delta).coerceAtLeast(0))
}
