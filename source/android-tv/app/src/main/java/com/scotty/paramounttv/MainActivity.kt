package com.scotty.paramounttv

import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        val browse = sourceOverride ?: AndroidBrowse(this)
        setContent { TvApp(browse) }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_DOWN) {
            onRemoteBack?.invoke()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    companion object {
        /** Instrumented tests install a fake catalog here. Production leaves it null. */
        var sourceOverride: Browse? = null
        var onRemoteBack: (() -> Unit)? = null
    }
}
