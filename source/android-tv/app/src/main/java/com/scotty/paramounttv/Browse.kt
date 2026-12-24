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
import kotlinx.coroutines.Job
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.scotty.paramounttv.catalog.Viewing
import com.scotty.paramounttv.catalog.connectCloud
import com.scotty.paramounttv.catalog.registerAccount
import com.scotty.paramounttv.catalog.sendPasswordRecovery
import com.scotty.paramounttv.catalog.manageProfile
import com.scotty.paramounttv.catalog.removeProfile
import com.scotty.paramounttv.catalog.subscriptionRows
import com.scotty.paramounttv.catalog.deviceRows
import com.scotty.paramounttv.catalog.sendDeviceManagementEmail
import com.scotty.paramounttv.catalog.validateParentPin
import com.scotty.paramounttv.catalog.accountHistory
import com.scotty.paramounttv.catalog.accountContinueWatching
import com.scotty.paramounttv.catalog.accountNextEpisode
import com.scotty.paramounttv.catalog.viewingMetadata
import java.io.File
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
    suspend fun resume(entry: Entry): Long = resumePosition(entry.ref)
    suspend fun saveEntry(entry: Entry): Boolean = toggleSave(entry)
    suspend fun saveCloudEntry(entry: Entry): Boolean = saveEntry(entry)
    fun viewing(entry: Entry): Viewing = entry.viewing
    fun seriesCurrent(entry: Entry): Entry? = null
    fun playbackEntry(entry: Entry): Entry = entry
    suspend fun syncAccountViewing(force: Boolean = false) {}
    suspend fun nextEpisode(entry: Entry): Entry? = null
    suspend fun markWatched(entry: Entry) {}
    val accountViewingNotice: String get() = ""
    val accountViewingRevision: Int get() = 0
    fun checkpoint(plan: Plan, positionMs: Long, durationMs: Long, finished: Boolean, reason: String) {
        if (!plan.preview) noteProgress(plan.contentId, plan.title, plan.image, positionMs, finished, plan.live)
    }
    suspend fun preview(entry: Entry): Plan? = null
    val autoPlay: Boolean get() = true
    val subtitlesEnabled: Boolean get() = false
    suspend fun accountAction(action: String, values: Map<String, String>) { throw ApiException("account", "ACTION_UNAVAILABLE", 0) }
    fun preference(key: String) {}
    fun cloudSaved(ref: String): Boolean? = null
    val libraryNotice: String get() = ""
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
    private var cloudListIds: Set<String>? = null
    private val libraryLock = Any()
    private var libraryWorker: Job? = null
    override var libraryNotice by mutableStateOf("")
        private set
    override fun cloudSaved(ref: String): Boolean? { revision; return cloudListIds?.contains(ref) }
    private val refreshed = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val historyLock = Any()
    private val seriesHistoryAt = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private var accountHistoryAt = 0L
    private val sessionLock = Any()
    private var shelfLoaded = false
    private var restoreAttemptAt = 0L
    private val completionInFlight = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    override var accountViewingNotice by mutableStateOf("")
        private set
    override var accountViewingRevision by androidx.compose.runtime.mutableIntStateOf(0)
        private set
    override var previewsEnabled by mutableStateOf(preferences.getBoolean("previews", true))
        private set
    override val reportFile get() = report.file
    override val versionName: String = BuildConfig.VERSION_NAME
    override val signedIn: Boolean get() { revision; return client.signedIn }
    override val profileName: String get() { revision; return client.profileName.ifBlank { savedProfileName } }
    override fun togglePreviews() { previewsEnabled = !previewsEnabled; preferences.edit().putBoolean("previews", previewsEnabled).apply() }
    override val autoPlay: Boolean get() { revision; return preferences.getBoolean("autoplay", true) }
    override val subtitlesEnabled: Boolean get() { revision; return preferences.getBoolean("subtitles", false) }
    override fun preference(key: String) {
        if (key !in setOf("autoplay", "subtitles")) return
        preferences.edit().putBoolean(key, !preferences.getBoolean(key, key == "autoplay")).apply(); revision++
    }
    override suspend fun accountAction(action: String, values: Map<String, String>) = io {
        if (action == "clear-history") { shelf.clearHistory(); persist(); revision++; return@io }
        when (action) {
            "connect-cloud" -> client.connectCloud(values["email"].orEmpty(), values["password"].orEmpty())
            "register" -> client.registerAccount(values)
            "recover" -> client.sendPasswordRecovery(values["email"].orEmpty())
            "save-profile" -> client.manageProfile(values["id"].orEmpty(), values["name"].orEmpty(), when (values["type"]) { "Older kids" -> "KIDS"; "Younger kids" -> "YOUNGER_KIDS"; else -> "ADULT" }, values["pin"].orEmpty())
            "delete-profile" -> client.removeProfile(values["id"].orEmpty(), values["pin"].orEmpty())
            "devices-email" -> client.sendDeviceManagementEmail()
            "unlock-playback" -> client.validateParentPin(values["pin"].orEmpty())
            else -> throw ApiException("account", "ACTION_UNAVAILABLE", 0)
        }
        if (action !in setOf("recover", "devices-email", "unlock-playback")) { syncProfile(); cache.clear(); persist() }
    }

    override fun hasStoredSession(): Boolean = synchronized(sessionLock) {
        val saved = try { store.read() } catch (_: Exception) { null } ?: return@synchronized false
        savedProfileName = saved.optString("profile_name")
        val cookies = saved.optJSONArray("cookies") ?: return@synchronized false
        if(cookies.length() == 0) return@synchronized false
        if(!shelfLoaded) {
            saved.optJSONObject("shelf")?.let { shelf.load(it) }
            shelf.profile(saved.optString("active_profile").ifBlank { "device" })
            saved.optString("device").takeIf { it.isNotBlank() }?.let { client.deviceId = it }
            client.importCookies(cookies)
            shelfLoaded = true
        }
        true
    }

    override suspend fun restore(): Boolean = io { restoreSession() }
    private fun restoreSession(force: Boolean = false): Boolean = synchronized(sessionLock) {
        if(client.signedIn) return@synchronized true
        if(!hasStoredSession()) return@synchronized false
        val now = System.currentTimeMillis()
        if(!force && now - restoreAttemptAt < 15_000) return@synchronized true
        restoreAttemptAt = now
        try {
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
                shelf.profile("device")
                persist()
                false
            } else {
                accountViewingNotice = "Connection unavailable. Showing saved viewing history; account sync will retry."
                client.playbackEvent("account_restore", error.code)
                true
            }
        } catch (error: Exception) {
            accountViewingNotice = "Connection unavailable. Showing saved viewing history; account sync will retry."
            client.playbackEvent("account_restore", error.javaClass.simpleName)
            true
        }
    }

    private val privateScreens = setOf("settings", "account", "profiles", "manage-profiles", "subscription", "devices", "diagnostics", "history", "mine", "progress")
    override fun cached(load: Load): List<Entry> = when (load.kind) {
        "mine" -> shelf.mine()
        "progress" -> shelf.watching()
        "history" -> shelf.history()
        "show" -> seasonsFirst(cache.read(load))
        else -> if (load.kind in privateScreens) emptyList() else cache.read(load)
    }
    override fun save(load: Load, rows: List<Entry>) { if (load.kind !in privateScreens) cache.write(load, rows) }
    override suspend fun first(load: Load): Slice = io {
        when (load.kind) {
            "mine" -> Slice(myList(), null)
            "progress" -> Slice(progress(), null)
            "settings", "account" -> Slice(settings(), null)
            "diagnostics" -> Slice(diagnosticsRows(), null)
            "profiles" -> Slice(client.profiles(), null)
            "manage-profiles" -> Slice(client.profiles().map { it.copy(action = "edit-profile") } + Entry("Add profile", action = "new-profile"), null)
            "subscription" -> Slice(client.subscriptionRows(), null)
            "devices" -> Slice(client.deviceRows(), null)
            "help" -> Slice(helpRows(), null)
            "history" -> Slice(historyRows(), null)
            "show" -> {
                syncSeriesHistory(load.ref)
                val page = client.firstSlice(load)
                val show = page.items.firstOrNull()
                Slice(seasonsFirst(page.items) + Entry(if (shelf.isSaved(load.ref)) "Remove series from My List" else "Save series to My List", "", show?.image.orEmpty(), "save-show", load.ref), page.next)
            }
            else -> if (load.kind == "home-open" && load.ref.contains("keepwatching", true)) Slice(progress(), null) else client.firstSlice(load)
        }
    }
    private fun seasonsFirst(rows: List<Entry>): List<Entry> = rows.filter { it.action in setOf("season", "episodes") } + rows.filter { it.action !in setOf("season", "episodes") }

    override suspend fun more(load: Load, cursor: Int): Slice = io { client.moreSlice(load, cursor) }
    override suspend fun present(kind: String, rows: List<Entry>): List<Entry> = io { client.present(kind, rows) }.map { it.copy(viewing = shelf.viewing(it.ref, it.durationMs)) }

    override suspend fun preload() {
        syncAccountViewing()
        val profile = client.account?.optJSONObject("activeProfile")?.optString("id")
        kotlinx.coroutines.supervisorScope {
            listOf("groups", "genres", "collections", "channels", "sports", "mine", "progress", "search", "settings").map { kind ->
                async { runCatching { val load = Load(kind); val page = first(load); if (client.account?.optJSONObject("activeProfile")?.optString("id") == profile) save(load, page.items) }.onFailure { client.playbackEvent("preload", (it as? ApiException)?.code ?: it.javaClass.simpleName) } }
            }.awaitAll()
        }
    }

    override fun viewing(entry: Entry): Viewing {
        revision
        val local = shelf.viewing(entry.ref, entry.durationMs)
        return if (local.known) local else entry.viewing.copy(durationMs = maxOf(entry.durationMs, entry.viewing.durationMs))
    }
    override fun seriesCurrent(entry: Entry): Entry? { revision; return if (entry.action == "show") shelf.seriesCurrent(entry.ref) else null }
    override fun playbackEntry(entry: Entry): Entry = shelf.enrich(entry)
    override suspend fun nextEpisode(entry: Entry): Entry? = io { client.accountNextEpisode(entry) }
    override suspend fun markWatched(entry: Entry) = io {
        val actual = client.viewingMetadata(shelf.enrich(entry))
        if(actual.durationMs <= 0) throw ApiException("mark_watched", "RUNTIME_NOT_RETURNED", 0)
        checkpoint(Plan("", "", "", actual.ref, actual.title, actual.durationMs, false, false,
            image = actual.image, durationMs = actual.durationMs, seriesId = actual.seriesId,
            seasonNumber = actual.seasonNumber, episodeNumber = actual.episodeNumber, endCreditsMs = actual.endCreditsMs),
            actual.durationMs, actual.durationMs, true, "mark_watched")
    }
    override suspend fun syncAccountViewing(force: Boolean) = io {
        if(force) { refreshed.clear(); seriesHistoryAt.clear() }
        syncAccountHistory(force)
    }

    private fun syncAccountHistory(force: Boolean = false) {
        if (!client.signedIn && (!restoreSession(force) || !client.signedIn)) return
        val profile = shelf.profileKey()
        synchronized(historyLock) {
            if (!force && System.currentTimeMillis() - accountHistoryAt < 60_000) return
            val failures = ArrayList<String>()
            try {
                val records = client.accountHistory()
                if (shelf.profileKey() != profile) return
                shelf.importHistory(records, profile)
            } catch (error: Exception) { failures += "history"; client.playbackEvent("account_history_sync", (error as? ApiException)?.code ?: "REQUEST_FAILED") }
            try {
                val rows = client.accountContinueWatching()
                if (shelf.profileKey() != profile) return
                shelf.importContinue(rows, profile)
            } catch (error: Exception) { failures += "continue watching"; client.playbackEvent("account_continue_sync", (error as? ApiException)?.code ?: "REQUEST_FAILED") }
            if (shelf.profileKey() != profile) return
            accountHistoryAt = System.currentTimeMillis()
            accountViewingNotice = if (failures.isEmpty()) "" else "Paramount+ could not refresh ${failures.joinToString(" and ")}. Your saved account data remains available."
            persist(); revision++
            client.playbackEvent("account_viewing_resolved", shelf.viewingSummary())
            accountViewingRevision++
            if(failures.isEmpty()) retryCompletedProgress()
        }
    }

    private fun syncSeriesHistory(series: String) {
        if (!client.signedIn) return
        val profile = shelf.profileKey()
        val key = "$profile:$series"
        if (System.currentTimeMillis() - (seriesHistoryAt[key] ?: 0) < 60_000) return
        try {
            val records = client.accountHistory(series)
            if (shelf.profileKey() != profile) return
            shelf.importHistory(records, profile); persist(); revision++
            seriesHistoryAt[key] = System.currentTimeMillis()
        } catch (error: Exception) {
            client.playbackEvent("account_series_history", (error as? ApiException)?.code ?: "REQUEST_FAILED")
        }
    }
    override suspend fun refreshViewing(rows: List<Entry>) {
        if (!client.signedIn) return
        syncAccountViewing()
        val profile = client.account?.optJSONObject("activeProfile")?.optString("id").orEmpty()
        withContext(Dispatchers.IO) {
            rows.filter { it.action == "play" && it.extra != "live" }.map { it.seriesId }.filter { it.isNotBlank() }.distinct().take(8).forEach { syncSeriesHistory(it) }
            rows.filter { it.action == "play" && it.extra != "live" && it.ref.isNotBlank() }.distinctBy { it.ref }.take(30).chunked(4).forEach { batch ->
              kotlinx.coroutines.coroutineScope { batch.map { entry -> async {
                val key = profile + ":" + entry.ref
                val now = System.currentTimeMillis()
                if (now - (refreshed[key] ?: 0) < 60_000) return@async
                try {
                    val position = client.resumePosition(entry.ref)
                    if (client.account?.optJSONObject("activeProfile")?.optString("id") == profile) {
                        shelf.mergeRemote(entry, position, profile); refreshed[key] = now
                    }
                } catch (error: kotlinx.coroutines.CancellationException) { throw error }
                catch (error: Exception) { client.playbackEvent("visible_progress", (error as? ApiException)?.code ?: error.javaClass.simpleName) }
              } }.awaitAll() }
            }
            persist()
            val marks = rows.filter { it.action == "play" && it.extra != "live" }.map { viewing(it) }
            client.playbackEvent("viewing_labels", "items=${marks.size} watched=${marks.count { it.completed }} replay=${marks.count { !it.completed && it.watchedBefore }} in_progress=${marks.count { !it.completed && !it.watchedBefore && it.positionMs > 0 }} unwatched=${marks.count { !it.completed && !it.watchedBefore && it.positionMs == 0L && it.completionKnown }} unknown=${marks.count { !it.completionKnown && it.positionMs == 0L }}")
        }
        revision++
    }
    override suspend fun resumePosition(ref: String): Long = io {
        val remote = client.resumePosition(ref)
        if (shelf.pendingProgress(ref)) shelf.position(ref) else remote
    }
    override suspend fun resume(entry: Entry): Long = io {
        if (shelf.isAccountNext(entry.ref)) return@io 0L
        val profile = shelf.profileKey()
        val position = client.resumePosition(entry.ref)
        if (shelf.profileKey() == profile) { shelf.mergeRemote(entry, position, profile); persist(); revision++ }
        shelf.position(entry.ref)
    }
    override suspend fun saveCloudEntry(entry: Entry): Boolean = io {
        val target = if (entry.episodeNumber > 0 && entry.seriesId.isNotBlank()) entry.copy(action = "show", ref = entry.seriesId) else entry
        val before = client.myList().any { it.ref == target.ref }
        val added = client.saveMyList(target, before)
        cloudListIds = client.myList().map { it.ref }.toSet(); revision++
        persist()
        added
    }
    override suspend fun saveEntry(entry: Entry): Boolean = io {
        val target = if (entry.episodeNumber > 0 && entry.seriesId.isNotBlank()) entry.copy(action = "show", ref = entry.seriesId) else entry
        val saved = !shelf.isSaved(target.ref)
        shelf.save(target, saved, client.signedIn)
        persist()
        val check = Shelf().apply { store.read()?.optJSONObject("shelf")?.let { load(it) }; profile(client.account?.optJSONObject("activeProfile")?.optString("id").orEmpty().ifBlank { "device" }) }
        if (check.isSaved(target.ref) != saved) throw ApiException("local_my_list", "LOCAL_SAVE_NOT_CONFIRMED", 0)
        revision++
        background.launch { scheduleLibrarySync() }
        saved
    }

    private fun scheduleLibrarySync() {
        if (!client.signedIn || shelf.changes().isEmpty() || libraryWorker?.isActive == true) return
        val profile = shelf.profileKey()
        libraryWorker = background.launch {
            libraryNotice = "Syncing My List with Paramount+…"
            val confirmed = withContext(Dispatchers.IO) {
                synchronized(libraryLock) {
                    try {
                        var rounds = 0
                        while (shelf.changes().isNotEmpty() && rounds++ < 20) {
                            for (change in shelf.changes()) {
                                if (!client.signedIn || shelf.profileKey() != profile) return@synchronized false
                                val remote = client.myList()
                                val present = remote.any { it.ref == change.entry.ref }
                                if (present != change.saved) client.saveMyList(change.entry, present)
                                if (shelf.profileKey() != profile) return@synchronized false
                                shelf.acknowledge(change, profile); persist()
                            }
                        }
                        if (shelf.profileKey() == profile) {
                            val remote = client.myList()
                            if (!client.signedIn || shelf.profileKey() != profile) return@synchronized false
                            shelf.cloudSnapshot(remote, profile); cloudListIds = remote.map { it.ref }.toSet(); persist()
                        }
                        shelf.changes().isEmpty()
                    } catch (error: Exception) {
                        client.playbackEvent("my_list_sync", (error as? ApiException)?.code ?: "REQUEST_FAILED")
                        false
                    }
                }
            }
            if (shelf.profileKey() == profile) {
                libraryNotice = if (confirmed) "" else "Saved on this TV. Paramount+ sync will retry when you open My List."
                revision++
            }
        }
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
        try { client.connectCloud(email, password) } catch (error: Exception) { client.playbackEvent("account_cloud_connect", (error as? ApiException)?.code ?: "REQUEST_FAILED") }
        syncProfile()
        persist()
    }

    override suspend fun signOut() = io { synchronized(sessionLock) {
        libraryWorker?.cancel(); client.cancel(includeAccount = true)
        client.clearAccount()
        shelf.clear()
        shelf.profile("device")
        savedProfileName = ""
        cache.clear()
        persist()
    } }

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
            "manage-profiles" -> client.profiles().map { it.copy(action = "edit-profile") } + Entry("Add profile", action = "new-profile")
            "subscription" -> client.subscriptionRows()
            "devices" -> client.deviceRows()
            "help" -> helpRows()
            "history" -> historyRows()
            else -> client.load(load)
        }
    }

    override suspend fun plan(contentId: String, resume: Boolean, live: Boolean, title: String): Plan = io {
        val plan = client.plan(contentId, resume, live, title, shelf.position(contentId))
        if (resume && !live && shelf.isAccountNext(contentId)) plan.copy(positionMs = 0)
        else if (resume && !live && shelf.pendingProgress(contentId)) plan.copy(positionMs = shelf.position(contentId)) else plan
    }

    override fun toggleSave(entry: Entry): Boolean {
        val saved = shelf.toggle(entry)
        persist()
        return saved
    }

    override fun isSaved(ref: String): Boolean { revision; return shelf.isSaved(ref) }
    override fun progressOf(ref: String): Long = shelf.position(ref)
    override fun diagnostics(): String = report.read()
    override fun playbackEvent(stage: String, outcome: String) {
        client.playbackEvent(stage, outcome)
    }

    override fun noteProgress(contentId: String, title: String, image: String, positionMs: Long, finished: Boolean, live: Boolean) {
        checkpoint(Plan("", "", "", contentId, title, 0, live, false, image), positionMs, 0, finished, "checkpoint")
    }

    private fun retryCompletedProgress() {
        if(!client.signedIn) return
        val profile = client.account?.optJSONObject("activeProfile")?.optString("id")
        val shelfProfile = shelf.profileKey()
        val entries = shelf.pendingCompletions()
        if(entries.isNotEmpty()) client.playbackEvent("completion_retry", "queued=${entries.size}")
        entries.forEach { entry ->
            val key = "$shelfProfile:${entry.ref}"
            if(!completionInFlight.add(key)) return@forEach
            client.beacon(entry.ref, entry.durationMs, true, entry.seriesId) { confirmed ->
                completionInFlight.remove(key)
                background.launch {
                    if(client.account?.optJSONObject("activeProfile")?.optString("id") != profile) return@launch
                    if(confirmed) { shelf.acknowledgeProgress(entry.ref, entry.durationMs, shelfProfile); persist(); syncAccountViewing(true) }
                    client.playbackEvent("completion_retry", if(confirmed) "confirmed" else "unconfirmed")
                    revision++
                }
            }
        }
    }

    override fun checkpoint(plan: Plan, positionMs: Long, durationMs: Long, finished: Boolean, reason: String) {
        if(plan.preview || plan.live) return
        val duration = maxOf(plan.durationMs, durationMs.coerceAtLeast(0))
        val position = if(finished && duration > 0) duration else positionMs.coerceAtLeast(0)
        shelf.note(Entry(plan.title, "", plan.image, "play", plan.contentId, durationMs = duration, seriesId = plan.seriesId, seasonNumber = plan.seasonNumber, episodeNumber = plan.episodeNumber, endCreditsMs = plan.endCreditsMs), position, finished, reason)
        persist(); revision++
        client.playbackEvent("progress_local", "event=$reason position_ms=$position duration_ms=$duration finished=$finished")
        val profile = client.account?.optJSONObject("activeProfile")?.optString("id")
        val shelfProfile = shelf.profileKey()
        val completionKey = "$shelfProfile:${plan.contentId}"
        if(finished && !completionInFlight.add(completionKey)) return
        if(client.signedIn && (position > 0 || reason == "start")) client.beacon(plan.contentId, position, finished, plan.seriesId) { confirmed ->
            if(finished) completionInFlight.remove(completionKey)
            background.launch { if(client.account?.optJSONObject("activeProfile")?.optString("id") == profile) {
                if(confirmed) {
                    shelf.acknowledgeProgress(plan.contentId, position, shelfProfile); persist()
                    if(finished) syncAccountViewing(true)
                }
                progressNotice = if(confirmed) "" else if(finished) "Completion is saved on this TV; Paramount+ has not confirmed it yet."
                    else "Paramount+ progress save could not be confirmed. Your position is saved on this TV."
                revision++
            } }
        }
        else if(finished) completionInFlight.remove(completionKey)
    }

    private fun progress(): List<Entry> {
        syncAccountHistory()
        val rows = shelf.watching()
        return rows.ifEmpty { listOf(Entry("Nothing in progress", "Your Paramount+ profile’s current episodes appear here.", action = "none")) } +
            if (accountViewingNotice.isNotBlank()) listOf(Entry("Refresh Paramount+ history", accountViewingNotice, action = "refresh-history")) else emptyList()
    }

    private fun myList(): List<Entry> {
        val empty = listOf(Entry("Your My List is empty", "Hold OK on a movie or show and choose Add to My List.", action = "none"))
        if (!client.signedIn) return shelf.mine().ifEmpty { empty }
        val profile = shelf.profileKey()
        return synchronized(libraryLock) {
            try {
                val remote = client.myList()
                if (shelf.profileKey() != profile) return@synchronized emptyList()
                shelf.cloudSnapshot(remote, profile); cloudListIds = remote.map { it.ref }.toSet(); persist(); revision++
                if (shelf.changes().isEmpty()) libraryNotice = ""
                background.launch { scheduleLibrarySync() }
                shelf.mine().ifEmpty { empty }
            } catch (error: Exception) {
                client.playbackEvent("my_list_refresh", (error as? ApiException)?.code ?: "REQUEST_FAILED")
                libraryNotice = "Paramount+ could not refresh My List. Your saved titles remain available."
                shelf.mine().ifEmpty { empty } + Entry("Retry My List", "Refresh saved programs and pending changes", action = "retry")
            }
        }
    }

    private fun settings(): List<Entry> {
        val rows = ArrayList<Entry>()
        if (client.signedIn) {
            rows.add(Entry(client.profileName.ifBlank { "Profile" }, "Switch profile", "", "profiles"))
            rows.add(Entry("Manage profiles", "Create, rename or remove a profile", action = "manage-profiles"))
            rows.add(Entry("Subscription", "Your plan and billing", action = "subscription"))
            rows.add(Entry("Signed-in devices", "Account security and active devices", action = "devices"))
            rows.add(Entry("Reconnect cloud account", "Refresh account access with email sign-in", action = "connect-cloud"))
            rows.add(Entry("Sign out", "", "", "sign-out"))
        } else {
            rows.add(Entry("Sign in", "Activation code or email", "", "sign-in"))
            if (hasStoredSession()) rows.add(Entry("Refresh saved sign-in", "Reconnect after a temporary connection failure", action = "retry-account"))
        }
        rows.add(Entry("Diagnostics", "Redacted request log", "", "diagnostics"))
        if(progressNotice.isNotBlank()) rows.add(Entry("Playback sync pending", progressNotice, action = "diagnostics"))
        rows.add(Entry("Viewing history", "Watched programs from your Paramount+ profile and this TV", action = "history"))
        if (client.signedIn) rows.add(Entry("Refresh Paramount+ history", "Import watched history and current episodes from your account", action = "refresh-history"))
        rows.add(Entry("Browsing previews", if (previewsEnabled) "On · with sound" else "Off", "", "toggle-previews"))
        rows.add(Entry("Play next episode automatically", if (autoPlay) "On" else "Off", action = "toggle-autoplay"))
        rows.add(Entry("Subtitles by default", if (subtitlesEnabled) "On" else "Off", action = "toggle-subtitles"))
        rows.add(Entry("Help and support", "Sign-in, playback, billing and connection help", action = "help"))
        rows.add(Entry("Version", versionName, "", "none"))
        return rows
    }

    private fun historyRows(): List<Entry> {
        syncAccountHistory()
        return shelf.history().ifEmpty { listOf(Entry("No viewing history", "Your Paramount+ account’s returned viewing history appears here.", action = "none")) } +
            Entry("Refresh Paramount+ history", accountViewingNotice.ifBlank { "Refresh watched history and current episodes from your account" }, action = "refresh-history") +
            Entry("Clear history on this TV", "Imported Paramount+ account history is retained", action = "clear-history")
    }

    private fun helpRows(): List<Entry> = listOf(
        Entry("Getting started", "Sign in with your activation code or email. Use the D-pad to browse; hold OK on a program for saved-list actions.", action = "information"),
        Entry("Sign-in and password help", "Request an account recovery email", action = "recover"),
        Entry("Playback and connection help", "Retry playback after reconnecting. Protected programs require a compatible HDMI connection with the TV powered on. Press Home to stop playback and keep your saved position.", action = "information"),
        Entry("Manage subscription", "Billing or cancellation", action = "billing-help"),
        Entry("Contact Paramount+", "Visit support.paramountplus.com on your phone or computer for account support.", action = "information"),
        Entry("Diagnostics", "Save or share the complete diagnostic report", action = "diagnostics"),
    )

    private fun diagnosticsRows(): List<Entry> {
        val lines = report.read().lineSequence().filter { it.isNotBlank() }.toList()
        return listOf(Entry("Save diagnostic report", "diagnostic-report.jsonl", "", "report-save"), Entry("Share diagnostic report", "Complete retained report", "", "report-share")) + lines.map { Entry(it, "", "", "none") }
    }

    private fun syncProfile() {
        val id = client.account?.optJSONObject("activeProfile")?.optString("id").orEmpty()
        shelf.profile(id.ifBlank { "device" })
        libraryWorker?.cancel(); libraryWorker = null; libraryNotice = ""
        accountHistoryAt = 0L; seriesHistoryAt.clear(); accountViewingNotice = ""
        cloudListIds = null; progressNotice = ""; refreshed.clear()
        revision++
        background.launch { scheduleLibrarySync() }
        background.launch { syncAccountViewing() }
    }

    @Synchronized private fun persist() {
        val body = JSONObject()
            .put("device", client.deviceId)
            .put("cookies", client.exportCookies())
            .put("shelf", shelf.toJson())
            .put("profile_name", client.profileName.ifBlank { savedProfileName })
            .put("active_profile", shelf.profileKey())
        store.write(body)
    }

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }
}
