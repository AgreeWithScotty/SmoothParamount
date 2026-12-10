package com.scotty.paramounttv

import android.content.ContextWrapper
import android.os.SystemClock
import android.view.KeyEvent
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.scotty.paramounttv.catalog.Entry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class FeatureBehaviorTest {
    @Test fun completedHistoryAndProfilesStaySeparate() {
        val shelf = Shelf()
        val entry = Entry("Program", action = "play", ref = "id", durationMs = 600000)
        shelf.profile("one"); shelf.note(entry, 600000, true)
        assertTrue(shelf.viewing("id").completed)
        assertTrue(shelf.watching().isEmpty())
        shelf.profile("two"); assertFalse(shelf.viewing("id").known)
        shelf.note(entry, 120000, false)
        assertEquals(120000, shelf.position("id"))
        shelf.profile("one"); assertTrue(shelf.viewing("id").completed)
    }

    @Test fun diagnosticHistorySurvivesNewInstancesAndRedactsSensitiveValues() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = File(context.cacheDir, "report-test").apply { mkdirs() }
        val wrapped = object : ContextWrapper(context) { override fun getFilesDir() = dir }
        val report = DiagnosticReport(wrapped)
        report.append("test token=FAKE_SECRET https://example.invalid/path?q=FAKE_QUERY http=200")
        val saved = DiagnosticReport(wrapped).read()
        assertFalse(saved.contains("FAKE_SECRET")); assertFalse(saved.contains("FAKE_QUERY"))
        assertTrue(saved.contains("redacted"))
        assertEquals("diagnostic-report.jsonl", report.file.name)
    }

    @Test fun heldBackIsNotASecondExitPress() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        MainActivity.sourceOverride = FakeBrowse()
        try { ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val device = UiDevice.getInstance(instrumentation)
            assertTrue(device.wait(Until.hasObject(By.text("Browse the catalog")), 5000))
            val began = SystemClock.uptimeMillis()
            instrumentation.sendKeySync(KeyEvent(began, began, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK, 0))
            repeat(5) { index ->
                Thread.sleep(100)
                instrumentation.sendKeySync(KeyEvent(began, SystemClock.uptimeMillis(), KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK, index + 1))
            }
            instrumentation.sendKeySync(KeyEvent(began, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK, 0))
            assertEquals(Lifecycle.State.RESUMED, scenario.state)
            device.pressBack(); device.waitForIdle()
            assertEquals(Lifecycle.State.DESTROYED, scenario.state)
        } } finally { MainActivity.sourceOverride = null }
    }

}
