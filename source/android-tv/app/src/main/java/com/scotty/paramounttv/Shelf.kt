package com.scotty.paramounttv

import com.scotty.paramounttv.catalog.Entry
import com.scotty.paramounttv.catalog.Viewing
import com.scotty.paramounttv.catalog.AccountViewingRecord
import com.scotty.paramounttv.catalog.AccountContinueWatching
import org.json.JSONObject

/** Local My List and continue-watching marks for one profile key. */
class Shelf {
    private var profile = "device"
    private val saved = HashMap<String, HashMap<String, JSONObject>>()
    private val watching = HashMap<String, HashMap<String, JSONObject>>()
    private val cloud = HashMap<String, HashMap<String, JSONObject>>()
    private val pending = HashMap<String, HashMap<String, JSONObject>>()
    private val accountMarks = HashMap<String, HashMap<String, JSONObject>>()
    private val accountCursors = HashMap<String, HashMap<String, JSONObject>>()

    data class Change(val entry: Entry, val saved: Boolean)
    @Synchronized fun profileKey(): String = profile
    @Synchronized fun save(entry: Entry, desired: Boolean, synchronize: Boolean) {
        val list = saved.getOrPut(profile) { LinkedHashMap() }
        if (desired) list[entry.ref] = record(entry, 0) else list.remove(entry.ref)
        if (synchronize) pending.getOrPut(profile) { LinkedHashMap() }[entry.ref] = record(entry, 0).put("desired", desired)
        else if (!desired) cloud[profile]?.remove(entry.ref)
    }
    @Synchronized fun cloudSnapshot(rows: List<Entry>, expectedProfile: String = profile) {
        if (profile != expectedProfile) return
        cloud[profile] = LinkedHashMap<String, JSONObject>().apply { rows.forEach { put(it.ref, record(it, 0)) } }
    }
    @Synchronized fun changes(): List<Change> = pending[profile]?.values?.map { Change(entry(it), it.optBoolean("desired")) } ?: emptyList()
    @Synchronized fun acknowledge(change: Change, expectedProfile: String = profile) {
        if (profile != expectedProfile) return
        val row = pending[profile]?.get(change.entry.ref) ?: return
        if (row.optBoolean("desired") != change.saved) return
        pending[profile]?.remove(change.entry.ref)
        if (change.saved) cloud.getOrPut(profile) { LinkedHashMap() }[change.entry.ref] = record(change.entry, 0)
        else cloud[profile]?.remove(change.entry.ref)
    }

    @Synchronized fun profile(id: String) { profile = id.ifBlank { "device" } }

    @Synchronized fun toggle(entry: Entry): Boolean {
        val list = saved.getOrPut(profile) { LinkedHashMap() }
        val key = entry.ref
        if (key.isEmpty()) return false
        if (list.containsKey(key)) {
            list.remove(key)
            return false
        }
        list[key] = record(entry, 0)
        return true
    }

    @Synchronized fun isSaved(ref: String): Boolean = pending[profile]?.get(ref)?.optBoolean("desired")
        ?: (saved[profile]?.containsKey(ref) == true || cloud[profile]?.containsKey(ref) == true)

    @Synchronized fun mine(): List<Entry> {
        val rows = LinkedHashMap<String, JSONObject>()
        cloud[profile]?.let { rows.putAll(it) }; saved[profile]?.let { rows.putAll(it) }
        pending[profile]?.forEach { (id, value) -> if (value.optBoolean("desired")) rows[id] = value else rows.remove(id) }
        return rows.values.map { entry(it) }
    }

