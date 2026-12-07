package com.scotty.paramounttv

import android.content.Context
import com.scotty.paramounttv.catalog.ApiException
import com.scotty.paramounttv.catalog.CodeStart
import com.scotty.paramounttv.catalog.Entry
import com.scotty.paramounttv.catalog.Load
import com.scotty.paramounttv.catalog.ParamountClient
import com.scotty.paramounttv.catalog.Plan
import com.scotty.paramounttv.catalog.Slice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

interface Browse {
    val signedIn: Boolean
    val profileName: String
    val versionName: String
    fun hasStoredSession(): Boolean
    suspend fun restore(): Boolean
    fun needsProfilePick(): Boolean
    fun cached(load: Load): List<Entry>
    fun save(load: Load, rows: List<Entry>)
    suspend fun first(load: Load): Slice
    suspend fun more(load: Load, cursor: Int): Slice
    suspend fun present(kind: String, rows: List<Entry>): List<Entry>
    suspend fun beginCode(): CodeStart
    suspend fun poll(): Boolean
    fun cancel()
    suspend fun password(email: String, password: String)
    suspend fun signOut()
    suspend fun switchProfile(id: String)
    suspend fun entries(load: Load): List<Entry>
    suspend fun plan(contentId: String, resume: Boolean, live: Boolean, title: String): Plan
    fun toggleSave(entry: Entry): Boolean
    fun isSaved(ref: String): Boolean
    fun progressOf(ref: String): Long
    fun diagnostics(): String
    fun playbackEvent(stage: String, outcome: String) {}
    fun noteProgress(contentId: String, title: String, image: String, positionMs: Long, finished: Boolean, live: Boolean)
}

class AndroidBrowse(context: Context) : Browse {
    private val client = ParamountClient("SmoothParamount/${BuildConfig.VERSION_NAME} (Android TV)", diagnosticSink = {
        android.util.Log.i("SmoothParamount", it)
    })
    private val store = SessionStore(context.applicationContext)
    private val shelf = Shelf()
    private val cache = CatalogCache(context.applicationContext.cacheDir)
    override val versionName: String = BuildConfig.VERSION_NAME
    override val signedIn: Boolean get() = client.signedIn
    override val profileName: String get() = client.profileName

    override fun hasStoredSession(): Boolean {
        val saved = try { store.read() } catch (_: Exception) { null } ?: return false
        val cookies = saved.optJSONArray("cookies") ?: return false
        return cookies.length() > 0
    }

    override suspend fun restore(): Boolean = io {
        val saved = try { store.read() } catch (_: Exception) { null } ?: return@io false
        val device = saved.optString("device")
        if (device.isNotEmpty()) client.deviceId = device
        saved.optJSONObject("shelf")?.let { shelf.load(it) }
        val cookies = saved.optJSONArray("cookies") ?: return@io false
        if (cookies.length() == 0) return@io false
        try {
            client.importCookies(cookies)
            client.bootstrap()
            client.verify()
            syncProfile()
            persist()
            true
        } catch (error: ApiException) {
            val dropped = error.code == "AUTHENTICATED_ACCOUNT_NOT_RETURNED" || error.code == "SIGN_IN_REQUIRED"
            if (dropped) {
                client.clearAccount()
                persist()
                false
            } else {
                true
            }
        } catch (_: Exception) {
            true
        }
    }

    override fun cached(load: Load): List<Entry> = cache.read(load)
    override fun save(load: Load, rows: List<Entry>) { cache.write(load, rows) }
    override suspend fun first(load: Load): Slice = io {
        when (load.kind) {
            "mine" -> Slice(shelf.mine().ifEmpty { listOf(Entry("Nothing saved on this device", "Save a title from its panel", "", "none")) }, null)
            "progress" -> Slice(progress(), null)
            "settings" -> Slice(settings(), null)
            "diagnostics" -> Slice(diagnosticsRows(), null)
            "profiles" -> Slice(client.profiles(), null)
            "show" -> {
                val page = client.firstSlice(load)
                val show = page.items.firstOrNull()
                Slice(page.items + Entry(if (shelf.isSaved(load.ref)) "Remove series from My List" else "Save series to My List", "", show?.image.orEmpty(), "save-show", load.ref), page.next)
            }
            else -> client.firstSlice(load)
        }
    }
    override suspend fun more(load: Load, cursor: Int): Slice = io { client.moreSlice(load, cursor) }
    override suspend fun present(kind: String, rows: List<Entry>): List<Entry> = io { client.present(kind, rows) }

