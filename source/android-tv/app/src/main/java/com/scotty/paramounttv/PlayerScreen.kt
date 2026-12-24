package com.scotty.paramounttv

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.unit.dp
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
import androidx.media3.session.MediaSession
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import com.scotty.paramounttv.catalog.ParamountClient
import com.scotty.paramounttv.catalog.Plan

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(model: AppModel) {
    val plan = model.player ?: return
    val context = LocalContext.current
    val playable = ParamountClient.https(plan.manifest)
    var paused by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf(if(playable) "" else "No playback session was returned.") }
    var tracks by remember { mutableStateOf<List<TrackChoice>>(emptyList()) }
    var picking by remember { mutableStateOf(false) }
    var trackIndex by remember { mutableIntStateOf(0) }
    var controls by remember { mutableStateOf(false) }
    var interaction by remember { mutableIntStateOf(0) }
    var position by remember { mutableLongStateOf(plan.positionMs) }
    var duration by remember { mutableLongStateOf(plan.durationMs) }
    var finished by remember { mutableStateOf(false) }
    var autoAdvance by remember { mutableStateOf(true) }
    var promptDismissed by remember { mutableStateOf(false) }
    var handedOffAtCredits by remember { mutableStateOf(false) }
    var zone by remember { mutableStateOf(PlayerFocus.Transport) }
    var index by remember { mutableIntStateOf(if(plan.live) 0 else 1) }
    var nextIndex by remember { mutableIntStateOf(0) }
    var lastSeek by remember { mutableLongStateOf(0) }
    val failed = !playable || note.startsWith("ERROR_")
    val earlyPrompt = !finished && !failed && !plan.live && !promptDismissed && model.nextEpisode != null &&
        plan.endCreditsMs > 0 && position >= plan.endCreditsMs && (duration <= 0 || plan.endCreditsMs < duration)
    val actions = buildList {
        if(!plan.live) add(TransportAction("rewind", "Rewind 10 seconds", "rewind"))
        add(TransportAction("toggle", if(paused) "Play" else "Pause", if(paused) "play" else "pause"))
        if(!plan.live) add(TransportAction("forward", "Forward 10 seconds", "forward"))
        if(!plan.live && model.nextEpisode != null) add(TransportAction("next", "Next episode", "next"))
        add(TransportAction("tracks", "Audio and subtitles", "captions"))
    }
    val endActions = buildList {
        if(model.nextEpisode != null) add("next") else if(model.nextEpisodeState == "failed") add("retry-next")
        add("replay"); add("return")
    }
    var previousActions by remember { mutableStateOf(actions.map { it.id }) }
    var previousEndActions by remember { mutableStateOf(endActions) }
    val playerFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { playerFocus.requestFocus(); model.browse.playbackEvent("player_chrome", "compact_transport_v1") }
    val player = remember(plan.manifest) {
        if(!playable) null else buildPlayer(context, plan, model, { note = it }, { tracks = it }, { finished = true; controls = false; zone = PlayerFocus.Next; nextIndex = 0 })
    }
    val mediaSession = remember(player) { player?.let { MediaSession.Builder(context, it).setId("smooth-${model.playbackRevision}").build() } }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(plan.widevine) {
        val window = (context as? android.app.Activity)?.window
        if(plan.widevine) window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if(plan.widevine) window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) }
    }
    LaunchedEffect(controls, interaction, picking, failed, finished) {
        if(controls && !picking && !failed && !finished) { delay(4000); controls = false }
    }
    LaunchedEffect(finished, autoAdvance, model.nextEpisode?.ref, model.browse.autoPlay) {
        if(finished && autoAdvance && model.nextEpisode != null && model.browse.autoPlay) model.playNextEpisode()
    }
    LaunchedEffect(actions.map { it.id }) {
        val old = previousActions.getOrNull(index)
        index = actions.indexOfFirst { it.id == old }.takeIf { it >= 0 } ?: actions.indexOfFirst { it.id == "toggle" }
        previousActions = actions.map { it.id }
    }
    LaunchedEffect(failed) {
        if(failed) { picking = false; controls = false; nextIndex = 0; zone = PlayerFocus.Next }
    }
    LaunchedEffect(finished, endActions) {
        if(finished) {
            val previous = previousEndActions.getOrNull(nextIndex)
            nextIndex = if(autoAdvance) 0 else endActions.indexOf(previous).takeIf { it >= 0 } ?: 0
        }
        previousEndActions = endActions
    }
    LaunchedEffect(earlyPrompt) {
        if(earlyPrompt) {
            nextIndex = 0
            model.browse.playbackEvent("player_credits_prompt", "shown_compact")
        }
    }
    LaunchedEffect(earlyPrompt, controls, picking, paused) {
        if(earlyPrompt && !controls && !picking && !paused) zone = PlayerFocus.Next
        else if(!earlyPrompt && !finished && zone == PlayerFocus.Next) zone = PlayerFocus.Transport
    }
    LaunchedEffect(tracks) { trackIndex = trackIndex.coerceIn(0, (tracks.size - 1).coerceAtLeast(0)) }
    LaunchedEffect(player) {
        var checkpointAt = android.os.SystemClock.elapsedRealtime()
        while(player != null) {
            delay(500)
            position = player.currentPosition.coerceAtLeast(0)
            duration = maxOf(duration, player.duration.takeIf { it > 0 } ?: plan.durationMs)
            paused = !player.playWhenReady
            if(player.isPlaying && position > 1000 && android.os.SystemClock.elapsedRealtime() - checkpointAt >= 15_000) {
                checkpointAt = android.os.SystemClock.elapsedRealtime()
                model.browse.checkpoint(plan, position, duration, false, "periodic")
                model.browse.playbackEvent("playing", "position_ms=${player.currentPosition}")
            }
        }
    }
    fun dismissPrompt() {
        promptDismissed = true; controls = false; zone = PlayerFocus.Transport
        model.browse.playbackEvent("player_credits_prompt", "dismissed")
    }
    fun perform(action: String) {
        interaction++
        when(action) {
            "toggle" -> { toggle(player) { paused = it }; controls = true }
            "rewind", "forward" -> { seek(player, plan, if(action == "forward") 10_000 else -10_000); controls = true }
            "tracks" -> { picking = true; trackIndex = tracks.indexOfFirst { it.label.startsWith("✓") }.coerceAtLeast(0) }
            "next" -> {
                if(earlyPrompt) {
                    handedOffAtCredits = true
                    model.browse.checkpoint(plan, position, duration, true, "next_episode_at_provider_credits")
                }
                model.playNextEpisode()
            }
            "credits" -> dismissPrompt()
            "retry-next" -> model.retryNextEpisode()
            "replay" -> model.replay()
            "retry" -> model.retryPlayback()
            "return" -> model.player = null
        }
    }
    BindPlayerBack(model) {
        when(playerBackDestination(picking, earlyPrompt, zone, controls, failed, finished)) {
            PlayerBackDestination.Tracks -> { picking = false; controls = true }
            PlayerBackDestination.Credits -> dismissPrompt()
            PlayerBackDestination.Transport -> { controls = false; zone = PlayerFocus.Transport }
            PlayerBackDestination.Caller -> model.player = null
        }
    }
    DisposableEffect(player, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if(event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                player?.let { model.browse.checkpoint(plan, it.currentPosition, maxOf(duration, it.duration.takeIf { d -> d > 0 } ?: plan.durationMs), finished || handedOffAtCredits || it.playbackState == Player.STATE_ENDED, "background"); it.pause() }
                model.player = null
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    DisposableEffect(player) {
        onDispose {
            if(player != null && (player.currentPosition > 1000 || finished)) model.browse.checkpoint(plan, player.currentPosition, maxOf(duration, player.duration.takeIf { it > 0 } ?: plan.durationMs), finished || handedOffAtCredits || player.playbackState == Player.STATE_ENDED, "stop")
            mediaSession?.release(); player?.release()
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black).testTag("screen-player").focusRequester(playerFocus).focusable().onPreviewKeyEvent { event ->
        if(event.key == Key.Back) return@onPreviewKeyEvent false
        if(event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent playerRemoteKey(event.key)
        val repeat = event.nativeKeyEvent.repeatCount
        val confirm = event.key in listOf(Key.DirectionCenter, Key.Enter, Key.NumPadEnter)
        if(confirm && repeat > 0) return@onPreviewKeyEvent true
        interaction++
        if(finished) autoAdvance = false
        when(event.key) {
            Key.MediaPlayPause -> { if(repeat == 0) { if(finished) perform(if(model.nextEpisode != null) "next" else "replay") else perform("toggle") }; return@onPreviewKeyEvent true }
            Key.MediaPlay -> { if(finished && repeat == 0) perform(if(model.nextEpisode != null) "next" else "replay") else { player?.play(); paused = false; controls = true }; return@onPreviewKeyEvent true }
            Key.MediaPause -> { player?.pause(); paused = true; controls = true; return@onPreviewKeyEvent true }
            Key.MediaStop -> { model.player = null; return@onPreviewKeyEvent true }
            Key.MediaNext -> { if(repeat == 0 && model.nextEpisode != null) perform("next"); return@onPreviewKeyEvent true }
            Key.MediaFastForward, Key.MediaRewind -> {
                if(plan.live) return@onPreviewKeyEvent true
                val now = android.os.SystemClock.elapsedRealtime()
                if(!finished && !failed && (repeat == 0 || now - lastSeek >= 180)) {
                    val step = if(repeat >= 12) 60_000L else if(repeat >= 4) 30_000L else 10_000L
                    seek(player, plan, if(event.key == Key.MediaFastForward) step else -step); lastSeek = now
                }
                controls = true; zone = PlayerFocus.Timeline; return@onPreviewKeyEvent true
            }
            else -> Unit
        }
        if(picking) return@onPreviewKeyEvent when(event.key) {
            Key.DirectionLeft, Key.DirectionRight -> true
            Key.DirectionDown -> { trackIndex = (trackIndex + 1).coerceAtMost((tracks.size - 1).coerceAtLeast(0)); true }
            Key.DirectionUp -> { trackIndex = (trackIndex - 1).coerceAtLeast(0); true }
            Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { tracks.getOrNull(trackIndex)?.let { chooseTrack(player, it) }; picking = false; controls = true; true }
            else -> false
        }
        if(failed || finished) return@onPreviewKeyEvent when(event.key) {
            Key.DirectionLeft -> { nextIndex = (nextIndex - 1).coerceAtLeast(0); true }
            Key.DirectionRight -> { nextIndex = (nextIndex + 1).coerceAtMost(if(failed) 1 else endActions.lastIndex); true }
            Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { perform(if(failed) if(nextIndex == 0) "retry" else "return" else endActions.getOrElse(nextIndex) { "return" }); true }
            Key.DirectionUp, Key.DirectionDown -> true
            else -> false
        }
        if(earlyPrompt && zone == PlayerFocus.Next) return@onPreviewKeyEvent when(event.key) {
            Key.DirectionLeft -> { nextIndex = 0; true }
            Key.DirectionRight -> { nextIndex = 1; true }
            Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { perform(if(nextIndex == 0) "next" else "credits"); true }
            Key.DirectionUp, Key.DirectionDown -> { controls = true; zone = PlayerFocus.Timeline; true }
            else -> false
        }
        if(!controls) {
            when(event.key) {
                Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { zone = PlayerFocus.Transport; index = actions.indexOfFirst { it.id == "toggle" }; perform("toggle"); return@onPreviewKeyEvent true }
                Key.DirectionUp, Key.DirectionDown -> { controls = true; zone = PlayerFocus.Transport; index = actions.indexOfFirst { it.id == "toggle" }; return@onPreviewKeyEvent true }
                Key.DirectionLeft, Key.DirectionRight -> { controls = true; zone = if(plan.live) PlayerFocus.Transport else PlayerFocus.Timeline }
                else -> return@onPreviewKeyEvent false
            }
        }
        when(event.key) {
            Key.DirectionLeft, Key.DirectionRight -> {
                if(zone == PlayerFocus.Timeline) {
                    val now = android.os.SystemClock.elapsedRealtime()
                    if(repeat == 0 || now - lastSeek >= 180) {
                        val step = if(repeat >= 12) 60_000L else if(repeat >= 4) 30_000L else 10_000L
                        seek(player, plan, if(event.key == Key.DirectionRight) step else -step); lastSeek = now
                    }
                } else index = (index + if(event.key == Key.DirectionRight) 1 else -1).coerceIn(0, actions.lastIndex)
                true
            }
            Key.DirectionUp -> { zone = if(zone == PlayerFocus.Transport && !plan.live) PlayerFocus.Timeline else if(earlyPrompt) PlayerFocus.Next else zone; if(zone == PlayerFocus.Next) controls = false; true }
            Key.DirectionDown -> { zone = if(zone == PlayerFocus.Timeline) PlayerFocus.Transport else if(earlyPrompt) PlayerFocus.Next else zone; if(zone == PlayerFocus.Next) controls = false; true }
            Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { perform(if(zone == PlayerFocus.Timeline) "toggle" else actions.getOrNull(index)?.id ?: "toggle"); true }
            else -> false
        }
    }) {
        if(player != null) AndroidView(factory = { viewContext -> nativeVideoView(viewContext, player, plan.widevine).apply { layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT) } }, modifier = Modifier.fillMaxSize(), onRelease = { it.player = null })
        if(note == "Buffering" && !failed) PlayerBuffering()
        if(controls && !failed && !finished && !picking) PlayerTransport(plan, position, duration, actions, index, zone, { at -> index = at; zone = PlayerFocus.Transport; perform(actions[at].id) }, { zone = PlayerFocus.Timeline })
        if(earlyPrompt && !picking && !controls) PlayerNextCard(model.nextEpisode, false, nextIndex, zone == PlayerFocus.Next, model.nextEpisodeState, { at -> nextIndex = at; zone = PlayerFocus.Next; perform(if(at == 0) "next" else "credits") }, Modifier.align(Alignment.BottomEnd).padding(end = 28.dp, bottom = 28.dp))
        if(finished && !failed) PlayerEndCard(model.nextEpisode, model.nextEpisodeState, endActions, nextIndex, { at -> nextIndex = at; perform(endActions[at]) }, Modifier.align(Alignment.BottomEnd).padding(28.dp))
        if(failed) PlayerFailure(note, nextIndex, { at -> nextIndex = at; perform(if(at == 0) "retry" else "return") }, Modifier.align(Alignment.Center))
        if(picking) PlayerTracks(tracks.map { it.label }, trackIndex, { at -> trackIndex = at; tracks.getOrNull(at)?.let { chooseTrack(player, it) }; picking = false; controls = true }, Modifier.align(Alignment.CenterEnd).padding(28.dp))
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
    onEnded: () -> Unit,
): ExoPlayer {
    val streams = DataSource.Factory { SecureMediaDataSource(plan.manifest, plan.token, false) }
    val manager = if (plan.widevine) DefaultDrmSessionManager.Builder()
        .setUuidAndExoMediaDrmProvider(C.WIDEVINE_UUID, FrameworkMediaDrm.DEFAULT_PROVIDER)
        .setMultiSession(true)
        .build(ServiceDrmCallback(plan)) else DrmSessionManager.DRM_UNSUPPORTED
    val protection = DrmSessionManagerProvider { manager }
    val player = ExoPlayer.Builder(context)
        .setSeekBackIncrementMs(10_000).setSeekForwardIncrementMs(10_000)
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