    @Synchronized fun watching(): List<Entry> {
        val rows = LinkedHashMap<String, Entry>()
        accountCursors[profile]?.values?.forEach { cursor ->
            val series = cursor.optString("seriesId")
            val local = if (series.isBlank()) watching[profile]?.get(cursor.optString("ref")) else localSeries(series)
            if (local != null && local.optBoolean("pendingProgress") && local.optLong("watchedAt") >= cursor.optLong("watchedAt")) {
                if (!local.optBoolean("finished")) rows[local.optString("ref")] = entry(local)
            } else if (!viewing(cursor.optString("ref"), cursor.optLong("duration")).completed) rows[cursor.optString("ref")] = entry(cursor)
        }
        val extras = if (accountCursors.containsKey(profile)) watching[profile]?.values?.filter { it.optBoolean("pendingProgress") }.orEmpty() else allMarks()
        extras.filter { !viewing(it.optString("ref"), it.optLong("duration")).completed && it.optLong("position") > 0 }.forEach {
            val series = it.optString("seriesId")
            if (series.isBlank() || rows.values.none { item -> item.seriesId == series }) rows[it.optString("ref")] = entry(it)
        }
        return rows.values.toList()
    }
    @Synchronized fun history(): List<Entry> = allMarks().filter { it.optBoolean("watched") || it.optBoolean("finished") || it.optLong("position") > 0 }.sortedByDescending { it.optLong("watchedAt") }.map { entry(it) }
    @Synchronized fun clearHistory() { watching.remove(profile) }

    @Synchronized fun seriesCurrent(series: String): Entry? {
        val cursor = accountCursors[profile]?.get(series)
        val local = localSeries(series)
        if (cursor != null && !(local?.optBoolean("pendingProgress") == true && local.optLong("watchedAt") >= cursor.optLong("watchedAt"))) return entry(cursor)
        return allMarks().filter { it.optString("seriesId") == series && it.optLong("watchedAt") > 0 }.maxByOrNull { it.optLong("watchedAt") }?.let { entry(it) }
    }

    @Synchronized fun importHistory(records: List<AccountViewingRecord>, expectedProfile: String) {
        if (profile != expectedProfile) return
        val target = accountMarks.getOrPut(profile) { LinkedHashMap() }
        records.forEach { row ->
            val previous = target[row.entry.ref]
            val previousTime = previous?.optLong("watchedAt") ?: 0L
            val olderPosition = row.timestampMs > 0 && previousTime > row.timestampMs
            // History flags and current-playback positions have independent timestamps.
            val flagTime = previous?.optLong("historyFlagAt")?.takeIf { it > 0 } ?: previousTime
            val acceptFlag = row.watched != null && (previous?.optBoolean("completionAuthoritative") != true || row.timestampMs == 0L || flagTime == 0L || row.timestampMs >= flagTime)
            val known = acceptFlag || previous?.optBoolean("completionAuthoritative") == true
            // hasWatched=false and a resume cursor do not retract an earlier completed viewing.
            val watchedBefore = previous?.optBoolean("watched") == true || previous?.optBoolean("finished") == true
            val item = row.entry.copy(durationMs = maxOf(row.entry.durationMs, previous?.optLong("duration") ?: 0L),
                image = row.entry.image.ifBlank { previous?.optString("image").orEmpty() },
                backdrop = row.entry.backdrop.ifBlank { previous?.optString("backdrop").orEmpty() },
                logo = row.entry.logo.ifBlank { previous?.optString("logo").orEmpty() },
                seriesId = row.entry.seriesId.ifBlank { previous?.optString("seriesId").orEmpty() },
                seasonNumber = row.entry.seasonNumber.takeIf { it > 0 } ?: previous?.optInt("seasonNumber") ?: 0,
                episodeNumber = row.entry.episodeNumber.takeIf { it > 0 } ?: previous?.optInt("episodeNumber") ?: 0,
                endCreditsMs = row.entry.endCreditsMs.takeIf { it > 0 } ?: previous?.optLong("endCreditsMs") ?: 0L).withPresentation(previous)
            val position = if(olderPosition) previous?.optLong("position") ?: 0L else row.positionMs ?: previous?.optLong("position") ?: 0L
            val atEnd = item.durationMs > 0 && position >= item.durationMs
            val completedAt = previous?.optLong("completedAt")?.takeIf { it > 0 } ?: previousTime
            val incomingPosition = row.positionMs
            val newerReplay = row.timestampMs > completedAt && incomingPosition != null && incomingPosition > 0 &&
                item.durationMs > 0 && incomingPosition < item.durationMs && row.watched != true
            val finished = atEnd || (acceptFlag && row.watched == true) || (previous?.optBoolean("finished") == true && !newerReplay)
            val watched = watchedBefore || row.watched == true || finished
            target[row.entry.ref] = record(item, position)
                .put("finished", finished)
                .put("completionAuthoritative", known || atEnd).put("watched", watched)
                .put("historyFlagAt", if(acceptFlag) row.timestampMs else flagTime)
                .put("completedAt", if(finished) maxOf(row.timestampMs, previous?.optLong("completedAt") ?: 0L) else previous?.optLong("completedAt") ?: 0L)
                .put("watchedAt", maxOf(row.timestampMs, previousTime))
                .put("fetchedAt", System.currentTimeMillis()).put("account", true)
        }
    }

