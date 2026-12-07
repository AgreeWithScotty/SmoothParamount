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

enum class Gate { Welcome, Code, Password, Profiles, App }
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
    private val stack = SnapshotStateList<Frame>()
    private val memory = HashMap<Section, List<Frame>>()
    private var job: Job? = null
    private var moreJob: Job? = null
    private var poll: Job? = null
    private var lastBack = 0L
    private var loadingMore = false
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
        }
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
        when (gate) {
            Gate.Code -> cancelCode()
            Gate.Password -> { gate = Gate.Welcome; message = "" }
            Gate.Profiles -> enter(Section.Home)
            Gate.Welcome -> exit()
            Gate.App -> when (pane) {
                Pane.Inspector -> pane = Pane.List
                Pane.List -> if (stack.size > 1) {
                    stack.removeAt(stack.lastIndex)
                    pane = Pane.List
                    reload()
                } else pane = Pane.Spine
                Pane.Spine -> exit()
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
        val names = ArrayList<String>()
        val playable = entry.action == "play" || (entry.action == "guide" && entry.extra.isNotEmpty())
        if (playable) {
            val id = playId(entry)
            if (entry.action != "guide" && entry.extra != "live" && browse.progressOf(id) > 30_000) names.add("Resume")
            names.add(if (entry.extra == "live" || entry.action == "guide") "Watch live" else "Play")
            names.add(if (browse.isSaved(id)) "Remove" else "Save")
        }
        if (entry.action in OPENS) names.add("Open")
        if (entry.action == "show") names.add(if (browse.isSaved(entry.ref)) "Remove" else "Save")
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
        return kind == "settings" || kind == "diagnostics" || kind == "search" || kind == "profiles"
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
        return gate == Gate.App && pane == Pane.List && selected()?.action == "query"
    }

    private fun open(entry: Entry?) {
        if (entry == null) return
        when (entry.action) {
            "play" -> { inspector = 0; pane = Pane.Inspector }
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
            "sign-in" -> { gate = Gate.Welcome; gateIndex = 0; message = "" }
            "sign-out" -> signOut()
            "retry" -> reload()
            "submit-search" -> submitSearch()
            "profile" -> switch(entry.ref)
            "save-show" -> {
                browse.toggleSave(entry.copy(title = pageTitle, action = "show", extra = ""))
                reload()
            }
            else -> Unit
        }
    }

    private fun runAction(name: String) {
        val entry = selected() ?: return
        when (name) {
            "Open" -> open(entry)
            "Play" -> play(playId(entry), false, entry.title, resume = false)
            "Watch live" -> play(playId(entry), true, entry.title, resume = false)
            "Resume" -> play(playId(entry), false, entry.title, resume = true)
            "Save", "Remove" -> {
                val target = if (entry.action == "guide") entry.copy(action = "play", ref = entry.extra, extra = "live", title = entry.title)
                else entry
                status = if (browse.toggleSave(target)) "Saved to My List" else "Removed from My List"
            }
        }
    }

    private fun playFocused(resume: Boolean) {
        val entry = selected() ?: return
        if (entry.action == "play") play(entry.ref, entry.extra == "live", entry.title, resume && entry.extra != "live")
        else if (entry.action == "guide" && entry.extra.isNotEmpty()) play(entry.extra, true, entry.title, false)
    }

    fun retryPlayback() {
        val previous = player ?: return
        player = null
        play(previous.contentId, previous.live, previous.title, resume = !previous.live)
    }

    private fun play(contentId: String, live: Boolean, title: String, resume: Boolean) {
        if (contentId.isEmpty()) return
        scope.launch {
            status = "Requesting playback"
            try {
                player = browse.plan(contentId, resume, live, title)
            } catch (error: Exception) {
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
            } catch (_: Exception) {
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
        browse.cancel()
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
        browse.cancel()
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
    }

    private suspend fun showProfiles() {
        rows = browse.entries(Load("profiles"))
        gate = Gate.Profiles
        gateIndex = rows.indexOfFirst { it.detail == "Active" }.coerceAtLeast(0)
    }

    private fun switch(id: String) {
        scope.launch {
            try {
                browse.switchProfile(id)
                enter(Section.Home)
            } catch (error: Exception) {
                message = (error as? ApiException)?.code ?: "PROFILE_FAILED"
            }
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
