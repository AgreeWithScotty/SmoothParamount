package com.scotty.paramounttv

import androidx.compose.ui.input.key.Key
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.scotty.paramounttv.catalog.Entry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ActivationCompletionTest {
    @Test fun activationCanSuspendWhileLoadingProfiles() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main + kotlinx.coroutines.SupervisorJob())
        lateinit var model: AppModel
        try {
            instrumentation.runOnMainSync {
                model = AppModel(FakeBrowse().apply { completeActivation = true }, scope)
                model.onKey(Key.DirectionCenter, 0)
            }
            val deadline = android.os.SystemClock.elapsedRealtime() + 5000
            var ready = false
            while (!ready && android.os.SystemClock.elapsedRealtime() < deadline) {
                instrumentation.runOnMainSync { ready = model.gate == Gate.Profiles }
                Thread.sleep(20)
            }
            assertTrue("Activation must finish the suspended profile request", ready)
            instrumentation.runOnMainSync { assertEquals("Alex", model.selected()?.title) }
        } finally {
            scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        }
    }
}

@RunWith(AndroidJUnit4::class)
class ShelfRegressionTest {
    @Test fun aSavedSeriesStillOpensTheSeriesAfterRestore() {
        val shelf = Shelf()
        shelf.profile("test")
        shelf.toggle(Entry("Series", action = "show", ref = "show-id"))
        val restored = Shelf().apply { load(shelf.toJson()); profile("test") }
        assertEquals("show", restored.mine().single().action)
        assertEquals("show-id", restored.mine().single().ref)
    }
}

/** Real CDM provisioning, without an account, media token or security-level changes. */
@androidx.media3.common.util.UnstableApi
@RunWith(AndroidJUnit4::class)
class DeviceProvisioningTest {
    @Test fun deviceCanProvisionAndOpenANativeWidevineSession() {
        val drm = androidx.media3.exoplayer.drm.FrameworkMediaDrm.newInstance(androidx.media3.common.C.WIDEVINE_UUID)
        try {
            val session = try {
                drm.openSession()
            } catch (_: android.media.NotProvisionedException) {
                val request = drm.provisionRequest
                val plan = com.scotty.paramounttv.catalog.Plan("", "https://example.invalid/widevine", "", "", "", 0, false, true)
                val response = ServiceDrmCallback(plan).executeProvisionRequest(androidx.media3.common.C.WIDEVINE_UUID, request)
                drm.provideProvisionResponse(response.data)
                drm.openSession()
            }
            assertTrue(session.isNotEmpty())
            drm.closeSession(session)
        } finally { drm.release() }
    }
}