    @Synchronized fun importContinue(rows: List<AccountContinueWatching>, expectedProfile: String) {
        if (profile != expectedProfile) return
        // hasFinishedCurrentEpisode describes this playback, not lifetime watched history.
        importHistory(rows.map { it.current.copy(watched = if (it.finished == true) true else null) }, expectedProfile)
        val cursors = LinkedHashMap<String, JSONObject>()
        rows.forEach { row ->
            val current = row.current
            val currentComplete = row.finished == true || viewing(current.entry.ref, current.entry.durationMs).completed
            val target = if (currentComplete) row.next ?: current.entry else current.entry
            if (!currentComplete || row.next != null) {
                val cursor = record(target, if (target.ref == current.entry.ref) current.positionMs ?: 0 else 0)
                    .put("finished", row.finished == true && target.ref == current.entry.ref).put("watched", accountMarks[profile]?.get(target.ref)?.optBoolean("watched") == true)
                    .put("playbackCompletionKnown", target.ref == current.entry.ref && row.finished != null)
                    .put("watchedAt", current.timestampMs).put("fetchedAt", System.currentTimeMillis())
                    .put("account", true).put("accountNext", target.ref != current.entry.ref)
                // A false current-playback flag at the same timestamp is not a new rewatch.
                val history = accountMarks[profile]?.get(target.ref)
                if(target.ref == current.entry.ref && history?.optBoolean("finished") == true &&
                    (current.timestampMs == 0L || current.timestampMs <= history.optLong("completedAt", history.optLong("watchedAt")) ||
                        target.durationMs > 0 && cursor.optLong("position") >= target.durationMs)) cursor.put("finished", true)
                cursors[target.seriesId.ifBlank { target.ref }] = cursor
            }
        }
        accountCursors[profile] = cursors
    }

    private fun localSeries(series: String): JSONObject? = watching[profile]?.values?.filter { it.optString("seriesId") == series }?.maxByOrNull { it.optLong("watchedAt") }
    private fun bestMark(ref: String): JSONObject? {
        val local = watching[profile]?.get(ref)
        val history = accountMarks[profile]?.get(ref)
        val cursor = accountCursors[profile]?.values?.firstOrNull { it.optString("ref") == ref }
        val remote = if (cursor != null && cursor.optLong("watchedAt") >= (history?.optLong("watchedAt") ?: 0)) cursor else history
        if (local == null) return remote
        if (remote == null) return local
        val remoteTime = remote.optLong("watchedAt")
        val localTime = local.optLong("watchedAt")
        if(local.optBoolean("finished") && remoteTime <= localTime) return local
        if (local.optBoolean("pendingProgress") && (remoteTime == 0L || localTime >= remoteTime)) return local
        if (remoteTime > 0 && remoteTime < localTime) return local
        return if (remoteTime >= localTime || remote.optLong("fetchedAt") > localTime || remote.optLong("positionFetchedAt") > localTime) remote else local
    }
    private fun allMarks(): List<JSONObject> = ((watching[profile]?.keys ?: emptySet()) + (accountMarks[profile]?.keys ?: emptySet())).mapNotNull { bestMark(it) }

