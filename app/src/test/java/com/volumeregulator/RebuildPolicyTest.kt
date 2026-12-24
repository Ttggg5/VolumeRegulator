package com.volumeregulator

import com.volumeregulator.RebuildPolicy.Decision
import com.volumeregulator.ReattachScheduler.Event
import org.junit.Assert.assertEquals
import org.junit.Test

class RebuildPolicyTest {
    private fun decide(event: Event, tv: Boolean = false, active: Boolean = true, call: Boolean = false) =
        RebuildPolicy.decide(event, tv, active, call)

    @Test fun phoneScreenOnNeverRebuilds() {
        assertEquals(Decision.SKIP, decide(Event.SCREEN_ON))
        assertEquals(Decision.SKIP, decide(Event.SCREEN_ON, call = true))
        assertEquals(Decision.SKIP, decide(Event.DREAM_STOPPED))
    }

    @Test fun tvStillRebuildsAfterStandby() {
        assertEquals(Decision.NOW, decide(Event.SCREEN_ON, tv = true))
        assertEquals(Decision.NOW, decide(Event.DREAM_STOPPED, tv = true))
    }

    @Test fun deviceChangesWaitForTheCallToEnd() {
        assertEquals(Decision.NOW, decide(Event.DEVICE_CHANGED))
        assertEquals(Decision.DEFER, decide(Event.DEVICE_CHANGED, call = true))
        assertEquals(Decision.DEFER, decide(Event.EFFECT_LOST, call = true))
    }

    @Test fun nothingHappensWhileInactive() {
        for (event in Event.entries) for (tv in listOf(true, false)) {
            assertEquals(Decision.SKIP, decide(event, tv = tv, active = false))
        }
    }

    @Test fun manualRebuildIsImmediate() = assertEquals(Decision.NOW, decide(Event.MANUAL, call = true))
}
