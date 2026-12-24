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
    val endCreditsMs: Long = 0,
    val episodeImage: String = "",
    val synopsis: String = "",
    val metadata: List<String> = emptyList(),
)

data class AccountViewingRecord(val entry: Entry, val positionMs: Long?, val watched: Boolean?, val timestampMs: Long)
data class AccountContinueWatching(val current: AccountViewingRecord, val next: Entry?, val finished: Boolean? = current.watched)

data class Viewing(val positionMs: Long = 0, val durationMs: Long = 0, val completed: Boolean = false, val known: Boolean = false, val watchedBefore: Boolean = completed, val completionKnown: Boolean = known) {
    val fraction: Float get() = if (completed) 1f else if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val badge: String get() = when {
        completed -> "✓ Watched"
        watchedBefore -> if(positionMs > 0) "✓ Watched · replay" else "✓ Watched"
        known && positionMs > 0 -> "In progress"
        completionKnown -> "Unwatched"
        else -> ""
    }
    val remainingMs: Long get() = (durationMs - positionMs).coerceAtLeast(0)
    val shortLabel: String get() = when {
        completed -> "Watched"
        !known -> if (durationMs > 0) "${minutes(durationMs)} total" else ""
        positionMs <= 0 -> if (watchedBefore) "Watched" else if (completionKnown) "Unwatched" else ""
        durationMs > 0 -> "${(fraction * 100).toInt()}% · ${minutes(remainingMs)} left"
        else -> "${clock(positionMs)} played"
    }
    val label: String get() = when {
        !known -> ""
        completed -> "Watched"
        positionMs <= 0 -> if (watchedBefore) "Watched" else if (completionKnown) "Unwatched" else ""
        durationMs > 0 -> "${if (watchedBefore) "Rewatching · " else ""}${clock(positionMs)} / ${clock(durationMs)} · ${minutes(remainingMs)} left"
        else -> "In progress · ${clock(positionMs)} played"
    }
    companion object {
        fun clock(ms: Long): String {
            val seconds = ms.coerceAtLeast(0) / 1000
            return if (seconds >= 3600) "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)
            else "%d:%02d".format(seconds / 60, seconds % 60)
        }
        private fun minutes(ms: Long): String = if (ms in 1..59_999) "<1 min" else "${(ms.coerceAtLeast(0) + 59_999) / 60_000} min"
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
    val endCreditsMs: Long = 0,
)

class ApiException(val stage: String, val code: String, val http: Int, val displayMessage: String = "") : java.io.IOException(code)