    @Synchronized fun mergeRemote(entry: Entry, position: Long, expectedProfile: String = profile) {
        if (profile != expectedProfile) return
        val list = accountMarks.getOrPut(profile) { LinkedHashMap() }
        val previous = list[entry.ref]
        val complete = entry.copy(durationMs = maxOf(entry.durationMs, previous?.optLong("duration") ?: 0), image = entry.image.ifBlank { previous?.optString("image").orEmpty() }, backdrop = entry.backdrop.ifBlank { previous?.optString("backdrop").orEmpty() }, logo = entry.logo.ifBlank { previous?.optString("logo").orEmpty() }, seriesId = entry.seriesId.ifBlank { previous?.optString("seriesId").orEmpty() }, seasonNumber = entry.seasonNumber.takeIf { it > 0 } ?: previous?.optInt("seasonNumber") ?: 0, episodeNumber = entry.episodeNumber.takeIf { it > 0 } ?: previous?.optInt("episodeNumber") ?: 0).withPresentation(previous)
        // A zero is ambiguous. Reaching the provider's actual full runtime is completion evidence.
        val atEnd = complete.durationMs > 0 && position >= complete.durationMs
        val finished = previous?.optBoolean("finished") == true || atEnd
        list[entry.ref] = record(complete, if (finished && position == 0L) previous?.optLong("position") ?: position else position)
            .put("finished", finished).put("watched", finished || previous?.optBoolean("watched") == true || previous?.optBoolean("finished") == true)
            .put("positionFetchedAt", System.currentTimeMillis()).put("watchedAt", previous?.optLong("watchedAt") ?: 0).put("account", true)
            .put("completionAuthoritative", previous?.optBoolean("completionAuthoritative") == true || atEnd)
            .put("historyFlagAt", previous?.optLong("historyFlagAt") ?: previous?.optLong("watchedAt") ?: 0L)
            .put("completedAt", if(atEnd) maxOf(System.currentTimeMillis(), previous?.optLong("completedAt") ?: 0L) else previous?.optLong("completedAt") ?: 0L)
        accountCursors[profile]?.values?.filter { it.optString("ref") == entry.ref && !it.optBoolean("accountNext") }?.forEach {
            it.put("position", position).put("positionFetchedAt", System.currentTimeMillis())
            if(atEnd) it.put("finished", true).put("playbackCompletionKnown", true).put("watched", true)
        }
    }

