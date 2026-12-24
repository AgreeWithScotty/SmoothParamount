package com.scotty.paramounttv.catalog

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val safeId = Regex("[A-Za-z0-9_.:-]{1,220}")

/** Both timing fields in the TV activation response are milliseconds. */
fun activationStart(body: JSONObject): CodeStart {
    val code = body.optString("activationCode")
    if (code.isBlank() || body.optString("deviceToken").isBlank()) throw ApiException("activation_code", "CODE_NOT_RETURNED", 0)
    return CodeStart(code, body.optLong("retryInterval", 5000).coerceIn(1000, 30_000),
        body.optLong("retryDuration", 600_000).coerceIn(60_000, 900_000))
}
private val sportsWord = Regex("\\bsports?\\b")
private val sportsNames = listOf(
    "nfl", "ufc", "uefa", "boxing", "soccer", "golazo", "nba", "wnba", "nhl",
    "golf", "ncaa", "serie a", "premier league", "champions league", "wrestling",
)

fun looksLikeSports(title: String): Boolean {
    val text = title.lowercase()
    if (sportsWord.containsMatchIn(text)) return true
    return sportsNames.any { text.contains(it) }
}

fun runtime(seconds: Int): String {
    if (seconds <= 0) return ""
    val minutes = seconds / 60
    val hours = minutes / 60
    val rest = minutes % 60
    return if (hours > 0) "${hours}h ${rest}m" else "${minutes}m"
}

private fun episodeDate(value: String): String = try {
    val epoch = value.toLongOrNull()
    val date = if(epoch != null) {
        require(value.length in 12..14)
        Instant.ofEpochMilli(epoch).atZone(ZoneId.systemDefault()).toLocalDate()
    } else java.time.LocalDate.parse(value.take(10))
    date.format(DateTimeFormatter.ofPattern("MMM d, yyyy", java.util.Locale.US))
} catch (_: Exception) { "" }

fun clock(epochMs: Long): String {
    if (epochMs <= 0) return ""
    val zone = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault())
    return zone.format(DateTimeFormatter.ofPattern("EEE h:mm a"))
}

internal fun JSONObject.text(key: String): String = optString(key, "").trim()

internal fun JSONObject.whole(key: String): Int = when (val raw = opt(key)) {
    null, JSONObject.NULL -> 0
    is Number -> raw.toInt()
    is String -> raw.toIntOrNull() ?: 0
    else -> 0
}

fun safeToken(value: String): String {
    if (!safeId.matches(value)) throw ApiException("reference", "INVALID_PROVIDER_REFERENCE", 0)
    return value
}

fun servicePath(path: String): String {
    if (!path.startsWith("/") || path.contains("..") || path.contains("?") || path.contains(":") || path.contains("\\")) {
        throw ApiException("reference", "UNSAFE_API_PATH", 0)
    }
    return path
}

fun filesUrl(path: String, width: String = "w800"): String {
    if (!path.startsWith("files/")) return ""
    return "https://www.paramountplus.com/thumbnails/photos/$width/" + path.removePrefix("files/")
}

private val posterKeys = listOf(
    "filepath_show_browse_poster", "filepath_show_poster", "filepath_tile_portrait_xr",
    "filepath_movie_poster", "filepathPromoTilePosterImage",
)
private val backdropKeys = listOf(
    "filepath_show_hero_landscape", "filepath_tile_landscape_xr", "filepath_backdrop_xr", "filepath_brand_hero",
    "filepath_movie_hero_sky", "filepathBackgroundHeroImage", "filepathOTTImage",
)
private val logoKeys = listOf("filepath_title_logo_regular", "filepath_title_logo_center", "filepath_title_logo_left")

fun assetUrl(assets: JSONObject?, keys: List<String>, width: String): String {
    if (assets == null) return ""
    for (key in keys) {
        val url = filesUrl(assets.text(key), width)
        if (url.isNotEmpty()) return url
    }
    return ""
}

fun posterUrl(assets: JSONObject?): String = assetUrl(assets, posterKeys, "w400")
fun backdropUrl(assets: JSONObject?): String = assetUrl(assets, backdropKeys, "w800")
fun logoUrl(assets: JSONObject?): String = assetUrl(assets, logoKeys, "w400")
fun promoArt(info: JSONObject?): String = posterUrl(info).ifEmpty { backdropUrl(info) }

private fun artFile(assets: JSONObject?): String = posterUrl(assets).ifEmpty { backdropUrl(assets) }

