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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.scotty.paramounttv.catalog.Viewing
import java.io.File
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
    fun cancelAuthentication() { cancel() }
    suspend fun password(email: String, password: String)
    suspend fun signOut()
    suspend fun switchProfile(id: String)
    suspend fun switchWithPin(id: String, pin: String) { throw ApiException("profile", "PROVIDER_PIN_REQUIRED", 0) }
    suspend fun entries(load: Load): List<Entry>
    suspend fun plan(contentId: String, resume: Boolean, live: Boolean, title: String): Plan
    fun toggleSave(entry: Entry): Boolean
    fun isSaved(ref: String): Boolean
    fun progressOf(ref: String): Long
    fun diagnostics(): String
    val reportFile: File? get() = null
    val progressNotice: String get() = ""
    val previewsEnabled: Boolean get() = true
    fun togglePreviews() {}
    suspend fun preload() {}
    suspend fun refreshViewing(rows: List<Entry>) {}
    suspend fun resumePosition(ref: String): Long = progressOf(ref)
    suspend fun saveEntry(entry: Entry): Boolean = toggleSave(entry)
    suspend fun saveCloudEntry(entry: Entry): Boolean = saveEntry(entry)
    fun viewing(entry: Entry): Viewing = entry.viewing
    fun checkpoint(plan: Plan, positionMs: Long, durationMs: Long, finished: Boolean, reason: String) {
        if (!plan.preview) noteProgress(plan.contentId, plan.title, plan.image, positionMs, finished, plan.live)
    }
    suspend fun preview(entry: Entry): Plan? = null
    fun playbackEvent(stage: String, outcome: String) {}
    fun noteProgress(contentId: String, title: String, image: String, positionMs: Long, finished: Boolean, live: Boolean)
}

class AndroidBrowse(context: Context) : Browse {
    private val report = DiagnosticReport(context.applicationContext)
    private val client = ParamountClient("SmoothParamount/${BuildConfig.VERSION_NAME} (Android TV)", diagnosticSink = {
        report.append(it)
    })
    private val store = SessionStore(context.applicationContext)
    private val shelf = Shelf()
    private val cache = CatalogCache(context.applicationContext.cacheDir)
    private val preferences = context.getSharedPreferences("preferences", Context.MODE_PRIVATE)
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var savedProfileName = ""
    override var progressNotice by mutableStateOf("")
        private set
    private var revision by mutableStateOf(0)
    private val refreshed = java.util.concurrent.ConcurrentHashMap<String, Long>()
    override var previewsEnabled by mutableStateOf(preferences.getBoolean("previews", true))
        private set
    override val reportFile get() = report.file
    override val versionName: String = BuildConfig.VERSION_NAME
    override val signedIn: Boolean get() { revision; return client.signedIn }
    override val profileName: String get() { revision; return client.profileName.ifBlank { savedProfileName } }
    override fun togglePreviews() { previewsEnabled = !previewsEnabled; preferences.edit().putBoolean("previews", previewsEnabled).apply() }