    @Synchronized fun position(ref: String): Long = bestMark(ref)?.optLong("position") ?: 0L
    @Synchronized fun enrich(source: Entry): Entry {
        val stored = bestMark(source.ref)?.let { entry(it) } ?: return source
        return source.copy(durationMs = maxOf(source.durationMs, stored.durationMs), seriesId = source.seriesId.ifBlank { stored.seriesId },
            seasonNumber = source.seasonNumber.takeIf { it > 0 } ?: stored.seasonNumber,
            episodeNumber = source.episodeNumber.takeIf { it > 0 } ?: stored.episodeNumber,
            endCreditsMs = source.endCreditsMs.takeIf { it > 0 } ?: stored.endCreditsMs,
            episodeImage = source.episodeImage.ifBlank { stored.episodeImage }, synopsis = source.synopsis.ifBlank { stored.synopsis }, metadata = source.metadata.ifEmpty { stored.metadata })
    }
    @Synchronized fun pendingProgress(ref: String): Boolean = watching[profile]?.get(ref)?.optBoolean("pendingProgress") == true
    @Synchronized fun viewingSummary(): String {
        val marks = allMarks().map { viewing(it.optString("ref"), it.optLong("duration")) }
        return "records=${marks.size} watched=${marks.count { it.completed || it.watchedBefore }} completed=${marks.count { it.completed }} in_progress=${marks.count { !it.completed && it.positionMs > 0 }} unknown=${marks.count { !it.completionKnown && it.positionMs == 0L }}"
    }
    @Synchronized fun isAccountNext(ref: String): Boolean = bestMark(ref)?.optBoolean("accountNext") == true
    @Synchronized fun viewing(ref: String, duration: Long = 0): Viewing {
        val mark = bestMark(ref) ?: return Viewing(durationMs = duration)
        val history = accountMarks[profile]?.get(ref)
        val local = watching[profile]?.get(ref)
        val authoritative = mark.optBoolean("completionAuthoritative") || mark.optBoolean("playbackCompletionKnown") || mark.optBoolean("localPlayback")
        val historyKnown = history?.optBoolean("completionAuthoritative") == true
        val localKnown = local?.optBoolean("localPlayback") == true || local?.optBoolean("finished") == true
        val watched = mark.optBoolean("watched") || history?.optBoolean("watched") == true ||
            (localKnown && (local?.optBoolean("watched") == true || local?.optBoolean("finished") == true))
        val runtime = maxOf(duration, mark.optLong("duration"), history?.optLong("duration") ?: 0L)
        val atEnd = runtime > 0 && mark.optLong("position") >= runtime
        val finished = when {
            atEnd -> true
            mark.optBoolean("accountNext") -> historyKnown && history?.optBoolean("finished") == true
            authoritative -> mark.optBoolean("finished")
            historyKnown -> history?.optBoolean("finished") == true
            localKnown -> local?.optBoolean("finished") == true && mark.optLong("position") == 0L
            else -> false
        }
        return Viewing(mark.optLong("position"), runtime, finished, true,
            watched || finished, authoritative || historyKnown || localKnown || atEnd)
    }

    @Synchronized fun note(entry: Entry, positionMs: Long, finished: Boolean, reason: String = "checkpoint") {
        if (entry.ref.isEmpty() || entry.extra == "live") return
        val list = watching.getOrPut(profile) { LinkedHashMap() }
        if (positionMs < 1000 && !finished && reason !in setOf("start", "seek")) return
        val previous = list[entry.ref]
        val complete = entry.copy(durationMs = maxOf(entry.durationMs, previous?.optLong("duration") ?: 0), image = entry.image.ifBlank { previous?.optString("image").orEmpty() }, backdrop = entry.backdrop.ifBlank { previous?.optString("backdrop").orEmpty() }, logo = entry.logo.ifBlank { previous?.optString("logo").orEmpty() }).withPresentation(previous ?: accountMarks[profile]?.get(entry.ref))
        val ended = finished || (previous?.optBoolean("finished") == true && reason !in setOf("start", "seek"))
        val watched = ended || previous?.optBoolean("watched") == true || previous?.optBoolean("finished") == true || accountMarks[profile]?.get(entry.ref)?.optBoolean("watched") == true
        list[entry.ref] = record(complete, positionMs.coerceAtLeast(0)).put("finished", ended).put("watched", watched)
            .put("localPlayback", true).put("pendingProgress", true).put("watchedAt", System.currentTimeMillis())
    }

    @Synchronized fun pendingCompletions(): List<Entry> = watching[profile]?.values.orEmpty()
        .filter { it.optBoolean("finished") && it.optBoolean("pendingProgress") && it.optLong("duration") > 0 }
        .map { entry(it) }

    @Synchronized fun acknowledgeProgress(ref: String, position: Long, expectedProfile: String) {
        if (profile != expectedProfile) return
        val mark = watching[profile]?.get(ref) ?: return
        if (mark.optLong("position") == position) {
            mark.put("pendingProgress", false); accountMarks[profile]?.get(ref)?.remove("positionFetchedAt")
            accountCursors[profile]?.values?.filter { it.optString("ref") == ref }?.forEach { it.remove("positionFetchedAt") }
        }
    }

