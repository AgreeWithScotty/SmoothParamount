package com.scotty.paramounttv.catalog

import org.json.JSONObject

/** Native TV account contracts; no website session, inferred episode history or local queue. */
fun ParamountClient.accountHistory(showId: String = ""): List<AccountViewingRecord> {
    val path = if (showId.isBlank()) "/v3.0/androidtv/video/streams/history.json"
        else "/v3.0/androidtv/video/show/${safeToken(showId)}/streams/history.json"
    val rows = accountViewingPages(path, "account_history", listOf("history"), "totalCountInHistory")
    val result = ArrayList<AccountViewingRecord>()
    for (row in rows) {
        val model = row.optJSONObject("canModel")
        val id = row.text("contentId").ifBlank { model?.text("contentId").orEmpty() }
        safeToken(id)
        val parsed = videoEntry(model ?: JSONObject().put("contentId", id).put("title", row.text("contentTitle")))
            ?: throw ApiException("account_history", "HISTORY_CONTENT_NOT_RECOGNIZED", 0)
        val entry = viewingMetadata(parsed)
        if (entry.ref != id) throw ApiException("account_history", "HISTORY_CONTENT_MISMATCH", 0)
        result += AccountViewingRecord(entry.copy(seriesId = entry.seriesId.ifBlank { showId }), seconds(row, "medTime"),
            watchFlag(row, "hasWatched"), accountTimestamp(row.optLong("timestamp")))
    }
    playbackEvent("account_history_import", "records=${result.size} watched=${result.count { it.watched == true }} full_runtime=${result.count { it.entry.durationMs > 0 && (it.positionMs ?: 0) >= it.entry.durationMs }} with_runtime=${result.count { it.entry.durationMs > 0 }} with_series=${result.count { it.entry.seriesId.isNotBlank() }} with_time=${result.count { it.timestampMs > 0 }}")
    return result
}

fun ParamountClient.accountContinueWatching(): List<AccountContinueWatching> {
    val rows = accountViewingPages("/v3.1/androidtv/video/keepwatching/watch-history.json", "account_continue", listOf("keepWatching", "carousel"), "totalCount")
    val result = ArrayList<AccountContinueWatching>()
    for (row in rows) {
        val model = row.optJSONObject("currentEpisodeCANModel") ?: throw ApiException("account_continue", "CURRENT_EPISODE_NOT_RETURNED", 0)
        val current = videoEntry(model)?.let { viewingMetadata(it) } ?: throw ApiException("account_continue", "CURRENT_EPISODE_NOT_RECOGNIZED", 0)
        val series = current.seriesId.ifBlank { row.text("showId").takeUnless { it == "0" || it == "null" }.orEmpty() }
        val suppliedNext = row.optJSONObject("nextEpisodeCANModel")?.let { videoEntry(it) }
        if (suppliedNext != null && series.isNotBlank() && suppliedNext.seriesId.isNotBlank() && suppliedNext.seriesId != series)
            throw ApiException("account_continue", "NEXT_EPISODE_SERIES_MISMATCH", 0)
        val next = suppliedNext?.copy(seriesId = series)
        if (next != null && next.ref == current.ref) throw ApiException("account_continue", "NEXT_EPISODE_REPEATS_CURRENT", 0)
        result += AccountContinueWatching(AccountViewingRecord(current.copy(seriesId = series), seconds(row, "medTime"),
            null, accountTimestamp(row.optLong("timestamp"))), next,
            watchFlag(row, "hasFinishedCurrentEpisode"))
    }
    playbackEvent("account_continue_import", "records=${result.size} finished=${result.count { it.finished == true }} supplied_next=${result.count { it.next != null }} with_time=${result.count { it.current.timestampMs > 0 }}")
    return result
}

/** Some history rows contain only an ID/title. Resolve the actual runtime, never a guessed length. */
fun ParamountClient.viewingMetadata(entry: Entry): Entry {
    if(entry.durationMs > 0) { historyMetadata[entry.ref] = entry; return entry }
    historyMetadata[entry.ref]?.let { return it }
    return try {
        val body = accountViewingRead("/v2.0/androidphone/video/cid/${safeToken(entry.ref)}.json", "account_history_metadata")
        val rows = body.optJSONArray("itemList") ?: throw ApiException("account_history_metadata", "METADATA_NOT_RETURNED", 0)
        val actual = (0 until rows.length()).mapNotNull { rows.optJSONObject(it)?.let(::videoEntry) }.firstOrNull { it.ref == entry.ref }
            ?: throw ApiException("account_history_metadata", "METADATA_CONTENT_MISMATCH", 0)
        actual.copy(title = actual.title.takeUnless { it == "Program" } ?: entry.title,
            seriesId = actual.seriesId.ifBlank { entry.seriesId }, image = actual.image.ifBlank { entry.image })
            .also { if(it.durationMs > 0) historyMetadata[it.ref] = it }
    } catch(error: Exception) {
        playbackEvent("account_history_metadata", (error as? ApiException)?.code ?: error.javaClass.simpleName)
        entry
    }
}