private fun thumbnail(row: JSONObject): String {
    val set = row.optJSONArray("thumbnailSet")
    if (set != null) {
        var fallback = ""
        for (i in 0 until set.length()) {
            val item = set.optJSONObject(i) ?: continue
            val url = item.text("url")
            if (!url.startsWith("https://")) continue
            val type = item.text("assetType")
            if(type.equals("Thumbnail", true) || type.equals("Still", true) || type.contains("episode", true)) return url
            if(type.isBlank() && fallback.isEmpty()) fallback = url
        }
        if (fallback.isNotEmpty()) return fallback
    }
    val direct = row.text("thumbnail")
    if (direct.startsWith("https://")) return direct
    return ""
}

fun videoEntry(row: JSONObject): Entry? {
    val nested = row.optJSONObject("movieContent")
    val source = nested ?: row
    val id = source.text("contentId").ifEmpty { source.text("content_id") }
    if (id.isEmpty()) return null
    if (!safeId.matches(id)) return null
    val title = source.text("label").ifBlank { source.text("title") }.ifBlank { row.text("title") }.ifBlank { "Program" }
    val season = source.whole("seasonNum")
    val episode = source.whole("episodeNum")
    val genre = source.text("genre").ifBlank { source.text("topLevelCategory") }.ifBlank { row.text("genre") }
    val year = source.whole("originalReleaseYear")
    val length = runtime(source.whole("duration"))
    val parts = ArrayList<String>()
    if (season > 0) parts.add("S$season E$episode")
    if (genre.isNotBlank()) parts.add(genre)
    if (year > 0) parts.add(year.toString())
    if (length.isNotBlank()) parts.add(length)
    val about = source.text("shortDescription").ifBlank { source.text("description") }
    val detail = listOf(parts.joinToString(" · "), about).filter { it.isNotBlank() }.joinToString("\n")
    val assets = source.optJSONObject("showAssets") ?: source.optJSONObject("movieAssets") ?: row.optJSONObject("movieAssets")
    val poster = posterUrl(assets)
    val still = thumbnail(source).ifEmpty { thumbnail(row) }
    val land = backdropUrl(assets).ifEmpty { still }
    val date = episodeDate(source.text("airDate").ifBlank { source.text("airdate") }.ifBlank { source.text("originalAirDate") })
    val rating = source.text("rating").ifBlank { source.text("contentRating") }.uppercase(java.util.Locale.ROOT)
    val metadata = listOf(length, date, rating, genre, year.takeIf { it > 0 && date.isBlank() }?.toString().orEmpty()).filter { it.isNotBlank() }.distinct()
    val live = if (source.optBoolean("isLive") || row.optBoolean("isLive")) "live" else ""
    return Entry(title, detail, poster, "play", id, live, land, logoUrl(assets), source.whole("duration").toLong() * 1000,
        source.text("trailerContentId").ifBlank { row.text("trailerContentId") }, row.text("videoPreviewURL").ifBlank { source.text("videoPreviewURL") },
        seriesId = source.text("showId").ifBlank { source.text("cbsShowId") }.takeUnless { it == "0" || it == "null" }.orEmpty(), seasonNumber = season, episodeNumber = episode,
        endCreditsMs = chapterTimeMs(source.opt("endCreditsChapterTime")), episodeImage = still, synopsis = about, metadata = metadata)
}

/** Provider chapter times can be numeric seconds or a clock string, including fractional seconds. */
internal fun chapterTimeMs(value: Any?): Long {
    val raw = value?.toString()?.trim().orEmpty()
    if (raw.isBlank() || raw.length > 32 || !Regex("[0-9:.]+").matches(raw)) return 0
    return try {
        val parts = raw.split(':')
        if (parts.size !in 1..3) return 0
        var seconds = java.math.BigDecimal.ZERO
        for ((index, part) in parts.withIndex()) {
            val amount = part.toBigDecimal()
            if (amount.signum() < 0 || index > 0 && amount >= java.math.BigDecimal(60)) return 0
            if (index < parts.lastIndex && amount.stripTrailingZeros().scale() > 0) return 0
            seconds = seconds.multiply(java.math.BigDecimal(60)).add(amount)
        }
        seconds.multiply(java.math.BigDecimal(1000)).toLong()
            .takeIf { it > 0 && seconds <= java.math.BigDecimal(Long.MAX_VALUE).divide(java.math.BigDecimal(1000)) } ?: 0
    } catch (_: NumberFormatException) { 0 }
      catch (_: ArithmeticException) { 0 }
}

