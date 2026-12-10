package com.scotty.paramounttv

import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackExitTest {
    @After fun clear() { MainActivity.sourceOverride = null }

    @Test fun physicalBackLeavesWelcome() {
        MainActivity.sourceOverride = FakeBrowse()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
            assertTrue(device.wait(Until.hasObject(By.text("Browse the catalog")), 5000))
            device.pressBack()
            assertTrue(device.wait(Until.hasObject(By.text("push back again to exit.")), 5000))
            device.pressBack()
            device.waitForIdle()
            assertEquals(Lifecycle.State.DESTROYED, scenario.state)
        }
    }

    @Test fun physicalBackCancelsActivationThenLeavesTheApp() {
        MainActivity.sourceOverride = FakeBrowse()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
            assertTrue(device.wait(Until.hasObject(By.text("Browse the catalog")), 5000))
            device.pressDPadCenter()
            assertTrue(device.wait(Until.hasObject(By.text("TESTCODE")), 5000))
            device.pressBack()
            assertTrue(device.wait(Until.hasObject(By.text("Browse the catalog")), 5000))
            device.pressBack()
            device.waitForIdle()
            assertEquals(Lifecycle.State.RESUMED, scenario.state)
            device.pressBack()
            device.waitForIdle()
            assertEquals(Lifecycle.State.DESTROYED, scenario.state)
        }
    }
}
