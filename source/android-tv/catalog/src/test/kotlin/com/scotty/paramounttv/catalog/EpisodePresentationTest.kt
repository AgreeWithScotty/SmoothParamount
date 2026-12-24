package com.scotty.paramounttv.catalog

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class EpisodePresentationTest {
    @Test fun numericAirDateUsesTheTvTimeZoneAndNeverDisplaysRawEpochDigits() {
        val previous = java.util.TimeZone.getDefault()
        try {
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("America/New_York"))
            val row = videoEntry(JSONObject("""{"contentId":"one","title":"First","airDate":1773619200000,"rating":"tv-14"}"""))!!
            assertEquals(listOf("Mar 15, 2026", "TV-14"), row.metadata)
            val bad = videoEntry(JSONObject("""{"contentId":"two","title":"Second","airDate":123}"""))!!
            assertEquals(emptyList<String>(), bad.metadata)
        } finally { java.util.TimeZone.setDefault(previous) }
    }

    @Test fun recommendationCarouselsKeepOnlyReturnedTypedShowIdsAndArtwork() {
        val page = JSONObject("""{"success":true,"result":{"data":[
          {"__typename":"ShowCarouselItem","id":"show-one","showTitle":"First series","poster":"https://images.invalid/one.jpg"},
          {"__typename":"MovieCarouselItem","id":"movie-one","title":"Movie"},
          {"__typename":"ShowCarouselItem","id":"unsafe/id","showTitle":"Invalid"},
          {"__typename":"ShowCarouselItem","id":"show-two","title":"Second series","thumb":"https://images.invalid/two.jpg"}
        ]}}""")
        val rows = recommendationShows(page)
        assertEquals(listOf("show-one", "show-two"), rows.map { it.ref })
        assertTrue(rows.all { it.action == "show" && it.image.startsWith("https://") })
    }
    @Test fun episodeStillIsKeptAlongsideSeriesHeroAndPoster() {
        val row = videoEntry(JSONObject("""{
          "contentId":"episode-one","title":"First episode","seasonNum":1,"episodeNum":1,
          "duration":2580,"shortDescription":"The team follows a lead.","airDate":"2026-03-15T00:00:00Z","rating":"TV-14","genre":"Drama",
          "thumbnailSet":[{"assetType":"Poster","url":"https://images.invalid/series-poster.jpg"},{"assetType":"Thumbnail","url":"https://images.invalid/episode-one.jpg"}],
          "showAssets":{"filepath_show_browse_poster":"files/poster.jpg","filepath_show_hero_landscape":"files/hero.jpg"}
        }"""))!!
        assertEquals("https://images.invalid/episode-one.jpg", row.episodeImage)
        assertTrue(row.image.endsWith("poster.jpg"))
        assertTrue(row.backdrop.endsWith("hero.jpg"))
        assertEquals("The team follows a lead.", row.synopsis)
        assertEquals(listOf("43m", "Mar 15, 2026", "TV-14", "Drama"), row.metadata)
    }

    @Test fun twoEpisodesDoNotLoseTheirDistinctThumbnailsToSharedShowAssets() {
        fun episode(id: String) = videoEntry(JSONObject("""{"contentId":"$id","title":"$id","seasonNum":1,"episodeNum":1,"thumbnail":"https://images.invalid/$id.jpg","showAssets":{"filepath_show_hero_landscape":"files/shared.jpg"}}"""))!!
        val one = episode("one"); val two = episode("two")
        assertEquals(one.backdrop, two.backdrop)
        assertNotEquals(one.episodeImage, two.episodeImage)
    }

    @Test fun posterOnlyResponseDoesNotClaimAnEpisodeStillOrMissingMetadata() {
        val row = videoEntry(JSONObject("""{"contentId":"one","title":"First","thumbnailSet":[{"assetType":"Poster","url":"https://images.invalid/poster.jpg"}],"showAssets":{"filepath_show_hero_landscape":"files/hero.jpg"}}"""))!!
        assertEquals("", row.episodeImage)
        assertEquals(emptyList<String>(), row.metadata)
        assertEquals("", row.synopsis)
    }
}
