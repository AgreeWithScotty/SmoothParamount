package com.scotty.paramounttv

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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

private val paper = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 20.sp, color = TvPalette.White)
private val amber = TvPalette.Blue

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
    var finished by remember { mutableStateOf(false) }
    var autoAdvance by remember { mutableStateOf(true) }
    var promptDismissed by remember { mutableStateOf(false) }
    var lastSeek by remember { mutableLongStateOf(0) }
    val failed = !playable || note.startsWith("ERROR_")
    val earlyPrompt = !finished && !failed && !plan.live && !promptDismissed && model.nextEpisode != null &&
        plan.endCreditsMs > 0 && position >= plan.endCreditsMs && (duration <= 0 || plan.endCreditsMs < duration)
    val buttons = if (finished) (if (model.nextEpisode != null) listOf("Play next episode") else if (model.nextEpisodeState == "failed") listOf("Retry next episode") else emptyList()) + listOf("Play again", "Return to browsing")
        else if (failed) listOf("Try again", "Close")
        else (if (earlyPrompt) listOf("Next episode", "Watch credits") else emptyList()) + listOf("Play or pause", "Subtitles and audio", "Close")
    var previousButtons by remember { mutableStateOf(buttons) }
    val playerFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(Unit) { playerFocus.requestFocus() }
    val player = remember(plan.manifest) {
        if (!playable) null else buildPlayer(context, plan, model, { note = it }, { tracks = it }, { finished = true; controls = true; index = 0 })
    }
    val mediaSession = remember(player) { player?.let { MediaSession.Builder(context, it).setId("smooth-${model.playbackRevision}").build() } }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(plan.widevine) {
        val window = (context as? android.app.Activity)?.window
        if (plan.widevine) window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (plan.widevine) window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) }
    }
    LaunchedEffect(player, controls, interaction, picking, paused, failed, finished, earlyPrompt) {
        if (controls && !picking && !paused && !failed && !finished && !earlyPrompt && player != null) {
            delay(5000)
            controls = false
        }
    }
    LaunchedEffect(finished, autoAdvance, model.nextEpisode?.ref, model.browse.autoPlay) {
        if (finished && autoAdvance && model.nextEpisode != null && model.browse.autoPlay) {
            model.playNextEpisode()
        }
    }
    LaunchedEffect(buttons) {
        val label = previousButtons.getOrNull(index)
        val takePromptFocus = earlyPrompt && !previousButtons.contains("Next episode") && !controls && !paused && !picking
        index = if (finished && autoAdvance || takePromptFocus) 0 else buttons.indexOf(label).takeIf { it >= 0 } ?: 0
        if (earlyPrompt) controls = true
        previousButtons = buttons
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
    DisposableEffect(player, lifecycle, earlyPrompt) {
        model.playerBack = {
            if (picking) picking = false
            else if (earlyPrompt) { promptDismissed = true; controls = false }
            else model.player = null
        }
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
            if (finished) autoAdvance = false
            interaction += 1
            val confirm = event.key in listOf(Key.DirectionCenter, Key.Enter, Key.NumPadEnter)
            if (confirm && repeat > 0) return@onPreviewKeyEvent true
            when (event.key) {
                Key.MediaPlayPause -> { if (repeat == 0) { if (finished) { if (model.nextEpisode != null) model.playNextEpisode() else model.replay() } else toggle(player) { paused = it } }; controls = true; return@onPreviewKeyEvent true }
                Key.MediaPlay -> { if (finished && repeat == 0) { if (model.nextEpisode != null) model.playNextEpisode() else model.replay() } else player?.play(); paused = false; return@onPreviewKeyEvent true }
                Key.MediaPause -> { player?.pause(); paused = true; controls = true; return@onPreviewKeyEvent true }
                Key.MediaStop -> { model.player = null; return@onPreviewKeyEvent true }
                Key.MediaNext -> { if (repeat == 0 && model.nextEpisode != null) model.playNextEpisode(); return@onPreviewKeyEvent true }
                Key.MediaFastForward, Key.MediaRewind -> {
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (!finished && !failed && (repeat == 0 || now - lastSeek >= 180)) {
                        val step = if (repeat >= 12) 60_000L else if (repeat >= 4) 30_000L else 15_000L
                        seek(player, plan, if (event.key == Key.MediaFastForward) step else -step); lastSeek = now
                    }
                    controls = true; return@onPreviewKeyEvent true
                }
                else -> Unit
            }
            if (!controls && !picking && confirm && !finished && !failed) {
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
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { tracks.getOrNull(trackIndex)?.let { chooseTrack(player, it) }; true }
                    Key.Back -> false
                    else -> false
                }
            } else when (event.key) {
                Key.DirectionDown -> { index = (index + 1).coerceAtMost(buttons.lastIndex); true }
                Key.DirectionUp -> { index = (index - 1).coerceAtLeast(0); true }
                Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                    when (buttons.getOrNull(index)) {
                        "Play or pause" -> toggle(player) { paused = it }
                        "Subtitles and audio" -> { picking = true; trackIndex = tracks.indexOfFirst { it.label.startsWith("✓") }.coerceAtLeast(0) }
                        "Try again" -> model.retryPlayback()
                        "Close" -> model.back()
                        "Play next episode" -> model.playNextEpisode()
                        "Next episode" -> {
                            model.browse.checkpoint(plan, position, duration, true, "next_episode_at_provider_credits")
                            model.playNextEpisode()
                        }
                        "Watch credits" -> { promptDismissed = true; controls = false }
                        "Retry next episode" -> model.retryNextEpisode()
                        "Play again" -> model.replay()
                        "Return to browsing" -> model.back()
                    }
                    true
                }
                Key.DirectionRight, Key.DirectionLeft -> {
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (!finished && !failed && (repeat == 0 || now - lastSeek >= 180)) {
                        val step = if (repeat >= 12) 60_000L else if (repeat >= 4) 30_000L else 15_000L
                        val forward = event.key == Key.DirectionRight || event.key == Key.MediaFastForward
                        seek(player, plan, if (forward) step else -step); lastSeek = now
                    }
                    controls = true; true
                }
                Key.Back -> false
                else -> false
            }
        },
    ) {
        if (player != null) {
            AndroidView(
                factory = { viewContext ->
                    nativeVideoView(viewContext, player, plan.widevine).apply {
                        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    }
                },
                modifier = Modifier.fillMaxSize(),
                onRelease = { view -> view.player = null },
            )
        }
        if (controls || note.isNotEmpty() || paused || model.browse.progressNotice.isNotEmpty()) Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(32.dp).heightIn(max = 440.dp).background(Brush.verticalGradient(listOf(Color(0xC20A1525), Color(0xF2050912))), RoundedCornerShape(16.dp)).border(1.dp, Color(0xFF2A3B54), RoundedCornerShape(16.dp)).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Type(if (plan.episodeNumber > 0) "S${plan.seasonNumber} E${plan.episodeNumber} · ${plan.title}" else plan.title, paper.copy(fontWeight = FontWeight.Bold, fontSize = 26.sp), maxLines = 2)
            if (note.isNotEmpty()) Type(note, paper, Modifier.padding(top = 8.dp).testTag("player-note"))
            if (paused) Type("Paused", paper.copy(color = amber), Modifier.padding(top = 8.dp).testTag("player-paused"))
            if ((finished || earlyPrompt) && model.nextEpisode != null) Type("Up next: ${model.nextEpisode!!.title}", paper.copy(fontSize = 20.sp), Modifier.padding(top = 8.dp))
            if (finished && model.nextEpisodeState == "loading") Type("Finding the next available episode…", paper.copy(fontSize = 17.sp))
            if (finished && model.nextEpisodeState == "failed") Type("The next episode could not be loaded. Choose Retry next episode.", paper.copy(fontSize = 17.sp))
            if (finished && model.nextEpisodeState == "end") Type("End of available episodes", paper.copy(fontSize = 17.sp))
            if (controls && !plan.live) {
                Type("${timeLabel(position)} / ${if (duration > 0) timeLabel(duration) else "--:--"}${if (duration > 0) " · ${timeLabel((duration - position).coerceAtLeast(0))} left" else ""}", paper, Modifier.testTag("player-time"))
                Box(Modifier.fillMaxWidth().height(5.dp).background(Color.DarkGray)) {
                    if (duration > 0) Box(Modifier.fillMaxWidth((position.toFloat() / duration).coerceIn(0f, 1f)).height(5.dp).background(amber))
                }
            }
            if (model.browse.progressNotice.isNotEmpty()) Type(model.browse.progressNotice, paper.copy(fontSize = 16.sp))
            if (controls && !picking) buttons.forEachIndexed { at, label ->
                PlayerChoice(label, at == index, if (at == index) "selected-row" else "player-$at")
            }
            if (picking) {
                if (tracks.isEmpty()) Type("No extra audio or subtitle tracks yet.", paper, Modifier.padding(top = 12.dp).testTag("selected-row"))
                tracks.forEachIndexed { at, choice ->
                    PlayerChoice(choice.label, at == trackIndex, if (at == trackIndex) "selected-row" else "track-$at")
                }
            }
        }
    }
}

