package com.scotty.paramounttv

import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        val browse = sourceOverride ?: AndroidBrowse(this)
        val openHistory = intent.action == "com.agreewithscotty.smoothparamount.VIEW_HISTORY"
        setContent { TvApp(browse, openHistory) }
    }

    companion object {
        /** Instrumented tests install a fake catalog here. Production leaves it null. */
        var sourceOverride: Browse? = null
    }
}
