package com.scotty.paramounttv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CoroutineScope

/** Single native composition for silent remote/IME instrumentation. Debug only. */
class RemoteHarnessActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureTvWindow()
        setContent {
            val scope = rememberCoroutineScope()
            val model = remember { requireNotNull(factory)(scope) }
            TvNavigationHost(model)
        }
    }

    companion object {
        var factory: ((CoroutineScope) -> AppModel)? = null
    }
}
