package com.scotty.paramounttv

import android.view.KeyEvent
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.scotty.paramounttv.catalog.*
import kotlinx.coroutines.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

/** Production input host, real remote events, synthetic catalogs and no media/network. */
@RunWith(AndroidJUnit4::class)
class RedesignedRemoteNavigationTest {
    private val source = NavigationBrowse()
    private lateinit var model: AppModel
    private lateinit var scope: CoroutineScope
    private var exits = 0
    init {
        RemoteHarnessActivity.factory = { hostScope ->
            scope = hostScope
            AppModel(source, hostScope) { exits++ }.also { model = it; it.prime() }
        }
    }
    @get:Rule val rule = createAndroidComposeRule<RemoteHarnessActivity>()

    @Before fun setup() {
        rule.waitForIdle()
    }
    @After fun cleanup() { rule.runOnIdle { RemoteHarnessActivity.factory = null } }
    private fun change(block: () -> Unit) { rule.runOnIdle(block); rule.waitForIdle() }
    private fun key(code: Int) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.sendKeyDownUpSync(code)
        rule.waitForIdle()
    }
    private fun down() = key(KeyEvent.KEYCODE_DPAD_DOWN)
    private fun up() = key(KeyEvent.KEYCODE_DPAD_UP)
    private fun left() = key(KeyEvent.KEYCODE_DPAD_LEFT)
    private fun right() = key(KeyEvent.KEYCODE_DPAD_RIGHT)
    private fun ok() = key(KeyEvent.KEYCODE_DPAD_CENTER)
    private fun back() { UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).pressBack(); rule.waitForIdle() }
    private fun section(section: Section) {
        change { model.chooseSection(section.ordinal) }
        rule.waitUntil(5_000) { !model.loading }
        right()
        assertEquals(Pane.List, model.pane)
    }
    private fun open(action: String) { change { model.chooseRow(model.rows.indexOfFirst { it.action == action }.also { assertTrue("Missing $action", it >= 0) }) }; rule.waitUntil(5_000) { !model.loading } }
    private fun fullyVisible() {
        rule.onNodeWithTag("selected-row").assertIsDisplayed()
        val node = rule.onNodeWithTag("selected-row").fetchSemanticsNode().boundsInRoot
        val root = rule.onNodeWithTag("tv-remote-root").fetchSemanticsNode().boundsInRoot
        assertTrue("Selected control clipped: $node / $root", node.top >= root.top && node.bottom <= root.bottom && node.left >= root.left && node.right <= root.right)
    }

    @Test fun utilityAndCatalogGridsScrollAndKeepTheirOwnStride() {
        for(section in listOf(Section.Settings, Section.Account, Section.Progress, Section.Mine, Section.Live, Section.Sports)) {
            section(section)
            val columns = model.gridColumns
            assertTrue(columns > 0)
            val steps = model.rows.size / columns + 1
            repeat(steps) { down(); fullyVisible() }
            val last = model.listIndex
            down(); assertEquals(last, model.listIndex)
            repeat(steps) { up() }
            assertEquals(0, model.listIndex)
            right(); assertEquals(1, model.listIndex)
            left(); left(); assertEquals(Pane.Spine, model.pane)
            right(); assertEquals(0, model.listIndex)
        }
        section(Section.Settings)
        for(action in listOf("subscription", "devices", "help", "history", "manage-profiles", "diagnostics")) {
            open(action)
            repeat(15) { down(); fullyVisible() }
            back()
            assertEquals("settings", model.pageKind)
            assertEquals(2, model.gridColumns)
        }
        section(Section.Live); right()
        val channel = model.listIndex
        ok(); assertEquals("guide", model.pageKind)
        repeat(5) { down(); fullyVisible() }
        back(); assertEquals("channels", model.pageKind); assertEquals(channel, model.listIndex)
        assertEquals(4, model.gridColumns)
    }

    @Test fun nestedSeasonsEpisodesDetailsAndDrawerReturnToActualParent() {
        section(Section.Mine)
        repeat(3) { down() }; right()
        val posterIndex = model.listIndex
        ok(); assertEquals("show", model.pageKind)
        rule.waitUntil(5_000) { model.seriesView?.episodes?.loaded == true }
        repeat(6) { right() }; fullyVisible()
        val seasonIndex = model.seriesView!!.tab
        down(); assertEquals(SeriesArea.Episodes, model.seriesView?.area)
        rule.waitUntil(5_000) { model.seriesView?.episodes?.loaded == true }
        repeat(10) { right() }; fullyVisible()
        val episodeIndex = model.seriesView!!.episodes.index
        ok(); assertEquals(Pane.Inspector, model.pane)
        right(); assertEquals(1, model.inspector)
        up(); down(); assertEquals(1, model.inspector)
        back(); assertEquals(episodeIndex, model.seriesView!!.episodes.index); fullyVisible()
        repeat(episodeIndex + 1) { left() }; assertEquals(Pane.Spine, model.pane)
        back(); assertEquals("show", model.pageKind); assertEquals(seasonIndex, model.seriesView!!.tab); assertEquals(SeriesArea.Tabs, model.seriesView?.area); fullyVisible()
        right(); assertEquals(seasonIndex + 1, model.seriesView!!.tab)
        back(); assertEquals("mine", model.pageKind); assertEquals(posterIndex, model.listIndex); fullyVisible()
    }

    @Test fun seriesPageUsesCompactTabsActualCardsAndRecommendationsWithRetainedFocus() {
        section(Section.Mine); ok()
        rule.waitUntil(5_000) { model.seriesView?.episodes?.loaded == true && model.seriesView?.relatedLoaded == true }
        rule.onNodeWithTag("series-season-selector").assertIsDisplayed()
        rule.onNodeWithText("About").assertDoesNotExist()
        up(); assertEquals(SeriesArea.Actions, model.seriesView?.area)
        right(); ok(); assertTrue(source.saved.value); assertNull(model.player)
        down(); right(); down()
        rule.waitUntil(5_000) { model.seriesView?.episodes?.loaded == true }
        repeat(5) { right() }; fullyVisible()
        val episode = model.seriesView!!.episodes.index
        down(); assertEquals(SeriesArea.Related, model.seriesView?.area)
        repeat(8) { right() }; fullyVisible()
        val related = model.seriesView!!.relatedIndex
        val parent = model.seriesView!!.show.ref
        ok(); assertNotEquals(parent, model.seriesView!!.show.ref)
        back(); assertEquals(parent, model.seriesView!!.show.ref)
        assertEquals(related, model.seriesView!!.relatedIndex); assertEquals(episode, model.seriesView!!.episodes.index); fullyVisible()
        back(); assertEquals(SeriesArea.Tabs, model.seriesView?.area)
        back(); assertEquals("mine", model.pageKind)
    }

    @Test fun seasonSwitchRejectsLateRowsAndEpisodeRetryRetainsTheSeries() {
        section(Section.Mine); ok()
        rule.waitUntil(5_000) { model.seriesView?.episodes?.loaded == true }
        source.heldSeason = "2"
        right(); assertEquals(1, model.seriesView!!.tab)
        right(); rule.waitUntil(5_000) { model.seriesView?.episodes?.loaded == true }
        source.season.complete(Unit)
        rule.waitForIdle()
        assertEquals(2, model.seriesView!!.tab)
        assertTrue(model.seriesView!!.episodes.rows.all { it.seasonNumber == 3 })
        source.failedSeason = "4"
        right(); down()
        rule.waitUntil(5_000) { model.seriesView?.episodes?.error?.isNotBlank() == true }
        fullyVisible()
        source.failedSeason = ""; ok()
        rule.waitUntil(5_000) { model.seriesView?.episodes?.rows?.isNotEmpty() == true }
        assertEquals(SeriesArea.Episodes, model.seriesView?.area)
        back(); assertEquals(SeriesArea.Tabs, model.seriesView?.area)
        back(); assertEquals("mine", model.pageKind)
    }

    @Test fun providerSuppliedNextEpisodeSelectsItsActualSeasonAndRow() {
        section(Section.Mine); ok()
        rule.waitUntil(5_000) { model.seriesView?.episodes?.loaded == true }
        source.suppliedNext = Entry("Provider-selected next", action="play", ref="2:episode-5", seriesId=model.seriesView!!.show.ref, seasonNumber=2, episodeNumber=6, durationMs=2_700_000)
        down(); key(KeyEvent.KEYCODE_MEDIA_PLAY)
        rule.waitUntil(5_000) { model.nextEpisodeState == "ready" }
        change { model.playNextEpisode() }
        rule.waitUntil(5_000) { model.player?.contentId == "2:episode-5" }
        assertEquals(1, model.seriesView!!.tab)
        assertEquals(5, model.seriesView!!.episodes.index)
        back(); back()
        assertEquals(SeriesArea.Episodes, model.seriesView?.area)
        assertEquals("2:episode-5", model.selected()?.ref)
        fullyVisible()
    }

    @Test fun episodeArtworkAndDescriptionsSurviveSparseHistoryAndReplayUpdates() {
        val episode = Entry("Synthetic episode", action="play", ref="fixture-history", seriesId="fixture-series", durationMs=2_700_000,
            episodeImage="https://images.invalid/episode.jpg", synopsis="The team follows a lead.", metadata=listOf("45m", "Drama"))
        val shelf = Shelf().apply { profile("fixture-profile") }
        shelf.importHistory(listOf(AccountViewingRecord(episode, 2_700_000, true, 100)), "fixture-profile")
        shelf.importHistory(listOf(AccountViewingRecord(episode.copy(episodeImage="", synopsis="", metadata=emptyList()), 2_700_000, true, 101)), "fixture-profile")
        shelf.note(Entry("Synthetic episode", action="play", ref=episode.ref, durationMs=episode.durationMs), 1_000, false, "seek")
        val restored = Shelf().apply { load(shelf.toJson()); profile("fixture-profile") }
        val row = restored.history().single()
        assertEquals(episode.episodeImage, row.episodeImage)
        assertEquals(episode.synopsis, row.synopsis)
        assertEquals(episode.metadata, row.metadata)
        assertTrue(restored.viewing(episode.ref, episode.durationMs).watchedBefore)
        val cache = CatalogCache(java.io.File(rule.activity.cacheDir, "synthetic-presentation"))
        val load = Load("episodes", "fixture-section", "1")
        cache.write(load, listOf(episode))
        assertEquals(episode.episodeImage, cache.read(load).single().episodeImage)
        assertEquals(episode.synopsis, cache.read(load).single().synopsis)
    }

    @Test fun searchHeaderGridAndReplacementQueryReturnCorrectly() {
        section(Section.Search)
        change { model.query = "First" }
        right(); ok()
        rule.waitUntil(5_000) { !model.loading }
        assertEquals("search", model.pageKind)
        down(); assertTrue(model.listIndex >= 2); fullyVisible()
        repeat(5) { down() }; fullyVisible()
        repeat(10) { up() }; assertTrue(model.listIndex < 2)
        change { model.query = "Replacement" }
        right(); ok(); rule.waitUntil(5_000) { !model.loading }
        change { model.query = "Unsubmitted edit" }
        back(); assertEquals("Unsubmitted edit", model.query)
        assertEquals(Pane.List, model.pane)
        back(); assertEquals(Pane.Spine, model.pane)
        back(); assertEquals(Section.Home, model.section)
        back(); assertEquals(1, exits)
    }

    @Test fun authenticationAndKeyboardReturnToTheirOpeningAction() {
        change { model.gate = Gate.Welcome; model.gateIndex = 1 }
        ok(); assertEquals(Gate.Password, model.gate)
        ok(); rule.waitUntil(5_000) {
            androidx.core.view.ViewCompat.getRootWindowInsets(rule.activity.window.decorView)?.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime()) == true
        }
        // Native keyboard animation/accessibility is outside the Compose clock.
        UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).waitForIdle(2_000)
        back(); assertEquals(Gate.Password, model.gate)
        rule.waitUntil(5_000) {
            androidx.core.view.ViewCompat.getRootWindowInsets(rule.activity.window.decorView)?.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime()) != true
        }
        rule.waitUntil(5_000) { model.keyboard == 0 }
        back(); assertEquals(Gate.Welcome, model.gate); assertEquals(1, model.gateIndex)
        repeat(2) { down() }; ok(); assertEquals(Gate.Form, model.gate)
        back(); assertEquals(Gate.Welcome, model.gate); assertEquals(3, model.gateIndex)
        down(); ok(); assertEquals("recover", model.form?.action)
        back(); assertEquals(4, model.gateIndex)
        change { model.gateIndex = 0 }
        ok(); rule.waitUntil(5_000) { model.code.isNotBlank() }
        back(); assertEquals(Gate.Welcome, model.gate); assertEquals(0, model.gateIndex)
    }

    @Test fun profileRetryPinAndBackRetainSettingsCaller() {
        source.failProfiles = true
        section(Section.Settings); open("profiles")
        rule.waitUntil(5_000) { model.profilesFailed }
        right(); assertEquals(1, model.gateIndex); fullyVisible()
        left(); source.failProfiles = false; ok()
        rule.waitUntil(5_000) { model.rows.size == 12 }
        repeat(9) { right() }; fullyVisible()
        ok(); assertEquals(Gate.Pin, model.gate)
        back(); assertEquals(Gate.Profiles, model.gate); assertEquals(9, model.gateIndex); fullyVisible()
        back(); assertEquals(Gate.App, model.gate); assertEquals("settings", model.pageKind)
        assertEquals("profiles", model.selected()?.action)
    }

    @Test fun nestedConfirmationAndBusyCancelRemainNavigable() {
        section(Section.Settings); open("manage-profiles"); open("edit-profile")
        change { model.form!!.values["name"] = "Edited name"; model.form!!.values["operation"] = "Delete profile"; model.gateIndex = model.form!!.fields.size }
        ok(); assertEquals("delete-profile", model.form?.action)
        back(); assertEquals("Edited name", model.form?.values?.get("name")); assertEquals(4, model.gateIndex)
        back(); back(); open("recover")
        source.holdAccount = true
        change { model.form!!.values["email"] = "fixture@example.invalid"; model.gateIndex = 1 }
        ok(); rule.waitUntil(5_000) { model.form?.busy == true }
        down(); assertEquals(2, model.gateIndex); rule.onNodeWithText("Cancel").assertIsDisplayed()
        ok(); assertEquals(Gate.App, model.gate)
        source.account.complete(Unit)
        rule.waitForIdle(); assertEquals(Gate.App, model.gate); assertEquals("settings", model.pageKind)
    }

    @Test fun changedTargetDoesNotActivateOnOkReleaseAndRapidBackIsNotDebounced() {
        section(Section.Mine)
        val start = android.os.SystemClock.uptimeMillis()
        change { model.remoteKey(KeyEvent(start, start, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 0), Key.DirectionCenter) }
        change { model.rows = listOf(Entry("Substitute", action = "recover")) }
        change { model.remoteKey(KeyEvent(start, start + 60, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER, 0), Key.DirectionCenter) }
        assertEquals(Gate.App, model.gate)
        change { model.back(); model.back(); model.back() }
        assertEquals(1, exits)
        change { model.onKey(Key.Back, 3) }
        assertEquals(1, exits)
    }

    @Test fun latePlaybackResultCannotReopenAfterBack() {
        section(Section.Progress); ok()
        rule.waitUntil(5_000) { model.actionsFor(model.selected()).firstOrNull() != "Cancel" }
        source.holdPlan = true
        ok(); rule.waitUntil(5_000) { source.planStarted }
        back(); assertNull(model.player)
        source.plan.complete(Unit)
        rule.waitForIdle(); assertNull(model.player); assertEquals(Pane.Inspector, model.pane)
        back(); assertEquals(Pane.List, model.pane)
    }

    @Test fun emptyOfflineRestrictedAndExpiredScreensAlwaysHaveAnExit() {
        for(rows in listOf(emptyList(), listOf(Entry("Empty library", action="none")), listOf(Entry("Try again", action="retry")), listOf(Entry("Restricted", action="none")), listOf(Entry("Sign in again", action="sign-in")))) {
            section(Section.Mine)
            change { model.rows = rows; model.pane = Pane.List }
            down(); right(); up()
            back(); assertEquals(Pane.Spine, model.pane)
            back(); assertEquals(Section.Home, model.section)
        }
        section(Section.Search)
        change { model.query = "No result"; source.noResults = true }
        right(); ok(); rule.waitUntil(5_000) { !model.loading }
        down(); assertTrue(model.listIndex < 2)
        back(); assertEquals("No result", model.query)
    }

    @Test fun longAccountFormsRevealCancelAndKeepOptionNavigationSpatial() {
        change { model.gate = Gate.Welcome; model.gateIndex = 3 }
        ok(); assertEquals(6, model.form?.fields?.size)
        repeat(5) { down() }
        right(); assertEquals("Yes", model.form?.values?.get("requiredAgreement"))
        left(); assertEquals("No", model.form?.values?.get("requiredAgreement"))
        down(); rule.onNodeWithText("Create account").assertIsDisplayed()
        down(); rule.onNodeWithText("Cancel").assertIsDisplayed()
        ok(); assertEquals(Gate.Welcome, model.gate); assertEquals(3, model.gateIndex)
    }

    @Test fun silentPlayerFailureUsesRemoteActionsAndRestoresCaller() {
        section(Section.Progress); ok()
        change { model.player = Plan("", "", "", "fixture", "Synthetic playback failure", 0, false, false) }
        rule.onNodeWithTag("player-error").assertIsDisplayed()
        right(); up(); down(); ok()
        assertNull(model.player); assertEquals(Pane.Inspector, model.pane)
        change { model.player = Plan("", "", "", "fixture", "Synthetic playback failure", 0, false, false) }
        back(); assertNull(model.player); assertEquals(Pane.Inspector, model.pane)
    }

    @Test fun playerBackReadsRecomposedOverlayStateAndLeavesSystemKeysAlone() {
        val credits = mutableStateOf(false)
        var result = PlayerBackDestination.Caller
        change { rule.activity.setContent { BindPlayerBack(model) { result = playerBackDestination(false, credits.value, PlayerFocus.Next, false, false, false) } } }
        change { credits.value = true }
        change { model.playerBack!!.invoke() }
        assertEquals(PlayerBackDestination.Credits, result)
        change { credits.value = false }
        change { model.playerBack!!.invoke() }
        assertEquals(PlayerBackDestination.Caller, result)
        assertEquals(PlayerBackDestination.Tracks, playerBackDestination(true, true, PlayerFocus.Next, true, false, false))
        assertEquals(PlayerBackDestination.Transport, playerBackDestination(false, false, PlayerFocus.Transport, true, false, false))
        assertEquals(PlayerBackDestination.Caller, playerBackDestination(false, false, PlayerFocus.Transport, true, true, false))
        assertEquals(PlayerBackDestination.Caller, playerBackDestination(false, false, PlayerFocus.Transport, true, false, true))
        assertFalse(playerRemoteKey(Key.Back)); assertFalse(playerRemoteKey(Key.VolumeUp)); assertTrue(playerRemoteKey(Key.MediaPlayPause))
        change { rule.activity.setContent { } }; assertNull(model.playerBack)
    }
}

