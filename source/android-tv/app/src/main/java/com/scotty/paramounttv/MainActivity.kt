package com.scotty.paramounttv

import android.os.Bundle
import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureTvWindow()
        val browse = sourceOverride ?: AndroidBrowse(this)
        val openHistory = intent.action == "com.agreewithscotty.smoothparamount.VIEW_HISTORY"
        setContent { TvApp(browse, openHistory) }
    }

    companion object {
        /** Instrumented tests install a fake catalog here. Production leaves it null. */
        var sourceOverride: Browse? = null
    }
}

/** Immersive TV chrome while retaining IME inset/dismissal delivery. */
internal fun ComponentActivity.configureTvWindow() {
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
    window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    WindowCompat.setDecorFitsSystemWindows(window, false)
    WindowCompat.getInsetsController(window, window.decorView).apply {
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        hide(WindowInsetsCompat.Type.systemBars())
    }
}
