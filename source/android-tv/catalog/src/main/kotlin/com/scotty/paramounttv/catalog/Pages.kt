package com.scotty.paramounttv.catalog

/** `step` is how many service rows this page consumed, which can exceed playable items. */
data class Page<T>(val items: List<T>, val total: Int?, val step: Int = items.size)

/** One screenful. `next` is the offset to ask for, or null when this was the last page. */
data class Slice(val items: List<Entry>, val next: Int?)

/** The following offset, or null when `total` is already covered or a short page ended the list. */
fun sliceNext(start: Int, step: Int, total: Int?, pageSize: Int): Int? {
    if (step <= 0) return null
    val next = start + step
    if (next <= start) return null
    if (total != null) return if (next < total) next else null
    return if (step >= pageSize) next else null
}

/**
 * Follows an offset until `total` is covered or, when the service has no total, a short page ends the list.
 * An empty page before `total` fails instead of pretending the list is complete.
 */
object PageWalker {
    fun <T> collect(pageSize: Int, capPages: Int = 80, fetch: (start: Int) -> Page<T>): List<T> {
        if (pageSize < 1) throw ApiException("pagination", "PAGINATION_PAGE_SIZE", 0)
        val out = ArrayList<T>()
        var start = 0
        var pages = 0
        while (pages < capPages) {
            val page = fetch(start)
            pages += 1
            val step = page.step
            if (step < 0) throw ApiException("pagination", "PAGINATION_STUCK", 0)
            out.addAll(page.items)
            if (step == 0) {
                val total = page.total
                if (total != null && start < total) throw ApiException("pagination", "PAGINATION_SHORT", 0)
                return out
            }
            val next = start + step
            if (next <= start) throw ApiException("pagination", "PAGINATION_STUCK", 0)
            val total = page.total
            if (total != null && next >= total) return out
            if (total == null && step < pageSize) return out
            start = next
        }
        throw ApiException("pagination", "PAGINATION_CAP", 0)
    }
}
