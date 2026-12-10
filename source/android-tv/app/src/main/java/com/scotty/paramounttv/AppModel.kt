package com.scotty.paramounttv

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.input.key.Key
import com.scotty.paramounttv.catalog.ApiException
import com.scotty.paramounttv.catalog.Entry
import com.scotty.paramounttv.catalog.Load
import com.scotty.paramounttv.catalog.Plan
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull

enum class Gate { Welcome, Code, Password, Pin, Profiles, App }
enum class Pane { Spine, List, Inspector }

enum class Section(val label: String, val load: Load) {
    Home("Home", Load("home")),
    Tv("TV", Load("groups")),
    Movies("Movies", Load("genres")),
    Collections("Collections", Load("collections")),
    Live("Live", Load("channels")),
    Sports("Sports", Load("sports")),
    Mine("My List", Load("mine")),
    Progress("In Progress", Load("progress")),
    Search("Search", Load("search")),
    Settings("Settings", Load("settings")),
    Account("Account", Load("account")),
}

data class Frame(val load: Load, val title: String, val index: Int = 0, val next: Int? = null)

class AppModel(val browse: Browse, private val scope: CoroutineScope, private val exit: () -> Unit = {}) {
    var gate by mutableStateOf(Gate.Welcome)
    var gateIndex by mutableIntStateOf(0)
    var code by mutableStateOf("")
    var message by mutableStateOf("")
    var pane by mutableStateOf(Pane.Spine)
    var spine by mutableIntStateOf(0)
    var rows by mutableStateOf<List<Entry>>(emptyList())
    var status by mutableStateOf("")
    var query by mutableStateOf("")
    var player by mutableStateOf<Plan?>(null)
    var playerBack: (() -> Unit)? = null
    var inspector by mutableIntStateOf(0)
    var keyboard by mutableIntStateOf(0)
    var submitTick by mutableIntStateOf(0)
    var pinSubmitTick by mutableIntStateOf(0)
    private var pinProfile = ""
    var reportAction by mutableStateOf("")
    var exitNotice by mutableStateOf("")
    private var exitArmedAt = 0L
    private var okHeld: Job? = null
    private var longOk = false
    private var okPressEligible = false
    private val resumePoints = androidx.compose.runtime.mutableStateMapOf<String, Long>()
    private val resumeFailures = androidx.compose.runtime.mutableStateMapOf<String, Boolean>()
    private val resumeChecking = androidx.compose.runtime.mutableStateMapOf<String, Boolean>()
    private val stack = SnapshotStateList<Frame>()
    private val memory = HashMap<Section, List<Frame>>()
    private var job: Job? = null
    private var moreJob: Job? = null
    private var poll: Job? = null
    private var lastBack = 0L
    private var loadingMore = false
    private var playbackJob: Job? = null
    private val activationChecks = Channel<Unit>(Channel.CONFLATED)

    val section: Section get() = Section.entries[spine]
    val listIndex: Int get() = stack.lastOrNull()?.index ?: 0
    val pageTitle: String get() = stack.lastOrNull()?.title ?: section.label
    val pageKind: String get() = stack.lastOrNull()?.load?.kind.orEmpty()

    /** Called before the first frame. A stored session opens Home with the last cached rows. */
    fun prime() {
        if (!browse.hasStoredSession()) return
        gate = Gate.App
        spine = Section.Home.ordinal
        stack.clear()
        stack.add(Frame(Section.Home.load, Section.Home.label))
        val saved = browse.cached(Section.Home.load)
        if (saved.isNotEmpty()) rows = saved
    }

    fun start() {
        scope.launch {
            if (!browse.hasStoredSession()) return@launch
            val still = browse.restore()
            if (!still) {
                gate = Gate.Welcome
                rows = emptyList()
                stack.clear()
                return@launch
            }
            if (stack.isEmpty()) enter(Section.Home) else reload()
            scope.launch { browse.preload() }
        }
    }

