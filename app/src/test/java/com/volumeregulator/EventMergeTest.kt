package com.volumeregulator

import org.junit.Assert.assertEquals
import org.junit.Test

class EventMergeTest {
    @Test fun differentEventsAreKept() {
        val l = mutableListOf<String>()
        EventMerge.append(l, "t1", "service connected")
        EventMerge.append(l, "t2", "show CARD")
        assertEquals(listOf("t1 service connected", "t2 show CARD"), l)
    }

    @Test fun repeatsAreCounted() {
        val l = mutableListOf<String>()
        EventMerge.append(l, "t1", "key to system: disabled")
        EventMerge.append(l, "t2", "key to system: disabled")
        EventMerge.append(l, "t3", "key to system: disabled")
        assertEquals(listOf("t3 key to system: disabled ×3"), l)
        EventMerge.append(l, "t4", "show CARD")
        assertEquals("t4 show CARD", l.last())
    }
}
