package com.scotty.paramounttv.catalog

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class ActivationTimingTest {
    @Test fun providerMillisecondsAreNotMultipliedByAThousand() {
        val response = JSONObject().put("activationCode", "TESTCODE").put("deviceToken", "TESTTOKEN")
            .put("retryInterval", 5000).put("retryDuration", 180000)
        val started = activationStart(response)
        assertEquals(5000L, started.intervalMs)
        assertEquals(180000L, started.ttlMs)
    }
    @Test fun missingTimingUsesMillisecondDefaults() {
        val started = activationStart(JSONObject().put("activationCode", "TESTCODE").put("deviceToken", "TESTTOKEN"))
        assertEquals(5000L, started.intervalMs)
        assertEquals(600000L, started.ttlMs)
    }
}
