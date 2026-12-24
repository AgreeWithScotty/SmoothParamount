package com.scotty.paramounttv.catalog

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.CookieManager
import java.net.CookiePolicy
import java.net.HttpCookie
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Collections
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * US Paramount+ apps-api. Playback uses only the session-token manifest and license
 * the service returns for the selected content id. No alternate CDN is constructed.
 */
class ParamountClient(private val userAgent: String, private val enqueueProgress: (() -> Unit) -> Unit = { progressExecutor.execute(it) }, private val diagnosticSink: (String) -> Unit = {}) {
    private val cookies = CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER)
    private val log = ArrayList<String>()
    private val liveFallbacks = HashMap<String, String>()
    private val dmaTokens = HashMap<String, String>()
    private val connections = Collections.synchronizedSet(HashSet<HttpURLConnection>())
    private val connectionStages = java.util.concurrent.ConcurrentHashMap<HttpURLConnection, String>()
    internal val historyMetadata = java.util.concurrent.ConcurrentHashMap<String, Entry>()
    var deviceId: String = randomDevice()
    var locale: String = "en-us"
    @Volatile var account: JSONObject? = null
    private var challenge: JSONObject? = null
    private var verifiedAt = 0L

    val signedIn: Boolean get() = account != null
    val profileName: String get() = account?.optJSONObject("activeProfile")?.text("name") ?: ""

    fun cancel(includeAccount: Boolean = false) {
        val protected = setOf("configuration", "account_status", "activation_code", "activation_status", "account_login", "profile_switch", "profile_refresh", "profile_pin", "progress_sync", "progress_confirm_read", "account_history", "account_history_metadata", "account_continue", "account_next")
        val open = synchronized(connections) {
            connections.filter { includeAccount || connectionStages[it] !in protected }.also { connections.removeAll(it.toSet()) }
        }
        for (connection in open) runCatching { connection.disconnect() }
    }
    fun diagnostics(): String = synchronized(log) { log.joinToString("\n") }

    fun clearAccount() {
        account = null
        challenge = null
        cookies.cookieStore.removeAll()
        liveFallbacks.clear()
        dmaTokens.clear()
        watchListKeys.clear()
        historyMetadata.clear()
        verifiedAt = 0L
    }

    fun exportCookies(): JSONArray {
        val list = JSONArray()
        for (cookie in cookies.cookieStore.cookies) {
            if (cookie.hasExpired()) continue
            list.put(JSONObject()
                .put("name", cookie.name)
                .put("value", cookie.value)
                .put("version", cookie.version)
                .put("domain", cookie.domain ?: "www.paramountplus.com")
                .put("path", cookie.path ?: "/"))
        }
        return list
    }

    fun importCookies(list: JSONArray) {
        cookies.cookieStore.removeAll()
        for (i in 0 until list.length()) {
            val row = list.getJSONObject(i)
            val cookie = HttpCookie(row.getString("name"), row.getString("value"))
            cookie.version = row.optInt("version", 0)
            cookie.domain = row.getString("domain")
            cookie.path = row.optString("path", "/")
            cookie.secure = true
            cookies.cookieStore.add(URI.create(ROOT), cookie)
        }
    }

    fun bootstrap() {
        val response = get("/v2.0/androidphone/app/status.json", emptyMap(), "configuration")
        val app = response.getJSONObject("appVersion")
        if (!app.optBoolean("availableInRegion") || !app.text("clientRegion").equals("US", true)) {
            throw ApiException("configuration", "US_SERVICE_UNAVAILABLE_IN_REGION", 0)
        }
        val locales = response.optJSONArray("localesSupport")
        if (locales != null) {
            for (i in 0 until locales.length()) {
                val row = locales.optJSONObject(i) ?: continue
                if (row.optBoolean("isDefaultLanguage")) locale = row.text("lang").ifBlank { "en-us" }
            }
        }
    }

    fun beginCode(): CodeStart {
        clearAccount()
        bootstrap()
        val body = post("/v2.0/androidtv/ott/auth/code.json", mapOf("deviceId" to deviceId), "activation_code")
        val started = activationStart(body)
        challenge = body
        note("activation_timing", "interval_ms=${started.intervalMs} ttl_ms=${started.ttlMs}", 200)
        return started
    }

    fun pollCode(): Boolean {
        val pending = challenge ?: throw ApiException("activation_status", "NO_ACTIVATION", 0)
        val result = post(
            "/v2.0/androidtv/ott/auth/status.json",
            mapOf(
                "deviceId" to deviceId,
                "activationCode" to pending.getString("activationCode"),
                "deviceToken" to pending.getString("deviceToken"),
            ),
            "activation_status",
            tolerate = true,
        )
        if (result.optBoolean("regenerateCode")) throw ApiException("activation_status", "ACTIVATION_CODE_EXPIRED", 0)
        if (!result.optBoolean("success")) { note("activation_status", "waiting", 200); return false }
        note("activation_status", "activated", 200)
        verify()
        return true
    }

    fun password(email: String, password: String) {
        clearAccount()
        bootstrap()
        post(
            "/v2.0/androidtv/auth/login.json",
            mapOf("j_username" to email, "j_password" to password, "deviceId" to deviceId),
            "account_login",
        )
        verify()
    }

    @Synchronized fun verify() {
        val body = get("/v3.0/androidtv/login/status.json", emptyMap(), "account_status")
        val active = body.optJSONObject("activeProfile")
        if (active == null || active.text("id").isEmpty() || body.optJSONArray("accountProfiles") == null) {
            note("account_status", "not_authenticated", 200)
            account = null
            throw ApiException("account_status", "AUTHENTICATED_ACCOUNT_NOT_RETURNED", 0)
        }
        account = body
        verifiedAt = System.currentTimeMillis()
        note("account_verified", "success", 200)
    }

    fun profiles(): List<Entry> {
        val current = account ?: throw ApiException("profile", "SIGN_IN_REQUIRED", 0)
        val active = current.getJSONObject("activeProfile").getString("id")
        val fromKids = current.getJSONObject("activeProfile").text("profileType").let { it.contains("kid", true) || it.contains("child", true) }
        val rows = current.getJSONArray("accountProfiles")
        val items = ArrayList<Entry>()
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            val id = safeToken(row.getString("id"))
            val name = row.text("name").ifBlank { "Profile" }
            val kids = row.text("profileType").contains("kid", true)
            val locked = row.optBoolean("isLocked") || current.optBoolean("requirePinSwitchProfileEnabled") || (fromKids && id != active)
            val mark = listOf(if (id == active) "Active" else "Switch", if (row.text("profileType").contains("YOUNGER", true)) "Younger kids" else if (kids) "Kids" else "", if (locked) "PIN required" else "").filter { it.isNotBlank() }.joinToString(" · ")
            items.add(Entry(name, mark, row.text("profilePicPath"), "profile", id, if (locked) "pin" else ""))
        }
        return items
    }

    fun switchProfile(id: String, pin: String? = null) {
        if (account == null) throw ApiException("profile", "SIGN_IN_REQUIRED", 0)
        val target = profiles().firstOrNull { it.ref == id }
        val active = account?.optJSONObject("activeProfile")?.text("id")
        if (target?.extra == "pin" && id != active) {
            if (pin == null) throw ApiException("profile", "PROVIDER_PIN_REQUIRED", 0)
            val allowed = graph("query isValidParentalControlPIN(\u0024pin:String!){isValidParentalControlPIN(pin:\u0024pin)}", JSONObject().put("pin", pin), "profile_pin").optBoolean("isValidParentalControlPIN")
            if (!allowed) throw ApiException("profile_pin", "PIN_NOT_ACCEPTED", 0)
        }
        post("/v2.0/androidtv/user/account/profile/switch/${safeToken(id)}.json", emptyMap(), "profile_switch")
        verify()
    }

    fun load(load: Load): List<Entry> = when (load.kind) {
        "home" -> homeWithArt(walk("home", 40) { start -> homePage(start, 40) })
        "groups" -> groupsWithArt(groups())
        "group" -> group(load.ref)
        "genres" -> genresWithArt(genres(get("/v3.0/androidphone/movies/genre.json", emptyMap(), "genres")))
        "movies" -> if (load.ref == "popular") trending(get("/v3.0/androidphone/movies/trending.json", emptyMap(), "movies"))
        else movies(load.ref)
        "collections" -> collections()
        "hub" -> hub(load.ref)
        "hub-videos" -> hubVideos(load.ref)
        "channels" -> channels()
        "guide" -> guide(load.ref)
        "sports" -> sports()
        "search" -> if (load.ref.isBlank()) emptyList() else search(load.ref)
        "show" -> show(load.ref)
        "episodes" -> episodes(load.ref, load.extra)
        "related" -> related(load.ref)
        "home-open" -> openHome(load.ref, load.extra)
        "keep" -> keepWatching()
        else -> throw ApiException("dispatch", "UNSUPPORTED_LOAD", 0)
    }

    /** The first screenful. Does not walk later pages and does not wait on artwork. */
    fun firstSlice(load: Load): Slice = slice(load, 0)

    /** The following screenful. `cursor` is the offset [firstSlice] returned. */
    fun moreSlice(load: Load, cursor: Int): Slice = slice(load, cursor)

    /**
     * Fills artwork for rows that arrived without it. Requests run together.
     * A failed row keeps its title.
     */
    fun present(kind: String, rows: List<Entry>): List<Entry> = when (kind) {
        "home", "collections" -> parallel(rows) { paintRow(it) }
        "groups" -> parallel(rows) { paintGroup(it) }
        "genres" -> parallel(rows) { paintGenre(it) }
        else -> rows
    }

    private fun slice(load: Load, cursor: Int): Slice = when (load.kind) {
        "home" -> homeSlice(cursor)
        "groups" -> Slice(groups(), null)
        "group" -> Slice(group(load.ref), null)
        "genres" -> Slice(genres(get("/v3.0/androidphone/movies/genre.json", emptyMap(), "genres")), null)
        "movies" -> movieSlice(load.ref, cursor)
        "collections" -> collectionSlice()
        "hub" -> Slice(hub(load.ref), null)
        "hub-videos" -> Slice(hubVideos(load.ref), null)
        "channels" -> channelSlice(cursor)
        "guide" -> guideSlice(load.ref, cursor)
        "sports" -> sportsSlice()
        "search" -> Slice(if (load.ref.isBlank()) emptyList() else search(load.ref), null)
        "show" -> Slice(show(load.ref), null)
        "episodes" -> episodeSlice(load.ref, load.extra, cursor)
        "related" -> Slice(related(load.ref), null)
        "home-open" -> openHomeSlice(load.ref, load.extra, cursor)
        else -> throw ApiException("dispatch", "UNSUPPORTED_LOAD", 0)
    }

    private fun homeSlice(start: Int): Slice {
        val page = homePage(start, 12)
        return Slice(page.items, sliceNext(start, page.step, page.total, 12))
    }

    private fun movieSlice(genre: String, start: Int): Slice {
        if (genre == "popular") return Slice(trending(get("/v3.0/androidphone/movies/trending.json", emptyMap(), "movies")), null)
        val page = moviePage(genre, start, 40)
        return Slice(page.items, sliceNext(start, page.step, page.total, 40))
    }

    private fun episodeSlice(sectionId: String, season: String, begin: Int): Slice {
        val page = episodePage(sectionId, season, begin, 40)
        return Slice(page.items, sliceNext(begin, page.step, page.total, 40))
    }

    private fun channelSlice(start: Int): Slice {
        val dma = dmaOnce()
        val query = linkedMapOf(
            "start" to start.toString(),
            "rows" to "24",
            "_clientRegion" to "US",
            "showListing" to "true",
            "addOns" to "",
        )
        if (dma != null) query["dma"] = dma
        val page = channelPage(get("/v3.0/androidphone/live/channels.json", query, "live_channels"))
        return Slice(page.items, sliceNext(start, page.step, page.total, 24))
    }

    private fun guideSlice(slug: String, start: Int): Slice {
        val body = get(
            "/v3.0/androidphone/live/channels/${safeToken(slug)}/listings.json",
            mapOf("start" to start.toString(), "rows" to "25", "_clientRegion" to "US", "showListing" to "true"),
            "guide",
        )
        val rows = body.optJSONArray("listing") ?: JSONArray()
        if (!body.has("total")) throw ApiException("guide", "GUIDE_TOTAL_MISSING", 0)
        val page = Page(listings(rows), body.getInt("total"), rows.length())
        return Slice(page.items, sliceNext(start, page.step, page.total, 25))
    }

    private fun collectionSlice(): Slice {
        val first = homePage(0, 40)
        val picked = ArrayList<Entry>()
        picked.addAll(first.items.filter { it.detail == "promotion" || it.detail == "brands" })
        val more = sliceNext(0, first.step, first.total, 40)
        if (picked.isEmpty() && more != null) {
            picked.addAll(homePage(more, 40).items.filter { it.detail == "promotion" || it.detail == "brands" })
        }
        if (picked.isEmpty()) throw ApiException("collections", "NO_COLLECTIONS", 0)
        return Slice(picked, null)
    }

    private fun sportsSlice(): Slice {
        val showGroup = groups().firstOrNull { it.title.equals("Sports", true) }
        val shows = if (showGroup != null) group(showGroup.ref).take(18) else emptyList()
        val films = try { moviePage("sports", 0, 12).items } catch (_: Exception) { emptyList() }
        return Slice(shows + films, null)
    }

    private fun openHomeSlice(path: String, paramsJson: String, start: Int): Slice {
        val safe = servicePath(path)
        val params = linkedMapOf<String, String>()
        val extra = if (paramsJson.isBlank()) JSONObject() else JSONObject(paramsJson)
        val keys = extra.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = extra.opt(key)
            if (value != null && value != JSONObject.NULL) params[key] = value.toString()
        }
        params["rows"] = "24"
        params["start"] = start.toString()
        params.putIfAbsent("_clientRegion", "US")
        account?.optJSONObject("activeProfile")?.text("userId")?.takeIf { it.isNotEmpty() }?.let { params.putIfAbsent("userId", it) }
        val body = get("/v3.0/androidphone$safe", params, "collection")
        val items = when {
            safe.endsWith("/promotions.json") -> promotions(body)
            safe.endsWith("/listings.json") -> listings(body.optJSONArray("listing") ?: JSONArray())
            safe.endsWith("/channels.json") -> channelPage(body).items
            else -> carousel(body)
        }
        val total = when {
            body.has("total") -> body.getInt("total")
            body.has("numFound") -> body.getInt("numFound")
            else -> null
        }
        return Slice(items, sliceNext(start, items.size, total, 24))
    }

    private var dmaCached = false
    private var dmaValue: String? = null

    private fun dmaOnce(): String? {
        if (dmaCached) return dmaValue
        dmaCached = true
        dmaValue = try { localDma() } catch (_: Exception) { null }
        return dmaValue
    }

    private fun parallel(rows: List<Entry>, block: (Entry) -> Entry): List<Entry> {
        if (rows.isEmpty()) return rows
        val pool = Executors.newFixedThreadPool(6)
        try {
            val jobs = rows.map { row -> pool.submit<Entry> { runCatching { block(row) }.getOrDefault(row) } }
            return jobs.mapIndexed { index, job -> runCatching { job.get(25, TimeUnit.SECONDS) }.getOrElse { rows[index] } }
        } finally {
            pool.shutdownNow()
        }
    }

    private fun paintRow(row: Entry): Entry {
        if (row.action != "home" || row.image.isNotEmpty() || row.backdrop.isNotEmpty()) return row
        val sampled = try { sampleArts(row) } catch (_: Exception) { emptyList() }
        val items = sampled.ifEmpty { try { search(row.title.take(48)).take(4) } catch (_: Exception) { emptyList() } }
        val poster = items.firstOrNull { it.image.isNotEmpty() }?.image.orEmpty()
        val land = items.firstOrNull { it.backdrop.isNotEmpty() }?.backdrop.orEmpty()
        if (poster.isEmpty() && land.isEmpty()) return row
        return row.copy(image = poster, backdrop = land.ifEmpty { poster })
    }

    private fun paintGroup(row: Entry): Entry {
        if (row.backdrop.isNotEmpty() || row.image.isNotEmpty()) return row
        val art = try { firstShowArt(row.ref) } catch (_: Exception) { "" }
        return if (art.isEmpty()) row else row.copy(backdrop = art)
    }

    private fun paintGenre(row: Entry): Entry {
        if (row.image.isNotEmpty() || row.backdrop.isNotEmpty()) return row
        val first = try {
            if (row.ref == "popular") trending(get("/v3.0/androidphone/movies/trending.json", emptyMap(), "genre_art")).firstOrNull()
            else moviePage(row.ref, 0, 1).items.firstOrNull()
        } catch (_: Exception) { null } ?: return row
        return row.copy(image = first.image, backdrop = first.backdrop.ifEmpty { first.image }, logo = first.logo)
    }

    fun moviePage(genre: String, start: Int, rows: Int): Page<Entry> {
        val query = linkedMapOf(
            "includeTrailerInfo" to "false",
            "packageCode" to "CBS_ALL_ACCESS_AD_FREE_PACKAGE",
            "platformType" to "androidphone",
            "start" to start.toString(),
            "rows" to rows.toString(),
            "includeContentInfo" to "true",
        )
        if (genre.isNotEmpty()) query["genre"] = genre
        return moviePage(get("/v3.0/androidphone/movies.json", query, "movies"))
    }

    fun episodePage(sectionId: String, season: String, begin: Int, rows: Int): Page<Entry> {
        val query = linkedMapOf("rows" to rows.toString(), "begin" to begin.toString())
        if (season.isNotEmpty()) {
            query["params"] = "seasonNum=$season"
            query["seasonNum"] = season
        }
        return episodePage(get("/v2.0/androidphone/videos/section/${safeToken(sectionId)}.json", query, "episodes"))
    }

    fun homePage(start: Int, rows: Int): Page<Entry> {
        val query = mapOf(
            "minProximity" to "1",
            "minCarouselItems" to "1",
            "maxCarouselItems" to "1",
            "rows" to rows.toString(),
            "start" to start.toString(),
        )
        return homeRows(get("/v3.0/androidphone/home/configurator.json", query, "home"))
    }

    fun plan(contentId: String, resume: Boolean, live: Boolean, title: String, localMs: Long): Plan {
        if (account == null) throw ApiException("playback", "SIGN_IN_REQUIRED", 0)
        refreshSession()
        val id = safeToken(contentId)
        if (live) {
            val fallback = liveFallbacks[id]
            if (fallback != null && https(fallback)) {
                note("playback_plan", "success", 200)
                return Plan(fallback, "", "", id, title, 0, true, false)
            }
        }
        val session = get("/v3.1/androidphone/irdeto-control/session-token.json", mapOf("contentId" to id), "playback_session")
        var manifest = session.text("streamingUrl")
        val license = session.text("url")
        val token = session.text("ls_session")
        if (manifest.isEmpty() && live) {
            val fallback = liveFallbacks[id]
            if (fallback != null && https(fallback)) manifest = fallback
        }
        if (!https(manifest)) throw ApiException("playback_session", "PROVIDER_DID_NOT_RETURN_HTTPS_STREAM", 0)
        val widevine = license.lowercase().contains("widevine")
        if (widevine && (!https(license) || token.isEmpty())) throw ApiException("playback_session", "INCOMPLETE_WIDEVINE_SESSION", 0)
        if (license.isNotEmpty() && !widevine) throw ApiException("playback_session", "UNSUPPORTED_RETURNED_DRM", 0)
        var position = 0L
        if (resume && !live) {
            try {
                val progress = get("/v3.0/androidphone/video/streams.json", mapOf("contentId" to id), "resume_position")
                position = progress.optLong("mediaTime").coerceAtLeast(0) * 1000
            } catch (error: ApiException) {
                note("resume_position", error.code, error.http)
                position = localMs.coerceAtLeast(0)
            }
            if (position == 0L) position = localMs.coerceAtLeast(0)
        }
        note("playback_plan", "success", 200)
        return Plan(manifest, license, token, id, title, position, live, widevine)
    }

    fun resumePosition(contentId: String, stage: String = "resume_position"): Long {
        if (!signedIn) throw ApiException("resume_position", "SIGN_IN_REQUIRED", 0)
        val body = get("/v3.0/androidphone/video/streams.json", mapOf("contentId" to safeToken(contentId)), stage)
        if (!body.has("mediaTime") || body.isNull("mediaTime")) throw ApiException("resume_position", "PROGRESS_NOT_RETURNED", 0)
        if (body.has("contentId") && body.text("contentId") != contentId) throw ApiException("resume_position", "PROGRESS_CONTENT_MISMATCH", 0)
        return body.optLong("mediaTime").coerceAtLeast(0) * 1000
    }

    internal fun accountViewingRead(path: String, stage: String, query: Map<String, String> = emptyMap()): JSONObject {
        refreshSession()
        val user = account?.optJSONObject("activeProfile")?.text("userId").orEmpty()
        if (user.isBlank()) throw ApiException(stage, "SIGN_IN_REQUIRED", 0)
        // History uses the profile selected in the native session. A userId query overrides
        // that context and is not part of the native history repository's request map.
        val context = if (stage == "account_next") mapOf("platformType" to "androidtv") else emptyMap()
        return get(path, query + context, stage)
    }

    private var watchListVersion = "v3.1"
    private val watchListKeys = java.util.concurrent.ConcurrentHashMap<String, String>()

    private fun watchListUser(): String = account?.optJSONObject("activeProfile")?.text("userId")?.takeIf { it.isNotBlank() }
        ?: throw ApiException("my_list_read", "SIGN_IN_REQUIRED", 0)

    private fun watchListRequest(path: String, query: Map<String, String>, write: Boolean = false): JSONObject {
        fun request(version: String): JSONObject = exchange("$API/$version/androidtv/user/$path.json", query, if (write) "POST" else "GET", null, if (write) "my_list_write" else "my_list_read", true, false)
        return try { request(watchListVersion) } catch (error: ApiException) {
            if (watchListVersion != "v3.1" || error.http !in setOf(404, 405)) throw error
            watchListVersion = "v3.0"; request(watchListVersion)
        }
    }

    fun myList(): List<Entry> {
        refreshSession()
        val user = watchListUser()
        val keys = HashMap<String, String>()
        val items = ArrayList<Entry>()
        var start = 0
        repeat(80) {
            val body = watchListRequest("watchlist", mapOf("userId" to user, "start" to start.toString(), "rows" to "40"))
            val rows = body.optJSONArray("watchList") ?: throw ApiException("my_list_read", "WATCHLIST_NOT_RETURNED", 0)
            for (i in 0 until rows.length()) {
                val row = rows.optJSONObject(i) ?: continue
                val content = row.optJSONObject("content") ?: continue
                val kind = row.text("contentType").ifBlank { row.text("content_type") }.lowercase()
                val entry = when {
                    kind.contains("show") -> showEntry(content)
                    kind.contains("movie") -> videoEntry(content) ?: videoEntry(JSONObject(content.toString()).apply { remove("movieContent") })
                    kind.contains("channel") -> content.text("slug").takeIf { it.isNotBlank() }?.let { slug -> Entry(content.text("channelName").ifBlank { content.text("title") }, "Live channel", filesUrl(content.text("filePathLogo")), "guide", slug) }
                    else -> null
                } ?: continue
                items += entry
                row.text("watchListId").ifBlank { row.text("watchlistId") }.takeIf { it.isNotBlank() }?.let { keys[entry.ref] = it }
            }
            start += rows.length()
            val total = body.optInt("total", start)
            if (start >= total || rows.length() < 40) {
                watchListKeys.clear(); watchListKeys.putAll(keys)
                return items.distinctBy { it.ref }
            }
        }
        throw ApiException("my_list_read", "WATCHLIST_PAGINATION_LIMIT", 0)
    }

    /** Native TV watchlist protocol: typed content IDs on add; server watchlist UUID on remove. */
    fun saveMyList(entry: Entry, wasSaved: Boolean): Boolean {
        refreshSession()
        val user = watchListUser()
        if (wasSaved) {
            val kind = if (entry.action == "show") "show" else if (entry.action == "guide") "channel" else "movie"
            val version = if (kind == "channel") "v3.1" else "v3.0"
            val exists = get("/$version/androidtv/user/watchlist/$kind/${safeToken(entry.ref)}/exists.json", mapOf("userId" to user), "my_list_read")
            if (exists.optBoolean("foundWatchList") || exists.optBoolean("watchListFound")) {
                val uuid = exists.optJSONObject("watchList")?.text("uuidId")?.takeIf { it.isNotBlank() } ?: watchListKeys[entry.ref]
                    ?: throw ApiException("my_list_write", "WATCHLIST_ENTRY_NOT_FOUND", 0)
                exchange("$API/v3.1/androidtv/user/watchlist/remove.json", mapOf("userId" to user, "watchListUUID" to uuid), "POST", null, "my_list_write", true, false)
            }
        } else {
            val key = if (entry.action == "show") "showId" else if (entry.action == "guide") "channelSlug" else "movieContentId"
            watchListRequest("watchlist/add", mapOf("userId" to user, key to safeToken(entry.ref)), true)
        }
        val present = myList().any { it.ref == entry.ref }
        if (present == wasSaved) throw ApiException("my_list_write", "MY_LIST_WRITE_NOT_CONFIRMED", 0)
        return present
    }

    internal fun graph(query: String, variables: JSONObject, stage: String, anonymous: Boolean = false, signup: Boolean = false): JSONObject {
        if (!anonymous && !signedIn) throw ApiException(stage, "SIGN_IN_REQUIRED", 0)
        val operation = Regex("(?:query|mutation)\\s+([A-Za-z0-9_]+)").find(query)?.groupValues?.get(1)
        val response = exchange("$ROOT/api/tn/${if (signup) "signup" else "app-shell"}/graphql/", emptyMap(), "POST", null, stage, true, false,
            JSONObject().put("query", query).put("variables", variables).put("operationName", operation ?: JSONObject.NULL).toString())
        if (response.optJSONArray("errors")?.length()?.let { it > 0 } == true) {
            val message = response.getJSONArray("errors").optJSONObject(0)?.optString("message").orEmpty()
            val category = when {
                message.contains("Cannot query field", true) -> "OPERATION_UNAVAILABLE"
                message.contains("syntax", true) -> "QUERY_SYNTAX"
                message.contains("variable", true) -> "INVALID_VARIABLE"
                message.contains("auth", true) || message.contains("logged", true) -> "NOT_AUTHORIZED"
                message.contains("csrf", true) -> "CSRF_REQUIRED"
                message.contains("operationName", true) -> "OPERATION_NAME_REQUIRED"
                else -> "PROVIDER_FEATURE_REJECTED"
            }
            note(stage, category, 200)
            throw ApiException(stage, category, 0)
        }
        return response.optJSONObject("data") ?: throw ApiException(stage, "GRAPHQL_DATA_NOT_RETURNED", 0)
    }

    @Synchronized private fun refreshSession() {
        if (!signedIn) throw ApiException("account_status", "SIGN_IN_REQUIRED", 0)
        if (System.currentTimeMillis() - verifiedAt < 15 * 60_000) return
        val id = account?.optJSONObject("activeProfile")?.text("id").orEmpty()
        if (id.isNotBlank()) post("/v2.0/androidtv/user/account/profile/switch/${safeToken(id)}.json", emptyMap(), "profile_refresh")
        verify()
    }

    fun beacon(contentId: String, positionMs: Long, completed: Boolean = false, seriesId: String = "", onResult: (Boolean) -> Unit = {}) {
        val profile = account?.optJSONObject("activeProfile") ?: run { onResult(false); return }
        if (positionMs < 0) { onResult(false); return }
        val profileId = profile.text("id")
        val query = linkedMapOf(
            "contentid" to contentId, "userid" to profile.text("userId"),
            "profileid" to profile.text("referenceProfileId"), "medtime" to (positionMs / 1000).toString(),
            "premium" to "true", "sessionid" to "", "platform" to "",
        )
        enqueueProgress {
            try {
                if(account?.optJSONObject("activeProfile")?.text("id") != profileId) {
                    note("progress_sync", "cancelled_profile_changed", 0); onResult(false); return@enqueueProgress
                }
                val response = exchange("https://sparrow.paramountplus.com/streamer/v1.0/ingest/beacon.json", query, "GET", null, "progress_sync", false, false)
                if(!response.optBoolean("success")) throw ApiException("progress_sync", "PROGRESS_WRITE_REJECTED", 200)
                if(account?.optJSONObject("activeProfile")?.text("id") != profileId) {
                    note("progress_confirm", "profile_changed_ignored", 0); onResult(false); return@enqueueProgress
                }
                if(completed) {
                    // Read completion evidence, not a proximity tolerance around the submitted time.
                    var confirmed = false
                    for(attempt in 1..3) {
                        if(account?.optJSONObject("activeProfile")?.text("id") != profileId) break
                        val history = runCatching { accountHistory(seriesId) }.onFailure {
                            note("completion_history_read", (it as? ApiException)?.code ?: it.javaClass.simpleName, (it as? ApiException)?.http ?: 0)
                        }.getOrDefault(emptyList())
                        confirmed = history.any { it.entry.ref == contentId && (it.watched == true ||
                            it.entry.durationMs > 0 && (it.positionMs ?: 0L) >= it.entry.durationMs) }
                        if(!confirmed) confirmed = runCatching { accountContinueWatching().any {
                            it.current.entry.ref == contentId && (it.finished == true ||
                                it.current.entry.durationMs > 0 && (it.current.positionMs ?: 0L) >= it.current.entry.durationMs)
                        } }.onFailure {
                            note("completion_continue_read", (it as? ApiException)?.code ?: it.javaClass.simpleName, (it as? ApiException)?.http ?: 0)
                        }.getOrDefault(false)
                        if(!confirmed) {
                            val actual = viewingMetadata(Entry("Program", action = "play", ref = contentId))
                            if(actual.durationMs > 0) confirmed = resumePosition(contentId, "progress_confirm_read") >= actual.durationMs
                        }
                        note("completion_confirm", "attempt=$attempt watched=$confirmed", 200)
                        if(confirmed) break
                        if(attempt < 3) Thread.sleep(attempt * 500L)
                    }
                    onResult(confirmed)
                } else {
                    val saved = resumePosition(contentId, "progress_confirm_read")
                    val confirmed = kotlin.math.abs(saved - positionMs) <= 15_000
                    note("progress_confirm", if(confirmed) "confirmed" else "not_yet_visible", 200)
                    onResult(confirmed)
                }
            } catch(error: Exception) {
                note(if(completed) "completion_sync" else "progress_sync", (error as? ApiException)?.code ?: error.javaClass.simpleName, (error as? ApiException)?.http ?: 0)
                onResult(false)
            }
        }
    }

    fun playbackEvent(stage: String, outcome: String) { note(stage, outcome, 0) }

    private fun movies(genre: String): List<Entry> {
        val items = walk("movies", 40) { start -> moviePage(genre, start, 40) }
        requireUnique("movies", items)
        return items
    }

    private fun episodes(sectionId: String, season: String): List<Entry> {
        val items = walk("episodes", 40) { begin -> episodePage(sectionId, season, begin, 40) }
        requireUnique("episodes", items)
        return items
    }

    private fun groups(): List<Entry> {
        val rows = get("/v2.0/androidphone/shows/groups.json", mapOf("includeAllShowGroups" to "true"), "show_groups")
            .getJSONArray("showGroups")
        val items = ArrayList<Entry>()
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            val id = row.opt("id")?.toString() ?: continue
            if (!Regex("[A-Za-z0-9_.:-]{1,80}").matches(id)) continue
            items.add(Entry(row.text("title").ifBlank { "Shows" }, "Shows", "", "group", id, ""))
        }
        if (items.isEmpty()) throw ApiException("show_groups", "NO_SHOW_GROUPS", 0)
        return items
    }

    private fun group(id: String): List<Entry> {
        val body = get("/v2.0/androidphone/shows/group/${safeToken(id)}.json", mapOf("includeAllShowGroups" to "true"), "show_group")
        val group = body.getJSONObject("group")
        val rows = group.optJSONArray("showGroupItems") ?: JSONArray()
        val items = showRows(rows)
        if (group.has("totalShowGroupCount") && !group.isNull("totalShowGroupCount")) {
            val total = group.getInt("totalShowGroupCount")
            if (items.size < total) throw ApiException("show_group", "PAGINATION_SHORT", 0)
        }
        return items
    }

    private fun show(id: String): List<Entry> {
        val safe = safeToken(id)
        val data = get("/v3.0/androidphone/shows/$safe.json", emptyMap(), "show_detail")
        val info = data.getJSONObject("show").getJSONArray("results").getJSONObject(0)
        val menu = get("/v3.0/androidphone/shows/$safe/menu.json", emptyMap(), "show_menu")
            .getJSONArray("showMenu").getJSONObject(0).getJSONArray("links")
        val out = ArrayList<Entry>()
        val assets = data.optJSONObject("showAssets")
        val poster = posterUrl(assets)
        val hero = backdropUrl(assets).ifEmpty { poster }
        val mark = logoUrl(assets)
        val about = info.text("about")
        if (about.isNotBlank() || hero.isNotEmpty()) out.add(Entry("About", about, hero, "none", "", "", hero, mark))
        for (i in 0 until menu.length()) {
            val link = menu.optJSONObject(i) ?: continue
            val unique = link.text("videoConfigUniqueName")
            if (unique.isNotEmpty()) {
                val config = get(
                    "/v2.0/androidphone/shows/$safe/videos/config/${safeToken(unique)}.json",
                    mapOf("platformType" to "apps", "rows" to "1", "begin" to "0"),
                    "episode_sections",
                )
                val sections = config.optJSONArray("videoSectionMetadata") ?: continue
                if (config.optInt("numFound") == 0 || sections.length() == 0) continue
                val section = sections.getJSONObject(0)
                val sectionId = section.text("sectionId")
                if (sectionId.isEmpty()) continue
                val type = section.text("section_type")
                if (section.optBoolean("display_seasons") && type.lowercase().contains("episode")) {
                    val seasonJson = get("/v3.0/androidphone/shows/$safe/video/season/availability.json", emptyMap(), "seasons")
                    for (season in seasons(seasonJson)) {
                        out.add(Entry("Season ${season.number}", "${season.count} episodes", poster, "season", sectionId, season.number, hero, mark))
                    }
                } else {
                    out.add(Entry(link.text("title").ifBlank { type.ifBlank { "Videos" } }, type, "", "episodes", sectionId, ""))
                }
            } else if (link.text("page_type") == "related_shows") {
                out.add(Entry(link.text("title").ifBlank { "Related" }, "", "", "related", safe, ""))
            }
        }
        if (out.isEmpty()) throw ApiException("show_detail", "NO_SEASONS", 0)
        return out
    }

    private fun related(id: String): List<Entry> {
        val safe = safeToken(id)
        try {
            val rows = get("/v2.0/androidphone/shows/$safe/related/shows.json", emptyMap(), "related").optJSONArray("relatedShows") ?: JSONArray()
            val items = showRows(rows)
            if(items.isNotEmpty()) return items
        } catch(error: ApiException) {
            if(error.code == "SIGN_IN_REQUIRED") throw error
            note("related", "legacy_unavailable", error.http)
        }
        // Follow the first-party show page's supplied recommendation configuration.
        // Neither the show slug, carousel ID nor its opaque token is constructed here.
        val slug = graph("query ShowSlugById(\$id:String!){showSlugById(id:\$id){slug}}", JSONObject().put("id", safe), "related_slug", anonymous = !signedIn)
            .optJSONObject("showSlugById")?.text("slug").orEmpty()
        if(slug.isBlank()) throw ApiException("related", "SHOW_SLUG_NOT_RETURNED", 0)
        val home = graph("query ShowHomeData(\$slug:String!){showHome(slug:\$slug){carouselConfigs{title model orientation carouselId includeVersion token carouselType}}}", JSONObject().put("slug", slug), "related_config", anonymous = !signedIn)
            .optJSONObject("showHome") ?: throw ApiException("related", "SHOW_PAGE_NOT_RETURNED", 0)
        val configs = home.optJSONArray("carouselConfigs") ?: JSONArray()
        val config = (0 until configs.length()).mapNotNull { configs.optJSONObject(it) }.firstOrNull {
            val label = it.text("title").lowercase()
            label.contains("you may also like") || label.contains("related") || it.text("model").contains("ymal", true)
        } ?: return emptyList()
        val token = config.text("token")
        if(token.isBlank()) throw ApiException("related", "CAROUSEL_TOKEN_NOT_RETURNED", 0)
        val params = JSONObject().put("start", "0").put("rows", "18")
        for(key in listOf("model", "orientation", "carouselId", "includeVersion", "carouselType")) {
            if(config.has(key) && !config.isNull(key)) params.put(key, config.get(key))
        }
        val query = "query GetHybridCarouselData(\$carouselParams:CarouselParams!,\$token:String!){carouselData(carouselParams:\$carouselParams,token:\$token){success result{data{__typename id contentType thumb ... on ShowCarouselItem{title showTitle description poster thumbLandscape hero logo}}}}}"
        val page = graph(query, JSONObject().put("carouselParams", params).put("token", encode(token).replace("+", "%20")), "related_carousel", anonymous = !signedIn)
            .optJSONObject("carouselData") ?: throw ApiException("related", "CAROUSEL_NOT_RETURNED", 0)
        if(page.has("success") && !page.optBoolean("success")) throw ApiException("related", "CAROUSEL_REJECTED", 0)
        val items = recommendationShows(page)
        note("related", "first_party_items=${items.size}", 200)
        return items
    }

    private fun collections(): List<Entry> {
        val rows = walk("home", 40) { start -> homePage(start, 40) }
        val items = rows.filter { it.detail == "promotion" || it.detail == "brands" }
        if (items.isEmpty()) throw ApiException("collections", "NO_COLLECTIONS", 0)
        return homeWithArt(items)
    }

    private fun hub(slug: String): List<Entry> {
        val hub = get("/v3.0/androidphone/hub/${safeToken(slug)}.json", emptyMap(), "hub").getJSONObject("hub")
        val rows = hub.optJSONArray("hubItems") ?: JSONArray()
        val items = ArrayList<Entry>()
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            if (row.text("entityType") != "videoConfig") continue
            val title = row.opt("entity")?.toString()?.trim().orEmpty().ifBlank { "Collection" }
            val url = row.text("entityUrl")
            val id = Regex("/hub/videoConfig/([A-Za-z0-9_-]+)\\.json").find(url)?.groupValues?.get(1) ?: continue
            items.add(Entry(title, hub.text("title"), "", "hub-videos", id, ""))
        }
        if (rows.length() > 0 && items.isEmpty()) throw ApiException("hub", "UNRECOGNIZED_HUB", 0)
        return items
    }

    private fun hubVideos(id: String): List<Entry> {
        val body = get("/v3.0/androidphone/hub/videoConfig/${safeToken(id)}.json", emptyMap(), "hub_videos")
        val rows = body.optJSONArray("carousel") ?: JSONArray()
        val items = ArrayList<Entry>()
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            videoEntry(row)?.let { items.add(it) }
        }
        val section = body.optJSONArray("section")?.optJSONObject(0)?.optJSONObject("sectionItems")
        val total = section?.optInt("itemCount", items.size) ?: items.size
        if (rows.length() > 0 && items.isEmpty()) throw ApiException("hub_videos", "UNRECOGNIZED_HUB_VIDEOS", 0)
        if (items.size < total && rows.length() >= total) {
            // Parsed fewer playable rows than the service counted, and the payload was complete.
        } else if (items.size < total && rows.length() < total) {
            throw ApiException("hub_videos", "PAGINATION_SHORT", 0)
        }
        return items
    }

    private fun channels(): List<Entry> {
        val dma = localDma()
        return walk("live_channels", 50) { start ->
            val query = linkedMapOf(
                "start" to start.toString(),
                "rows" to "50",
                "_clientRegion" to "US",
                "showListing" to "true",
                "addOns" to "",
            )
            if (dma != null) query["dma"] = dma
            channelPage(get("/v3.0/androidphone/live/channels.json", query, "live_channels"))
        }
    }

    private fun channelPage(body: JSONObject): Page<Entry> {
        if (!body.has("total")) throw ApiException("live_channels", "CHANNEL_TOTAL_MISSING", 0)
        val rows = body.optJSONArray("channels") ?: throw ApiException("live_channels", "CHANNEL_LIST_NOT_RETURNED", 0)
        val items = ArrayList<Entry>()
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            val name = row.text("channelName").ifBlank { "Live" }
            val slug = row.text("slug")
            val listing = row.optJSONArray("currentListing")?.optJSONObject(0)
            val now = listing?.text("title").orEmpty()
            val id = listing?.text("videoContentId").orEmpty().ifEmpty { row.text("videoContentId") }
            val detail = now.ifBlank { row.text("description") }
            val ids = row.optJSONArray("dma") ?: listing?.optJSONArray("dma")
            if (ids != null && id.isNotEmpty()) {
                for (n in 0 until ids.length()) {
                    val url = dmaTokens[ids.opt(n)?.toString().orEmpty()] ?: continue
                    liveFallbacks[id] = url
                    break
                }
            }
            val playable = id.isNotEmpty() && Regex("[A-Za-z0-9_.:-]{1,220}").matches(id)
            val logo = filesUrl(row.text("filePathLogo"), "w400").ifEmpty { filesUrl(row.text("filepathFallbackImage"), "w800") }
            if (slug.isNotEmpty() && Regex("[A-Za-z0-9_-]{1,120}").matches(slug)) {
                items.add(Entry(name, detail, logo, "guide", slug, if (playable) id else "", logo, ""))
            } else if (playable) {
                items.add(Entry(name, detail, logo, "play", id, "live", logo, ""))
            }
        }
        return Page(items, body.getInt("total"), rows.length())
    }

    private fun guide(slug: String): List<Entry> {
        return walk("guide", 25) { start ->
            val body = get(
                "/v3.0/androidphone/live/channels/${safeToken(slug)}/listings.json",
                mapOf("start" to start.toString(), "rows" to "25", "_clientRegion" to "US", "showListing" to "true"),
                "guide",
            )
            val rows = body.optJSONArray("listing") ?: JSONArray()
            if (!body.has("total")) throw ApiException("guide", "GUIDE_TOTAL_MISSING", 0)
            Page(listings(rows), body.getInt("total"), rows.length())
        }
    }

    private fun sports(): List<Entry> {
        val showGroup = groups().firstOrNull { it.title.equals("Sports", true) }
        val shows = if (showGroup != null) group(showGroup.ref) else emptyList()
        val films = movies("sports")
        val live = channels().filter { looksLikeSports(it.title + " " + it.detail) }
        val events = walk("home", 40) { homePage(it, 40) }.filter { it.detail == "schedule" && looksLikeSports(it.title) }
        return (shows + films + live + events).distinctBy { it.action + ":" + it.ref + ":" + it.title }
    }

    private fun search(query: String): List<Entry> {
        val body = get(
            "/v3.0/androidphone/contentsearch/search.json",
            mapOf("term" to query, "termCount" to "50", "showCanVids" to "true"),
            "search",
        )
        return searchTerms(body)
    }

    private fun openHome(path: String, paramsJson: String): List<Entry> {
        val safe = servicePath(path)
        val params = linkedMapOf<String, String>()
        val extra = if (paramsJson.isBlank()) JSONObject() else JSONObject(paramsJson)
        val keys = extra.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = extra.opt(key)
            if (value != null && value != JSONObject.NULL) params[key] = value.toString()
        }
        params.putIfAbsent("rows", "40")
        params.putIfAbsent("start", "0")
        params.putIfAbsent("_clientRegion", "US")
        account?.optJSONObject("activeProfile")?.text("userId")?.takeIf { it.isNotEmpty() }?.let { params.putIfAbsent("userId", it) }
        val body = get("/v3.0/androidphone$safe", params, "collection")
        return when {
            safe.endsWith("/promotions.json") -> promotions(body)
            safe.endsWith("/listings.json") -> {
                val rows = body.optJSONArray("listing") ?: body.optJSONArray("carousel") ?: JSONArray()
                val parsed = listings(rows)
                if (rows.length() > 0 && parsed.isEmpty()) throw ApiException("collection", "UNRECOGNIZED_COLLECTION_STRUCTURE", 0)
                parsed
            }
            safe.endsWith("/channels.json") -> channelPage(body).items
            else -> carousel(body)
        }
    }

    private fun promotions(body: JSONObject): List<Entry> {
        val rows = body.optJSONArray("carousel") ?: throw ApiException("collection", "UNRECOGNIZED_COLLECTION_STRUCTURE", 0)
        val items = ArrayList<Entry>()
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            val content = row.optJSONObject("content")
            val info = row.optJSONObject("promotionInfo")
            val slug = content?.text("hubSlug").orEmpty()
            val title = content?.text("title").orEmpty().ifBlank { info?.text("title").orEmpty() }
            val art = promoArt(info)
            if (slug.isNotEmpty() && Regex("[A-Za-z0-9_-]{1,80}").matches(slug) && title.isNotBlank()) {
                items.add(Entry(title, info?.text("aboutCopy").orEmpty(), art, "hub", slug, "", art, ""))
            } else {
                val source = content ?: row
                val parsed = videoEntry(source) ?: videoEntry(row) ?: showEntry(source) ?: showEntry(row)
                if (parsed != null) {
                    items.add(if (art.isEmpty()) parsed else parsed.copy(image = art, backdrop = parsed.backdrop.ifEmpty { art }))
                }
            }
        }
        if (rows.length() > 0 && items.isEmpty()) throw ApiException("collection", "UNRECOGNIZED_COLLECTION_STRUCTURE", 0)
        return items
    }

    private fun carousel(body: JSONObject): List<Entry> {
        val rows = body.optJSONArray("carousel")
            ?: body.optJSONArray("homeShowGroupSections")
            ?: body.optJSONArray("listing")
            ?: throw ApiException("collection", "UNRECOGNIZED_COLLECTION_STRUCTURE", 0)
        val items = ArrayList<Entry>()
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            when {
                row.has("showId") -> showEntry(row)?.let { items.add(it) }
                row.optJSONObject("movieContent") != null || row.has("contentId") -> videoEntry(row)?.let { items.add(it) }
                row.text("id").isNotEmpty() && row.text("title").isNotEmpty() ->
                    items.add(Entry(row.text("title"), "", "", "group", row.text("id"), ""))
            }
        }
        if (rows.length() > 0 && items.isEmpty()) throw ApiException("collection", "UNRECOGNIZED_COLLECTION_STRUCTURE", 0)
        return items
    }

    private fun keepWatching(): List<Entry> = accountContinueWatching().map { row ->
        if (row.finished == true) row.next ?: row.current.entry else row.current.entry
    }.distinctBy { it.ref }

    private fun localDma(): String? {
        val ip = exchange("$ROOT/apps/user/ip.json", emptyMap(), "GET", null, "region_lookup", true, false).text("ip")
        val body = get(
            "/v3.0/androidphone/dma.json",
            mapOf(
                "ipaddress" to ip,
                "dtp" to "8",
                "syncBackVersion" to "3.0",
                "mvpdId" to "AllAccess",
                "is60FPS" to "true",
                "did" to deviceId,
            ),
            "regional_channels",
        )
        val rows = body.optJSONArray("dmas") ?: return null
        var local: String? = null
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            val url = row.optJSONObject("tokenDetails")?.text("playback_url").orEmpty()
            val id = row.opt("dma")?.toString().orEmpty()
            if (id.isNotEmpty() && https(url)) dmaTokens[id] = url
            if (local == null && row.has("stationId")) local = id
        }
        return local
    }

    private fun <T> walk(stage: String, pageSize: Int, fetch: (Int) -> Page<T>): List<T> =
        try {
            PageWalker.collect(pageSize, fetch = fetch)
        } catch (error: ApiException) {
            if (error.stage == "pagination") throw ApiException(stage, error.code, error.http) else throw error
        }

    private fun groupsWithArt(rows: List<Entry>): List<Entry> = rows.map { row ->
        val art = try { firstShowArt(row.ref) } catch (_: Exception) { "" }
        if (art.isEmpty()) row else row.copy(image = art, backdrop = art)
    }

    private fun firstShowArt(groupId: String): String {
        val body = get(
            "/v2.0/androidphone/shows/group/${safeToken(groupId)}.json",
            mapOf("includeAllShowGroups" to "true"),
            "show_group_art",
        )
        val first = body.getJSONObject("group").optJSONArray("showGroupItems")?.optJSONObject(0) ?: return ""
        return showEntry(first)?.backdrop?.ifEmpty { showEntry(first)?.image }.orEmpty()
    }

    private fun genresWithArt(rows: List<Entry>): List<Entry> = paintDistinct(rows) { row ->
        if (row.ref == "popular") trending(get("/v3.0/androidphone/movies/trending.json", emptyMap(), "genre_art"))
        else moviePage(row.ref, 0, 8).items
    }

    private fun homeWithArt(rows: List<Entry>): List<Entry> = paintDistinct(rows) { artForHome(it) }

    private fun paintDistinct(rows: List<Entry>, choicesFor: (Entry) -> List<Entry>): List<Entry> {
        val choices = rows.map { row ->
            if (row.image.isNotEmpty() || row.backdrop.isNotEmpty()) artCandidates(listOf(row))
            else try { artCandidates(choicesFor(row)) } catch (_: Exception) { emptyList() }
        }
        val picked = assignArt(choices)
        return rows.mapIndexed { index, row ->
            val art = picked[index]
            if (art.isEmpty() || row.image.isNotEmpty()) row else row.copy(image = art, backdrop = art)
        }
    }

    private fun artForHome(row: Entry): List<Entry> {
        if (row.action != "home") return emptyList()
        val sampled = try { sampleArts(row) } catch (_: Exception) { emptyList() }
        if (sampled.isNotEmpty()) return sampled
        return try { search(row.title.take(48)) } catch (_: Exception) { emptyList() }
    }

    private fun sampleArts(row: Entry): List<Entry> {
        val params = linkedMapOf<String, String>()
        val extra = try { JSONObject(row.extra.ifBlank { "{}" }) } catch (_: Exception) { JSONObject() }
        val keys = extra.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = extra.opt(key)
            if (value != null && value != JSONObject.NULL) params[key] = value.toString()
        }
        params["rows"] = "3"
        params["start"] = "0"
        params["_clientRegion"] = "US"
        val body = get("/v3.0/androidphone" + servicePath(row.ref), params, "home_art")
        return when {
            row.ref.endsWith("/promotions.json") -> promotions(body)
            row.ref.endsWith("/listings.json") -> listings(body.optJSONArray("listing") ?: org.json.JSONArray())
            row.ref.endsWith("/channels.json") -> channelPage(body).items
            else -> try { carousel(body) } catch (_: Exception) { emptyList() }
        }
    }

    private fun artFromShow(data: JSONObject): String {
        val assets = data.optJSONObject("showAssets") ?: return ""
        val path = assets.text("filepath_show_browse_poster")
        return if (path.startsWith("files/")) "https://www.paramountplus.com/thumbnails/photos/w800/" + path.removePrefix("files/") else ""
    }

    private fun get(path: String, query: Map<String, String>, stage: String, tolerate: Boolean = false): JSONObject {
        servicePath(path)
        return exchange(API + path, query, "GET", null, stage, true, tolerate)
    }

    private fun post(path: String, form: Map<String, String>, stage: String, tolerate: Boolean = false): JSONObject {
        servicePath(path)
        return exchange(API + path, emptyMap(), "POST", form, stage, true, tolerate)
    }

    private fun exchange(
        address: String,
        query: Map<String, String>,
        method: String,
        form: Map<String, String>?,
        stage: String,
        useCookies: Boolean,
        tolerate: Boolean,
        jsonBody: String? = null,
    ): JSONObject {
        var current = if (address.startsWith("$ROOT/api/tn/")) address else appendQuery(address, query)
        var verb = method
        var body = form
        for (hop in 0 until 5) {
            if (Thread.currentThread().isInterrupted) throw ApiException(stage, "CANCELED", 0)
            if (!https(current)) throw ApiException(stage, "HTTPS_REQUIRED", 0)
            val uri = URI.create(current)
            val host = uri.host
            if (host != "www.paramountplus.com" && host != "sparrow.paramountplus.com") {
                throw ApiException(stage, "UNEXPECTED_API_ORIGIN", 0)
            }
            val connection = (uri.toURL() as URL).openConnection() as HttpURLConnection
            connectionStages[connection] = stage
            connections.add(connection)
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 15000
                connection.readTimeout = 20000
                connection.requestMethod = verb
                if (stage.startsWith("my_list") || stage in setOf("account_history", "account_continue", "account_next")) { connection.useCaches = false; connection.setRequestProperty("Cache-Control", "max-age=0") }
                connection.setRequestProperty("User-Agent", userAgent)
                connection.setRequestProperty("Accept", "application/json")
                if (jsonBody != null) {
                    connection.setRequestProperty("Origin", ROOT)
                    connection.setRequestProperty("Referer", "$ROOT/")
                    connection.setRequestProperty("request-source", if (stage.startsWith("my_list")) "my-list-config" else JSONObject(jsonBody).optString("operationName", stage))
                }
                if (useCookies) {
                    if (jsonBody != null && uri.host == URI.create(ROOT).host) {
                        // The TV auth endpoints can scope their cookies to /apps-api. The provider's
                        // first-party GraphQL service uses that same session on a different path.
                        // Forward only cookies belonging to this exact first-party host, never media.
                        val hostCookies = cookies.cookieStore.cookies.filter { cookie ->
                            val domain = cookie.domain.orEmpty().trimStart('.')
                            !cookie.hasExpired() && (domain.isBlank() || uri.host == domain || uri.host.endsWith(".$domain"))
                        }.sortedByDescending { it.path.orEmpty().startsWith("/apps-api") }.distinctBy { it.name }.joinToString("; ") { "${it.name}=${it.value}" }
                        if (hostCookies.isNotBlank()) connection.setRequestProperty("Cookie", hostCookies)
                    } else {
                        val headers = cookies.get(uri, emptyMap())
                        for ((key, value) in headers) connection.setRequestProperty(key, value.joinToString("; "))
                    }
                }
                val began = System.nanoTime()
                note(stage, "attempt=${hop + 1}", 0)
                if (body != null || jsonBody != null) {
                    val encoded = jsonBody ?: body!!.entries.joinToString("&") { (key, value) ->
                        encode(key) + "=" + encode(value)
                    }
                    val bytes = encoded.toByteArray(StandardCharsets.UTF_8)
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", if (jsonBody != null) "application/json" else "application/x-www-form-urlencoded")
                    connection.setFixedLengthStreamingMode(bytes.size)
                    connection.outputStream.use { it.write(bytes) }
                }
                val status = connection.responseCode
                note(stage, "elapsed_ms=${(System.nanoTime() - began) / 1000000}", status)
                if (useCookies) cookies.put(uri, connection.headerFields)
                if (jsonBody != null && uri.path.startsWith("/api/tn/signup/") && status in 200..299) {
                    // A successful identity exchange can renew root-scoped session cookies.
                    // Remove older copies of those same names from the TV API path so the
                    // native account and cloud operations cannot select different sessions.
                    val renewed = connection.headerFields.filterKeys { it?.equals("Set-Cookie", true) == true }.values.flatten()
                        .flatMap { runCatching { HttpCookie.parse(it) }.getOrDefault(emptyList()) }.map { it.name }.toSet()
                    cookies.cookieStore.cookies.filter { it.name in renewed && it.path.orEmpty().startsWith("/apps-api") }
                        .forEach { cookies.cookieStore.remove(URI.create(ROOT), it) }
                }
                if (status in 300..399) {
                    val location = connection.getHeaderField("Location") ?: throw ApiException(stage, "REDIRECT_WITHOUT_LOCATION", status)
                    val next = uri.resolve(location).toString()
                    note(stage, "redirect_hop=${hop + 1} same_origin=${URI.create(next).host == host}", status)
                    if (URI.create(next).host != host) throw ApiException(stage, "CROSS_ORIGIN_API_REDIRECT", status)
                    current = next
                    if (status == 303) {
                        verb = "GET"
                        body = null
                    }
                    continue
                }
                val stream = if (status >= 400) connection.errorStream else connection.inputStream
                val bytes = if (stream == null) ByteArray(0) else readBounded(stream, 8 * 1024 * 1024)
                val json = try {
                    JSONObject(String(bytes, StandardCharsets.UTF_8))
                } catch (_: Exception) {
                    null
                }
                if (status >= 400 || json == null) {
                    val code = when {
                        status == 401 || status == 403 -> "SIGN_IN_REQUIRED"
                        json == null -> "NON_JSON_SERVICE_RESPONSE"
                        else -> "SERVICE_REJECTED"
                    }
                    note(stage, code, status)
                    throw ApiException(stage, code, status)
                }
                if (json.has("success") && !json.optBoolean("success") && !tolerate) {
                    val message = json.text("message").lowercase()
                    val code = when {
                        message.contains("userid") || message.contains("not logged") || message.contains("sign in") -> "SIGN_IN_REQUIRED"
                        message.contains("region") || message.contains("country") -> "REGION"
                        message.contains("subscr") || message.contains("entitle") -> "ENTITLEMENT"
                        else -> "SERVICE_REJECTED"
                    }
                    note(stage, code, status)
                    throw ApiException(stage, code, status)
                }
                val shape = json.keys().asSequence().take(12).map { key ->
                    val name = key.takeIf { it.matches(Regex("[A-Za-z][A-Za-z0-9_]{0,35}")) } ?: "field"
                    "$name:${when (val value = json.opt(key)) { is JSONArray -> "array(${value.length()})"; is JSONObject -> "object"; else -> "scalar" }}"
                }.joinToString(",").take(280)
                note(stage, "structure=$shape", status)
                note(stage, "success", status)
                return json
            } catch (error: Exception) {
                val location = error.stackTrace.firstOrNull { it.className.startsWith("com.scotty.paramounttv") }
                note(stage, "exception=${error.javaClass.simpleName} location=${location?.fileName ?: "native"}:${location?.lineNumber ?: 0}", 0)
                throw error
            } finally {
                connections.remove(connection)
                connectionStages.remove(connection)
                connection.disconnect()
            }
        }
        throw ApiException(stage, "TOO_MANY_REDIRECTS", 0)
    }

    private fun appendQuery(address: String, query: Map<String, String>): String {
        val joiner = if (address.contains("?")) "&" else "?"
        val extra = linkedMapOf("at" to APP_IDENTIFIER, "locale" to locale)
        extra.putAll(query)
        return address + joiner + extra.entries.joinToString("&") { (key, value) -> encode(key) + "=" + encode(value) }
    }

    private fun note(stage: String, outcome: String, http: Int) {
        val line = "$stage $outcome http=$http"
        synchronized(log) {
            log.add(line)
        }
        runCatching { diagnosticSink(line) }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    companion object {
        private val progressExecutor = Executors.newSingleThreadExecutor { task -> Thread(task, "paramount-progress").apply { isDaemon = true } }
        private const val ROOT = "https://www.paramountplus.com"
        private const val API = "$ROOT/apps-api"
        // Public application identifier from the published protocol reference. Not an account credential.
        private const val APP_IDENTIFIER = "ABB+XYTJa4Y14QBS5+7jCYvFe04w88I5dxzStu4zlQ4rqTTW/iMZ33tuiqPzzdgMJjQ="

        fun https(url: String): Boolean = try {
            val uri = URI(url)
            uri.scheme == "https" && uri.host != null && uri.rawUserInfo == null && uri.rawFragment == null && (uri.port == -1 || uri.port == 443)
        } catch (_: Exception) {
            false
        }

        fun randomDevice(): String = java.util.UUID.randomUUID().toString().replace("-", "").take(16)

        fun readBounded(input: InputStream, max: Int): ByteArray {
            input.use { stream ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    if (out.size() + count > max) throw java.io.IOException("Response exceeds boundary")
                    out.write(buffer, 0, count)
                }
                return out.toByteArray()
            }
        }
    }
}