    /** Complete presses, not key repeats, count toward exit or a held-OK action. */
    fun remoteKey(event: android.view.KeyEvent, key: Key): Boolean {
        if (event.keyCode == android.view.KeyEvent.KEYCODE_BACK) {
            if (event.action == android.view.KeyEvent.ACTION_DOWN && event.repeatCount == 0) back()
            return true
        }
        val ok = event.keyCode in listOf(android.view.KeyEvent.KEYCODE_DPAD_CENTER, android.view.KeyEvent.KEYCODE_ENTER, android.view.KeyEvent.KEYCODE_NUMPAD_ENTER)
        if (ok && player == null) {
            if (BuildConfig.DEBUG) android.util.Log.i("SmoothKeys", "ok action=${event.action} repeat=${event.repeatCount} elapsed=${event.eventTime - event.downTime} gate=$gate pane=$pane kind=${selected()?.action} held=$longOk")
            if (event.action == android.view.KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                longOk = false
                okPressEligible = gate == Gate.App && pane == Pane.List && selected()?.action in listOf("play", "show")
                okHeld?.cancel()
                if (okPressEligible) {
                    okHeld = scope.launch { delay(500); longOk = true; openDetails() }
                }
            } else if (event.action == android.view.KeyEvent.ACTION_UP) {
                okHeld?.cancel()
                if (!longOk && okPressEligible && event.eventTime - event.downTime >= 500) { longOk = true; openDetails() }
                if (!longOk) activate()
                longOk = false
            }
            return true
        }
        if (event.action != android.view.KeyEvent.ACTION_DOWN) return false
        exitArmedAt = 0; exitNotice = ""
        okHeld?.cancel()
        return onKey(key, event.repeatCount)
    }

    private fun exitFromRoot() {
        val now = SystemClock.elapsedRealtime()
        if (exitArmedAt > 0 && now - exitArmedAt <= 3000) { exit(); return }
        exitArmedAt = now
        exitNotice = "push back again to exit."
        scope.launch { delay(3000); if (SystemClock.elapsedRealtime() - exitArmedAt >= 3000) exitNotice = "" }
    }

    fun onKey(key: Key, repeat: Int): Boolean {
        if (player != null) return false
        val jump = if (repeat >= 4) 6 else 1
        return when (key) {
            Key.DirectionDown -> { move(jump); true }
            Key.DirectionUp -> { move(-jump); true }
            Key.DirectionLeft -> { left(); true }
            Key.DirectionRight -> { right(); true }
            Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { activate(); true }
            Key.MediaPlay, Key.MediaPlayPause -> { playFocused(resume = true); true }
            Key.Search -> { openSearch(); true }
            Key.ChannelUp -> { reading(-1); channelRows() }
            Key.ChannelDown -> { reading(1); channelRows() }
            Key.Back -> { back(); true }
            else -> false
        }
    }

