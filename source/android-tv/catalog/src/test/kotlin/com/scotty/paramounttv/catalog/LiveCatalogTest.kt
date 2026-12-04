package com.scotty.paramounttv.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/** Real Paramount+ responses. Skipped unless LIVE_CATALOG=1. No account and no playback. */
class LiveCatalogTest {
    private val client = ParamountClient("SmoothParamount/0.4.2-magazine-tv-private (Android TV)")

    @Before fun online() {
        assumeTrue("set LIVE_CATALOG=1 to call Paramount+", System.getenv("LIVE_CATALOG") == "1")
    }

    @Test fun horrorGenreReachesNumFound() {
        client.bootstrap()
        val first = client.moviePage("horror", 0, 40)
        val total = first.total ?: error("horror total missing")
        assertTrue("horror should span more than one page of 40", total > 40)
        val all = PageWalker.collect(40) { start -> client.moviePage("horror", start, 40) }
        assertEquals(total, client.moviePage("horror", 0, 40).total)
        assertTrue(all.size <= total)
        assertEquals(all.size, all.map { it.ref }.distinct().size)
        assertTrue(all.size > 40)
        val walked = client.load(Load("movies", "horror"))
        assertEquals(all.size, walked.size)
    }

    @Test fun seriesSeasonsAndEpisodesReachItemCount() {
        client.bootstrap()
        val found = client.load(Load("search", "Yellowjackets")).firstOrNull { it.action == "show" }
            ?: error("Yellowjackets was not in search")
        val show = client.load(Load("show", found.ref))
        val seasons = show.filter { it.action == "season" }
        assertTrue(seasons.size >= 2)
        val season = seasons.maxBy { it.detail.substringBefore(" ").toIntOrNull() ?: 0 }
        assertTrue(season.extra.isNotEmpty())
        val counted = season.detail.substringBefore(" ").toInt()
        assertTrue(counted > 4)
        val paged = PageWalker.collect(4) { begin -> client.episodePage(season.ref, season.extra, begin, 4) }
        assertEquals(counted, paged.size)
        assertTrue(paged.all { it.detail.contains("S${season.extra} E") && it.ref.isNotEmpty() })
        val app = client.load(Load("episodes", season.ref, season.extra))
        assertEquals(paged.map { it.ref }, app.map { it.ref })
    }

    @Test fun homeAndSportsGroupFollowTheReportedTotals() {
        client.bootstrap()
        val first = client.homePage(0, 40)
        val total = first.total ?: error("home total missing")
        assertTrue(total > first.step)
        val home = client.load(Load("home"))
        assertEquals(total, home.size)
        val sports = client.load(Load("groups")).first { it.title.equals("Sports", true) }
        val shows = client.load(Load("group", sports.ref))
        assertTrue(shows.size > 50)
        assertTrue(shows.all { it.action == "show" && it.ref.isNotEmpty() })
    }
}
