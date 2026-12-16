package com.scotty.paramounttv

import androidx.annotation.OptIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.*
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.drm.*
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.scotty.paramounttv.catalog.Entry
import com.scotty.paramounttv.catalog.Plan
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
internal fun PreviewPanel(model: AppModel, entry: Entry, modifier: Modifier, artwork: @Composable () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var plan by remember(entry.ref) { mutableStateOf<Plan?>(null) }
    var frame by remember(entry.ref) { mutableStateOf(false) }
    var foreground by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) foreground = true
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) foreground = false
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val enabled = foreground && model.browse.previewsEnabled && model.pane == Pane.List && model.player == null && (entry.previewUrl.isNotBlank() || model.browse.signedIn)
    LaunchedEffect(entry.ref, entry.previewRef, entry.previewUrl, enabled) {
        plan = null; frame = false
        if (enabled && (entry.previewUrl.isNotBlank() || entry.previewRef.isNotBlank())) {
            delay(1800)
            try { plan = model.browse.preview(entry) }
            catch (error: kotlinx.coroutines.CancellationException) { throw error }
            catch (error: Exception) { model.browse.playbackEvent("preview", error.javaClass.simpleName) }
        }
    }
    val player = remember(plan) {
        plan?.let { preview ->
            val streams = DataSource.Factory { SecureMediaDataSource(preview.manifest, preview.token, false) }
            val manager = if (preview.widevine) DefaultDrmSessionManager.Builder().setUuidAndExoMediaDrmProvider(C.WIDEVINE_UUID, FrameworkMediaDrm.DEFAULT_PROVIDER).build(ServiceDrmCallback(preview)) else DrmSessionManager.DRM_UNSUPPORTED
            ExoPlayer.Builder(context).setMediaSourceFactory(DefaultMediaSourceFactory(context).setDataSourceFactory(streams).setDrmSessionManagerProvider { manager }).build().apply {
                setAudioAttributes(AudioAttributes.DEFAULT, true)
                volume = 1f
                addListener(object : Player.Listener {
                    override fun onRenderedFirstFrame() { frame = true; model.browse.playbackEvent("preview_first_frame", "rendered") }
                    override fun onPlayerError(error: PlaybackException) { frame = false; stop(); model.browse.playbackEvent("preview_error", error.errorCodeName) }
                })
                val item = MediaItem.Builder().setUri(preview.manifest)
                if (preview.widevine) item.setDrmConfiguration(MediaItem.DrmConfiguration.Builder(C.WIDEVINE_UUID).setLicenseUri(preview.license).setForceDefaultLicenseUri(true).build())
                setMediaItem(item.build()); playWhenReady = true
            }
        }
    }
    val securePreview = plan?.widevine == true
    DisposableEffect(player, lifecycle, securePreview) {
        val window = (context as? android.app.Activity)?.window
        if (securePreview) window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) { player?.stop(); frame = false } }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); player?.release(); if (securePreview) window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) }
    }
    Box(modifier) {
        artwork()
        if (player != null && enabled) key(player) { AndroidView(factory = { nativeVideoView(it, player, securePreview).apply { resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT } }, modifier = Modifier.fillMaxSize().graphicsLayer { alpha = if (frame) 1f else 0f }, onRelease = { it.player = null }) }
        Box(Modifier.align(Alignment.CenterStart).width(18.dp).fillMaxHeight().background(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent))))
    }
}