fun showEntry(row: JSONObject): Entry? {
    val id = row.text("showId").ifEmpty { row.text("show_id") }.ifEmpty { row.text("relatedShowId") }
    if (id.isEmpty() || !safeId.matches(id)) return null
    val title = row.text("title").ifBlank { row.text("showTitle") }.ifBlank { row.text("relatedShowTitle") }.ifBlank { "Series" }
    val about = row.text("about").ifBlank { row.text("relatedShowAboutCopy") }.ifBlank { row.text("category") }
    val assets = row.optJSONObject("showAssets")
    return Entry(title, about, posterUrl(assets), "show", id, "", backdropUrl(assets), logoUrl(assets), previewRef = row.text("trailerContentId"), previewUrl = row.text("videoPreviewURL"), synopsis = about)
}

/** Only explicitly typed provider show IDs become native series destinations. */
fun recommendationShows(page: JSONObject): List<Entry> {
    val result = page.opt("result")
    val groups = if(result is JSONArray) (0 until result.length()).mapNotNull { result.optJSONObject(it) }
        else listOfNotNull(result as? JSONObject)
    val items = ArrayList<Entry>()
    for(group in groups) {
        val rows = group.optJSONArray("data") ?: continue
        for(index in 0 until rows.length()) {
            val row = rows.optJSONObject(index) ?: continue
            if(row.text("__typename") != "ShowCarouselItem" && !row.text("contentType").equals("show", true)) continue
            val id = row.text("id")
            val title = row.text("showTitle").ifBlank { row.text("title") }
            if(!safeId.matches(id) || title.isBlank()) continue
            val image = row.text("poster").ifBlank { row.text("thumb") }.takeIf { it.startsWith("https://") }.orEmpty()
            val backdrop = row.text("hero").ifBlank { row.text("thumbLandscape") }.takeIf { it.startsWith("https://") }.orEmpty()
            items += Entry(title, row.text("description"), image, "show", id, backdrop=backdrop, logo=row.text("logo"), synopsis=row.text("description"))
        }
    }
    return items.distinctBy { it.ref }
}

fun genres(json: JSONObject): List<Entry> {
    val rows = json.getJSONArray("genres")
    val out = ArrayList<Entry>()
    out.add(Entry("A–Z", "Every movie", "", "movies", "", ""))
    for (i in 0 until rows.length()) {
        val row = rows.optJSONObject(i) ?: continue
        val slug = row.text("slug")
        val title = row.text("title").ifBlank { slug }
        if (title.isBlank()) continue
        out.add(Entry(title, if (slug == "popular") "Trending" else "Genre", "", "movies", slug, ""))
    }
    if (out.size < 2) throw ApiException("genres", "UNRECOGNIZED_GENRE_LIST", 0)
    return out
}

fun moviePage(json: JSONObject): Page<Entry> {
    if (!json.has("numFound")) throw ApiException("movies", "MOVIE_TOTAL_MISSING", 0)
    val rows = json.optJSONArray("movies") ?: JSONArray()
    val items = ArrayList<Entry>()
    for (i in 0 until rows.length()) {
        val row = rows.optJSONObject(i) ?: continue
        val video = videoEntry(row) ?: continue
        items.add(video)
    }
    if (rows.length() > 0 && items.isEmpty()) throw ApiException("movies", "UNRECOGNIZED_MOVIE_PAGE", 0)
    return Page(items, json.getInt("numFound"), rows.length())
}

fun trending(json: JSONObject): List<Entry> {
    val rows = json.optJSONArray("trending") ?: JSONArray()
    val items = ArrayList<Entry>()
    for (i in 0 until rows.length()) {
        val row = rows.optJSONObject(i) ?: continue
        val content = row.optJSONObject("content") ?: row
        val type = row.text("content_type").ifBlank { content.text("content_type") }
        if (type == "show" || content.has("showId")) {
            showEntry(content)?.let { items.add(it) }
        } else {
            videoEntry(content)?.let { items.add(it) }
        }
    }
    if (rows.length() > 0 && items.isEmpty()) throw ApiException("movies", "UNRECOGNIZED_TRENDING", 0)
    return items
}

data class SeasonRow(val number: String, val count: Int)