    fun back() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastBack < 40) return
        lastBack = now
        if (player != null) { playerBack?.invoke() ?: run { player = null }; return }
        if (playbackJob?.isActive == true) { playbackJob?.cancel(); browse.cancel(); status = ""; return }
        when (gate) {
            Gate.Code -> cancelCode()
            Gate.Password -> { gate = Gate.Welcome; message = "" }
            Gate.Pin -> { gate = Gate.Profiles; gateIndex = 0; message = ""; pinProfile = "" }
            Gate.Profiles -> enter(Section.Home)
            Gate.Welcome -> exitFromRoot()
            Gate.App -> when (pane) {
                Pane.Inspector -> pane = Pane.List
                Pane.List -> if (stack.size > 1) {
                    stack.removeAt(stack.lastIndex)
                    pane = Pane.List
                    reload()
                } else pane = Pane.Spine
                Pane.Spine -> exitFromRoot()
            }
        }
    }

    fun submitPassword(email: String, password: String) {
        scope.launch {
            message = ""
            try {
                browse.password(email, password)
                afterLogin()
            } catch (error: Exception) {
                message = (error as? ApiException)?.code ?: "SIGN_IN_FAILED"
            }
        }
    }

    fun actionsFor(entry: Entry?): List<String> {
        if (entry == null) return emptyList()
        if (resumeChecking[entry.ref] == true) return listOf("Checking progress", "Cancel")
        val names = ArrayList<String>()
        val playable = entry.action == "play" || (entry.action == "guide" && entry.extra.isNotEmpty())
        if (playable) {
            val id = playId(entry)
            val resume = maxOf(browse.progressOf(id), resumePoints[id] ?: 0) > 0
            if (entry.action != "guide" && entry.extra != "live" && resume) names.add("Resume")
            names.add(if (entry.extra == "live" || entry.action == "guide") "Watch live" else if (resume || resumeFailures[id] == true) "Start over" else "Play")
            if (resumeFailures[id] == true) names.add("Retry progress")
            names.add(if (browse.isSaved(id)) "Remove from this TV" else "Save on this TV")
        }
        if (entry.action in OPENS) names.add("Open")
        if (entry.action == "show") names.add(if (browse.isSaved(entry.ref)) "Remove from this TV" else "Save on this TV")
        if (browse.signedIn && entry.action in listOf("play", "show")) names.add("Add or remove from Paramount+ cloud")
        return names
    }

    fun selected(): Entry? = rows.getOrNull(if (gate == Gate.Profiles) gateIndex else listIndex)

    fun chooseInspector(index: Int) {
        inspector = index
        pane = Pane.Inspector
        actionsFor(selected()).getOrNull(index)?.let { runAction(it) }
    }

    private fun move(delta: Int) {
        when (gate) {
            Gate.Welcome -> gateIndex = (gateIndex + delta).coerceIn(0, 2)
            Gate.Code -> gateIndex = (gateIndex + delta).coerceIn(0, 2)
            Gate.Password -> gateIndex = (gateIndex + delta).coerceIn(0, 3)
            Gate.Pin -> gateIndex = (gateIndex + delta).coerceIn(0, 2)
            Gate.Profiles -> if (rows.isNotEmpty()) gateIndex = (gateIndex + delta).coerceIn(0, rows.lastIndex)
            Gate.App -> when (pane) {
                Pane.Spine -> if (delta > 0 && rows.isNotEmpty()) pane = Pane.List
                Pane.Inspector -> inspector = (inspector + delta).coerceIn(0, (actionsFor(selected()).size - 1).coerceAtLeast(0))
                Pane.List -> moveList(delta)
            }
        }
    }

    private fun moveSpine(delta: Int) {
        remember()
        val next = (spine + delta).coerceIn(0, Section.entries.lastIndex)
        if (next == spine) return
        spine = next
        restore(Section.entries[next])
    }

    private fun linearPage(): Boolean {
        val kind = stack.lastOrNull()?.load?.kind ?: return false
        return kind == "settings" || kind == "account" || kind == "diagnostics" || kind == "search" || kind == "profiles"
    }

    private fun moveList(delta: Int) {
        if (rows.isEmpty() || stack.isEmpty()) return
        val frame = stack.last()
        val next = if (linearPage() || kotlin.math.abs(delta) > 1) {
            if (delta < 0 && frame.index == 0) {
                pane = Pane.Spine
                return
            }
            (frame.index + delta).coerceIn(0, rows.lastIndex)
        } else {
            val direction = if (delta > 0) com.scotty.paramounttv.catalog.Direction.Down else com.scotty.paramounttv.catalog.Direction.Up
            com.scotty.paramounttv.catalog.neighbor(com.scotty.paramounttv.catalog.spreadSlots(rows.size), frame.index, direction)
                ?: if (delta < 0) {
                    pane = Pane.Spine
                    return
                } else frame.index
        }
        stack[stack.lastIndex] = frame.copy(index = next)
        inspector = 0
        maybeMore(next)
    }

    private fun nudge(direction: com.scotty.paramounttv.catalog.Direction) {
        if (rows.isEmpty() || stack.isEmpty() || pane != Pane.List || linearPage()) return
        val frame = stack.last()
        val next = com.scotty.paramounttv.catalog.neighbor(
            com.scotty.paramounttv.catalog.spreadSlots(rows.size),
            frame.index,
            direction,
        ) ?: return
        stack[stack.lastIndex] = frame.copy(index = next)
    }

    private fun left() {
        if (gate != Gate.App) return
        when (pane) {
            Pane.Spine -> moveSpine(-1)
            Pane.List -> nudge(com.scotty.paramounttv.catalog.Direction.Left)
            Pane.Inspector -> pane = Pane.List
        }
    }

    private fun right() {
        if (gate != Gate.App) return
        when (pane) {
            Pane.Spine -> moveSpine(1)
            Pane.List -> nudge(com.scotty.paramounttv.catalog.Direction.Right)
            Pane.Inspector -> Unit
        }
    }

    private fun activate() {
        if (wantsKeyboard()) { keyboard += 1; return }
        when (gate) {
            Gate.Welcome -> when (gateIndex) {
                0 -> startCode()
                1 -> { gate = Gate.Password; gateIndex = 0; message = "" }
                else -> enter(Section.Home)
            }
            Gate.Code -> when (gateIndex) {
                0 -> activationChecks.trySend(Unit).let { }
                1 -> cancelCode()
                else -> startCode()
            }
            Gate.Password -> when (gateIndex) {
                2 -> submitTick += 1
                3 -> { gate = Gate.Welcome; message = "" }
                else -> Unit
            }
            Gate.Pin -> when (gateIndex) { 1 -> pinSubmitTick++; 2 -> { gate = Gate.Profiles; gateIndex = 0; message = "" } }
            Gate.Profiles -> selected()?.let { switch(it.ref) }
            Gate.App -> when (pane) {
                Pane.Spine -> if (rows.isNotEmpty()) pane = Pane.List
                Pane.List -> open(selected())
                Pane.Inspector -> actionsFor(selected()).getOrNull(inspector)?.let { runAction(it) }
            }
        }
    }

    private fun wantsKeyboard(): Boolean {
        if (gate == Gate.Password && gateIndex <= 1) return true
        if (gate == Gate.Pin && gateIndex == 0) return true
        return gate == Gate.App && pane == Pane.List && selected()?.action == "query"
    }

    private fun open(entry: Entry?) {
        if (entry == null) return
        when (entry.action) {
            "play" -> openDetails()
            "guide" -> push(Load("guide", entry.ref), entry.title + " guide")
            "show" -> push(Load("show", entry.ref), entry.title)
            "group" -> push(Load("group", entry.ref), entry.title)
            "movies" -> push(Load("movies", entry.ref), entry.title.ifBlank { "Movies" })
            "home" -> push(Load("home-open", entry.ref, entry.extra), entry.title)
            "hub" -> push(Load("hub", entry.ref), entry.title)
            "hub-videos" -> push(Load("hub-videos", entry.ref), entry.title)
            "season", "episodes" -> push(Load("episodes", entry.ref, entry.extra), entry.title)
            "related" -> push(Load("related", entry.ref), entry.title)
            "profiles" -> { scope.launch { showProfiles() } }
            "diagnostics" -> push(Load("diagnostics"), "Diagnostics")
            "report-save" -> reportAction = "save"
            "report-share" -> reportAction = "share"
            "toggle-previews" -> { browse.togglePreviews(); reload() }
            "sign-in" -> { gate = Gate.Welcome; gateIndex = 0; message = "" }
            "sign-out" -> signOut()
            "retry" -> reload()
            "retry-more" -> { rows = rows.filter { it.action != "retry-more" }; loadingMore = false; maybeMore(listIndex) }
            "submit-search" -> submitSearch()
            "profile" -> switch(entry.ref)
            "save-show" -> {
                save(entry.copy(title = pageTitle, action = "show", extra = ""))
            }
            else -> Unit
        }
    }

    private fun runAction(name: String) {
        val entry = selected() ?: return
        when (name) {
            "Cancel" -> { pane = Pane.List; status = "" }
            "Open" -> open(entry)
            "Play", "Start over" -> play(playId(entry), false, entry.title, resume = false)
            "Watch live" -> play(playId(entry), true, entry.title, resume = false)
            "Resume" -> play(playId(entry), false, entry.title, resume = true)
            "Retry progress" -> openDetails()
            "Add or remove from Paramount+ cloud" -> save(entry, true)
            "Save", "Remove", "Save on this TV", "Remove from this TV" -> {
                val target = if (entry.action == "guide") entry.copy(action = "play", ref = entry.extra, extra = "live", title = entry.title)
                else entry
                save(target)
            }
        }
    }

    private fun save(entry: Entry, cloud: Boolean = false) {
        scope.launch {
            status = if (cloud) "Checking Paramount+ My List" else "Saving My List on this TV"
            try { status = if (cloud) { if (browse.saveCloudEntry(entry)) "Saved to Paramount+ My List" else "Removed from Paramount+ My List" } else { if (browse.saveEntry(entry)) "Saved on this TV" else "Removed from this TV" } }
            catch (error: Exception) { status = "My List was not confirmed · ${(error as? ApiException)?.code ?: "REQUEST_FAILED"}" }
            rows = rows.toList()
        }
    }

    private fun openDetails() {
        val entry = selected() ?: return
        pane = Pane.Inspector; inspector = 0
        if (entry.action != "play" || entry.extra == "live" || !browse.signedIn) return
        scope.launch {
            resumeChecking[entry.ref] = true
            status = "Checking resume position"
            try {
                val point = browse.resumePosition(entry.ref)
                resumePoints[entry.ref] = maxOf(point, browse.progressOf(entry.ref))
                resumeFailures.remove(entry.ref)
                if (pane == Pane.Inspector && selected()?.ref == entry.ref) status = ""
            } catch (error: Exception) {
                resumeFailures[entry.ref] = true
                if (pane == Pane.Inspector && selected()?.ref == entry.ref) status = "Paramount+ progress could not be checked. Retry progress or use the saved position on this TV."
            } finally {
                resumeChecking.remove(entry.ref)
            }
        }
    }

    private fun playFocused(resume: Boolean) {
        val entry = selected() ?: return
        if (entry.action == "play") openDetails()
        else if (entry.action == "guide" && entry.extra.isNotEmpty()) play(entry.extra, true, entry.title, false)
    }

    fun retryPlayback() {
        val previous = player ?: return
        player = null
        play(previous.contentId, previous.live, previous.title, resume = !previous.live)
    }

    private fun play(contentId: String, live: Boolean, title: String, resume: Boolean) {
        if (contentId.isEmpty()) return
        playbackJob?.cancel()
        playbackJob = scope.launch {
            status = "Requesting playback"
            try {
                val entry = selected()
                player = browse.plan(contentId, resume, live, title).copy(image = entry?.image.orEmpty(), durationMs = entry?.durationMs ?: 0)
                status = ""
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) {
                val code = (error as? ApiException)?.code ?: "PLAYBACK_FAILED"
                if (code == "SIGN_IN_REQUIRED") {
                    gate = Gate.Welcome
                    gateIndex = 0
                    message = "Sign in to play."
                } else status = code
            }
        }
    }

    private fun submitSearch() {
        val text = query.trim()
        if (text.isEmpty()) { status = "Type a title"; return }
        remember()
        stack.add(Frame(Load("search", text), "Search", 2))
        pane = Pane.List
        inspector = 0
        reload()
    }

    private fun openSearch() {
        if (gate != Gate.App) enter(Section.Search) else {
            remember()
            spine = Section.Search.ordinal
            restore(Section.Search)
            pane = Pane.List
        }
    }

    private fun push(load: Load, title: String) {
        remember()
        stack.add(Frame(load, title, 0))
        pane = Pane.List
        inspector = 0
        reload()
    }

    private fun enter(section: Section) {
        gate = Gate.App
        spine = section.ordinal
        memory.remove(section)
        restore(section)
    }

    private fun restore(section: Section) {
        stack.clear()
        val saved = memory[section]
        if (saved.isNullOrEmpty()) stack.add(Frame(section.load, section.label))
        else stack.addAll(saved)
        pane = Pane.Spine
        reload()
    }

    private fun remember() {
        if (stack.isNotEmpty()) memory[section] = stack.toList()
    }

    private fun reload() {
        val current = stack.lastOrNull() ?: return
        job?.cancel()
        moreJob?.cancel()
        loadingMore = false
        browse.cancel()
        val saved = browse.cached(current.load)
        rows = saved
        status = ""
        job = scope.launch {
            try {
                val slice = if (current.load.kind == "search") {
                    com.scotty.paramounttv.catalog.Slice(searchRows(current.load.ref), null)
                } else browse.first(current.load)
                if (stack.lastOrNull()?.load != current.load) return@launch
                rows = slice.items
                val index = current.index.coerceIn(0, (slice.items.size - 1).coerceAtLeast(0))
                if (stack.lastOrNull()?.load == current.load) {
                    stack[stack.lastIndex] = stack.last().copy(index = index, next = slice.next)
                }
                noteCount(slice.items)
                browse.save(current.load, slice.items)
                val decorated = browse.present(current.load.kind, slice.items)
                if (stack.lastOrNull()?.load != current.load) return@launch
                rows = applyArt(rows, decorated)
                browse.save(current.load, rows)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (rows.isNotEmpty()) return@launch
                val code = (error as? ApiException)?.code ?: "REQUEST_FAILED"
                rows = if (code == "SIGN_IN_REQUIRED") listOf(Entry("Sign in to open this", code, "", "sign-in"))
                else listOf(Entry("Try again", code, "", "retry"))
                status = ""
            }
        }
    }

    private fun maybeMore(index: Int) {
        val frame = stack.lastOrNull() ?: return
        val cursor = frame.next ?: return
        if (loadingMore || rows.size - index > 6) return
        loadingMore = true
        val load = frame.load
        moreJob = scope.launch {
            try {
                val slice = browse.more(load, cursor)
                if (stack.lastOrNull()?.load != load) return@launch
                val seen = rows.map { it.action + ":" + it.ref + ":" + it.title }.toSet()
                val extra = slice.items.filter { (it.action + ":" + it.ref + ":" + it.title) !in seen }
                rows = rows + extra
                if (stack.lastOrNull()?.load == load) stack[stack.lastIndex] = stack.last().copy(next = slice.next)
                noteCount(rows)
                val decorated = browse.present(load.kind, extra)
                if (stack.lastOrNull()?.load == load) rows = applyArt(rows, decorated)
                browse.save(load, rows)
            } catch (_: CancellationException) {
            } catch (error: Exception) {
                if (stack.lastOrNull()?.load == load) {
                    rows = rows.filter { it.action != "retry-more" } + Entry("Retry loading more", (error as? ApiException)?.code ?: "REQUEST_FAILED", "", "retry-more")
                    status = "The next page could not be loaded."
                }
            } finally {
                loadingMore = false
            }
        }
    }

    private fun noteCount(loaded: List<Entry>) {
        val counted = loaded.count { it.action != "none" && it.action != "query" && it.action != "submit-search" }
        status = when {
            loaded.isEmpty() -> ""
            loaded.size == 1 && loaded[0].action == "none" -> ""
            else -> "$counted titles"
        }
    }

    private fun applyArt(current: List<Entry>, decorated: List<Entry>): List<Entry> {
        val by = decorated.associateBy { it.action + ":" + it.ref + ":" + it.title }
        return current.map { row ->
            val art = by[row.action + ":" + row.ref + ":" + row.title] ?: return@map row
            if (row.image == art.image && row.backdrop == art.backdrop && row.logo == art.logo) row
            else row.copy(image = art.image.ifEmpty { row.image }, backdrop = art.backdrop.ifEmpty { row.backdrop }, logo = art.logo.ifEmpty { row.logo })
        }
    }

    private suspend fun searchRows(text: String): List<Entry> {
        val results = if (text.isBlank()) emptyList() else browse.first(Load("search", text)).items
        return listOf(
            Entry("Title", text, "", "query"),
            Entry("Search", if (text.isBlank()) "Type a title, then choose Search" else "Results for $text", "", "submit-search"),
        ) + results
    }

    private fun startCode() {
        poll?.cancel()
        job?.cancel()
        moreJob?.cancel()
        browse.cancelAuthentication()
        while (activationChecks.tryReceive().isSuccess) { }
        gate = Gate.Code
        code = ""
        message = ""
        gateIndex = 0
        poll = scope.launch {
            try {
                val started = browse.beginCode()
                code = started.code
                val deadline = SystemClock.elapsedRealtime() + started.ttlMs
                while (true) {
                    withTimeoutOrNull(started.intervalMs) { activationChecks.receive() }
                    if (SystemClock.elapsedRealtime() > deadline) throw ApiException("activation", "ACTIVATION_CODE_EXPIRED", 0)
                    try {
                        if (browse.poll()) { afterLogin(); return@launch }
                        message = "Waiting for confirmation. Choose Check now after activating."
                    } catch (error: CancellationException) { throw error }
                    catch (error: Exception) {
                        if ((error as? ApiException)?.code == "ACTIVATION_CODE_EXPIRED") throw error
                        message = "Could not confirm yet. Retrying; you can also choose Check now."
                        browse.playbackEvent("activation_retry", (error as? ApiException)?.code ?: error.javaClass.simpleName)
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                code = ""
                message = (error as? ApiException)?.code ?: "SIGN_IN_FAILED"
            }
        }
    }

    private fun cancelCode() {
        poll?.cancel()
        browse.cancelAuthentication()
        code = ""
        gate = Gate.Welcome
        message = ""
    }

    private suspend fun afterLogin() {
        // The activation coroutine calls this itself. Canceling it here aborts
        // the suspended profile load before the picker can open.
        poll = null
        code = ""
        if (browse.needsProfilePick()) showProfiles() else enter(Section.Home)
        scope.launch { browse.preload() }
    }

    private suspend fun showProfiles() {
        rows = browse.entries(Load("profiles"))
        gate = Gate.Profiles
        gateIndex = rows.indexOfFirst { it.detail.startsWith("Active") }.coerceAtLeast(0)
    }

    private fun switch(id: String) {
        if (rows.firstOrNull { it.ref == id }?.let { it.extra == "pin" && !it.detail.startsWith("Active") } == true) {
            pinProfile = id; gate = Gate.Pin; gateIndex = 0; message = ""; return
        }
        scope.launch {
            try {
                browse.switchProfile(id)
                memory.clear(); resumePoints.clear(); resumeFailures.clear()
                enter(Section.Home)
            } catch (error: Exception) {
                message = (error as? ApiException)?.code ?: "PROFILE_FAILED"
            }
        }
    }

    fun submitPin(pin: String) {
        scope.launch {
            try {
                browse.switchWithPin(pinProfile, pin)
                pinProfile = ""; memory.clear(); resumePoints.clear(); resumeFailures.clear()
                enter(Section.Home)
            } catch (error: Exception) { message = "PIN could not be verified · ${(error as? ApiException)?.code ?: "REQUEST_FAILED"}" }
        }
    }

    private fun signOut() {
        scope.launch {
            browse.signOut()
            player = null
            memory.clear()
            stack.clear()
            rows = emptyList()
            gate = Gate.Welcome
            gateIndex = 0
            resumePoints.clear(); resumeFailures.clear()
            message = ""
        }
    }

    private fun reading(delta: Int) {
        if (!channelRows() || rows.isEmpty() || stack.isEmpty()) return
        val frame = stack.last()
        stack[stack.lastIndex] = frame.copy(index = (frame.index + delta).coerceIn(0, rows.lastIndex))
    }

    private fun channelRows(): Boolean {
        val kind = stack.lastOrNull()?.load?.kind
        return gate == Gate.App && (kind == "channels" || kind == "guide") && pane != Pane.Spine
    }

    private fun playId(entry: Entry): String = if (entry.action == "guide") entry.extra else entry.ref

    private companion object {
        val OPENS = setOf(
            "show", "group", "movies", "home", "hub", "hub-videos", "season", "episodes",
            "related", "guide", "profiles", "diagnostics", "submit-search", "sign-in", "sign-out", "retry", "profile",
        )
    }
}
