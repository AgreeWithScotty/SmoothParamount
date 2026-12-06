package com.scotty.paramounttv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.scotty.paramounttv.catalog.CodeStart
import com.scotty.paramounttv.catalog.Entry
import com.scotty.paramounttv.catalog.Load
import com.scotty.paramounttv.catalog.Plan
import com.scotty.paramounttv.catalog.Slice
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RemoteNavigationTest {
    private val fake = FakeBrowse()

    init { MainActivity.sourceOverride = fake }

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Before fun install() { MainActivity.sourceOverride = fake }
    @After fun clear() { MainActivity.sourceOverride = null }

    @Test fun dPadWalksEveryScreenAndRestoresFocus() {
        rule.waitForIdle()
        await("welcome-selected", "Activation")
        down()
        await("welcome-selected", "Email")
        down()
        await("welcome-selected", "Browse")
        ok()
        await("page-title", "Home")
        await("selected-spine", "Home")
        fastScrollKeepsASelection()
        section("TV")
        section("Movies")
        down()
        await("selected-row", "A–Z")
        right()
        await("selected-row", "Horror")
        ok()
        await("page-title", "Horror")
        await("page-status", "3 titles")
        await("selected-row", "One")
        back()
        await("selected-row", "Horror")
        section("TV")
        down()
        ok()
        await("page-title", "Dramas")
        ok()
        await("page-title", "Yellowjackets")
        right()
        await("selected-row", "Season 1")
        ok()
        await("selected-row", "S1 E1")
        back()
        await("selected-row", "Season 1")
        back()
        section("Collections")
        down(); ok()
        await("page-title", "Holiday")
        ok()
        await("selected-row", "Episode")
        back(); back()
        section("Live")
        down()
        await("selected-row", "CBS News")
        channelDown()
        await("selected-row", "CBS Sports HQ")
        ok()
        await("page-title", "guide")
        back()
        section("Sports")
        await("page-title", "Sports")
        section("My List")
        await("selected-spine", "My List")
        section("In Progress")
        section("Search")
        down()
        rule.onNodeWithTag("search-field").performTextInput("Yellow")
        down()
        ok()
        await("selected-row", "Yellowjackets")
        back()
        section("Settings")
        down()
        await("selected-row", "Sign in")
        down()
        await("selected-row", "Profiles")
        ok()
        await("page-title", "Who")
        await("selected-row", "Alex")
        down()
        await("selected-row", "Sam")
        back()
        await("page-title", "Home")
        section("Settings")
        down()
        await("selected-row", "Sign in")
        ok()
        await("welcome-selected", "Activation")
        ok()
        await("code-value", "TESTCODE")
        back()
        await("welcome-selected", "Activation")
        down(); down(); ok()
        section("Movies")
        down()
        right()
        ok()
        await("selected-row", "One")
        ok()
        await("selected-row", "Play")
        down()
        await("selected-row", "Save")
        ok()
        await("selected-row", "Remove")
        up(); ok()
        await("player-note", "No playback session")
        await("selected-row", "Play or pause")
        down(); down(); down(); ok()
        androidx.test.uiautomator.UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).pressBack()
        rule.waitForIdle()
        rule.onNodeWithTag("screen-player").assertIsDisplayed()
        await("selected-row", "Subtitles and audio")
        up(); up(); up()
        down()
        await("selected-row", "Back 10 seconds")
        mediaPlayPause()
        rule.onNodeWithTag("player-paused").assertIsDisplayed()
        back()
        await("selected-row", "Play")
        back()
        await("selected-row", "One")
        rule.onNodeWithTag("selected-spine").assertDoesNotExist()
    }

    private fun fastScrollKeepsASelection() {
        down()
        await("selected-row", "Home row 0")
        down()
        await("selected-row", "Home row 3")
        assertEquals(1, rule.onAllNodesWithTag("selected-row").fetchSemanticsNodes().size)
        back()
    }

    private fun section(label: String) {
        repeat(8) { up() }
        repeat(12) { left() }
        repeat(12) {
            try {
                rule.onNodeWithTag("selected-spine").assertTextContains(label, ignoreCase = true)
                rule.onNodeWithTag("page-title").assertTextContains(label, ignoreCase = true)
                return
            } catch (_: AssertionError) {
                right()
            }
        }
        error("Did not reach $label")
    }

    private fun up() = tap(Key.DirectionUp)

    private fun down() = tap(Key.DirectionDown)
    private fun left() = tap(Key.DirectionLeft)
    private fun right() = tap(Key.DirectionRight)
    private fun ok() = tap(Key.DirectionCenter)
    private fun channelDown() = tap(Key.ChannelDown)

    private fun tap(key: Key) {
        rule.onRoot().performKeyInput { pressKey(key) }
        rule.waitForIdle()
    }

    private fun back() {
        rule.activity.onBackPressedDispatcher.onBackPressed()
        rule.waitForIdle()
        Thread.sleep(80)
    }

    private fun mediaPlayPause() = tap(Key.MediaPlayPause)

    private fun await(tag: String, text: String) {
        rule.waitUntil(8_000) {
            try {
                rule.onNodeWithTag(tag).assertTextContains(text, substring = true, ignoreCase = true)
                true
            } catch (_: Throwable) {
                false
            }
        }
        rule.onNodeWithTag(tag).assertTextContains(text, substring = true, ignoreCase = true)
    }
}

@RunWith(AndroidJUnit4::class)
class StoredSessionTest {
    private val fake = FakeBrowse()

