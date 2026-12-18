package com.scotty.paramounttv

import com.scotty.paramounttv.catalog.Entry
import com.scotty.paramounttv.catalog.Viewing
import org.json.JSONObject

/** Local My List and continue-watching marks for one profile key. */
class Shelf {
    private var profile = "device"
    private val saved = HashMap<String, HashMap<String, JSONObject>>()
    private val watching = HashMap<String, HashMap<String, JSONObject>>()
    private val cloud = HashMap<String, HashMap<String, JSONObject>>()
    private val pending = HashMap<String, HashMap<String, JSONObject>>()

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

    @Synchronized fun watching(): List<Entry> = watching[profile]?.values?.filter { !it.optBoolean("finished") && it.optLong("position") > 0 }?.map { entry(it) } ?: emptyList()
    @Synchronized fun history(): List<Entry> = watching[profile]?.values?.filter { it.optBoolean("finished") || it.optLong("position") > 0 }?.sortedByDescending { it.optLong("watchedAt") }?.map { entry(it) } ?: emptyList()
    @Synchronized fun clearHistory() { watching.remove(profile) }

    @Synchronized fun mergeRemote(entry: Entry, position: Long) {
        val list = watching.getOrPut(profile) { LinkedHashMap() }
        val previous = list[entry.ref]
        val complete = entry.copy(durationMs = maxOf(entry.durationMs, previous?.optLong("duration") ?: 0), image = entry.image.ifBlank { previous?.optString("image").orEmpty() }, backdrop = entry.backdrop.ifBlank { previous?.optString("backdrop").orEmpty() }, logo = entry.logo.ifBlank { previous?.optString("logo").orEmpty() }, seriesId = entry.seriesId.ifBlank { previous?.optString("seriesId").orEmpty() }, seasonNumber = entry.seasonNumber.takeIf { it > 0 } ?: previous?.optInt("seasonNumber") ?: 0, episodeNumber = entry.episodeNumber.takeIf { it > 0 } ?: previous?.optInt("episodeNumber") ?: 0)
        list[entry.ref] = record(complete, maxOf(position, previous?.optLong("position") ?: 0)).put("finished", previous?.optBoolean("finished") ?: false).put("watchedAt", previous?.optLong("watchedAt") ?: 0)
    }

    @Synchronized fun position(ref: String): Long = watching[profile]?.get(ref)?.optLong("position") ?: 0L
    @Synchronized fun viewing(ref: String, duration: Long = 0): Viewing {
        val mark = watching[profile]?.get(ref) ?: return Viewing(durationMs = duration)
        return Viewing(mark.optLong("position"), maxOf(duration, mark.optLong("duration")), mark.optBoolean("finished"), true)
    }

    @Synchronized fun note(entry: Entry, positionMs: Long, finished: Boolean) {
        if (entry.ref.isEmpty() || entry.extra == "live") return
        val list = watching.getOrPut(profile) { LinkedHashMap() }
        if (positionMs < 1000 && !finished) return
        list[entry.ref] = record(entry, positionMs).put("finished", finished).put("watchedAt", System.currentTimeMillis())
    }

    @Synchronized fun toJson(): JSONObject = JSONObject().put("saved", dump(saved)).put("watching", dump(watching)).put("cloud", dump(cloud)).put("pending", dump(pending))

    @Synchronized fun load(json: JSONObject) {
        saved.clear(); watching.clear(); cloud.clear(); pending.clear()
        readInto(json.optJSONObject("saved"), saved)
        readInto(json.optJSONObject("watching"), watching)
        readInto(json.optJSONObject("cloud"), cloud)
        readInto(json.optJSONObject("pending"), pending)
    }

    @Synchronized fun clear() { saved.clear(); watching.clear(); cloud.clear(); pending.clear() }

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

    private fun entry(json: JSONObject): Entry {
        val position = json.optLong("position")
        val detail = if (position > 0) "Resume ${position / 60000} min" else json.optString("detail")
        val ref = json.optString("ref")
        return Entry(json.optString("title"), detail, json.optString("image"), json.optString("action", "play"), ref, json.optString("extra"), json.optString("backdrop"), json.optString("logo"), json.optLong("duration"), viewing = viewing(ref, json.optLong("duration")), seriesId = json.optString("seriesId"), seasonNumber = json.optInt("seasonNumber"), episodeNumber = json.optInt("episodeNumber"))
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
