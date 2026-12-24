package com.scotty.paramounttv

import androidx.compose.runtime.*
import androidx.compose.ui.input.key.Key

internal enum class PlayerBackDestination { Tracks, Credits, Transport, Caller }

internal fun playerBackDestination(picking: Boolean, credits: Boolean, focus: PlayerFocus, controls: Boolean, failed: Boolean, finished: Boolean): PlayerBackDestination = when {
    picking -> PlayerBackDestination.Tracks
    credits && focus == PlayerFocus.Next -> PlayerBackDestination.Credits
    controls && !failed && !finished -> PlayerBackDestination.Transport
    credits -> PlayerBackDestination.Credits
    else -> PlayerBackDestination.Caller
}

/** The callback must read current overlay state after every recomposition. */
@Composable
internal fun BindPlayerBack(model: AppModel, onBack: () -> Unit) {
    val latest by rememberUpdatedState(onBack)
    DisposableEffect(model) {
        val handler: () -> Unit = { latest() }
        model.playerBack = handler
        onDispose { if(model.playerBack === handler) model.playerBack = null }
    }
}

internal fun playerRemoteKey(key: Key): Boolean = key in setOf(
    Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.DirectionLeft, Key.DirectionRight,
    Key.DirectionUp, Key.DirectionDown, Key.MediaPlayPause, Key.MediaPlay, Key.MediaPause,
    Key.MediaStop, Key.MediaNext, Key.MediaFastForward, Key.MediaRewind,
)
