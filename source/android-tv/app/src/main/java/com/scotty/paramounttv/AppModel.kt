package com.scotty.paramounttv

import android.os.SystemClock
import kotlin.math.sign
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
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull

enum class Gate { Welcome, Code, Password, Pin, Profiles, Form, App }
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

private val frameIds = java.util.concurrent.atomic.AtomicLong()
data class Frame(
    val load: Load, val title: String, val index: Int = 0, val next: Int? = null,
    val id: Long = frameIds.incrementAndGet(), val items: List<Entry>? = null,
    val notice: String = "", val scrollIndex: Int = 0, val scrollOffset: Int = 0,
    val searchText: String? = null, val railColumn: Int = 0, val feature: Boolean = true, val railScroll: Map<String, Pair<Int, Int>> = emptyMap(), val railColumns: Map<String, Int> = emptyMap(), val columns: Int = 0,
    val series: SeriesView? = null,
)

data class DiscoveryRail(val category: Entry, val items: List<Entry> = emptyList(), val loaded: Boolean = false, val loading: Boolean = false)

class AppModel(val browse: Browse, private val scope: CoroutineScope, private val exit: () -> Unit = {}) {
    var gate by mutableStateOf(Gate.Welcome)
    var gateIndex by mutableIntStateOf(0)
    var code by mutableStateOf("")
    var message by mutableStateOf("")
    var pane by mutableStateOf(Pane.Spine)
    var spine by mutableIntStateOf(0)
    var rows by mutableStateOf<List<Entry>>(emptyList())
    var status by mutableStateOf("")
    var loading by mutableStateOf(false)
        private set
    var query by mutableStateOf("")
    var player by mutableStateOf<Plan?>(null)
    var playerBack: (() -> Unit)? = null
    var playbackRevision by mutableIntStateOf(0)
        private set
    private var detailEntry by mutableStateOf<Entry?>(null)
    var inspector by mutableIntStateOf(0)
    var detailScrollTick by mutableIntStateOf(0)
        private set
    var keyboard by mutableIntStateOf(0)
    var submitTick by mutableIntStateOf(0)
    var pinSubmitTick by mutableIntStateOf(0)
    var form by mutableStateOf<NativeForm?>(null)
    private var formReturnGate = Gate.App
    private var formReturnPane = Pane.List
    private var formReturnIndex = 0
    private var formJob: Job? = null
    private val formParents = ArrayDeque<Pair<NativeForm, Int>>()
    private var profileRevision = 0
    var nextEpisode by mutableStateOf<Entry?>(null)
        private set
    var nextEpisodeState by mutableStateOf("")
        private set
    private var nextEpisodeLoad: Load? = null
    private var nextEpisodeRows: List<Entry> = emptyList()
    private var playbackEntry: Entry? = null
    private var playbackLoad: Load? = null
    private var nextEpisodeJob: Job? = null
    private var pinProfile = ""
    private var pinReturnIndex = 0
    var profilesFailed by mutableStateOf(false)
        private set
    var reportAction by mutableStateOf("")
    private var okHeld: Job? = null
    private var longOk = false
    private var okPressEligible = false
    private var okDown = false
    private var okTarget: List<Any?>? = null
    private val resumePoints = androidx.compose.runtime.mutableStateMapOf<String, Long>()
    private val resumeFailures = androidx.compose.runtime.mutableStateMapOf<String, Boolean>()
    private val resumeChecking = androidx.compose.runtime.mutableStateMapOf<String, Boolean>()
    private val stack = SnapshotStateList<Frame>()
    private val memory = HashMap<Section, List<Frame>>()
    private var job: Job? = null
    private var moreJob: Job? = null
    private var poll: Job? = null
    private var loadingMore = false
    private var playbackJob: Job? = null
    private var playbackRequest = 0L
    private var seriesJob: Job? = null
    private var relatedJob: Job? = null
    private var seriesRequest = 0L
    private var authJob: Job? = null
    private var profileJob: Job? = null
    private var loadRevision = 0L
    private var welcomeFromApp = false
    private var welcomeReturnPane = Pane.List
    private var profilesFromApp = false
    private var profilesReturnPane = Pane.List
    var menuFocusRevision by mutableIntStateOf(0)
        private set
    var gridColumns: Int
        get() = stack.lastOrNull()?.columns?.takeIf { it > 0 } ?: when(pageKind) {
            "diagnostics" -> 1
            "settings", "account", "subscription", "devices", "help", "guide" -> 2
            "episodes", "history", "progress" -> 4
            "show", "profiles", "manage-profiles", "channels", "sports" -> 4
            else -> if(pageKind == "search" || rows.any { it.action in setOf("show", "play") }) 7 else 4
        }
        set(value) {
            if(stack.isNotEmpty() && value > 0 && stack.last().columns != value) stack[stack.lastIndex] = stack.last().copy(columns = value)
        }
    var discoveryRails by mutableStateOf<List<DiscoveryRail>>(emptyList())
        private set
    private var discoveryKey = ""
    private var discoveryJob: Job? = null
    val discovery: Boolean get() = gate == Gate.App && pageKind == "home"
    val discoveryColumn: Int get() = stack.lastOrNull()?.railColumn ?: 0
    val discoveryFeature: Boolean get() = discovery && stack.lastOrNull()?.feature == true
    private var saving: Job? = null
    private val activationChecks = Channel<Unit>(Channel.CONFLATED)

    val section: Section get() = Section.entries[spine]
    val listIndex: Int get() = stack.lastOrNull()?.index ?: 0
    val pageTitle: String get() = stack.lastOrNull()?.title ?: section.label
    val pageKind: String get() = stack.lastOrNull()?.load?.kind.orEmpty()
    val seriesTitle: String get() = stack.lastOrNull { it.load.kind == "show" }?.title.orEmpty()
    val pageId: Long get() = stack.lastOrNull()?.id ?: 0
    val scrollIndex: Int get() = stack.lastOrNull()?.scrollIndex ?: 0
    val scrollOffset: Int get() = stack.lastOrNull()?.scrollOffset ?: 0
    val seriesView: SeriesView? get() = stack.lastOrNull()?.series?.takeIf { pageKind == "show" }
    private fun seriesUpdate(change: (SeriesView) -> SeriesView) {
        val frame = stack.lastOrNull() ?: return
        val current = frame.series ?: return
        stack[stack.lastIndex] = frame.copy(series = change(current))
    }

    fun rememberSeriesRail(id: Long, area: SeriesArea, key: String, index: Int, offset: Int) {
        val view = seriesView ?: return
        if(pageId != id || gate != Gate.App) return
        val value = index to offset
        when(area) {
            SeriesArea.Tabs -> if(view.tabScroll != value) seriesUpdate { it.copy(tabScroll = value) }
            SeriesArea.Episodes -> if(view.key == key && view.episodes.scroll != value) seriesUpdate { it.copy(pages = it.pages + (key to it.episodes.copy(scroll = value))) }
            SeriesArea.Related -> if(view.relatedScroll != value) seriesUpdate { it.copy(relatedScroll = value) }
            else -> Unit
        }
    }

    /** Series-specific controls are rows of actions, tabs, episodes and recommendations. */
    private fun prepareSeries() {
        if(pageKind != "show" || stack.isEmpty()) return
        val frame = stack.last()
        val prior = frame.series ?: SeriesView(Entry(frame.title, action="show", ref=frame.load.ref))
        val about = rows.firstOrNull { it.action == "none" && it.detail.isNotBlank() }
        val art = rows.firstOrNull { it.logo.isNotBlank() || it.backdrop.isNotBlank() }
        val tabs = rows.filter { it.action in setOf("season", "episodes") }
        val previousTab = prior.tabs.getOrNull(prior.tab)
        val tab = tabs.indexOfFirst { it.ref == previousTab?.ref && it.extra == previousTab?.extra }.takeIf { it >= 0 } ?: prior.tab.coerceIn(0, tabs.lastIndex.coerceAtLeast(0))
        val show = prior.show.copy(detail = about?.detail?.ifBlank { prior.show.detail } ?: prior.show.detail,
            synopsis = about?.detail?.ifBlank { prior.show.synopsis } ?: prior.show.synopsis,
            logo = art?.logo?.ifBlank { prior.show.logo } ?: prior.show.logo,
            backdrop = art?.backdrop?.ifBlank { prior.show.backdrop } ?: prior.show.backdrop)
        stack[stack.lastIndex] = frame.copy(series = prior.copy(show = show, tabs = tabs, tab = tab, relatedSource = rows.firstOrNull { it.action == "related" }))
        ensureSeriesData()
    }

    fun ensureSeriesData() {
        val view = seriesView ?: return
        if(view.tabs.isNotEmpty() && !view.episodes.loaded && seriesJob?.isActive != true) loadSeriesEpisodes()
        if(view.relatedSource != null && !view.relatedLoaded && relatedJob?.isActive != true) loadSeriesRelated()
    }

