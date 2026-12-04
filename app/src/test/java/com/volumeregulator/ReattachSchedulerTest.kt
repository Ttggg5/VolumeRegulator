package com.volumeregulator

import com.volumeregulator.ReattachScheduler.Event
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReattachSchedulerTest {
    @Test fun wakingUpRebuildsSeveralTimes() {
        assertEquals(listOf(0L, 1000L, 5000L), ReattachScheduler.delaysFor(Event.SCREEN_ON))
        assertEquals(listOf(500L), ReattachScheduler.delaysFor(Event.DEVICE_CHANGED))
    }

    @Test fun nearbyRebuildsAreMerged() {
        // A device change 500 ms after a pending rebuild at 1000 ms is merged; 5000 ms is new.
        val pending = listOf(1000L)
        assertEquals(listOf(5000L), ReattachScheduler.toSchedule(0, listOf(1100L, 5000L), pending))
        assertEquals(listOf(100L, 1000L), ReattachScheduler.toSchedule(0, listOf(100L, 200L, 1000L), emptyList()))
    }

    @Test fun lostRebuildsAreRateLimited() {
        assertTrue(ReattachScheduler.allowLost(10_000, 0))
        assertFalse(ReattachScheduler.allowLost(10_500, 10_000))
        assertTrue(ReattachScheduler.allowLost(12_000, 10_000))
    }
}
