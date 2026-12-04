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
)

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
)

class ApiException(val stage: String, val code: String, val http: Int) : java.io.IOException(code)