    private fun loadSeriesEpisodes(more: Boolean = false) {
        val view = seriesView ?: return
        val load = view.load ?: return
        val id = pageId
        val key = view.key
        val previous = view.episodes
        val cursor = if(more) previous.next ?: return else null
        seriesJob?.cancel()
        val request = ++seriesRequest
        val cached = if(more) previous.rows else browse.cached(load).ifEmpty { previous.rows }.filter { it.action != "series-retry" }
        seriesUpdate { it.copy(pages = it.pages + (key to previous.copy(rows = cached, loading = true, error = ""))) }
        seriesJob = scope.launch {
            try {
                val slice = if(cursor == null) browse.first(load) else browse.more(load, cursor)
                if(!isActive || pageId != id || request != seriesRequest || seriesView?.key != key) return@launch
                val items = slice.items.map { it.copy(seriesId = it.seriesId.ifBlank { view.show.ref }, seasonNumber = it.seasonNumber.takeIf { n -> n > 0 } ?: load.extra.toIntOrNull() ?: 0) }
                val combined = (if(more) cached + items else items).distinctBy { it.action + ":" + it.ref }
                val current = browse.seriesCurrent(view.show)?.takeUnless { browse.viewing(it).completed }
                val index = if(!previous.loaded && !more && current != null) combined.indexOfFirst { it.ref == current.ref }.takeIf { it >= 0 } ?: 0 else previous.index.coerceIn(0, combined.lastIndex.coerceAtLeast(0))
                seriesUpdate { it.copy(pages = it.pages + (key to SeriesEpisodes(combined, index, slice.next, loaded = true, scroll = previous.scroll))) }
                browse.save(load, combined)
            } catch(error: CancellationException) { throw error }
            catch(error: Exception) {
                if(!isActive || pageId != id || request != seriesRequest || seriesView?.key != key) return@launch
                val signIn = (error as? ApiException)?.http == 401 || (error as? ApiException)?.code == "SIGN_IN_REQUIRED"
                val message = userMessage(error)
                seriesUpdate { current ->
                    val old = current.episodes
                    val kept = old.rows.filter { it.action != "series-retry" }
                    val retry = if(kept.isNotEmpty()) kept + Entry(if(signIn) "Sign in again" else "Try again", message, action="series-retry") else kept
                    current.copy(pages = current.pages + (key to old.copy(rows = retry, loaded = true, loading = false, error = message, signIn = signIn)))
                }
            }
        }
    }

    private fun loadSeriesRelated() {
        val view = seriesView ?: return
        val source = view.relatedSource ?: return
        val id = pageId
        relatedJob?.cancel()
        seriesUpdate { it.copy(relatedLoading = true) }
        relatedJob = scope.launch {
            try {
                val load = Load("related", source.ref)
                val page = browse.first(load)
                val items = browse.present("related", page.items)
                if(!isActive || pageId != id) return@launch
                seriesUpdate { it.copy(related = items, relatedLoaded = true, relatedLoading = false, relatedIndex = it.relatedIndex.coerceIn(0, items.lastIndex.coerceAtLeast(0))) }
            } catch(error: CancellationException) { throw error }
            catch(error: Exception) {
                if(isActive && pageId == id) seriesUpdate { it.copy(related = listOf(Entry("Try again", userMessage(error), action="series-related-retry")), relatedLoaded = true, relatedLoading = false) }
            }
        }
    }

    fun seriesPrimary(): Entry? {
        val view = seriesView ?: return null
        return browse.seriesCurrent(view.show)?.takeUnless { browse.viewing(it).completed }
            ?: view.episodes.rows.firstOrNull { it.action == "play" }
    }

    fun chooseSeriesTab(index: Int) {
        val view = seriesView ?: return
        if(index !in view.tabs.indices) return
        pane = Pane.List
        seriesUpdate { it.copy(tab = index, area = SeriesArea.Tabs) }
        if(index != view.tab) { seriesJob?.cancel(); seriesRequest++ }
        ensureSeriesData()
    }
    fun chooseSeriesEpisode(index: Int) {
        val view = seriesView ?: return
        if(view.episodes.rows.isEmpty()) { seriesUpdate { it.copy(area = SeriesArea.Episodes) }; seriesActivate(); return }
        if(index !in view.episodes.rows.indices) return
        pane = Pane.List
        seriesUpdate { it.copy(area = SeriesArea.Episodes, pages = it.pages + (it.key to it.episodes.copy(index = index))) }
        seriesActivate()
    }
    fun chooseSeriesRelated(index: Int) {
        if(index !in (seriesView?.related?.indices ?: return)) return
        pane = Pane.List; seriesUpdate { it.copy(area = SeriesArea.Related, relatedIndex = index) }; seriesActivate()
    }
    fun chooseSeriesAction(index: Int) {
        pane = Pane.List; seriesUpdate { it.copy(area = SeriesArea.Actions, action = index.coerceIn(0, 2)) }; seriesActivate()
    }

    private fun seriesHorizontal(delta: Int) {
        val view = seriesView ?: return
        val at = when(view.area) { SeriesArea.Actions -> view.action; SeriesArea.Tabs -> view.tab; SeriesArea.Episodes -> view.episodes.index; SeriesArea.Related -> view.relatedIndex }
        if(delta < 0 && at == 0) { pane = Pane.Spine; return }
        when(view.area) {
            SeriesArea.Actions -> seriesUpdate { it.copy(action = (it.action + delta).coerceIn(0, 2)) }
            SeriesArea.Tabs -> chooseSeriesTab((at + delta).coerceIn(0, view.tabs.lastIndex.coerceAtLeast(0)))
            SeriesArea.Episodes -> {
                val index = (at + delta).coerceIn(0, view.episodes.rows.lastIndex.coerceAtLeast(0))
                seriesUpdate { it.copy(pages = it.pages + (it.key to it.episodes.copy(index = index))) }
                if(index >= view.episodes.rows.size - 4 && view.episodes.next != null && seriesJob?.isActive != true) loadSeriesEpisodes(more = true)
            }
            SeriesArea.Related -> seriesUpdate { it.copy(relatedIndex = (it.relatedIndex + delta).coerceIn(0, it.related.lastIndex.coerceAtLeast(0))) }
        }
    }

    private fun seriesVertical(delta: Int) {
        val view = seriesView ?: return
        val area = when(view.area) {
            SeriesArea.Actions -> if(delta > 0) SeriesArea.Tabs else SeriesArea.Actions
            SeriesArea.Tabs -> if(delta < 0) SeriesArea.Actions else SeriesArea.Episodes
            SeriesArea.Episodes -> if(delta < 0) SeriesArea.Tabs else if(view.related.isNotEmpty()) SeriesArea.Related else SeriesArea.Episodes
            SeriesArea.Related -> if(delta < 0) SeriesArea.Episodes else SeriesArea.Related
        }
        seriesUpdate { it.copy(area = area) }; ensureSeriesData()
    }

    private fun seriesActivate() {
        val view = seriesView ?: return
        if(view.tabs.isEmpty()) { rows.firstOrNull { it.action in setOf("retry", "sign-in") }?.let { open(it) }; return }
        when(view.area) {
            SeriesArea.Actions -> if(view.action == 2) {
                detailEntry = (rows.firstOrNull { it.action == "none" } ?: view.show.copy(action = "none")).copy(title = view.show.title, logo = view.show.logo, backdrop = view.show.backdrop, synopsis = view.show.description())
                pane = Pane.Inspector; inspector = 0
            } else if(view.action == 1) save(view.show) else {
                val episode = seriesPrimary()
                if(episode == null) { seriesUpdate { it.copy(area = SeriesArea.Episodes) }; ensureSeriesData() }
                else {
                    playbackLoad = view.tabs.firstOrNull { it.extra.toIntOrNull() == episode.seasonNumber }?.let { Load("episodes", it.ref, it.extra) }
                    play(episode.ref, false, episode.title, resume = !browse.viewing(episode).completed, source = episode)
                }
            }
            SeriesArea.Tabs -> { seriesUpdate { it.copy(area = SeriesArea.Episodes) }; ensureSeriesData() }
            SeriesArea.Episodes -> if(view.selected()?.action == "series-retry" || view.episodes.rows.isEmpty() && view.episodes.error.isNotBlank()) {
                if(view.episodes.signIn) beginSignIn() else loadSeriesEpisodes(more = view.episodes.next != null && view.episodes.rows.isNotEmpty())
            } else view.selected()?.let { open(it) }
            SeriesArea.Related -> if(view.selected()?.action == "series-related-retry") loadSeriesRelated() else open(view.selected())
        }
    }

    private fun currentEpisodeLoad(): Load? = seriesView?.takeIf { it.area == SeriesArea.Episodes }?.load
        ?: stack.lastOrNull()?.load?.takeIf { it.kind == "episodes" }

    fun rememberScroll(id: Long, index: Int, offset: Int) {
        if (gate != Gate.App || pageId != id || stack.isEmpty()) return
        val current = stack.last()
        if (current.scrollIndex != index || current.scrollOffset != offset)
            stack[stack.lastIndex] = current.copy(scrollIndex = index, scrollOffset = offset)
    }

