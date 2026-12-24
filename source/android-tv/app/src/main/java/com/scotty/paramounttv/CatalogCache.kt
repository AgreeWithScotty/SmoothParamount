package com.scotty.paramounttv

import com.scotty.paramounttv.catalog.Entry
import com.scotty.paramounttv.catalog.Load
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Last screenful for a load, so the next launch can paint before the network answers. */
class CatalogCache(root: File) {
    private val dir = File(root, "catalog").apply { mkdirs() }
    fun clear() { dir.listFiles()?.filter { it.isFile && it.extension == "json" }?.forEach { it.delete() } }

    fun read(load: Load): List<Entry> {
        val file = file(load)
        if (!file.isFile) return emptyList()
        return try {
            val rows = JSONArray(file.readText())
            val items = ArrayList<Entry>(rows.length())
            for (i in 0 until rows.length()) {
                val row = rows.optJSONObject(i) ?: continue
                items.add(
                    Entry(
                        title = row.optString("title"),
                        detail = row.optString("detail"),
                        image = row.optString("image"),
                        action = row.optString("action"),
                        ref = row.optString("ref"),
                        extra = row.optString("extra"),
                        backdrop = row.optString("backdrop"),
                        logo = row.optString("logo"),
                        durationMs = row.optLong("durationMs"), previewRef = row.optString("previewRef"), previewUrl = row.optString("previewUrl"),
                        seriesId = row.optString("seriesId"), seasonNumber = row.optInt("seasonNumber"), episodeNumber = row.optInt("episodeNumber"),
                        endCreditsMs = row.optLong("endCreditsMs"),
                        episodeImage = row.optString("episodeImage"), synopsis = row.optString("synopsis"), metadata = row.optJSONArray("metadata")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty(),
                    ),
                )
            }
            items
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun write(load: Load, rows: List<Entry>) {
        if (rows.isEmpty()) { file(load).delete(); return }
        val kept = rows.take(48)
        val array = JSONArray()
        for (row in kept) {
            array.put(
                JSONObject()
                    .put("title", row.title)
                    .put("detail", row.detail)
                    .put("image", row.image)
                    .put("action", row.action)
                    .put("ref", row.ref)
                    .put("extra", row.extra)
                    .put("backdrop", row.backdrop)
                    .put("logo", row.logo).put("durationMs", row.durationMs).put("previewRef", row.previewRef).put("previewUrl", row.previewUrl)
                    .put("seriesId", row.seriesId).put("seasonNumber", row.seasonNumber).put("episodeNumber", row.episodeNumber).put("endCreditsMs", row.endCreditsMs)
                    .put("episodeImage", row.episodeImage).put("synopsis", row.synopsis).put("metadata", JSONArray(row.metadata)),
            )
        }
        try {
            file(load).writeText(array.toString())
        } catch (_: Exception) {
        }
    }

    private fun file(load: Load): File {
        val key = listOf(load.kind, load.ref, load.extra).joinToString("|")
        val name = key.hashCode().toUInt().toString(16) + ".json"
        return File(dir, name)
    }
}
