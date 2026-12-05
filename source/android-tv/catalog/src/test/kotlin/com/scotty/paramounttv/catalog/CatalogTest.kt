package com.scotty.paramounttv.catalog

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MagazineTest {
    @Test fun rightOfTheFeatureIsTheTopRightTile() {
        val slots = spreadSlots(6)
        assertEquals(1, neighbor(slots, 0, Direction.Right))
        assertEquals(0, neighbor(slots, 1, Direction.Left))
    }

    @Test fun downFromTheFeatureIsTheTileUnderIt() {
        val slots = spreadSlots(8)
        assertEquals(3, neighbor(slots, 0, Direction.Down))
        assertEquals(0, neighbor(slots, 3, Direction.Up))
    }

    @Test fun downFromTheTopRightTileIsTheOneBeneath() {
        val slots = spreadSlots(6)
        assertEquals(2, neighbor(slots, 1, Direction.Down))
    }

    @Test fun focusDoesNotWrapOffTheLeftEdge() {
        assertEquals(null, neighbor(spreadSlots(4), 0, Direction.Left))
    }

    @Test fun sliceStopsAtTheReportedTotal() {
        assertEquals(40, sliceNext(0, 40, 49, 40))
        assertEquals(null, sliceNext(40, 9, 49, 40))
        assertEquals(null, sliceNext(0, 12, 12, 12))
        assertEquals(null, sliceNext(0, 0, 10, 40))
    }

    @Test fun aRepeatedHeroUsesTheNextTitlesArt() {
        val first = artCandidates(listOf(
            Entry("A", image = "thumb-a", action = "play", backdrop = "lightning"),
            Entry("B", image = "thumb-b", action = "play", backdrop = "ring"),
        ))
        val second = artCandidates(listOf(
            Entry("C", image = "thumb-c", action = "play", backdrop = "lightning"),
            Entry("D", image = "thumb-d", action = "play", backdrop = "dock"),
        ))
        assertEquals(listOf("lightning", "ring", "thumb-a", "thumb-b"), first)
        assertEquals(listOf("lightning", "dock"), assignArt(listOf(first, second)))
        assertEquals(listOf("lightning", "lightning"), assignArt(listOf(listOf("lightning"), listOf("lightning"))))
    }
}

class PageWalkerTest {
    @Test fun walksEveryPageUntilTotal() {
        val calls = ArrayList<Int>()
        val items = PageWalker.collect(40) { start ->
            calls.add(start)
            val count = if (start < 80) 40 else 15
            Page((start until start + count).map { "title-$it" }, 95, count)
        }
        assertEquals(listOf(0, 40, 80), calls)
        assertEquals(95, items.size)
        assertEquals("title-0", items.first())
        assertEquals("title-94", items.last())
    }

    @Test fun shortPageWithoutTotalEndsTheList() {
        val items = PageWalker.collect(40) { start ->
            if (start == 0) Page(listOf("a", "b"), null, 2) else error("should stop")
        }
        assertEquals(listOf("a", "b"), items)
    }

    @Test fun emptyPageBeforeTotalFails() {
        val error = runCatching {
            PageWalker.collect(40) { Page(emptyList<String>(), 10, 0) }
        }.exceptionOrNull()
        assertTrue(error is ApiException)
        assertEquals("PAGINATION_SHORT", (error as ApiException).code)
    }

    @Test fun continuesWhenAPageIsShorterThanAskedButTotalRemains() {
        val items = PageWalker.collect(40) { start ->
            when (start) {
                0 -> Page(List(38) { "a$it" }, 42, 38)
                38 -> Page(List(4) { "b$it" }, 42, 4)
                else -> error("unexpected $start")
            }
        }
        assertEquals(42, items.size)
    }

    @Test fun capStopsATotalThatNeverArrives() {
        val error = runCatching {
            PageWalker.collect(10, capPages = 3) { start -> Page(List(10) { "$start-$it" }, 10_000, 10) }
        }.exceptionOrNull()
        assertEquals("PAGINATION_CAP", (error as ApiException).code)
    }
}