    @Synchronized fun toJson(): JSONObject = JSONObject().put("viewingSchema", 2).put("saved", dump(saved)).put("watching", dump(watching)).put("cloud", dump(cloud)).put("pending", dump(pending)).put("accountMarks", dump(accountMarks)).put("accountCursors", dump(accountCursors))

    @Synchronized fun load(json: JSONObject) {
        saved.clear(); watching.clear(); cloud.clear(); pending.clear(); accountMarks.clear(); accountCursors.clear()
        readInto(json.optJSONObject("saved"), saved)
        readInto(json.optJSONObject("watching"), watching)
        readInto(json.optJSONObject("cloud"), cloud)
        readInto(json.optJSONObject("pending"), pending)
        readInto(json.optJSONObject("accountMarks"), accountMarks)
        // Older builds inferred completion from resume time. Those are not provider watched flags.
        if(json.optInt("viewingSchema") < 2) accountMarks.values.forEach { profileMarks ->
            profileMarks.values.filter { !it.optBoolean("completionAuthoritative") || !it.optBoolean("finished") }.forEach {
                it.put("finished", false).put("watched", false).put("completionAuthoritative", false)
            }
        }
        readInto(json.optJSONObject("accountCursors"), accountCursors)
    }

    @Synchronized fun clear() { saved.clear(); watching.clear(); cloud.clear(); pending.clear(); accountMarks.clear(); accountCursors.clear() }

    private fun record(entry: Entry, positionMs: Long) = JSONObject()
        .put("title", entry.title)
        .put("detail", entry.detail)
        .put("image", entry.image)
        .put("action", entry.action)
        .put("ref", entry.ref)
        .put("extra", entry.extra)
        .put("position", positionMs)
        .put("duration", entry.durationMs)
        .put("backdrop", entry.backdrop)
        .put("logo", entry.logo)
        .put("seriesId", entry.seriesId).put("seasonNumber", entry.seasonNumber).put("episodeNumber", entry.episodeNumber)
        .put("endCreditsMs", entry.endCreditsMs)
        .put("episodeImage", entry.episodeImage).put("synopsis", entry.synopsis).put("metadata", org.json.JSONArray(entry.metadata))

    private fun Entry.withPresentation(previous: JSONObject?): Entry = copy(
        episodeImage = episodeImage.ifBlank { previous?.optString("episodeImage").orEmpty() },
        synopsis = synopsis.ifBlank { previous?.optString("synopsis").orEmpty() },
        metadata = metadata.ifEmpty { previous?.optJSONArray("metadata")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty() },
    )

    private fun entry(json: JSONObject): Entry {
        val position = json.optLong("position")
        val ref = json.optString("ref")
        val detail = viewing(ref, json.optLong("duration")).label.ifBlank { json.optString("detail") }
        return Entry(json.optString("title"), detail, json.optString("image"), json.optString("action", "play"), ref, json.optString("extra"), json.optString("backdrop"), json.optString("logo"), json.optLong("duration"), viewing = viewing(ref, json.optLong("duration")), seriesId = json.optString("seriesId"), seasonNumber = json.optInt("seasonNumber"), episodeNumber = json.optInt("episodeNumber"), endCreditsMs = json.optLong("endCreditsMs"), episodeImage = json.optString("episodeImage"), synopsis = json.optString("synopsis"), metadata = json.optJSONArray("metadata")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty())
    }

    private fun dump(source: Map<String, Map<String, JSONObject>>): JSONObject {
        val out = JSONObject()
        for ((key, rows) in source) out.put(key, JSONObject(rows))
        return out
    }

    private fun readInto(json: JSONObject?, target: MutableMap<String, HashMap<String, JSONObject>>) {
        if (json == null) return
        val profiles = json.keys()
        while (profiles.hasNext()) {
            val name = profiles.next()
            val rows = json.optJSONObject(name) ?: continue
            val map = LinkedHashMap<String, JSONObject>()
            val keys = rows.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                rows.optJSONObject(key)?.let { map[key] = it }
            }
            target[name] = map
        }
    }
}
