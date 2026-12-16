package com.scotty.paramounttv

import android.content.Context
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

/** Attach the secure surface before starting decoder/DRM preparation. */
@androidx.annotation.OptIn(UnstableApi::class)
internal fun nativeVideoView(context: Context, player: ExoPlayer, secure: Boolean): PlayerView {
    val view = PlayerView(context)
    val surface = view.videoSurfaceView as? SurfaceView
    surface?.setSecure(secure)
    view.player = player
    view.useController = false
    view.isFocusable = false
    fun start() {
        if (view.player === player && view.isAttachedToWindow && (surface == null || surface.holder.surface.isValid) && player.playbackState == Player.STATE_IDLE && player.playerError == null) player.prepare()
    }
    surface?.holder?.addCallback(object : SurfaceHolder.Callback {
        override fun surfaceCreated(holder: SurfaceHolder) = start()
        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}
        override fun surfaceDestroyed(holder: SurfaceHolder) {}
    })
    view.post { start() }
    return view
}