class ParseTest {
    @Test fun moviePageReadsTotalAndSkipsRowsWithoutVideo() {
        val json = JSONObject(
            """
            {"numFound":95,"movies":[
              {"movieContent":{"contentId":"abc_1","label":"One","genre":"Horror","duration":5400,"shortDescription":"A film"}},
              {"title":"not playable"}
            ]}
            """.trimIndent(),
        )
        val page = moviePage(json)
        assertEquals(95, page.total)
        assertEquals(2, page.step)
        assertEquals(1, page.items.size)
        assertEquals("One", page.items[0].title)
        assertEquals("abc_1", page.items[0].ref)
        assertEquals("play", page.items[0].action)
        assertTrue(page.items[0].detail.contains("Horror"))
    }

    @Test fun genreListIncludesEverySlugAndTheFullCatalogRow() {
        val json = JSONObject("""{"genres":[{"slug":"horror","title":"Horror"},{"slug":"popular","title":"Popular"}]}""")
        val rows = genres(json)
        assertEquals("A–Z", rows[0].title)
        assertEquals("", rows[0].ref)
        assertEquals("horror", rows[1].ref)
        assertEquals("popular", rows[2].ref)
    }

    @Test fun seasonsSkipEmptyAndSortAscending() {
        val json = JSONObject(
            """
            {"video_available_season":{"itemList":[
              {"seasonNum":"4","totalCount":3},
              {"seasonNum":"1","totalCount":10},
              {"seasonNum":"2","totalCount":0},
              {"seasonNum":"3","totalCount":"9"}
            ]}}
            """.trimIndent(),
        )
        val rows = seasons(json)
        assertEquals(listOf("1", "3", "4"), rows.map { it.number })
        assertEquals(listOf(10, 9, 3), rows.map { it.count })
    }

    @Test fun episodesReadStringNumbersAndTotal() {
        val json = JSONObject(
            """
            {"sectionItems":{"itemCount":10,"resultSize":1,"itemList":[
              {"contentId":"ep1","label":"It Girl","title":"Show - It Girl","seasonNum":"3","episodeNum":"1","duration":3539,"shortDescription":"Opens"}
            ]}}
            """.trimIndent(),
        )
        val page = episodePage(json)
        assertEquals(10, page.total)
        assertEquals(1, page.step)
        assertEquals("It Girl", page.items[0].title)
        assertTrue(page.items[0].detail.startsWith("S3 E1"))
        assertEquals("ep1", page.items[0].ref)
    }

    @Test fun episodePagesWalkToItemCount() {
        val all = (1..10).map { n ->
            """{"contentId":"ep$n","label":"Episode $n","seasonNum":"1","episodeNum":"$n","duration":1200}"""
        }
        val items = PageWalker.collect(4) { begin ->
            val slice = all.drop(begin).take(4)
            val body = JSONObject("""{"sectionItems":{"itemCount":10,"itemList":[${slice.joinToString(",")}]}}""")
            episodePage(body)
        }
        assertEquals(10, items.size)
        assertEquals("Episode 1", items.first().title)
        assertEquals("Episode 10", items.last().title)
        assertTrue(items.all { it.detail.startsWith("S1 E") })
    }

    @Test fun sportsMatchIsAWordNotASubstring() {
        assertTrue(looksLikeSports("CBS Sports HQ"))
        assertTrue(looksLikeSports("NFL on CBS"))
        assertTrue(looksLikeSports("Zuffa Boxing"))
        assertFalse(looksLikeSports("Transport"))
        assertFalse(looksLikeSports("The Chi"))
    }

    @Test fun homeRowKeepsTheReturnedPath() {
        val json = JSONObject(
            """
            {"total":42,"config":[{"title":"Explore Brands","model":"promotion","apiBaseUrl":"/home/configurator/brands.json","apiParams":{"name":"Brands"}}]}
            """.trimIndent(),
        )
        val page = homeRows(json)
        assertEquals(42, page.total)
        assertEquals("home", page.items[0].action)
        assertEquals("/home/configurator/brands.json", page.items[0].ref)
        assertTrue(page.items[0].extra.contains("Brands"))
    }
}
