package com.scotty.paramounttv.catalog

import org.json.JSONObject

/** Native TV account contracts; no website session, inferred episode history or local queue. */
fun ParamountClient.accountHistory(showId: String = ""): List<AccountViewingRecord> {
    val path = if (showId.isBlank()) "/v3.0/androidtv/video/streams/history.json"
        else "/v3.0/androidtv/video/show/${safeToken(showId)}/streams/history.json"
    val body = accountViewingRead(path, "account_history")
    if (body.has("success") && !body.optBoolean("success")) throw ApiException("account_history", "HISTORY_REJECTED", 0)
    val rows = body.optJSONArray("history") ?: throw ApiException("account_history", "HISTORY_NOT_RETURNED", 0)
    val result = ArrayList<AccountViewingRecord>()
    for (index in 0 until rows.length()) {
        val row = rows.optJSONObject(index) ?: throw ApiException("account_history", "HISTORY_ROW_NOT_RECOGNIZED", 0)
        val model = row.optJSONObject("canModel")
        val id = row.text("contentId").ifBlank { model?.text("contentId").orEmpty() }
        safeToken(id)
        val entry = videoEntry(model ?: JSONObject().put("contentId", id).put("title", row.text("contentTitle")))
            ?: throw ApiException("account_history", "HISTORY_CONTENT_NOT_RECOGNIZED", 0)
        if (entry.ref != id) throw ApiException("account_history", "HISTORY_CONTENT_MISMATCH", 0)
        result += AccountViewingRecord(entry.copy(seriesId = entry.seriesId.ifBlank { showId }), seconds(row, "medTime"),
            if (row.has("hasWatched") && !row.isNull("hasWatched")) row.optBoolean("hasWatched") else null, accountTimestamp(row.optLong("timestamp")))
    }
    if (body.optInt("count", rows.length()) > rows.length()) throw ApiException("account_history", "HISTORY_RESPONSE_INCOMPLETE", 0)
    return result
}

fun ParamountClient.accountContinueWatching(): List<AccountContinueWatching> {
    val body = accountViewingRead("/v3.1/androidtv/video/keepwatching/watch-history.json", "account_continue")
    if (body.has("success") && !body.optBoolean("success")) throw ApiException("account_continue", "CONTINUE_REJECTED", 0)
    val rows = body.optJSONArray("keepWatching") ?: body.optJSONArray("carousel")
        ?: throw ApiException("account_continue", "CONTINUE_NOT_RETURNED", 0)
    val result = ArrayList<AccountContinueWatching>()
    for (index in 0 until rows.length()) {
        val row = rows.optJSONObject(index) ?: throw ApiException("account_continue", "CONTINUE_ROW_NOT_RECOGNIZED", 0)
        val model = row.optJSONObject("currentEpisodeCANModel") ?: throw ApiException("account_continue", "CURRENT_EPISODE_NOT_RETURNED", 0)
        val current = videoEntry(model) ?: throw ApiException("account_continue", "CURRENT_EPISODE_NOT_RECOGNIZED", 0)
        val series = current.seriesId.ifBlank { row.text("showId").takeUnless { it == "0" || it == "null" }.orEmpty() }
        val suppliedNext = row.optJSONObject("nextEpisodeCANModel")?.let { videoEntry(it) }
        if (suppliedNext != null && series.isNotBlank() && suppliedNext.seriesId.isNotBlank() && suppliedNext.seriesId != series)
            throw ApiException("account_continue", "NEXT_EPISODE_SERIES_MISMATCH", 0)
        val next = suppliedNext?.copy(seriesId = series)
        if (next != null && next.ref == current.ref) throw ApiException("account_continue", "NEXT_EPISODE_REPEATS_CURRENT", 0)
        result += AccountContinueWatching(AccountViewingRecord(current.copy(seriesId = series), seconds(row, "medTime"),
            if (row.has("hasFinishedCurrentEpisode")) row.optBoolean("hasFinishedCurrentEpisode") else null,
            accountTimestamp(row.optLong("timestamp"))), next)
    }
    if (body.optInt("totalCount", rows.length()) > rows.length()) throw ApiException("account_continue", "CONTINUE_RESPONSE_INCOMPLETE", 0)
    return result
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
