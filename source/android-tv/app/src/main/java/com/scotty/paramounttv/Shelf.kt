package com.scotty.paramounttv

import com.scotty.paramounttv.catalog.Entry
import org.json.JSONObject

/** Local My List and continue-watching marks for one profile key. */
class Shelf {
    private var profile = "device"
    private val saved = HashMap<String, HashMap<String, JSONObject>>()
    private val watching = HashMap<String, HashMap<String, JSONObject>>()

    fun profile(id: String) { profile = id.ifBlank { "device" } }

    fun toggle(entry: Entry): Boolean {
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

    fun isSaved(ref: String): Boolean = saved[profile]?.containsKey(ref) == true

    fun mine(): List<Entry> = saved[profile]?.values?.map { entry(it) } ?: emptyList()

    fun watching(): List<Entry> = watching[profile]?.values?.map { entry(it) }?.filter { !it.extra.startsWith("done") } ?: emptyList()

    fun position(ref: String): Long = watching[profile]?.get(ref)?.optLong("position") ?: 0L

    fun note(entry: Entry, positionMs: Long, finished: Boolean) {
        if (entry.ref.isEmpty() || entry.extra == "live") return
        val list = watching.getOrPut(profile) { LinkedHashMap() }
        if (finished || positionMs < 1000) {
            if (finished) list.remove(entry.ref)
            return
        }
        list[entry.ref] = record(entry, positionMs)
    }

    fun toJson(): JSONObject = JSONObject().put("saved", dump(saved)).put("watching", dump(watching))

    fun load(json: JSONObject) {
        saved.clear(); watching.clear()
        readInto(json.optJSONObject("saved"), saved)
        readInto(json.optJSONObject("watching"), watching)
    }

    fun clear() { saved.clear(); watching.clear() }

    private fun record(entry: Entry, positionMs: Long) = JSONObject()
        .put("title", entry.title)
        .put("detail", entry.detail)
        .put("image", entry.image)
        .put("action", entry.action)
        .put("ref", entry.ref)
        .put("extra", entry.extra)
        .put("position", positionMs)

    private fun entry(json: JSONObject): Entry {
        val position = json.optLong("position")
        val detail = if (position > 0) "Resume ${position / 60000} min" else json.optString("detail")
        return Entry(json.optString("title"), detail, json.optString("image"), json.optString("action", "play"), json.optString("ref"), json.optString("extra"))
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
