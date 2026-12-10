package com.scotty.paramounttv

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.scotty.paramounttv.catalog.Load
import com.scotty.paramounttv.catalog.ParamountClient
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.async
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Explicit opt-in signed-app tests. Account/session values never leave the app. */
@RunWith(AndroidJUnit4::class)
class ProviderFeatureTest {
    private suspend fun restored(): Pair<AndroidBrowse, ParamountClient> {
        assumeTrue(InstrumentationRegistry.getArguments().getString("liveProvider") == "true")
        val browse = AndroidBrowse(InstrumentationRegistry.getInstrumentation().targetContext)
        val restored = kotlinx.coroutines.coroutineScope {
            val request = async(kotlinx.coroutines.Dispatchers.IO) { browse.restore() }
            repeat(5) { kotlinx.coroutines.delay(20); browse.cancel() }
            request.await()
        }
        assertTrue("Catalog cancellation must not interrupt real account restoration", restored && browse.signedIn)
        val field = AndroidBrowse::class.java.getDeclaredField("client").apply { isAccessible = true }
        return browse to (field.get(browse) as ParamountClient)
    }

    @Test fun nativeMetadataAndPreview() = runBlocking {
        val (browse, client) = restored()
        if (android.os.Build.VERSION.SDK_INT >= 28) android.media.MediaDrm(androidx.media3.common.C.WIDEVINE_UUID).use { drm -> println("PROVIDER_OUTPUT connected_hdcp=${drm.connectedHdcpLevel} max_hdcp=${drm.maxHdcpLevel}") }
        val page = client.firstSlice(Load("movies"))
        assertTrue(page.items.isNotEmpty())
        assertTrue(page.items.any { it.durationMs > 0 })
        println("PROVIDER_METADATA rows=${page.items.size} duration=${page.items.count { it.durationMs > 0 }} trailer=${page.items.count { it.previewRef.isNotBlank() }}")
        val entry = page.items.first { it.previewRef.isNotBlank() && it.previewRef != it.ref }
        println("PROVIDER_PREVIEW_SELECTION index=${page.items.indexOf(entry)} title=${entry.title}")
        val before = browse.progressOf(entry.ref)
        val previewsWereEnabled = browse.previewsEnabled
        if (!previewsWereEnabled) browse.togglePreviews()
        try {
            val preview = browse.preview(entry) ?: error("Returned trailer must produce a plan")
            assertTrue(preview.preview)
            assertEquals(entry.previewRef, preview.contentId)
            assertEquals(before, browse.progressOf(entry.ref))
        } finally { if (!previewsWereEnabled) browse.togglePreviews() }
        println("PROVIDER_PREVIEW native_plan=true progress_unchanged=true")
    }

    @Test fun cloudMyListWriteAndReadback() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("cloudWrites") == "true")
        val (_, client) = restored()
        val before = client.myList()
        val entry = client.firstSlice(Load("movies")).items.first { item -> before.none { it.ref == item.ref } }
        try { assertTrue(client.saveMyList(entry, false)) }
        finally { if (client.myList().any { it.ref == entry.ref }) assertFalse(client.saveMyList(entry, true)) }
        println("PROVIDER_CLOUD_ADD_REMOVE verified=true")
    }
}
