package com.scotty.paramounttv

import com.scotty.paramounttv.catalog.Entry
import com.scotty.paramounttv.catalog.Load

enum class SeriesArea { Actions, Tabs, Episodes, Related }

data class SeriesEpisodes(
    val rows: List<Entry> = emptyList(), val index: Int = 0, val next: Int? = null,
    val loaded: Boolean = false, val loading: Boolean = false, val error: String = "", val signIn: Boolean = false,
    val scroll: Pair<Int, Int> = 0 to 0,
)

data class SeriesView(
    val show: Entry, val tabs: List<Entry> = emptyList(), val tab: Int = 0,
    val area: SeriesArea = SeriesArea.Tabs, val action: Int = 0,
    val pages: Map<String, SeriesEpisodes> = emptyMap(),
    val relatedSource: Entry? = null, val related: List<Entry> = emptyList(),
    val relatedIndex: Int = 0, val relatedLoaded: Boolean = false, val relatedLoading: Boolean = false,
    val tabScroll: Pair<Int, Int> = 0 to 0, val relatedScroll: Pair<Int, Int> = 0 to 0,
) {
    val load: Load? get() = tabs.getOrNull(tab)?.let { Load("episodes", it.ref, it.extra) }
    val key: String get() = load?.let { it.ref + ":" + it.extra }.orEmpty()
    val episodes: SeriesEpisodes get() = pages[key] ?: SeriesEpisodes()
    fun selected(): Entry? = when(area) {
        SeriesArea.Actions -> show
        SeriesArea.Tabs -> tabs.getOrNull(tab)
        SeriesArea.Episodes -> episodes.rows.getOrNull(episodes.index)
            ?: if(episodes.error.isNotBlank()) Entry(if(episodes.signIn) "Sign in" else "Try again", episodes.error, action="series-retry") else null
        SeriesArea.Related -> related.getOrNull(relatedIndex)
    }
    val focusToken: List<Any?> get() = listOf(area, tab, action, episodes.index, relatedIndex, selected()?.ref, selected()?.action)
}

internal fun Entry.description(): String = synopsis.ifBlank {
    if(detail.contains('\n')) detail.substringAfter('\n').trim()
    else detail.takeUnless { it.startsWith("S$seasonNumber E$episodeNumber") || it == viewing.label }.orEmpty()
}

internal fun Entry.facts(): List<String> = metadata.ifEmpty {
    if(detail.contains('\n')) detail.substringBefore('\n').split(" · ").filterNot { it.matches(Regex("S\\d+ E\\d+")) }
    else emptyList()
}.filter { it.isNotBlank() && it != "null" }
