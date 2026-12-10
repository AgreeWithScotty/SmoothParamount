package com.scotty.paramounttv

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.focusable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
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
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager
import androidx.media3.exoplayer.drm.DrmSessionManager
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.drm.FrameworkMediaDrm
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import androidx.media3.session.MediaSession
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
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
    var controls by remember { mutableStateOf(true) }
    var interaction by remember { mutableIntStateOf(0) }
    var position by remember { mutableLongStateOf(plan.positionMs) }
    var duration by remember { mutableLongStateOf(plan.durationMs) }
    val failed = note.startsWith("ERROR_")
    val buttons = listOf("Play or pause", "Subtitles and audio") + (if (failed) listOf("Try again", "Close") else listOf("Close"))
    val playerFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(Unit) { playerFocus.requestFocus() }
    val player = remember(plan.manifest) {
        if (!playable) null else buildPlayer(context, plan, model, { note = it }, { tracks = it })
    }
    val mediaSession = remember(player) { player?.let { MediaSession.Builder(context, it).build() } }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(plan.widevine) {
        val window = (context as? android.app.Activity)?.window
        if (plan.widevine) window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (plan.widevine) window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) }
    }
    LaunchedEffect(player, controls, interaction, picking, paused, failed) {
        if (controls && !picking && !paused && !failed && player != null) {
            delay(5000)
            controls = false
        }
    }
    LaunchedEffect(player) {
        var checkpointAt = android.os.SystemClock.elapsedRealtime()
        while (player != null) {
            delay(500)
            position = player.currentPosition.coerceAtLeast(0)
            duration = player.duration.takeIf { it > 0 } ?: plan.durationMs
            paused = !player.playWhenReady
            if (player.isPlaying && position > 1000 && android.os.SystemClock.elapsedRealtime() - checkpointAt >= 15_000) {
                checkpointAt = android.os.SystemClock.elapsedRealtime()
                model.browse.checkpoint(plan, position, duration, false, "periodic")
                model.browse.playbackEvent("playing", "position_ms=${player.currentPosition}")
            }
        }
    }
    DisposableEffect(player, lifecycle) {
        model.playerBack = { if (picking) picking = false else model.player = null }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                player?.let { model.browse.checkpoint(plan, it.currentPosition, it.duration.takeIf { d -> d > 0 } ?: plan.durationMs, it.playbackState == Player.STATE_ENDED, "background"); it.pause() }
                model.player = null
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); model.playerBack = null }
    }
    DisposableEffect(player) {
        onDispose {
            if (player != null && player.currentPosition > 1000) {
                model.browse.checkpoint(plan, player.currentPosition, player.duration.takeIf { it > 0 } ?: plan.durationMs, player.playbackState == Player.STATE_ENDED, "stop")
            }
            mediaSession?.release()
            player?.release()
        }
    }
    Box(
        Modifier.fillMaxSize().background(Color.Black).testTag("screen-player")
            .focusRequester(playerFocus).focusable()
            .onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            val repeat = event.nativeKeyEvent.repeatCount
            interaction += 1
            if (!picking && event.key in listOf(Key.DirectionCenter, Key.Enter) && repeat > 0) return@onPreviewKeyEvent true
            if (!controls && !picking && event.key in listOf(Key.DirectionCenter, Key.Enter)) {
                index = 0; controls = true; toggle(player) { paused = it }
                return@onPreviewKeyEvent true
            }
            if (!controls && event.key in listOf(Key.DirectionDown, Key.DirectionUp)) {
                controls = true
                return@onPreviewKeyEvent true
            }
            if (picking) {
                when (event.key) {
                    Key.DirectionDown -> { if (tracks.isNotEmpty()) trackIndex = (trackIndex + 1).coerceAtMost(tracks.lastIndex); true }
                    Key.DirectionUp -> { trackIndex = (trackIndex - 1).coerceAtLeast(0); true }
                    Key.DirectionCenter, Key.Enter -> { tracks.getOrNull(trackIndex)?.let { chooseTrack(player, it) }; true }
                    Key.Back -> false
                    else -> false
                }
            } else when (event.key) {
                Key.DirectionDown -> { index = (index + 1).coerceAtMost(buttons.lastIndex); true }
                Key.DirectionUp -> { index = (index - 1).coerceAtLeast(0); true }
                Key.DirectionCenter, Key.Enter -> {
                    when (buttons[index]) {
                        "Play or pause" -> toggle(player) { paused = it }
                        "Subtitles and audio" -> picking = true
                        "Try again" -> model.retryPlayback()
                        "Close" -> model.back()
                    }
                    true
                }
                Key.MediaPlayPause -> { toggle(player) { paused = it }; true }
                Key.MediaPlay -> { player?.play(); paused = false; true }
                Key.MediaPause -> { player?.pause(); paused = true; true }
                Key.DirectionRight, Key.MediaFastForward -> { seek(player, plan, 15_000); controls = true; true }
                Key.DirectionLeft, Key.MediaRewind -> { seek(player, plan, -15_000); controls = true; true }
                Key.Back -> false
                else -> false
            }
        },
    ) {
        if (player != null) {
            AndroidView(
                factory = { viewContext ->
                    PlayerView(viewContext).apply {
                        (videoSurfaceView as? android.view.SurfaceView)?.setSecure(plan.widevine)
                        this.player = player
                        useController = false
                        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (controls || note.isNotEmpty() || paused || model.browse.progressNotice.isNotEmpty()) Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(32.dp).background(Color(0xB0000000)).padding(16.dp)) {
            Type(plan.title, paper.copy(fontFamily = FontFamily.Serif, fontSize = 32.sp))
            if (note.isNotEmpty()) Type(note, paper, Modifier.padding(top = 8.dp).testTag("player-note"))
            if (paused) Type("Paused", paper.copy(color = amber), Modifier.padding(top = 8.dp).testTag("player-paused"))
            if (controls && !plan.live) {
                Type("${timeLabel(position)} / ${timeLabel(duration)}", paper, Modifier.testTag("player-time"))
                Box(Modifier.fillMaxWidth().height(5.dp).background(Color.DarkGray)) {
                    if (duration > 0) Box(Modifier.fillMaxWidth((position.toFloat() / duration).coerceIn(0f, 1f)).height(5.dp).background(amber))
                }
            }
            if (model.browse.progressNotice.isNotEmpty()) Type(model.browse.progressNotice, paper.copy(fontSize = 16.sp))
            if (controls && !picking) buttons.forEachIndexed { at, label ->
                Type(label, paper.copy(color = if (at == index) amber else Color(0xFFF3EEE4)), Modifier.padding(top = 10.dp).testTag(if (at == index) "selected-row" else "player-$at"))
            }
            if (picking) {
                if (tracks.isEmpty()) Type("No extra audio or subtitle tracks yet.", paper, Modifier.padding(top = 12.dp).testTag("selected-row"))
                tracks.forEachIndexed { at, choice ->
                    Type(choice.label, paper.copy(color = if (at == trackIndex) amber else Color(0xFFF3EEE4)), Modifier.padding(top = 6.dp).testTag(if (at == trackIndex) "selected-row" else "track-$at"))
                }
            }
        }
    }
}

private data class TrackChoice(val label: String, val group: Tracks.Group?, val index: Int)

@OptIn(UnstableApi::class)
private fun buildPlayer(
    context: android.content.Context,
    plan: Plan,
    model: AppModel,
    note: (String) -> Unit,
    onTracks: (List<TrackChoice>) -> Unit,
): ExoPlayer {
    val streams = DataSource.Factory { SecureMediaDataSource(plan.manifest, plan.token, false) }
    val manager = if (plan.widevine) DefaultDrmSessionManager.Builder()
        .setUuidAndExoMediaDrmProvider(C.WIDEVINE_UUID, FrameworkMediaDrm.DEFAULT_PROVIDER)
        .setMultiSession(true)
        .build(ServiceDrmCallback(plan)) else DrmSessionManager.DRM_UNSUPPORTED
    val protection = DrmSessionManagerProvider { manager }
    val player = ExoPlayer.Builder(context)
        .setSeekBackIncrementMs(15_000).setSeekForwardIncrementMs(15_000)
        .setMediaSourceFactory(DefaultMediaSourceFactory(context).setDataSourceFactory(streams).setDrmSessionManagerProvider(protection))
        .build()
    player.setAudioAttributes(AudioAttributes.DEFAULT, true)
    var frame = false
    var last = 0L
    player.addListener(object : Player.Listener {
        override fun onRenderedFirstFrame() {
            frame = true; note(""); model.browse.playbackEvent("first_frame", "rendered")
            model.browse.checkpoint(plan, player.currentPosition, player.duration.takeIf { it > 0 } ?: plan.durationMs, false, "start")
        }
        override fun onTracksChanged(tracks: Tracks) { onTracks(readTracks(tracks)) }
        override fun onPlayerError(error: PlaybackException) {
            val crypto = generateSequence(error as Throwable) { it.cause }.filterIsInstance<android.media.MediaCodec.CryptoException>().firstOrNull()
            val output = crypto?.errorCode == android.media.MediaCodec.CryptoException.ERROR_INSUFFICIENT_OUTPUT_PROTECTION
            note(if (output) "ERROR_OUTPUT_PROTECTION: Check that the TV is on and its HDMI connection supports this program, then try again." else error.errorCodeName)
            model.browse.playbackEvent("player_error", error.errorCodeName)
            if (crypto != null) model.browse.playbackEvent("player_crypto_error", "code=${crypto.errorCode}")
        }
        override fun onIsPlayingChanged(playing: Boolean) {
            val position = player.currentPosition
            if (frame && position > 1000) model.browse.checkpoint(plan, position, player.duration.takeIf { it > 0 } ?: plan.durationMs, false, if (playing) "play" else "pause")
            last = position
            model.browse.playbackEvent("is_playing", playing.toString())
        }
        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_BUFFERING) note("Buffering")
            else if (state == Player.STATE_READY) note("")
            if (state == Player.STATE_ENDED) {
                model.browse.checkpoint(plan, player.currentPosition, player.duration.takeIf { it > 0 } ?: plan.durationMs, true, "completion")
                note("Playback finished")
            }
        }
        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            if (frame && reason == Player.DISCONTINUITY_REASON_SEEK) model.browse.checkpoint(plan, newPosition.positionMs, player.duration.takeIf { it > 0 } ?: plan.durationMs, false, "seek")
        }
    })
    player.addAnalyticsListener(object : AnalyticsListener {
        override fun onDrmKeysLoaded(eventTime: AnalyticsListener.EventTime) { model.browse.playbackEvent("drm_keys", "loaded") }
    })
    val item = MediaItem.Builder()
        .setUri(plan.manifest)
        .setMimeType(if (plan.manifest.lowercase().contains(".mpd")) MimeTypes.APPLICATION_MPD else if (android.net.Uri.parse(plan.manifest).path.orEmpty().endsWith(".mp4")) MimeTypes.VIDEO_MP4 else MimeTypes.APPLICATION_M3U8)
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
    out.add(TrackChoice("Subtitles off", null, 0))
    for (group in tracks.groups) {
        if (group.type != C.TRACK_TYPE_AUDIO && group.type != C.TRACK_TYPE_TEXT) continue
        for (index in 0 until group.length) {
            if (!group.isTrackSupported(index)) continue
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
    if (choice.group == null) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        return
    }
    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
        .setTrackTypeDisabled(choice.group.type, false)
        .setOverrideForType(TrackSelectionOverride(choice.group.mediaTrackGroup, choice.index))
        .build()
}

private fun toggle(player: ExoPlayer?, paused: (Boolean) -> Unit) {
    if (player == null) { paused(true); return }
    if (player.playbackState == Player.STATE_ENDED) { player.seekTo(0); player.play() }
    else if (player.playWhenReady) player.pause() else player.play()
    paused(!player.playWhenReady)
}

private fun seek(player: ExoPlayer?, plan: Plan, delta: Long) {
    if (player == null || plan.live) return
    val end = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
    player.seekTo((player.currentPosition + delta).coerceIn(0, end))
}

private fun timeLabel(ms: Long): String {
    val seconds = ms.coerceAtLeast(0) / 1000
    return if (seconds >= 3600) "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60) else "%d:%02d".format(seconds / 60, seconds % 60)
}