fun seasons(json: JSONObject): List<SeasonRow> {
    val rows = json.getJSONObject("video_available_season").getJSONArray("itemList")
    val out = ArrayList<SeasonRow>()
    for (i in 0 until rows.length()) {
        val row = rows.optJSONObject(i) ?: continue
        val count = row.whole("totalCount")
        if (count < 1) continue
        val number = row.opt("seasonNum")?.toString()?.trim().orEmpty()
        if (number.isEmpty()) continue
        out.add(SeasonRow(number, count))
    }
    return out.sortedBy { it.number.toIntOrNull() ?: Int.MAX_VALUE }
}

fun episodePage(json: JSONObject): Page<Entry> {
    val section = json.getJSONObject("sectionItems")
    if (!section.has("itemCount")) throw ApiException("episodes", "EPISODE_TOTAL_MISSING", 0)
    val rows = section.optJSONArray("itemList") ?: JSONArray()
    val items = ArrayList<Entry>()
    for (i in 0 until rows.length()) {
        val row = rows.optJSONObject(i) ?: continue
        videoEntry(row)?.let { items.add(it) }
    }
    if (rows.length() > 0 && items.isEmpty()) throw ApiException("episodes", "UNRECOGNIZED_EPISODE_PAGE", 0)
    return Page(items, section.getInt("itemCount"), rows.length())
}

fun showRows(rows: JSONArray): List<Entry> {
    val items = ArrayList<Entry>()
    for (i in 0 until rows.length()) {
        val row = rows.optJSONObject(i) ?: continue
        showEntry(row)?.let { items.add(it) }
    }
    if (rows.length() > 0 && items.isEmpty()) throw ApiException("shows", "UNRECOGNIZED_SHOW_LIST", 0)
    return items
}

fun homeRows(json: JSONObject): Page<Entry> {
    if (!json.has("total")) throw ApiException("home", "HOME_TOTAL_MISSING", 0)
    val rows = json.optJSONArray("config") ?: JSONArray()
    val items = ArrayList<Entry>()
    for (i in 0 until rows.length()) {
        val row = rows.optJSONObject(i) ?: continue
        val path = row.text("apiBaseUrl")
        if (!path.startsWith("/") || path.contains("..") || path.contains("?")) continue
        val title = row.text("title").ifBlank { "Collection" }
        val model = row.text("model")
        val paramsObj = JSONObject(row.optJSONObject("apiParams")?.toString() ?: "{}")
        val carousel = row.text("carouselId")
        if (carousel.isNotEmpty()) paramsObj.put("carouselId", carousel)
        items.add(Entry(title, model, "", "home", path, paramsObj.toString()))
    }
    if (rows.length() > 0 && items.isEmpty()) throw ApiException("home", "UNRECOGNIZED_HOME", 0)
    return Page(items, json.getInt("total"), rows.length())
}

fun searchTerms(json: JSONObject): List<Entry> {
    val rows = json.optJSONArray("terms") ?: JSONArray()
    val items = ArrayList<Entry>()
    for (i in 0 until rows.length()) {
        val row = rows.optJSONObject(i) ?: continue
        when (row.text("term_type")) {
            "show" -> showEntry(row)?.let { items.add(it) }
            "movie" -> {
                val videos = row.optJSONObject("videoList")?.optJSONArray("itemList")
                val first = videos?.optJSONObject(0)
                if (first != null) videoEntry(first)?.let { items.add(it) }
            }
        }
    }
    return items
}

fun listings(rows: JSONArray): List<Entry> {
    val items = ArrayList<Entry>()
    for (i in 0 until rows.length()) {
        val row = rows.optJSONObject(i) ?: continue
        val title = row.text("title").ifBlank { "Listing" }
        val whenText = clock(row.optLong("startTimestamp"))
        val about = row.text("description")
        val detail = listOf(whenText, about).filter { it.isNotBlank() }.joinToString("\n")
        val id = row.text("videoContentId")
        val still = filesUrl(row.text("filePathThumb"), "w800")
        if (id.isNotEmpty() && safeId.matches(id)) {
            items.add(Entry(title, detail, still, "play", id, "live", still, ""))
        } else {
            items.add(Entry(title, detail, still, "none", "", "", still, ""))
        }
    }
    return items
}

fun requireUnique(stage: String, items: List<Entry>) {
    val ids = items.map { it.action + ":" + it.ref }.filter { it.length > 1 }
    if (ids.size != ids.distinct().size) throw ApiException(stage, "PAGINATION_REPEAT", 0)
}