@Composable
private fun PlayerChoice(label: String, selected: Boolean, tag: String) {
    val reveal = remember { BringIntoViewRequester() }
    LaunchedEffect(selected) { if (selected) reveal.bringIntoView() }
    Type(label, paper.copy(color = if (selected) TvPalette.Ink else TvPalette.White, fontSize = 18.sp, fontWeight = if(selected) FontWeight.Bold else FontWeight.Medium),
        Modifier.bringIntoViewRequester(reveal).fillMaxWidth().padding(top = 5.dp)
            .background(if(selected) TvPalette.White else Color(0x991C2D45), RoundedCornerShape(8.dp))
            .border(if(selected) 1.5.dp else 1.dp, if(selected) amber else Color(0xFF2A3B54), RoundedCornerShape(8.dp)).padding(horizontal = 14.dp, vertical = 10.dp).testTag(tag))
}

private data class TrackChoice(val label: String, val group: Tracks.Group?, val index: Int)

@OptIn(UnstableApi::class)
private fun buildPlayer(
    context: android.content.Context,
    plan: Plan,
    model: AppModel,
    note: (String) -> Unit,
    onTracks: (List<TrackChoice>) -> Unit,
    onEnded: () -> Unit,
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
    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !model.browse.subtitlesEnabled)
        .setPreferredTextLanguage(java.util.Locale.getDefault().language)
        .build()
    var frame = false
    var observedDuration = plan.durationMs
    fun durationNow(): Long {
        if(player.duration > 0) observedDuration = maxOf(observedDuration, player.duration)
        return observedDuration
    }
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
            if (frame && position > 1000) model.browse.checkpoint(plan, position, player.duration.takeIf { it > 0 } ?: plan.durationMs, player.playbackState == Player.STATE_ENDED, if (playing) "play" else "pause")
            model.browse.playbackEvent("is_playing", playing.toString())
        }
        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) { durationNow() }
        override fun onPlaybackStateChanged(state: Int) {
            val duration = durationNow()
            if (state == Player.STATE_BUFFERING) note("Buffering")
            else if (state == Player.STATE_READY) note("")
            if (state == Player.STATE_ENDED) {
                model.browse.checkpoint(plan, if(duration > 0) duration else player.currentPosition, duration, true, "completion")
                note("Playback finished")
                onEnded()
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
    // Secure SurfaceView creation precedes DRM preparation. This also avoids acquiring a
    // decoder for a view that was removed while a playback request was completing.
    player.playWhenReady = true
    return player
}

private fun readTracks(tracks: Tracks): List<TrackChoice> {
    val out = ArrayList<TrackChoice>()
    val subtitlesOn = tracks.groups.any { it.type == C.TRACK_TYPE_TEXT && it.isSelected }
    out.add(TrackChoice(if (subtitlesOn) "Subtitles off" else "✓ Subtitles off", null, 0))
    for (group in tracks.groups) {
        if (group.type != C.TRACK_TYPE_AUDIO && group.type != C.TRACK_TYPE_TEXT) continue
        for (index in 0 until group.length) {
            if (!group.isTrackSupported(index)) continue
            val format = group.getTrackFormat(index)
            val kind = if (group.type == C.TRACK_TYPE_TEXT) "Subtitles" else "Audio"
            out.add(TrackChoice("${if (group.isTrackSelected(index)) "✓ " else ""}$kind · ${format.label ?: format.language ?: kind}", group, index))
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
