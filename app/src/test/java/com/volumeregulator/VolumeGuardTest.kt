package com.volumeregulator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VolumeGuardTest {
    @Test fun dropsToTheLowestNonZeroStep() = assertEquals(1, VolumeGuard.guardIndex(12, 0, muted = false))
    @Test fun respectsAHigherStreamMinimum() = assertEquals(2, VolumeGuard.guardIndex(12, 2, muted = false))
    @Test fun neverZero() = assertEquals(1, VolumeGuard.lowestStep(0))
    @Test fun leavesAMutedStreamAlone() = assertNull(VolumeGuard.guardIndex(12, 0, muted = true))
    @Test fun nothingToDoAtTheLowestStep() {
        assertNull(VolumeGuard.guardIndex(1, 0, muted = false))
        assertNull(VolumeGuard.guardIndex(0, 0, muted = false))
    }
}
