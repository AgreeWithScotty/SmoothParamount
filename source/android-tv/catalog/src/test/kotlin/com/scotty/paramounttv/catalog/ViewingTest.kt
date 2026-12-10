package com.scotty.paramounttv.catalog

import org.junit.Assert.*
import org.junit.Test

class ViewingTest {
    @Test fun unknownViewingStatusIsBlank() { assertEquals("", Viewing(durationMs = 600000).label) }
    @Test fun knownStatusShowsPlayedAndTimeLeft() {
        val mark = Viewing(120000, 600000, known = true)
        assertEquals("2 min played · 8 min left", mark.label)
        assertEquals(0.2f, mark.fraction, 0.001f)
    }
    @Test fun watchedAndUnwatchedAreExplicit() {
        assertEquals("Watched", Viewing(completed = true, known = true).label)
        assertEquals("Unwatched", Viewing(known = true).label)
        assertEquals(1f, Viewing(700000, 600000).fraction, 0.001f)
    }
}
