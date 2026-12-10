package com.scotty.paramounttv

import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Rule
import org.junit.Test

class LongPressNavigationTest {
    init { MainActivity.sourceOverride = FakeBrowse() }
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    @After fun clear() { MainActivity.sourceOverride = null }
    private fun key(key: Key) { rule.onRoot().performKeyInput { pressKey(key) }; rule.waitForIdle() }
    @Test fun nativeHeldOkOpensActionsAndKeepsTheParentSelection() {
        key(Key.DirectionDown); key(Key.DirectionDown); key(Key.DirectionCenter)
        key(Key.DirectionRight); key(Key.DirectionDown); key(Key.DirectionCenter)
        rule.onNodeWithTag("selected-row").assertTextContains("Yellowjackets")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val began = SystemClock.uptimeMillis()
        instrumentation.sendKeySync(KeyEvent(began, began, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 0))
        Thread.sleep(700)
        instrumentation.sendKeySync(KeyEvent(began, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER, 0))
        rule.waitForIdle()
        rule.onNodeWithTag("screen-details").assertIsDisplayed()
        rule.onNodeWithTag("selected-row").assertTextContains("Open")
        key(Key.DirectionDown)
        rule.onNodeWithTag("selected-row").assertTextContains("Save on this TV").assertIsDisplayed()
        rule.activity.onBackPressedDispatcher.onBackPressed()
        rule.waitForIdle()
        rule.onNodeWithTag("selected-row").assertTextContains("Yellowjackets")
    }
}
