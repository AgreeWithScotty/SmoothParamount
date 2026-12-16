package com.scotty.paramounttv.catalog

/** One row the TV list can show. `ref` is a service id, never a playback URL. */
data class Entry(
    val title: String,
    val detail: String = "",
    val image: String = "",
    val action: String,
    val ref: String = "",
    val extra: String = "",
    val backdrop: String = "",
    val logo: String = "",
    val durationMs: Long = 0,
    val previewRef: String = "",
    val previewUrl: String = "",
    val viewing: Viewing = Viewing(),
    val seriesId: String = "",
    val seasonNumber: Int = 0,
    val episodeNumber: Int = 0,
)

data class Viewing(val positionMs: Long = 0, val durationMs: Long = 0, val completed: Boolean = false, val known: Boolean = false) {
    val fraction: Float get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val label: String get() = when {
        !known -> ""
        completed -> "Watched"
        positionMs <= 0 -> "Unwatched"
        durationMs > 0 -> "${positionMs / 60000} min played · ${(durationMs - positionMs).coerceAtLeast(0) / 60000} min left"
        else -> "In Progress · ${positionMs / 60000} min played"
    }
}

/** What a screen loads. `ref` and `extra` mean whatever that kind needs. */
data class Load(val kind: String, val ref: String = "", val extra: String = "")

data class CodeStart(val code: String, val intervalMs: Long, val ttlMs: Long)

data class Plan(
    val manifest: String,
    val license: String,
    val token: String,
    val contentId: String,
    val title: String,
    val positionMs: Long,
    val live: Boolean,
    val widevine: Boolean,
    val image: String = "",
    val durationMs: Long = 0,
    val preview: Boolean = false,
    val seriesId: String = "",
    val seasonNumber: Int = 0,
    val episodeNumber: Int = 0,
)

class ApiException(val stage: String, val code: String, val http: Int, val displayMessage: String = "") : java.io.IOException(code)
