package com.scotty.paramounttv

import android.content.Context
import com.scotty.paramounttv.catalog.ApiException
import com.scotty.paramounttv.catalog.CodeStart
import com.scotty.paramounttv.catalog.Entry
import com.scotty.paramounttv.catalog.Load
import com.scotty.paramounttv.catalog.ParamountClient
import com.scotty.paramounttv.catalog.Plan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

interface Browse {
    val signedIn: Boolean
    val profileName: String
    val versionName: String
    suspend fun restore(): Boolean
    fun needsProfilePick(): Boolean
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
    fun noteProgress(contentId: String, title: String, image: String, positionMs: Long, finished: Boolean, live: Boolean)
}

class AndroidBrowse(context: Context) : Browse {
    private val client = ParamountClient("SmoothParamount/${BuildConfig.VERSION_NAME} (Android TV)")
    private val store = SessionStore(context.applicationContext)
    private val shelf = Shelf()
    override val versionName: String = BuildConfig.VERSION_NAME
    override val signedIn: Boolean get() = client.signedIn
    override val profileName: String get() = client.profileName

    override suspend fun restore(): Boolean = io {
        val saved = try { store.read() } catch (_: Exception) { null }
        if (saved != null) {
            val device = saved.optString("device")
            if (device.isNotEmpty()) client.deviceId = device
            saved.optJSONObject("shelf")?.let { shelf.load(it) }
            val cookies = saved.optJSONArray("cookies")
            if (cookies != null && cookies.length() > 0) {
                try {
                    client.importCookies(cookies)
                    client.bootstrap()
                    client.verify()
                    syncProfile()
                    persist()
                    return@io true
                } catch (_: Exception) {
                    client.clearAccount()
                    persist()
                }
            }
        }
        false
    }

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
        val saved = shelf.toggle(entry.copy(action = "play"))
        persist()
        return saved
    }

    override fun isSaved(ref: String): Boolean = shelf.isSaved(ref)
    override fun progressOf(ref: String): Long = shelf.position(ref)
    override fun diagnostics(): String = client.diagnostics()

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