private class NavigationBrowse : Browse {
    override val signedIn = true
    override val profileName = "Fixture"
    override val versionName = "navigation-fixture"
    override val previewsEnabled = false
    var failProfiles = false
    var noResults = false
    val saved = mutableStateOf(false)
    var heldSeason = ""
    var failedSeason = ""
    val season = CompletableDeferred<Unit>()
    var suppliedNext: Entry? = null
    var holdAccount = false
    var holdPlan = false
    var planStarted = false
    val account = CompletableDeferred<Unit>()
    val plan = CompletableDeferred<Unit>()
    override fun hasStoredSession() = true
    override suspend fun restore() = true
    override fun needsProfilePick() = false
    override fun cached(load: Load): List<Entry> {
      if(load.kind == "episodes" && load.extra == failedSeason && failedSeason.isNotBlank()) return emptyList()
      return when(load.kind) {
        "search" -> if(load.ref.isBlank()) listOf(Entry("Title", action="query"), Entry("Search", action="submit-search")) else if(noResults) emptyList() else posters()
        "home", "mine", "movies", "group", "related" -> posters()
        "show" -> (1..24).map { Entry("Season $it", "$it episodes", action="season", ref="fixture-section", extra="$it") } + listOf(Entry("About", "Follow the team as they investigate a new lead.", action="none"), Entry("You May Also Like", action="related", ref=load.ref), Entry("Save series to My List", action="save-show", ref=load.ref))
        "profiles", "manage-profiles" -> (0..11).map { Entry("Profile $it", if(it == 0) "Active" else "", action=if(load.kind == "profiles") "profile" else "edit-profile", ref="profile-$it", extra=if(it == 9) "pin" else "") }
        "episodes", "history", "progress", "guide" -> (0..31).map { Entry("Episode $it", "Synthetic episode", action="play", ref="${load.extra}:episode-$it", seasonNumber=load.extra.toIntOrNull() ?: 1, episodeNumber=it+1, durationMs=2_700_000, synopsis="The team follows a different lead in episode $it.", metadata=listOf("45m", "Drama")) }
        "channels", "sports" -> (0..31).map { Entry("Channel $it", action="guide", ref="channel-$it") }
        "settings", "account" -> listOf("profiles", "manage-profiles", "subscription", "devices", "help", "history", "diagnostics", "recover", "sign-in", "information").map { Entry(it, "Synthetic action", action=it) } + (0..23).map { Entry("Preference $it", action="none") }
        "subscription", "devices", "help", "diagnostics" -> (0..31).map { Entry("Item $it", "Synthetic information", action="none") }
        else -> emptyList()
      }
    }
    private fun posters() = (0..41).map { Entry("Series $it", action="show", ref="series-$it") }
    override fun save(load: Load, rows: List<Entry>) {}
    override suspend fun first(load: Load): Slice {
        if(load.kind == "episodes" && load.extra == heldSeason && heldSeason.isNotBlank()) withContext(NonCancellable) { season.await() }
        if(load.kind == "episodes" && load.extra == failedSeason && failedSeason.isNotBlank()) error("Synthetic episode failure")
        return Slice(cached(load), null)
    }
    override suspend fun more(load: Load, cursor: Int) = Slice(emptyList(), null)
    override suspend fun present(kind: String, rows: List<Entry>) = rows
    override suspend fun beginCode() = CodeStart("FIXTURE", 30_000, 90_000)
    override suspend fun poll() = false
    override fun cancel() {}
    override suspend fun password(email: String, password: String) {}
    override suspend fun signOut() {}
    override suspend fun switchProfile(id: String) {}
    override suspend fun entries(load: Load): List<Entry> { if(failProfiles && load.kind == "profiles") error("Synthetic connection failure"); return cached(load) }
    override suspend fun accountAction(action: String, values: Map<String, String>) { if(holdAccount) withContext(NonCancellable) { account.await() } }
    override suspend fun nextEpisode(entry: Entry): Entry? = suppliedNext?.takeUnless { it.ref == entry.ref }
    override suspend fun plan(contentId: String, resume: Boolean, live: Boolean, title: String): Plan {
        planStarted = true
        if(holdPlan) withContext(NonCancellable) { plan.await() }
        return Plan("", "", "", contentId, title, 0, false, false)
    }
    override fun toggleSave(entry: Entry): Boolean { saved.value = !saved.value; return saved.value }
    override fun isSaved(ref: String) = saved.value
    override fun progressOf(ref: String) = 0L
    override fun diagnostics() = ""
    override fun noteProgress(contentId: String, title: String, image: String, positionMs: Long, finished: Boolean, live: Boolean) {}
}