private fun ParamountClient.accountViewingPages(path: String, stage: String, arrays: List<String>, totalKey: String): List<JSONObject> {
    val result = ArrayList<JSONObject>()
    val pages = HashSet<String>()
    var start = 0
    repeat(80) { page ->
        val body = accountViewingRead(path, stage, mapOf("start" to start.toString(), "rows" to "100"))
        if (body.has("success") && !body.optBoolean("success")) throw ApiException(stage, "VIEWING_REJECTED", 0)
        val rows = arrays.firstNotNullOfOrNull { body.optJSONArray(it) } ?: throw ApiException(stage, "VIEWING_ROWS_NOT_RETURNED", 0)
        val total = body.optInt(totalKey, -1)
        playbackEvent("${stage}_page", "page=${page + 1} start=$start requested=100 received=${rows.length()} count=${body.optInt("count", -1)} rows=${body.optInt("rows", -1)} total=$total")
        val signature = (0 until rows.length()).joinToString("|") { index ->
            val row = rows.optJSONObject(index) ?: throw ApiException(stage, "VIEWING_ROW_NOT_RECOGNIZED", 0)
            row.optString("contentId") + ":" + row.optString("timestamp") + ":" + row.optString("medTime")
        }
        if (rows.length() > 0 && !pages.add(signature)) throw ApiException(stage, "VIEWING_PAGINATION_REPEAT", 0)
        for (index in 0 until rows.length()) result += rows.getJSONObject(index)
        if (total >= 0 && result.size >= total) return result
        if (rows.length() == 0) {
            if (total < 0) return result
            throw ApiException(stage, "VIEWING_RESPONSE_INCOMPLETE", 0)
        }
        if (total < 0 && rows.length() < body.optInt("rows", 100).coerceAtLeast(1)) return result
        start += rows.length()
    }
    throw ApiException(stage, "VIEWING_PAGINATION_CAP", 0)
}

fun ParamountClient.accountNextEpisode(current: Entry): Entry? {
    if (current.seriesId.isBlank()) throw ApiException("account_next", "EPISODE_SERIES_REQUIRED", 0)
    val body = accountViewingRead("/v3.0/androidtv/continuousplay/shows/${safeToken(current.seriesId)}/content/${safeToken(current.ref)}/nextEpisode.json", "account_next")
    if (body.has("success") && !body.optBoolean("success")) throw ApiException("account_next", "NEXT_EPISODE_REJECTED", 0)
    if (!body.has("nextVideo")) throw ApiException("account_next", "NEXT_EPISODE_NOT_RETURNED", 0)
    if (body.isNull("nextVideo")) return null
    val entry = body.optJSONObject("nextVideo")?.let { videoEntry(it) }
        ?: throw ApiException("account_next", "NEXT_EPISODE_NOT_RECOGNIZED", 0)
    if (entry.ref == current.ref || entry.seriesId.isNotBlank() && entry.seriesId != current.seriesId)
        throw ApiException("account_next", "NEXT_EPISODE_MISMATCH", 0)
    return entry.copy(seriesId = current.seriesId)
}

private fun seconds(row: JSONObject, key: String): Long? {
    if (!row.has(key) || row.isNull(key)) return null
    val value = row.optLong(key, -1)
    if (value < 0 || value > Long.MAX_VALUE / 1000) throw ApiException("account_history", "INVALID_MEDIA_TIME", 0)
    return value * 1000
}

private fun accountTimestamp(value: Long): Long = when {
    value <= 0 -> 0
    value < 100_000_000_000L -> value * 1000
    else -> value
}

private fun watchFlag(row: JSONObject, key: String): Boolean? {
    if(!row.has(key) || row.isNull(key)) return null
    return when(val value = row.opt(key)) {
        is Boolean -> value
        "true", "TRUE", "1", 1 -> true
        "false", "FALSE", "0", 0 -> false
        else -> throw ApiException("account_history", "INVALID_WATCH_FLAG", 0)
    }
}