    init {
        fake.stored = true
        fake.homeCache = listOf(Entry("Cached row", "Collection", "", "home", "/cached.json", "{}"))
        MainActivity.sourceOverride = fake
    }

    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Before fun install() { MainActivity.sourceOverride = fake }
    @After fun clear() { MainActivity.sourceOverride = null }

    @Test fun storedSessionOpensHome() {
        rule.waitUntil(8_000) {
            try {
                rule.onNodeWithTag("page-title").assertTextContains("Home", ignoreCase = true)
                true
            } catch (_: Throwable) {
                false
            }
        }
        rule.onNodeWithTag("welcome-selected").assertDoesNotExist()
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        rule.onNodeWithTag("page-title").assertTextContains("Home", ignoreCase = true)
        rule.onNodeWithTag("welcome-selected").assertDoesNotExist()
    }
}

class FakeBrowse : Browse {
    var completeActivation = false
    var signed = false
    var stored = false
    var homeCache: List<Entry> = emptyList()
    private val saved = LinkedHashSet<String>()
    override val signedIn get() = signed
    override val profileName = "Alex"
    override val versionName = "test"
    override fun hasStoredSession() = stored
    override suspend fun restore() = stored || signed
    override fun cached(load: Load) = if (load.kind == "home") homeCache else emptyList()
    override fun save(load: Load, rows: List<Entry>) { if (load.kind == "home") homeCache = rows }
    override suspend fun first(load: Load) = Slice(entries(load), null)
    override suspend fun more(load: Load, cursor: Int) = Slice(emptyList<Entry>(), null)
    override suspend fun present(kind: String, rows: List<Entry>) = rows
    override fun needsProfilePick() = signed
    override suspend fun beginCode() = CodeStart("TESTCODE", if (completeActivation) 10 else 60_000, 600_000)
    override suspend fun poll(): Boolean { if (completeActivation) signed = true; return completeActivation }
    override fun cancel() = Unit
    override suspend fun password(email: String, password: String) { signed = email.isNotEmpty() && password.isNotEmpty() }
    override suspend fun signOut() { signed = false }
    override suspend fun switchProfile(id: String) = Unit
    override suspend fun entries(load: Load): List<Entry> {
        if (load.kind == "profiles") kotlinx.coroutines.delay(10)
        return when (load.kind) {
        "home" -> List(20) { Entry("Home row $it", "Collection", "", "home", "/row/$it.json", "{}") }
        "groups" -> listOf(Entry("Dramas", "Shows", "", "group", "611"), Entry("Comedies", "Shows", "", "group", "605"))
        "group" -> listOf(Entry("Yellowjackets", "Drama", "", "show", "61457230"))
        "genres" -> listOf(Entry("A–Z", "Every movie", "", "movies", ""), Entry("Horror", "Genre", "", "movies", "horror"))
        "movies" -> listOf(Entry("One", "Horror", "", "play", "m1"), Entry("Two", "Horror", "", "play", "m2"), Entry("Three", "Horror", "", "play", "m3"))
        "collections" -> listOf(Entry("Holiday", "Collection", "", "hub", "holiday"))
        "hub" -> listOf(Entry("Classic Christmas", "", "", "hub-videos", "279"))
        "hub-videos" -> listOf(Entry("Episode", "S1 E1", "", "play", "ep"))
        "channels" -> listOf(
            Entry("CBS News", "Now", "", "guide", "cbs-news", "n1"),
            Entry("CBS Sports HQ", "Game", "", "guide", "sports", "n2"),
            Entry("Movies", "Film", "", "guide", "movies", "n3"),
        )
        "guide" -> listOf(Entry("Evening", "Tonight", "", "play", "n1", "live"))
        "sports" -> listOf(Entry("NFL on CBS", "Schedule", "", "show", "nfl"))
        "mine" -> if (saved.isEmpty()) listOf(Entry("Nothing saved on this device", "", "", "none")) else saved.map { Entry(it, "", "", "play", it) }
        "progress" -> listOf(Entry("Nothing in progress", "", "", "none"))
        "search" -> if (load.ref.isBlank()) emptyList() else listOf(Entry("Yellowjackets", "Result", "", "show", "61457230"))
        "show" -> listOf(
            Entry("About", "A series", "", "none"),
            Entry("Season 1", "10 episodes", "", "season", "301", "1"),
            Entry("Season 2", "9 episodes", "", "season", "301", "2"),
        )
        "episodes" -> listOf(Entry("It Girl", "S${load.extra} E1 · 59m", "", "play", "ep1"), Entry("Next", "S${load.extra} E2", "", "play", "ep2"))
        "settings" -> listOf(
            Entry("Sign in", "Activation code or email", "", "sign-in"),
            Entry("Profiles", "Switch profile", "", "profiles"),
            Entry("Diagnostics", "Redacted request log", "", "diagnostics"),
        )
        "diagnostics" -> listOf(Entry("home success http=200", "", "", "none"))
        "profiles" -> listOf(Entry("Alex", "Active", "", "profile", "a"), Entry("Sam", "Switch", "", "profile", "b"))
        else -> listOf(Entry("Empty", "", "", "none"))
        }
    }
    override suspend fun plan(contentId: String, resume: Boolean, live: Boolean, title: String) =
        Plan("", "", "", contentId, title, 0, live, false)
    override fun toggleSave(entry: Entry) = saved.add(entry.ref)
    override fun isSaved(ref: String) = saved.contains(ref)
    override fun progressOf(ref: String) = 0L
    override fun diagnostics() = "home success http=200"
    override fun noteProgress(contentId: String, title: String, image: String, positionMs: Long, finished: Boolean, live: Boolean) = Unit
}
