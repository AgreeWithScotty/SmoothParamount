package com.scotty.paramounttv.catalog

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class ProgressDispatchTest {
    @Test fun progressQueuesNetworkWorkInsteadOfCallingItOnThePlayerThread() {
        val pending = ArrayList<() -> Unit>()
        val client = ParamountClient("test", enqueueProgress = { pending.add(it) })
        client.account = JSONObject().put("activeProfile", JSONObject().put("userId", "test").put("referenceProfileId", "test"))
        client.beacon("test-content", 15_000)
        assertEquals(1, pending.size)
        assertEquals("", client.diagnostics())
    }
}