    /** Called before the first frame. A stored session opens Home with the last cached rows. */
    fun prime(openHistory: Boolean = false) {
        if (!browse.hasStoredSession()) return
        gate = Gate.App
        pane = Pane.List
        spine = if(openHistory) Section.Settings.ordinal else Section.Home.ordinal
        stack.clear()
        val initial = if(openHistory) Load("history") else Section.Home.load
        stack.add(Frame(initial, if(openHistory) "Viewing history" else Section.Home.label))
        val saved = browse.cached(initial)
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
                okDown = true
                okTarget = activationTarget()
                longOk = false
                okPressEligible = gate == Gate.App && pane == Pane.List && selected()?.action in listOf("play", "show") && (seriesView == null || seriesView?.area in setOf(SeriesArea.Episodes, SeriesArea.Related))
                okHeld?.cancel()
                if (okPressEligible) {
                    val target = okTarget
                    okHeld = scope.launch { delay(500); if(okDown && target == activationTarget()) { longOk = true; openDetails() } }
                }
            } else if (event.action == android.view.KeyEvent.ACTION_UP) {
                okHeld?.cancel()
                if (!okDown || event.isCanceled || !longOk && okTarget != activationTarget()) { okDown = false; okTarget = null; return true }
                okDown = false
                if (!longOk && okPressEligible && event.eventTime - event.downTime >= 500) { longOk = true; openDetails() }
                if (!longOk) activate()
                longOk = false
                okTarget = null
            }
            return true
        }
        if (event.action != android.view.KeyEvent.ACTION_DOWN) return false
        okHeld?.cancel(); okDown = false
        return onKey(key, event.repeatCount)
    }

    fun onKey(key: Key, repeat: Int): Boolean {
        if (player != null) return false
        return when (key) {
            Key.DirectionDown -> { move(1); true }
            Key.DirectionUp -> { move(-1); true }
            Key.DirectionLeft -> { left(); true }
            Key.DirectionRight -> { right(); true }
            Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { activate(); true }
            Key.MediaPlay, Key.MediaPlayPause -> { if(repeat == 0) playFocused(resume = true); true }
            Key.Search -> { if(repeat == 0) openSearch(); true }
            Key.ChannelUp -> { reading(-1); channelRows() }
            Key.ChannelDown -> { reading(1); channelRows() }
            Key.Back -> { if(repeat == 0) back(); true }
            else -> false
        }
    }

    private fun activationTarget(): List<Any?> {
        val entry = if(gate == Gate.Profiles) rows.getOrNull(gateIndex) else selected()
        return when(gate) {
            Gate.App -> if(pane == Pane.Spine) listOf(gate, pane, spine) else if(pane == Pane.Inspector)
                listOf(gate, pane, pageId, entry?.ref, actionsFor(entry).getOrNull(inspector))
                else listOf(gate, pane, pageId, entry?.action, entry?.ref, entry?.extra, entry?.title, discoveryFeature, seriesView?.focusToken)
            Gate.Profiles -> listOf(gate, gateIndex, entry?.ref, profilesFailed)
            Gate.Form -> listOf(gate, form, gateIndex)
            else -> listOf(gate, gateIndex)
        }
    }

    fun back() {
        okHeld?.cancel(); okPressEligible = false; okDown = false; longOk = false
        if(keyboard > 0) { keyboard = 0; return }
        if (player != null) { playerBack?.invoke() ?: run { player = null }; return }
        if (playbackJob?.isActive == true) { playbackRequest++; playbackJob?.cancel(); nextEpisodeJob?.cancel(); browse.cancel(); status = ""; return }
        when (gate) {
            Gate.Code -> cancelCode()
            Gate.Password -> closePassword()
            Gate.Form -> closeForm()
            Gate.Pin -> cancelPin()
            Gate.Profiles -> closeProfiles()
            Gate.Welcome -> if (welcomeFromApp && stack.isNotEmpty()) {
                welcomeFromApp = false; gate = Gate.App; pane = welcomeReturnPane
                showFrame()
            } else exit()
            Gate.App -> when {
                pane == Pane.Inspector -> { pane = Pane.List; detailEntry = null; status = "" }
                seriesView?.area in setOf(SeriesArea.Episodes, SeriesArea.Related) -> { pane = Pane.List; seriesUpdate { it.copy(area = SeriesArea.Tabs) } }
                stack.size > 1 -> {
                    if(pageKind == "search" && stack[stack.lastIndex - 1].load.kind == "search") {
                        val parent = stack[stack.lastIndex - 1]
                        stack[stack.lastIndex - 1] = parent.copy(searchText = query)
                    }
                    stopLoads()
                    stack.removeAt(stack.lastIndex)
                    pane = Pane.List; inspector = 0
                    showFrame()
                    remember()
                }
                pane == Pane.List -> { pane = Pane.Spine; menuFocusRevision++ }
                section != Section.Home -> {
                    remember()
                    val home = memory[Section.Home]?.firstOrNull() ?: Frame(Section.Home.load, Section.Home.label)
                    stopLoads(); spine = Section.Home.ordinal
                    stack.clear(); stack.add(home); pane = Pane.Spine
                    showFrame(); menuFocusRevision++
                }
                else -> exit()
            }
        }
    }

    fun submitPassword(email: String, password: String) {
        authJob?.cancel()
        authJob = scope.launch {
            message = ""
            try {
                browse.password(email, password)
                if(!isActive || gate != Gate.Password) return@launch
                afterLogin()
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) {
                if(isActive && gate == Gate.Password) message = (error as? ApiException)?.code ?: "SIGN_IN_FAILED"
            }
        }
    }

    fun actionsFor(entry: Entry?): List<String> {
        if (entry == null) return emptyList()
        if(entry.action == "none") return listOf("Cancel")
        if (resumeChecking[entry.ref] == true) return listOf("Cancel")
        val names = ArrayList<String>()
        val libraryId = if (entry.episodeNumber > 0 && entry.seriesId.isNotBlank()) entry.seriesId else playId(entry)
        val playable = entry.action == "play" || (entry.action == "guide" && entry.extra.isNotEmpty())
        if (playable) {
            val id = playId(entry)
            val completed = browse.viewing(entry).completed
            val resume = !completed && (resumePoints[id] ?: browse.progressOf(id)) > 0
            if (entry.action != "guide" && entry.extra != "live" && resume) names.add("Resume")
            names.add(if (entry.extra == "live" || entry.action == "guide") "Watch live" else if (completed) "Play again" else if (resume || resumeFailures[id] == true) "Start over" else "Play")
            if (resumeFailures[id] == true) names.add("Retry progress")
            if(entry.action == "play" && entry.extra != "live" && !completed) names.add("Mark watched")
            names.add(if (browse.isSaved(libraryId)) "Remove from My List" else "Add to My List")
        }
        if (entry.action in OPENS) names.add("Open")
        if (entry.action == "show" && browse.seriesCurrent(entry)?.let { !browse.viewing(it).completed } == true) names.add(0, "Resume episode")
        if (entry.action == "show") names.add(if (browse.isSaved(entry.ref)) "Remove from My List" else "Add to My List")
        return names
    }

    fun selected(): Entry? = if (gate == Gate.App && pane == Pane.Inspector && detailEntry != null) detailEntry
        else if(gate == Gate.App && seriesView != null) seriesView?.selected() ?: rows.firstOrNull { it.action in setOf("retry", "sign-in") }
        else if (discovery) discoveryRails.getOrNull(listIndex)?.items?.getOrNull(discoveryColumn) ?: rows.getOrNull(listIndex)
        else rows.getOrNull(if (gate == Gate.Profiles) gateIndex else listIndex)

    fun prepareDiscovery() {
        if (!discovery) return
        val categories = rows.filter { it.action == "home" }
        val key = "$profileRevision:${browse.signedIn}:" + categories.joinToString("|") { it.ref + it.extra }
        if (key != discoveryKey) {
            val previous = if(discoveryKey.startsWith("$profileRevision:${browse.signedIn}:")) discoveryRails else emptyList()
            discoveryJob?.cancel(); discoveryJob = null; discoveryKey = key
            discoveryRails = categories.map { category ->
                previous.firstOrNull { it.category.ref == category.ref && it.category.extra == category.extra }?.copy(category = category, loading = false)
                    ?: DiscoveryRail(category, browse.cached(Load("home-open", category.ref, category.extra)).take(12), loaded = false)
            }
        }
        if (discoveryJob?.isActive == true || categories.isEmpty()) return
        val wanted = (listOf(listIndex, listIndex + 1, 0) + (0..minOf(2, categories.lastIndex))).distinct()
            .filter { it in discoveryRails.indices && !discoveryRails[it].loaded }
        if (wanted.isEmpty()) return
        val expected = discoveryKey
        val generation = loadRevision
        discoveryJob = scope.launch {
            try {
                for (index in wanted) {
                    if (!discovery || expected != discoveryKey || generation != loadRevision) break
                    val rail = discoveryRails.getOrNull(index) ?: continue
                    discoveryRails = discoveryRails.toMutableList().also { it[index] = rail.copy(loading = true) }
                    val load = Load("home-open", rail.category.ref, rail.category.extra)
                    try {
                        val page = browse.first(load)
                        if (!discovery || expected != discoveryKey || generation != loadRevision) break
                        browse.save(load, page.items)
                        val cards = page.items.take(12) + rail.category.copy(title = "See all", detail = rail.category.title)
                        discoveryRails = discoveryRails.toMutableList().also { it[index] = rail.copy(items = cards, loaded = true) }
                        browse.playbackEvent("discovery_rail", "success row=$index items=${page.items.size}")
                    } catch (error: CancellationException) {
                        browse.playbackEvent("discovery_rail", "cancelled row=$index"); throw error
                    } catch (error: Exception) {
                        if (!discovery || expected != discoveryKey || generation != loadRevision) break
                        val signIn = (error as? ApiException)?.code in setOf("SIGN_IN_REQUIRED", "AUTHENTICATED_ACCOUNT_NOT_RETURNED")
                        val failure = Entry(if(signIn) "Sign in to explore" else "Try this row again", userMessage(error), action = if(signIn) "sign-in" else "discovery-retry", ref = index.toString())
                        discoveryRails = discoveryRails.toMutableList().also { it[index] = rail.copy(items = rail.items + failure, loaded = true) }
                        browse.playbackEvent("discovery_rail", "failed row=$index code=${(error as? ApiException)?.code ?: error.javaClass.simpleName}")
                    }
                }
            } finally {
                if (expected == discoveryKey && generation == loadRevision) {
                    discoveryRails = discoveryRails.map { it.copy(loading = false) }
                    discoveryJob = null
                    if(discovery && coroutineContext.isActive) prepareDiscovery()
                }
            }
        }
    }

    fun discoveryViewport(key: String): Pair<Int, Int> = stack.lastOrNull()?.railScroll?.get(key) ?: (0 to 0)

    fun rememberDiscoveryScroll(page: Long, key: String, index: Int, offset: Int) {
        if(!discovery || pageId != page || stack.isEmpty()) return
        val frame = stack.last()
        val value = index to offset
        if(frame.railScroll[key] != value) stack[stack.lastIndex] = frame.copy(railScroll = frame.railScroll + (key to value))
    }

    fun chooseDiscovery(rail: Int, column: Int, feature: Boolean = false) {
        if(!discovery || stack.isEmpty()) return
        val items = discoveryRails.getOrNull(rail)?.items ?: return
        if(column !in items.indices) return
        stack[stack.lastIndex] = stack.last().copy(index = rail, railColumn = column, feature = feature)
        pane = Pane.List
        if(selected()?.action == "play") openDetails() else open(selected())
    }

    private fun moveDiscovery(delta: Int) {
        if(stack.isEmpty() || discoveryRails.isEmpty()) return
        val frame = stack.last()
        if(frame.feature) { if(delta > 0) stack[stack.lastIndex] = frame.copy(feature = false); return }
        if(delta < 0 && frame.index == 0) { stack[stack.lastIndex] = frame.copy(feature = true); return }
        val rail = (frame.index + delta).coerceIn(0, discoveryRails.lastIndex)
        val positions = frame.railColumns + (discoveryRails[frame.index].category.ref to frame.railColumn)
        val column = (positions[discoveryRails[rail].category.ref] ?: 0).coerceAtMost((discoveryRails[rail].items.size - 1).coerceAtLeast(0))
        stack[stack.lastIndex] = frame.copy(index = rail, railColumn = column, feature = false, railColumns = positions)
        maybeMore(rail); prepareDiscovery()
    }

    private fun nudgeDiscovery(delta: Int) {
        if(stack.isEmpty()) return
        val frame = stack.last()
        if(delta < 0 && (frame.feature || frame.railColumn == 0)) { pane = Pane.Spine; return }
        if(frame.feature) return
        val count = discoveryRails.getOrNull(frame.index)?.items?.size ?: 0
        stack[stack.lastIndex] = frame.copy(railColumn = (frame.railColumn + delta).coerceIn(0, (count - 1).coerceAtLeast(0)))
    }

    fun chooseSection(index: Int) {
        if (index !in Section.entries.indices || gate != Gate.App) return
        remember(); spine = index; restore(Section.entries[index])
    }

    fun chooseRow(index: Int) {
        if (index !in rows.indices || stack.isEmpty()) return
        if(seriesView != null) {
            val entry = rows[index]
            val at = seriesView!!.tabs.indexOfFirst { it.ref == entry.ref && it.extra == entry.extra && it.action == entry.action }
            if(at >= 0) { chooseSeriesTab(at); seriesActivate(); return }
        }
        stack[stack.lastIndex] = stack.last().copy(index = index)
        pane = Pane.List; inspector = 0; maybeMore(index)
        open(selected())
    }

    fun chooseInspector(index: Int) {
        inspector = index
        pane = Pane.Inspector
        actionsFor(selected()).getOrNull(index)?.let { runAction(it) }
    }

    fun chooseGate(index: Int) {
        if(gate == Gate.App || player != null) return
        gateIndex = index
        activate()
    }

    private fun move(delta: Int) {
        when (gate) {
            Gate.Welcome -> gateIndex = (gateIndex + delta).coerceIn(0, 4)
            Gate.Code -> gateIndex = (gateIndex + delta).coerceIn(0, 2)
            Gate.Password -> gateIndex = (gateIndex + delta).coerceIn(0, 3)
            Gate.Pin -> gateIndex = (gateIndex + delta).coerceIn(0, 2)
            Gate.Form -> gateIndex = (gateIndex + delta).coerceIn(0, (form?.fields?.size ?: 0) + 1)
            Gate.Profiles -> Unit
            Gate.App -> when (pane) {
                Pane.Spine -> moveSpine(delta)
                Pane.Inspector -> detailScrollTick += delta
                Pane.List -> if(seriesView != null) seriesVertical(delta) else if(discovery) moveDiscovery(delta) else moveList(delta)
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
        return kind == "diagnostics"
    }

    private fun moveList(delta: Int) {
        if (rows.isEmpty() || stack.isEmpty()) return
        val frame = stack.last()
        if(pageKind == "search") {
            val next = when {
                frame.index < 2 && delta < 0 -> frame.index
                frame.index < 2 && rows.size > 2 -> (2 + if(frame.index == 1) gridColumns - 1 else 0).coerceAtMost(rows.lastIndex)
                frame.index < 2 -> frame.index
                delta < 0 && frame.index - 2 < gridColumns -> if((frame.index - 2) % gridColumns == gridColumns - 1) 1 else 0
                delta > 0 && (frame.index - 2) / gridColumns == (rows.lastIndex - 2) / gridColumns -> frame.index
                delta > 0 && frame.index + gridColumns > rows.lastIndex -> frame.index
                else -> (frame.index + delta.sign * gridColumns).coerceIn(2, rows.lastIndex)
            }
            stack[stack.lastIndex] = frame.copy(index = next)
            return
        }
        val step = if (linearPage()) delta else delta.sign * gridColumns
        if (step < 0 && (linearPage() && frame.index == 0 || !linearPage() && frame.index < gridColumns)) {
            return
        }
        if (step > 0 && !linearPage() && frame.index / gridColumns == rows.lastIndex / gridColumns) return
        if(step > 0 && !linearPage() && frame.index + step > rows.lastIndex) return
        val next = (frame.index + step).coerceIn(0, rows.lastIndex)
        stack[stack.lastIndex] = frame.copy(index = next)
        inspector = 0
        maybeMore(next)
    }

    private fun nudge(direction: com.scotty.paramounttv.catalog.Direction) {
        if (rows.isEmpty() || stack.isEmpty() || pane != Pane.List || linearPage()) return
        val frame = stack.last()
        if(pageKind == "search" && frame.index < 2) {
            if(direction == com.scotty.paramounttv.catalog.Direction.Left && frame.index == 0) pane = Pane.Spine
            else stack[stack.lastIndex] = frame.copy(index = if(direction == com.scotty.paramounttv.catalog.Direction.Left) 0 else 1)
            return
        }
        val offset = if(pageKind == "search") 2 else 0
        val column = (frame.index - offset) % gridColumns
        if (direction == com.scotty.paramounttv.catalog.Direction.Left && column == 0) { pane = Pane.Spine; return }
        val next = when (direction) {
            com.scotty.paramounttv.catalog.Direction.Left -> if (column > 0) frame.index - 1 else frame.index
            com.scotty.paramounttv.catalog.Direction.Right -> if (column < gridColumns - 1 && frame.index < rows.lastIndex) frame.index + 1 else frame.index
            else -> frame.index
        }
        if (next != frame.index) {
            stack[stack.lastIndex] = frame.copy(index = next)
            inspector = 0
            maybeMore(next)
        }
    }

    private fun left() {
        if (gate == Gate.Form) { changeFormOption(-1); return }
        if(gate == Gate.Profiles) { gateIndex = (gateIndex - 1).coerceAtLeast(0); return }
        if (gate != Gate.App) return
        when (pane) {
            Pane.Spine -> Unit
            Pane.List -> if(seriesView != null) seriesHorizontal(-1) else if(rows.isEmpty()) pane = Pane.Spine else if(discovery) nudgeDiscovery(-1) else if(linearPage()) pane = Pane.Spine else nudge(com.scotty.paramounttv.catalog.Direction.Left)
            Pane.Inspector -> inspector = (inspector - 1).coerceAtLeast(0)
        }
    }

    private fun right() {
        if (gate == Gate.Form) { changeFormOption(1); return }
        if(gate == Gate.Profiles) { gateIndex = (gateIndex + 1).coerceAtMost(if(profilesFailed && rows.isEmpty()) 1 else rows.lastIndex.coerceAtLeast(0)); return }
        if (gate != Gate.App) return
        when (pane) {
            Pane.Spine -> if(rows.isNotEmpty()) pane = Pane.List
            Pane.List -> if(seriesView != null) seriesHorizontal(1) else if(discovery) nudgeDiscovery(1) else nudge(com.scotty.paramounttv.catalog.Direction.Right)
            Pane.Inspector -> inspector = (inspector + 1).coerceAtMost((actionsFor(selected()).size - 1).coerceAtLeast(0))
        }
    }

    private fun activate() {
        if (wantsKeyboard()) { keyboard += 1; return }
        when (gate) {
            Gate.Welcome -> when (gateIndex) {
                0 -> startCode()
                1 -> { gate = Gate.Password; gateIndex = 0; keyboard = 0; submitTick = 0; message = "" }
                2 -> enter(Section.Home)
                3 -> createAccountForm()
                4 -> recoveryForm()
            }
            Gate.Code -> when (gateIndex) {
                0 -> activationChecks.trySend(Unit).let { }
                1 -> cancelCode()
                else -> startCode()
            }
            Gate.Password -> when (gateIndex) {
                2 -> submitTick += 1
                3 -> closePassword()
                else -> Unit
            }
            Gate.Pin -> when (gateIndex) { 1 -> pinSubmitTick++; 2 -> cancelPin() }
            Gate.Form -> {
                val current = form ?: return
                if (current.busy) { if(gateIndex == current.fields.size + 1) closeForm(); return }
                if (gateIndex < current.fields.size) {
                    if (current.fields[gateIndex].options.isNotEmpty()) changeFormOption(1) else keyboard++
                } else if (gateIndex == current.fields.size) submitForm() else closeForm()
            }
            Gate.Profiles -> if(profilesFailed && rows.isEmpty()) { if(gateIndex == 0) loadProfiles() else closeProfiles() } else selected()?.let { switch(it.ref) }
            Gate.App -> when (pane) {
                Pane.Spine -> if (rows.isNotEmpty()) pane = Pane.List
                Pane.List -> if(seriesView != null) seriesActivate() else if(discovery && selected()?.action == "play") openDetails() else open(selected())
                Pane.Inspector -> actionsFor(selected()).getOrNull(inspector)?.let { runAction(it) }
            }
        }
    }

    private fun wantsKeyboard(): Boolean {
        if (gate == Gate.Password && gateIndex <= 1) return true
        if (gate == Gate.Pin && gateIndex == 0) return true
        if (gate == Gate.Form) return form?.busy != true && form?.fields?.getOrNull(gateIndex)?.let { it.options.isEmpty() } == true
        return gate == Gate.App && pane == Pane.List && selected()?.action == "query"
    }

    private fun open(entry: Entry?) {
        if (entry == null) return
        when (entry.action) {
            "none" -> if(pageKind == "show" && entry.detail.isNotBlank()) openDetails()
            "play" -> openDetails()
            "guide" -> push(Load("guide", entry.ref), entry.title + " guide")
            "show" -> push(Load("show", entry.ref), entry.title, entry)
            "group" -> push(Load("group", entry.ref), entry.title)
            "movies" -> push(Load("movies", entry.ref), entry.title.ifBlank { "Movies" })
            "home" -> push(Load("home-open", entry.ref, entry.extra), entry.title)
            "hub" -> push(Load("hub", entry.ref), entry.title)
            "hub-videos" -> push(Load("hub-videos", entry.ref), entry.title)
            "season", "episodes" -> push(Load("episodes", entry.ref, entry.extra), entry.title)
            "related" -> push(Load("related", entry.ref), entry.title)
            "profiles" -> showProfiles()
            "diagnostics" -> push(Load("diagnostics"), "Diagnostics")
            "report-save" -> reportAction = "save"
            "report-share" -> reportAction = "share"
            "toggle-previews" -> { browse.togglePreviews(); reload() }
            "toggle-autoplay" -> { browse.preference("autoplay"); reload() }
            "toggle-subtitles" -> { browse.preference("subtitles"); reload() }
            "manage-profiles" -> push(Load("manage-profiles"), "Manage profiles")
            "subscription" -> push(Load("subscription"), "Subscription")
            "devices" -> push(Load("devices"), "Signed-in devices")
            "help" -> push(Load("help"), "Help and support")
            "history" -> push(Load("history"), "Viewing history")
            "refresh-history" -> scope.launch {
                status = "Refreshing Paramount+ history"
                browse.syncAccountViewing(true)
                if (pageKind in setOf("history", "progress", "settings", "account")) reload() else status = browse.accountViewingNotice
            }
            "clear-history" -> openForm(NativeForm("Clear local viewing history?", "Clear playback history recorded by this app on this TV? Imported Paramount+ account history stays visible.", "clear-history", emptyList(), "Clear local history"))
            "new-profile" -> profileForm(null)
            "edit-profile" -> profileForm(entry)
            "connect-cloud" -> openForm(NativeForm("Reconnect account", "Refresh your Paramount+ cloud account access.", "connect-cloud", listOf(FormField("email", "Email"), FormField("password", "Password", true)), "Sign in"))
            "recover" -> recoveryForm()
            "devices-email" -> openForm(NativeForm("Manage devices", "Send the security email to your account address, then follow its link to manage signed-in devices.", "devices-email", emptyList(), "Send email"))
            "billing-help" -> information("Manage subscription", "Visit paramountplus.com/account on your phone or computer to change your plan, payment details or cancel. If another provider bills your subscription, manage it in that provider’s subscription settings.")
            "information" -> information(entry.title, entry.detail)
            "sign-in" -> beginSignIn()
            "retry-account" -> { status = "Refreshing sign-in"; start() }
            "sign-out" -> openForm(NativeForm("Sign out?", "This removes the account session, saved programs and viewing history stored on this TV.", "sign-out", emptyList(), "Sign out"))
            "discovery-retry" -> {
                val index = entry.ref.toIntOrNull() ?: return
                if(index in discoveryRails.indices) discoveryRails = discoveryRails.toMutableList().also { it[index] = it[index].copy(loaded = false, items = emptyList()) }
                prepareDiscovery()
            }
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
            "Cancel" -> { pane = Pane.List; detailEntry = null; status = "" }
            "Open" -> open(entry)
            "Play", "Play again", "Start over" -> play(playId(entry), false, entry.title, resume = false)
            "Watch live" -> play(playId(entry), true, entry.title, resume = false)
            "Resume" -> play(playId(entry), false, entry.title, resume = true)
            "Resume episode" -> browse.seriesCurrent(entry)?.let {
                playbackLoad = null; detailEntry = it
                play(it.ref, false, it.title, resume = true, source = it)
            }
            "Retry progress" -> openDetails()
            "Mark watched" -> scope.launch {
                try {
                    browse.markWatched(episodeContext(entry))
                    status = "Marked watched"
                    inspector = inspector.coerceAtMost((actionsFor(entry).size - 1).coerceAtLeast(0))
                } catch(error: CancellationException) { throw error }
                catch(error: Exception) { status = "Could not mark watched. Refresh the episode and try again." }
            }
            "Remove from Paramount+ My List", "Save to Paramount+ My List", "Update Paramount+ My List", "Remove series from Paramount+ My List", "Save series to Paramount+ My List", "Update series in Paramount+ My List" -> save(entry, true)
            "Save", "Remove", "Save on this TV", "Remove from this TV", "Add to My List", "Remove from My List" -> {
                val target = if (entry.action == "guide") entry.copy(action = "play", ref = entry.extra, extra = "live", title = entry.title)
                else entry
                save(target)
            }
        }
    }

    private fun save(entry: Entry, cloud: Boolean = false) {
        if (saving?.isActive == true) return
        saving = scope.launch {
            try {
                val added = browse.saveEntry(entry)
                val notice = if (added) "Added to My List" else "Removed from My List"
                if (pageKind == "mine") reload() else rows = rows.toList()
                status = notice
                inspector = inspector.coerceIn(0, (actionsFor(selected()).size - 1).coerceAtLeast(0))
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) { status = "Could not save My List. Try again." }
        }
    }

    private fun openDetails() {
        val entry = browse.playbackEntry(episodeContext(selected() ?: return))
        detailEntry = entry
        pane = Pane.Inspector; inspector = 0
        if (entry.action != "play" || entry.extra == "live" || !browse.signedIn) return
        val profile = profileRevision
        resumeChecking[entry.ref] = true
        status = "Checking resume position"
        scope.launch {
            try {
                val point = browse.resume(entry)
                if (profile != profileRevision) return@launch
                resumePoints[entry.ref] = point
                resumeFailures.remove(entry.ref)
                if (pane == Pane.Inspector && selected()?.ref == entry.ref) status = ""
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) {
                if (profile != profileRevision) return@launch
                resumeFailures[entry.ref] = true
                if (pane == Pane.Inspector && selected()?.ref == entry.ref) status = "Paramount+ progress could not be checked. Retry progress or use the saved position on this TV."
            } finally {
                if (profile == profileRevision) resumeChecking.remove(entry.ref)
            }
        }
    }

    private fun playFocused(resume: Boolean) {
        if (gate != Gate.App || pane == Pane.Spine) return
        if(seriesView != null && seriesView?.area in setOf(SeriesArea.Actions, SeriesArea.Tabs)) { seriesUpdate { it.copy(area = SeriesArea.Actions, action = 0) }; seriesActivate(); return }
        val entry = selected() ?: return
        if (entry.action == "play") play(entry.ref, entry.extra == "live", entry.title, resume && !browse.viewing(entry).completed)
        else if (entry.action == "guide" && entry.extra.isNotEmpty()) play(entry.extra, true, entry.title, false)
        else if (entry.action == "show") {
            val current = browse.seriesCurrent(entry)
            if (current != null && !browse.viewing(current).completed) {
                playbackLoad = null; detailEntry = current; pane = Pane.Inspector
                play(current.ref, false, current.title, resume, current)
            } else open(entry)
        }
    }

    fun retryPlayback() {
        val previous = player ?: return
        player = null
        play(previous.contentId, previous.live, previous.title, resume = !previous.live, source = playbackEntry)
    }

    fun playNextEpisode() {
        if (player == null && playbackJob?.isActive == true) return
        val next = nextEpisode ?: return
        val load = nextEpisodeLoad
        val seasonRows = nextEpisodeRows
        val series = seriesView
        if(series != null && series.show.ref == next.seriesId) {
            val tab = series.tabs.indexOfFirst { it.ref == load?.ref && it.extra == load?.extra }
            if(tab >= 0) {
                val key = series.tabs[tab].ref + ":" + series.tabs[tab].extra
                val actual = seasonRows.ifEmpty { series.pages[key]?.rows.orEmpty().filter { it.ref != next.ref } + next }
                seriesUpdate { it.copy(tab = tab, area = SeriesArea.Episodes, pages = it.pages + (key to SeriesEpisodes(actual, actual.indexOfFirst { row -> row.ref == next.ref }.coerceAtLeast(0), loaded = true))) }
            }
        }
        if (load != null && pageKind == "episodes" && seasonRows.isNotEmpty()) {
            val index = seasonRows.indexOfFirst { it.ref == next.ref }.coerceAtLeast(0)
            val current = stack.last()
            stack[stack.lastIndex] = if (current.load == load) current.copy(index = index, items = seasonRows, next = null)
                else Frame(load, "Season ${load.extra}", index = index, items = seasonRows)
            rows = seasonRows
        }
        playbackLoad = load
        detailEntry = next; pane = Pane.Inspector; inspector = 0
        player = null
        play(next.ref, false, next.title, resume = false, source = next)
    }

    fun retryNextEpisode() {
        val current = playbackEntry ?: return
        nextEpisodeJob?.cancel()
        val revision = playbackRevision
        nextEpisodeState = "loading"
        nextEpisodeJob = scope.launch { findNextEpisode(current, playbackLoad, revision) }
    }

    private fun episodeContext(entry: Entry, load: Load? = currentEpisodeLoad()): Entry {
        if (entry.action != "play" || entry.extra == "live" || load == null) return entry
        return entry.copy(seriesId = entry.seriesId.ifBlank { stack.lastOrNull { it.load.kind == "show" }?.load?.ref.orEmpty() },
            seasonNumber = entry.seasonNumber.takeIf { it > 0 } ?: load.extra.toIntOrNull() ?: 0)
    }

    fun replay() {
        val previous = player ?: return
        player = null
        play(previous.contentId, previous.live, previous.title, resume = false, source = playbackEntry)
    }

    private fun play(contentId: String, live: Boolean, title: String, resume: Boolean, source: Entry? = null) {
        if (contentId.isEmpty()) return
        playbackJob?.cancel()
        nextEpisodeJob?.cancel()
        val request = ++playbackRequest
        playbackJob = scope.launch {
            status = "Requesting playback"
            try {
                val entry = (source ?: selected())?.let { browse.playbackEntry(episodeContext(it, if (source == null) currentEpisodeLoad() else playbackLoad)) }
                playbackEntry = entry
                if (source == null) playbackLoad = currentEpisodeLoad()
                nextEpisode = null
                nextEpisodeLoad = null; nextEpisodeRows = emptyList(); nextEpisodeState = ""
                val plan = browse.plan(contentId, resume, live, title).copy(image = entry?.image.orEmpty(), durationMs = entry?.durationMs ?: 0, seriesId = entry?.seriesId.orEmpty(), seasonNumber = entry?.seasonNumber ?: 0, episodeNumber = entry?.episodeNumber ?: 0, endCreditsMs = entry?.endCreditsMs ?: 0)
                if(request != playbackRequest || !isActive) return@launch
                playbackRevision++
                player = plan
                status = ""
                if (!live && entry != null && (entry.episodeNumber > 0 || entry.seasonNumber > 0 || playbackLoad != null)) {
                    nextEpisodeState = "loading"
                    val revision = playbackRevision
                    nextEpisodeJob = scope.launch { findNextEpisode(entry, playbackLoad, revision) }
                }
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) {
                if(request != playbackRequest || !isActive) return@launch
                val code = (error as? ApiException)?.code ?: "PLAYBACK_FAILED"
                status = ""
                if (code.contains("PARENTAL", true) || code.contains("PIN_REQUIRED", true)) {
                    openForm(NativeForm("Parent PIN", "Enter your account’s parent PIN to continue with this program.", "unlock-playback", listOf(FormField("pin", "PIN", true)), "Continue", mapOf("contentId" to contentId, "title" to title, "live" to live.toString(), "resume" to resume.toString())))
                } else if (code == "SIGN_IN_REQUIRED" || code == "AUTHENTICATED_ACCOUNT_NOT_RETURNED" || (error as? ApiException)?.http == 401) {
                    beginSignIn("Sign in to play.")
                } else status = userMessage(error)
            }
        }
    }

    private suspend fun findNextEpisode(current: Entry, knownLoad: Load?, revision: Int) {
        fun active() = player?.contentId == current.ref && playbackRevision == revision
        try {
            val selected = browse.playbackEntry(current)
            val next = browse.nextEpisode(selected)
            if (!active()) return
            if (next == null) { nextEpisodeState = "end"; return }
            var nextLoad: Load? = knownLoad?.takeIf { it.extra.toIntOrNull() == next.seasonNumber }
            var nextRows: List<Entry> = emptyList()
            // Resolve only the screen containing Paramount's chosen ID, never a replacement candidate.
            try {
                if (nextLoad == null && next.seriesId.isNotBlank() && next.seasonNumber > 0) {
                    val seasons = browse.first(Load("show", next.seriesId)).items
                    val season = seasons.firstOrNull { it.action == "season" && it.extra.toIntOrNull() == next.seasonNumber }
                    if (season != null) nextLoad = Load("episodes", season.ref, season.extra)
                }
                val load = nextLoad
                if (load != null) {
                    val rows = ArrayList<Entry>()
                    val cursors = HashSet<Int>()
                    var page = browse.first(load)
                    var complete = false
                    repeat(80) {
                        if (!active()) throw CancellationException("Playback destination changed")
                        if (!complete) {
                            rows += page.items.map { episodeContext(it, load) }
                            val cursor = page.next
                            if (cursor == null) complete = true
                            else {
                                if (!cursors.add(cursor)) throw ApiException("next_episode", "PAGINATION_REPEAT", 0)
                                page = browse.more(load, cursor)
                            }
                        }
                    }
                    if (!complete) throw ApiException("next_episode", "PAGINATION_CAP", 0)
                    if (rows.any { it.ref == next.ref }) nextRows = rows.distinctBy { it.action + ":" + it.ref }
                }
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) { browse.playbackEvent("next_episode_screen", (error as? ApiException)?.code ?: "REQUEST_FAILED") }
            if (!active()) return
            nextEpisode = next; nextEpisodeLoad = nextLoad; nextEpisodeRows = nextRows; nextEpisodeState = "ready"
        } catch (error: CancellationException) { throw error }
        catch (error: Exception) {
            if (active()) nextEpisodeState = "failed"
            browse.playbackEvent("next_episode", (error as? ApiException)?.code ?: "REQUEST_FAILED")
        }
    }

    private fun submitSearch() {
        val text = query.trim()
        if (text.isEmpty()) { status = "Type a title"; return }
        remember()
        stopLoads()
        if (stack.size > 1 && stack.last().load.kind == "search" && stack.last().load.ref.isNotBlank())
            stack.removeAt(stack.lastIndex)
        val input = stack.indexOfLast { it.load.kind == "search" && it.load.ref.isBlank() }
        if(input >= 0) stack[input] = stack[input].copy(searchText = text)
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

    private fun push(load: Load, title: String, source: Entry? = null) {
        remember()
        stopLoads()
        stack.add(Frame(load, title, 0, series = source?.takeIf { load.kind == "show" }?.let { SeriesView(it) }))
        pane = Pane.List
        inspector = 0
        reload()
    }

    private fun enter(section: Section) {
        gate = Gate.App
        spine = section.ordinal
        memory.remove(section)
        restore(section)
        if(section == Section.Home) pane = Pane.List
    }

    private fun restore(section: Section) {
        stopLoads()
        stack.clear()
        val saved = memory[section]
        if (saved.isNullOrEmpty()) stack.add(Frame(section.load, section.label))
        else stack.addAll(saved)
        pane = Pane.Spine
        showFrame()
        if (stack.last().items?.isNotEmpty() == true && stack.last().load.kind in setOf("mine", "progress", "settings", "account", "history", "manage-profiles", "subscription", "devices", "diagnostics")) reload()
    }

    private fun remember() {
        if (gate == Gate.App && stack.isNotEmpty()) {
            val current = stack.last()
            stack[stack.lastIndex] = current.copy(items = rows, notice = status, searchText = query.takeIf { current.load.kind == "search" })
            memory[section] = stack.toList()
        }
    }

    private fun stopLoads() {
        loading = false
        loadRevision++
        job?.cancel(); moreJob?.cancel()
        discoveryJob?.cancel(); discoveryJob = null
        seriesJob?.cancel(); relatedJob?.cancel(); seriesRequest++
        loadingMore = false
        browse.cancel()
    }

    private fun showFrame() {
        val current = stack.lastOrNull() ?: return
        keyboard = 0
        if (current.load.kind == "search") query = current.searchText ?: current.load.ref
        val snapshot = current.items?.takeIf { it.isNotEmpty() }
        if (snapshot == null) reload() else {
            rows = snapshot; status = current.notice
            if (snapshot.isNotEmpty()) stack[stack.lastIndex] = current.copy(index = current.index.coerceIn(0, snapshot.lastIndex))
        }
    }

    private fun currentLoad(id: Long, revision: Long): Boolean =
        gate == Gate.App && stack.lastOrNull()?.id == id && loadRevision == revision

    private fun beginSignIn(notice: String = "") {
        if (gate == Gate.App) {
            remember(); welcomeFromApp = true; welcomeReturnPane = pane
            stopLoads()
        }
        gate = Gate.Welcome; gateIndex = 0; keyboard = 0; message = notice
    }

    private fun cancelAccountWork() {
        authJob?.cancel(); authJob = null
        profileJob?.cancel(); profileJob = null
        browse.cancelAuthentication()
    }

    fun accountViewingChanged() {
        if (gate == Gate.App && player == null && pageKind in setOf("history", "progress")) reload(selected()?.ref)
    }

    private fun reload(preferredRef: String? = null) {
        val current = stack.lastOrNull() ?: return
        stopLoads()
        val revision = loadRevision
        val saved = browse.cached(current.load)
        rows = if (current.load.kind in setOf("mine", "progress")) saved else saved.ifEmpty { current.items.orEmpty() }
        if (rows.isNotEmpty()) stack[stack.lastIndex] = current.copy(index = current.index.coerceIn(0, rows.lastIndex))
        if(current.load.kind == "show") prepareSeries()
        status = ""
        loading = true
        job = scope.launch {
            try {
                val raw = if (current.load.kind == "search") {
                    com.scotty.paramounttv.catalog.Slice(searchRows(current.load.ref), null)
                } else browse.first(current.load)
                val slice = if (current.load.kind == "episodes") raw.copy(items = raw.items.map { episodeContext(it, current.load) }) else raw
                if (!currentLoad(current.id, revision)) return@launch
                rows = slice.items.ifEmpty { listOf(Entry("Nothing available here", "Choose another category or try again later.", action = "none")) }
                val preferred = preferredRef?.takeIf { it.isNotBlank() }?.let { ref -> rows.indexOfFirst { it.ref == ref }.takeIf { it >= 0 } }
                val index = preferred ?: stack.last().index.coerceIn(0, (slice.items.size - 1).coerceAtLeast(0))
                if (currentLoad(current.id, revision)) {
                    stack[stack.lastIndex] = stack.last().copy(index = index, next = slice.next, items = rows)
                }
                noteCount(slice.items)
                browse.save(current.load, slice.items)
                if(current.load.kind == "home") { prepareDiscovery(); remember(); return@launch }
                val decorated = browse.present(current.load.kind, slice.items)
                if (!currentLoad(current.id, revision)) return@launch
                rows = applyArt(rows, decorated)
                if(current.load.kind == "show") prepareSeries()
                remember()
                browse.save(current.load, rows)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (!currentLoad(current.id, revision)) return@launch
                if ((error as? ApiException)?.http == 401 || (error as? ApiException)?.code in setOf("SIGN_IN_REQUIRED", "AUTHENTICATED_ACCOUNT_NOT_RETURNED")) {
                    showLoadFailure(current.load, Entry("Sign in again", "Your Paramount+ session expired.", action = "sign-in")); status = ""; return@launch
                }
                if (rows.isNotEmpty()) {
                    status = userMessage(error)
                    rows = rows.filter { it.action != "retry" } + Entry("Retry refreshing", "The last available programs remain on screen", action = "retry")
                    return@launch
                }
                val code = (error as? ApiException)?.code ?: "REQUEST_FAILED"
                showLoadFailure(current.load, if(code == "SIGN_IN_REQUIRED") Entry("Sign in to open this", userMessage(error), action = "sign-in")
                    else Entry("Try again", userMessage(error), action = "retry"))
                status = ""
            } finally {
                if(currentLoad(current.id, revision)) loading = false
            }
        }
    }

    private fun userMessage(error: Exception): String {
        val code = (error as? ApiException)?.code.orEmpty()
        return when {
            code.contains("SIGN_IN") || code.contains("AUTHENTICATED") -> "Your session expired. Sign in again to continue."
            code.contains("REGION") -> "This program is unavailable in your region."
            code.contains("ENTITLE") || code.contains("SUBSCRI") -> "This program requires an eligible Paramount+ subscription."
            error is java.io.IOException && error !is ApiException -> "Could not connect to Paramount+. Check the connection and try again."
            else -> "Paramount+ could not complete the request. Try again."
        }
    }

    private fun showLoadFailure(load: Load, entry: Entry) {
        rows = (if(load.kind == "search") searchControls(query) else emptyList()) + entry
        if(stack.isNotEmpty()) stack[stack.lastIndex] = stack.last().copy(index = if(load.kind == "search") 2 else 0, items = rows, next = null)
    }

    private fun maybeMore(index: Int) {
        val frame = stack.lastOrNull() ?: return
        val cursor = frame.next ?: return
        if (loadingMore || rows.size - index > 6) return
        loadingMore = true
        val load = frame.load
        val revision = loadRevision
        moreJob = scope.launch {
            try {
                val raw = browse.more(load, cursor)
                val slice = if (load.kind == "episodes") raw.copy(items = raw.items.map { episodeContext(it, load) }) else raw
                if (!currentLoad(frame.id, revision)) return@launch
                val seen = rows.map { it.action + ":" + it.ref + ":" + it.title }.toSet()
                val extra = slice.items.filter { (it.action + ":" + it.ref + ":" + it.title) !in seen }
                rows = rows + extra
                if (currentLoad(frame.id, revision)) stack[stack.lastIndex] = stack.last().copy(next = slice.next, items = rows)
                noteCount(rows)
                val decorated = browse.present(load.kind, extra)
                if (!currentLoad(frame.id, revision)) return@launch
                rows = applyArt(rows, decorated)
                remember()
                browse.save(load, rows)
            } catch (_: CancellationException) {
            } catch (error: Exception) {
                if (currentLoad(frame.id, revision)) {
                    rows = rows.filter { it.action != "retry-more" } + Entry("Retry loading more", (error as? ApiException)?.code ?: "REQUEST_FAILED", "", "retry-more")
                    status = "The next page could not be loaded."
                }
            } finally {
                if (currentLoad(frame.id, revision)) loadingMore = false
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
        return searchControls(text) + results
    }

    private fun searchControls(text: String): List<Entry> = listOf(
            Entry("Title", text, "", "query"),
            Entry("Search", if (text.isBlank()) "Type a title, then choose Search" else "Results for $text", "", "submit-search"),
        )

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
                if(!isActive || gate != Gate.Code) return@launch
                code = started.code
                val deadline = SystemClock.elapsedRealtime() + started.ttlMs
                while (true) {
                    withTimeoutOrNull(started.intervalMs) { activationChecks.receive() }
                    if (SystemClock.elapsedRealtime() > deadline) throw ApiException("activation", "ACTIVATION_CODE_EXPIRED", 0)
                    try {
                        val confirmed = browse.poll()
                        if(!isActive || gate != Gate.Code) return@launch
                        if (confirmed) { afterLogin(); return@launch }
                        message = "Waiting for confirmation. Choose Check now after activating."
                    } catch (error: CancellationException) { throw error }
                    catch (error: Exception) {
                        if(!isActive || gate != Gate.Code) return@launch
                        if ((error as? ApiException)?.code == "ACTIVATION_CODE_EXPIRED") throw error
                        message = "Could not confirm yet. Retrying; you can also choose Check now."
                        browse.playbackEvent("activation_retry", (error as? ApiException)?.code ?: error.javaClass.simpleName)
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if(isActive && gate == Gate.Code) {
                    code = ""
                    message = (error as? ApiException)?.code ?: "SIGN_IN_FAILED"
                }
            }
        }
    }

    private fun cancelCode() {
        poll?.cancel()
        browse.cancelAuthentication()
        code = ""
        gate = Gate.Welcome
        gateIndex = 0
        message = ""
    }

    private fun closePassword() {
        cancelAccountWork()
        gate = Gate.Welcome; gateIndex = 1; message = ""; keyboard = 0
    }

    private suspend fun afterLogin() {
        // The activation coroutine calls this itself. Canceling it here aborts
        // the suspended profile load before the picker can open.
        poll = null
        code = ""
        welcomeFromApp = false
        clearProfileScreens()
        if (browse.needsProfilePick()) showProfiles() else enter(Section.Home)
        scope.launch { browse.preload() }
    }

    private fun showProfiles() {
        profilesFromApp = gate == Gate.App
        profilesReturnPane = pane
        if (profilesFromApp) remember()
        stopLoads()
        loadProfiles()
    }

    private fun loadProfiles() {
        profileJob?.cancel()
        profilesFailed = false
        gate = Gate.Profiles; rows = emptyList(); gateIndex = 0; message = "Loading profiles"
        profileJob = scope.launch {
            try {
                val profiles = browse.entries(Load("profiles"))
                if (gate != Gate.Profiles || !isActive) return@launch
                rows = profiles; message = ""
                if(rows.isEmpty()) { profilesFailed = true; message = "No profiles were returned. Try again." }
                gateIndex = rows.indexOfFirst { it.detail.startsWith("Active") }.coerceAtLeast(0)
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) { if (gate == Gate.Profiles && isActive) { profilesFailed = true; message = userMessage(error) } }
        }
    }

    private fun closeProfiles() {
        cancelAccountWork()
        message = ""; keyboard = 0; pinProfile = ""
        if (profilesFromApp && stack.isNotEmpty()) {
            profilesFromApp = false; gate = Gate.App; pane = profilesReturnPane
            showFrame()
        } else enter(Section.Home)
    }

    private fun cancelPin() {
        profileJob?.cancel(); profileJob = null
        browse.cancelAuthentication()
        gate = Gate.Profiles; keyboard = 0; message = ""; pinProfile = ""
        gateIndex = pinReturnIndex.coerceIn(0, rows.lastIndex.coerceAtLeast(0))
    }

    private fun switch(id: String) {
        if (rows.firstOrNull { it.ref == id }?.let { it.extra == "pin" && !it.detail.startsWith("Active") } == true) {
            pinReturnIndex = gateIndex
            pinProfile = id; gate = Gate.Pin; gateIndex = 0; keyboard = 0; pinSubmitTick = 0; message = ""; return
        }
        profileJob?.cancel()
        profileJob = scope.launch {
            try {
                browse.switchProfile(id)
                if(!isActive || gate != Gate.Profiles) return@launch
                clearProfileScreens()
                enter(Section.Home)
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) {
                if(isActive && gate == Gate.Profiles) message = (error as? ApiException)?.code ?: "PROFILE_FAILED"
            }
        }
    }

    fun submitPin(pin: String) {
        profileJob?.cancel()
        profileJob = scope.launch {
            try {
                browse.switchWithPin(pinProfile, pin)
                if(!isActive || gate != Gate.Pin) return@launch
                pinProfile = ""; clearProfileScreens()
                enter(Section.Home)
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) { if(isActive && gate == Gate.Pin) message = "PIN could not be verified · ${(error as? ApiException)?.code ?: "REQUEST_FAILED"}" }
        }
    }

    private fun clearProfileScreens() {
        profileRevision++
        nextEpisodeJob?.cancel(); nextEpisodeJob = null
        memory.clear(); resumePoints.clear(); resumeFailures.clear(); resumeChecking.clear()
        nextEpisode = null; playbackEntry = null; playbackLoad = null
        nextEpisodeState = ""; nextEpisodeLoad = null; nextEpisodeRows = emptyList(); detailEntry = null
    }

    private fun openForm(value: NativeForm) {
        if (gate != Gate.Form) {
            formReturnGate = gate; formReturnPane = pane; formReturnIndex = gateIndex
            if (gate == Gate.App) { remember(); stopLoads() }
        } else form?.let { formParents.addLast(it to gateIndex) }
        form?.clearSecrets()
        form = value; gate = Gate.Form; gateIndex = 0; keyboard = 0
    }

    private fun closeForm(all: Boolean = false) {
        formJob?.cancel(); formJob = null
        form?.clearSecrets(); form = null
        if (!all && formParents.isNotEmpty()) {
            val (parent, index) = formParents.removeLast()
            parent.busy = false
            form = parent; gateIndex = index; keyboard = 0
            return
        }
        formParents.forEach { it.first.clearSecrets() }; formParents.clear()
        gate = formReturnGate; pane = formReturnPane; gateIndex = formReturnIndex; keyboard = 0
        if (gate == Gate.App) showFrame()
    }

    private fun changeFormOption(delta: Int) {
        val current = form ?: return
        if (current.busy) return
        val field = current.fields.getOrNull(gateIndex) ?: return
        if (field.options.isEmpty()) return
        val at = field.options.indexOf(current.values[field.key]).coerceAtLeast(0)
        current.values[field.key] = field.options[(at + delta + field.options.size) % field.options.size]
    }

    private fun information(title: String, description: String) = openForm(NativeForm(title, description, "information", emptyList(), "Done"))

    private fun recoveryForm() = openForm(NativeForm("Reset password", "Paramount+ will email a secure link. Complete the reset on your phone or computer, then sign in here.", "recover", listOf(FormField("email", "Account email")), "Send recovery email"))

    private fun createAccountForm() = openForm(NativeForm("Create Paramount+ account", "Creating an account does not purchase a subscription. Review paramountplus.com/legal/terms-of-use and privacy.paramount.com before accepting the agreement.", "register", listOf(
        FormField("fullName", "Full name"), FormField("email", "Email"), FormField("password", "Password", true), FormField("zip", "ZIP code"), FormField("birthday", "Birthday (YYYY-MM-DD)"), FormField("requiredAgreement", "Accept terms and privacy policy", options = listOf("No", "Yes")),
    ), "Create account"))

    private fun profileForm(entry: Entry?) = openForm(NativeForm(if (entry == null) "Create profile" else "Edit profile", "Choose a profile name and viewing category. The primary and current profiles cannot be deleted.", "save-profile", listOf(
        FormField("name", "Profile name", initial = entry?.title.orEmpty()),
        FormField("type", "Profile category", options = listOf("Adult", "Older kids", "Younger kids"), initial = if (entry?.detail?.contains("Younger", true) == true) "Younger kids" else if (entry?.detail?.contains("Kids", true) == true) "Older kids" else "Adult"),
        FormField("pin", "Parent PIN (if required)", true),
    ) + if (entry != null) listOf(FormField("operation", "Action", options = listOf("Save changes", "Delete profile"))) else emptyList(), "Continue", mapOf("id" to entry?.ref.orEmpty())))

    private fun submitForm() {
        val current = form ?: return
        if (current.busy) return
        if (current.action == "information") { closeForm(); return }
        if (current.action == "sign-out") { closeForm(all = true); signOut(); return }
        if (current.values["operation"] == "Delete profile") {
            openForm(NativeForm("Delete profile?", "This removes the profile and its personalized provider history. This action cannot be undone.", "delete-profile", listOf(FormField("pin", "Parent PIN (if required)", true)), "Delete profile", current.metadata)); return
        }
        val values = current.metadata + current.values.toMap()
        if (current.fields.any { it.key !in setOf("pin", "operation") && values[it.key].isNullOrBlank() }) {
            current.notice = "Complete the required fields."; return
        }
        current.busy = true; current.notice = "Submitting"
        current.clearSecrets()
        formJob = scope.launch {
            try {
                browse.accountAction(current.action, values)
                if(form !== current || !isActive) return@launch
                formJob = null
                closeForm(all = true)
                when (current.action) {
                    "register", "connect-cloud" -> { clearProfileScreens(); enter(Section.Home) }
                    "save-profile", "delete-profile" -> { clearProfileScreens(); enter(Section.Account); push(Load("manage-profiles"), "Manage profiles") }
                    "recover" -> information("Check your email", "If Paramount+ accepts this account address, its recovery email contains the next steps. Return to sign-in after resetting your password.")
                    "devices-email" -> information("Check your email", "Follow the account-security email to manage your signed-in devices.")
                    "unlock-playback" -> play(values["contentId"].orEmpty(), values["live"] == "true", values["title"].orEmpty(), values["resume"] == "true", playbackEntry)
                    else -> reload()
                }
            } catch (error: CancellationException) { throw error }
            catch (error: Exception) {
                if (form === current) {
                    current.busy = false
                    val api = error as? ApiException
                    current.notice = api?.displayMessage?.takeIf { it.isNotBlank() } ?: when (api?.code) {
                        "PIN_NOT_ACCEPTED", "PARENT_PIN_REQUIRED" -> "Enter the account’s correct four-digit parent PIN."
                        "CANNOT_DELETE_CURRENT_OR_PRIMARY_PROFILE" -> "Switch to another profile before deleting. The primary profile cannot be deleted."
                        "AGREEMENT_REQUIRED" -> "Accept the terms and privacy policy to create an account."
                        "ACCOUNT_CREATION_REJECTED" -> "Paramount+ could not create this account. Review the fields and try again."
                        "ACCOUNT_SIGN_IN_REJECTED" -> "Paramount+ did not accept these sign-in details. Re-enter your email and password."
                        "EMAIL_REQUIRED" -> "Enter a valid account email address."
                        else -> userMessage(error)
                    }
                }
            }
        }
    }

    private fun signOut() {
        scope.launch {
            browse.signOut()
            clearProfileScreens()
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