    override fun needsProfilePick(): Boolean = client.signedIn && client.profiles().size > 1

    override suspend fun beginCode(): CodeStart = io { client.beginCode() }
    override suspend fun poll(): Boolean = io {
        val done = client.pollCode()
        if (done) { syncProfile(); persist() }
        done
    }

    override fun cancel() { client.cancel() }

    override suspend fun password(email: String, password: String) = io {
        client.password(email, password)
        syncProfile()
        persist()
    }

    override suspend fun signOut() = io {
        client.clearAccount()
        shelf.clear()
        persist()
    }

    override suspend fun switchProfile(id: String) = io {
        client.switchProfile(id)
        syncProfile()
        persist()
    }

    override suspend fun entries(load: Load): List<Entry> = io {
        when (load.kind) {
            "mine" -> shelf.mine().ifEmpty { listOf(Entry("Nothing saved on this device", "Save a title from its panel", "", "none")) }
            "progress" -> progress()
            "settings" -> settings()
            "diagnostics" -> diagnosticsRows()
            "profiles" -> client.profiles()
            else -> client.load(load)
        }
    }

    override suspend fun plan(contentId: String, resume: Boolean, live: Boolean, title: String): Plan = io {
        client.plan(contentId, resume, live, title, shelf.position(contentId))
    }

    override fun toggleSave(entry: Entry): Boolean {
        val saved = shelf.toggle(entry)
        persist()
        return saved
    }

    override fun isSaved(ref: String): Boolean = shelf.isSaved(ref)
    override fun progressOf(ref: String): Long = shelf.position(ref)
    override fun diagnostics(): String = client.diagnostics()
    override fun playbackEvent(stage: String, outcome: String) {
        client.playbackEvent(stage, outcome)
        android.util.Log.i("SmoothParamount", "$stage $outcome")
    }

    override fun noteProgress(contentId: String, title: String, image: String, positionMs: Long, finished: Boolean, live: Boolean) {
        shelf.note(Entry(title, "", image, "play", contentId, if (live) "live" else ""), positionMs, finished)
        persist()
        if (client.signedIn && !live) client.beacon(contentId, positionMs)
    }

    private fun progress(): List<Entry> {
        val local = shelf.watching()
        val remote = if (!client.signedIn) emptyList() else try {
            client.load(Load("keep"))
        } catch (error: ApiException) {
            if (error.code == "UNRECOGNIZED_KEEP_WATCHING") {
                listOf(Entry("Paramount+ continue watching was not recognized", error.code, "", "none"))
            } else emptyList()
        }
        val rows = local + remote
        return rows.ifEmpty { listOf(Entry("Nothing in progress", "Playback you start is listed here", "", "none")) }
    }

    private fun settings(): List<Entry> {
        val rows = ArrayList<Entry>()
        if (client.signedIn) {
            rows.add(Entry(client.profileName.ifBlank { "Profile" }, "Switch profile", "", "profiles"))
            rows.add(Entry("Sign out", "", "", "sign-out"))
        } else {
            rows.add(Entry("Sign in", "Activation code or email", "", "sign-in"))
        }
        rows.add(Entry("Diagnostics", "Redacted request log", "", "diagnostics"))
        rows.add(Entry("Version", versionName, "", "none"))
        return rows
    }

    private fun diagnosticsRows(): List<Entry> {
        val lines = client.diagnostics().lineSequence().filter { it.isNotBlank() }.toList()
        if (lines.isEmpty()) return listOf(Entry("No requests yet", "", "", "none"))
        return lines.map { Entry(it, "", "", "none") }
    }

    private fun syncProfile() {
        val id = client.account?.optJSONObject("activeProfile")?.optString("id").orEmpty()
        shelf.profile(id.ifBlank { "device" })
    }

    private fun persist() {
        val body = JSONObject()
            .put("device", client.deviceId)
            .put("cookies", if (client.signedIn) client.exportCookies() else JSONArray())
            .put("shelf", shelf.toJson())
        store.write(body)
    }

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }
}
