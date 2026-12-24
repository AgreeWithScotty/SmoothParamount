package com.scotty.paramounttv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import com.scotty.paramounttv.catalog.*
import kotlinx.coroutines.delay

/** Debug-only, silent layout fixtures. No provider client, account, player or network is created. */
class DesignPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mode = intent.getStringExtra("mode").orEmpty()
        setContent {
            val scope = rememberCoroutineScope()
            val source = remember { DesignPreviewBrowse(mode) }
            val model = remember { AppModel(source, scope).also { it.prime() } }
            val focus = remember { FocusRequester() }
            LaunchedEffect(mode) {
                when(mode) {
                    "welcome" -> model.gate = Gate.Welcome
                    "email" -> model.gate = Gate.Password
                    "code" -> { model.gate = Gate.Code; model.code = "DEMO00" }
                    "pin" -> model.gate = Gate.Pin
                    "profiles" -> { model.gate = Gate.Profiles; model.rows = source.profileRows; model.gateIndex = 1 }
                    "form" -> { model.gate = Gate.Form; model.form = NativeForm("Create profile", "Choose a profile name and viewing category.", "preview", listOf(FormField("name", "Profile name"), FormField("type", "Viewing category", options = listOf("Adult", "Older kids", "Younger kids"))), "Continue") }
                    "dialog" -> { model.gate = Gate.Form; model.form = NativeForm("Clear local viewing history?", "Clear history recorded on this TV? Your imported account history stays visible.", "clear-history", emptyList(), "Clear local history") }
                    "settings", "account", "help", "diagnostics", "history", "manage-profiles" -> {
                        model.chooseSection(if(mode == "account") Section.Account.ordinal else Section.Settings.ordinal)
                        if(mode !in setOf("settings", "account")) model.chooseRow(model.rows.indexOfFirst { it.action == mode }.coerceAtLeast(0))
                    }
                    "search" -> { model.chooseSection(Section.Search.ordinal); delay(50); model.query = "Stories"; model.chooseRow(1) }
                    "movies" -> { model.chooseSection(Section.Movies.ordinal); model.chooseRow(0) }
                    "library" -> model.chooseSection(Section.Mine.ordinal)
                    "live" -> model.chooseSection(Section.Live.ordinal)
                    "empty", "offline", "restricted", "expired", "loading" -> model.chooseSection(Section.Mine.ordinal)
                    else -> {
                        model.chooseRow(0)
                        if(mode in setOf("episodes", "details")) model.chooseRow(0)
                        if(mode == "details") model.chooseRow(2)
                    }
                }
                delay(150)
                if(model.gate == Gate.App && model.pane != Pane.Inspector) model.pane = Pane.List
                focus.requestFocus()
                android.util.Log.i("SmoothDesign", "ready:$mode kind=${model.pageKind} rows=${model.rows.size} pane=${model.pane}")
            }
            BackHandler { model.back() }
            MaterialTheme {
                Box(Modifier.fillMaxSize().background(TvPalette.Ink).focusRequester(focus).focusable().onPreviewKeyEvent { model.remoteKey(it.nativeKeyEvent, it.key) }) {
                    when(model.gate) {
                        Gate.App -> Magazine(model)
                        Gate.Profiles -> ChoiceList(model, "Who's watching", model.rows)
                        Gate.Password -> PasswordScreen(model)
                        Gate.Code -> CodeScreen(model)
                        Gate.Pin -> PinScreen(model)
                        Gate.Form -> AccountForm(model)
                        else -> Welcome(model)
                    }
                    Type("SILENT DESIGN PREVIEW · NO ACCOUNT / MEDIA", ScreenBody.copy(fontSize = 8.sp, color = Color(0xFF6B829D)), Modifier.align(Alignment.BottomEnd).background(TvPalette.Ink).padding(5.dp))
                }
            }
        }
    }
}