    override fun hasStoredSession(): Boolean {
        val saved = try { store.read() } catch (_: Exception) { null } ?: return false
        savedProfileName = saved.optString("profile_name")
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
                savedProfileName = ""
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
            "mine" -> Slice(myList(), null)
            "progress" -> Slice(progress(), null)
            "settings", "account" -> Slice(settings(), null)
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
    override suspend fun present(kind: String, rows: List<Entry>): List<Entry> = io { client.present(kind, rows) }.map { it.copy(viewing = shelf.viewing(it.ref, it.durationMs)) }

    override suspend fun preload() {
        val profile = client.account?.optJSONObject("activeProfile")?.optString("id")
        kotlinx.coroutines.supervisorScope {
            listOf("groups", "genres", "collections", "channels", "sports", "mine", "progress", "search", "settings").map { kind ->
                async { runCatching { val load = Load(kind); val page = first(load); if (client.account?.optJSONObject("activeProfile")?.optString("id") == profile) cache.write(load, page.items) }.onFailure { client.playbackEvent("preload", (it as? ApiException)?.code ?: it.javaClass.simpleName) } }
            }.awaitAll()
        }
    }

    override fun viewing(entry: Entry): Viewing { revision; return shelf.viewing(entry.ref, entry.durationMs) }
    override suspend fun refreshViewing(rows: List<Entry>) {
        if (!client.signedIn) return
        val profile = client.account?.optJSONObject("activeProfile")?.optString("id").orEmpty()
        io {
            rows.filter { it.action == "play" && it.extra != "live" && it.ref.isNotBlank() }.take(6).forEach { entry ->
                val key = profile + ":" + entry.ref
                val now = System.currentTimeMillis()
                if (now - (refreshed[key] ?: 0) < 60_000) return@forEach
                refreshed[key] = now
                try {
                    val position = client.resumePosition(entry.ref)
                    if (client.account?.optJSONObject("activeProfile")?.optString("id") == profile) shelf.mergeRemote(entry, position)
                } catch (error: Exception) { client.playbackEvent("visible_progress", (error as? ApiException)?.code ?: error.javaClass.simpleName) }
            }
            persist()
        }
        revision++
    }
    override suspend fun resumePosition(ref: String): Long = io { maxOf(shelf.position(ref), client.resumePosition(ref)) }
    override suspend fun saveCloudEntry(entry: Entry): Boolean = io {
        val before = client.myList().any { it.ref == entry.ref }
        val added = client.saveMyList(entry, before)
        persist()
        added
    }
    override suspend fun saveEntry(entry: Entry): Boolean = io {
        val saved = shelf.toggle(entry)
        persist()
        val check = Shelf().apply { store.read()?.optJSONObject("shelf")?.let { load(it) }; profile(client.account?.optJSONObject("activeProfile")?.optString("id").orEmpty().ifBlank { "device" }) }
        if (check.isSaved(entry.ref) != saved) throw ApiException("local_my_list", "LOCAL_SAVE_NOT_CONFIRMED", 0)
        saved
    }

    override suspend fun preview(entry: Entry): Plan? = io {
        if (!previewsEnabled) return@io null
        if (ParamountClient.https(entry.previewUrl)) return@io Plan(entry.previewUrl, "", "", entry.previewRef, entry.title, 0, false, false, preview = true)
        if (entry.previewRef.isBlank() || entry.previewRef == entry.ref || !client.signedIn) return@io null
        client.plan(entry.previewRef, false, false, entry.title, 0).copy(preview = true)
    }

    override fun needsProfilePick(): Boolean = client.signedIn && client.profiles().size > 1

    override suspend fun beginCode(): CodeStart = io { client.beginCode() }
    override suspend fun poll(): Boolean = io {
        val done = client.pollCode()
        if (done) { syncProfile(); persist() }
        done
    }

    override fun cancel() { client.cancel() }
    override fun cancelAuthentication() { client.cancel(includeAccount = true) }

    override suspend fun password(email: String, password: String) = io {
        client.password(email, password)
        syncProfile()
        persist()
    }

    override suspend fun signOut() = io {
        client.clearAccount()
        shelf.clear()
        savedProfileName = ""
        cache.clear()
        persist()
    }

    override suspend fun switchProfile(id: String) = io {
        client.switchProfile(id)
        syncProfile()
        cache.clear()
        persist()
    }
    override suspend fun switchWithPin(id: String, pin: String) = io {
        client.switchProfile(id, pin)
        syncProfile(); cache.clear(); persist()
    }

    override suspend fun entries(load: Load): List<Entry> = io {
        when (load.kind) {
            "mine" -> myList()
            "progress" -> progress()
            "settings", "account" -> settings()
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
    override fun diagnostics(): String = report.read()
    override fun playbackEvent(stage: String, outcome: String) {
        client.playbackEvent(stage, outcome)
    }

    override fun noteProgress(contentId: String, title: String, image: String, positionMs: Long, finished: Boolean, live: Boolean) {
        checkpoint(Plan("", "", "", contentId, title, 0, live, false, image), positionMs, 0, finished, "checkpoint")
    }

    override fun checkpoint(plan: Plan, positionMs: Long, durationMs: Long, finished: Boolean, reason: String) {
        if (plan.preview || plan.live) return
        shelf.note(Entry(plan.title, "", plan.image, "play", plan.contentId, durationMs = durationMs), positionMs, finished)
        persist(); revision++
        client.playbackEvent("progress_local", "event=$reason position_ms=$positionMs duration_ms=$durationMs finished=$finished")
        val profile = client.account?.optJSONObject("activeProfile")?.optString("id")
        if (client.signedIn && (positionMs > 0 || reason == "start")) client.beacon(plan.contentId, positionMs) { confirmed ->
            background.launch { if (client.account?.optJSONObject("activeProfile")?.optString("id") == profile) { progressNotice = if (confirmed) "" else "Paramount+ progress save could not be confirmed. Your position is saved on this TV."; revision++ } }
        }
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
        val rows = (local + remote).distinctBy { it.ref.ifBlank { it.title } }
        return rows.ifEmpty { listOf(Entry("Nothing in progress", "Playback you start is listed here", "", "none")) }
    }

    private fun myList(): List<Entry> {
        val local = shelf.mine().map { it.copy(detail = "Saved on this TV\n" + it.detail) }
        if (!client.signedIn) return local.ifEmpty { listOf(Entry("Nothing saved on this TV", "Hold OK on a program to save it", "", "none")) }
        return try { (local + client.myList()).distinctBy { it.ref }.ifEmpty { listOf(Entry("My List is empty", "Hold OK on a program to save it", "", "none")) } }
        catch (error: Exception) {
            local.ifEmpty { listOf(Entry("Nothing saved on this TV", "Hold OK on a program to save it", "", "none")) } + Entry("Paramount+ cloud My List unavailable", "Paramount+ has not authorized this TV session for cloud lists. Local saves are available. Select to retry.", "", "retry")
        }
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
        rows.add(Entry("Browsing previews", if (previewsEnabled) "On · with sound" else "Off", "", "toggle-previews"))
        rows.add(Entry("Version", versionName, "", "none"))
        return rows
    }

    private fun diagnosticsRows(): List<Entry> {
        val lines = report.read().lineSequence().filter { it.isNotBlank() }.toList()
        return listOf(Entry("Save diagnostic report", "diagnostic-report.jsonl", "", "report-save"), Entry("Share diagnostic report", "Complete retained report", "", "report-share")) + lines.map { Entry(it, "", "", "none") }
    }

    private fun syncProfile() {
        val id = client.account?.optJSONObject("activeProfile")?.optString("id").orEmpty()
        shelf.profile(id.ifBlank { "device" })
        revision++
    }

    @Synchronized private fun persist() {
        val body = JSONObject()
            .put("device", client.deviceId)
            .put("cookies", if (client.signedIn) client.exportCookies() else JSONArray())
            .put("shelf", shelf.toJson())
            .put("profile_name", client.profileName)
        store.write(body)
    }

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }
}