private class DesignPreviewBrowse(private val mode: String) : Browse {
    override val signedIn = true
    override val profileName = "Preview"
    override val versionName = "layout"
    override val previewsEnabled = false
    val profileRows = listOf("Alex", "Sam", "Kids", "Guest").map { Entry(it, if(it == "Alex") "Current profile" else "", action = "profile", ref = it) }
    private val programs = (1..18).map { Entry("Story $it", "Drama · A new chapter unfolds.", action = if(it % 3 == 0) "play" else "show", ref = "preview-$it", durationMs = 2_700_000) }
    private val episodes = (1..12).map { Entry(listOf("A new beginning", "The next chapter", "Unfinished business", "Crossing the line")[(it - 1) % 4], "An unexpected turn brings the team closer to the truth.", action = "play", ref = "episode-$it", durationMs = 2_540_000, seriesId = "preview-series", seasonNumber = 1, episodeNumber = it) }
    override fun hasStoredSession() = true
    override suspend fun restore() = true
    override fun needsProfilePick() = false
    override fun cached(load: Load): List<Entry> = when(load.kind) {
        "home" -> listOf(Entry("The series", action = "show", ref = "preview-series"))
        "show" -> (1..4).map { Entry("Season $it", "10 episodes", action = "season", ref = "section", extra = it.toString()) } + listOf(Entry("About", "Follow the team as they face a new challenge in every chapter.", action = "none"), Entry("Related shows", action = "related", ref = "preview-series"), Entry("Save series to My List", action = "save-show", ref = "preview-series"))
        "episodes" -> episodes
        "mine" -> when(mode) {
            "empty" -> listOf(Entry("Your My List is empty", "Save a show or movie to find it here.", action = "none"))
            "offline" -> listOf(Entry("Try again", "Could not connect. Check your connection and try again.", action = "retry"))
            "restricted" -> listOf(Entry("Subscription required", "This program requires an eligible subscription.", action = "none"))
            "expired" -> listOf(Entry("Sign in again", "Your session expired. Sign in to continue.", action = "sign-in"))
            "loading" -> emptyList()
            else -> programs
        }
        "movies", "related" -> programs
        "search" -> if(load.ref.isBlank()) listOf(Entry("Title", action = "query"), Entry("Search", action = "submit-search")) else programs
        "history", "progress" -> episodes.take(5) + Entry("Refresh account history", action = "refresh-history")
        "genres" -> listOf(Entry("All movies", "Explore the collection", action = "movies"))
        "profiles" -> profileRows
        "manage-profiles" -> profileRows.map { it.copy(action = "edit-profile") } + Entry("Add profile", action = "new-profile")
        "channels" -> (1..9).map { Entry("Live channel $it", "News and entertainment", action = "guide", ref = "channel-$it", extra = "live") }
        "settings", "account" -> listOf(Entry("Profiles", "Switch your viewing profile", action = "manage-profiles"), Entry("Viewing history", "Watched episodes and current progress", action = "history"), Entry("Browsing previews", "Off", action = "toggle-previews"), Entry("Play next episode automatically", "On", action = "toggle-autoplay"), Entry("Subtitles by default", "Off", action = "toggle-subtitles"), Entry("Subscription", "Manage your plan", action = "subscription"), Entry("Devices", "Account access", action = "devices"), Entry("Help and support", "Find answers", action = "help"), Entry("Diagnostics", "Save or share the report", action = "diagnostics"), Entry("Version", "0.13.0-design", action = "none"))
        "help" -> listOf(Entry("Getting started", "Use the D-pad to explore. Choose a show, then its season and episode.", action = "information"), Entry("Sign-in help", "Recover access to your account", action = "recover"), Entry("Playback help", "Connection and device information", action = "information"), Entry("Manage subscription", "Plan and billing information", action = "billing-help"))
        "diagnostics" -> listOf(Entry("Save report", "Complete redacted report", action = "report-save"), Entry("Share report", "Choose an application", action = "report-share")) + (1..8).map { Entry("{\"time\":\"2026-12-24T10:00:00Z\",\"stage\":\"layout_preview\",\"outcome\":\"synthetic_fixture\",\"http\":200}", action = "none") }
        else -> emptyList()
    }
    override fun save(load: Load, rows: List<Entry>) {}
    override suspend fun first(load: Load): Slice { if(mode == "loading") delay(10_000); return Slice(cached(load), null) }
    override suspend fun more(load: Load, cursor: Int) = Slice(emptyList(), null)
    override suspend fun present(kind: String, rows: List<Entry>) = rows
    override suspend fun beginCode() = CodeStart("DEMO00", 5_000, 60_000)
    override suspend fun poll() = false
    override fun cancel() {}
    override suspend fun password(email: String, password: String) {}
    override suspend fun signOut() {}
    override suspend fun switchProfile(id: String) {}
    override suspend fun entries(load: Load) = cached(load)
    override suspend fun plan(contentId: String, resume: Boolean, live: Boolean, title: String): Plan = error("Silent fixture cannot play media")
    override fun toggleSave(entry: Entry) = false
    override fun isSaved(ref: String) = false
    override fun progressOf(ref: String) = 0L
    override fun diagnostics() = ""
    override fun noteProgress(contentId: String, title: String, image: String, positionMs: Long, finished: Boolean, live: Boolean) {}
    override fun viewing(entry: Entry) = if(entry.ref in setOf("episode-1", "episode-2")) Viewing(entry.durationMs, entry.durationMs, true, true) else if(entry.ref == "episode-3") Viewing(900_000, entry.durationMs, known = true) else Viewing(durationMs = entry.durationMs)
}
