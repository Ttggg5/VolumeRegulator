package com.volumeregulator

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MuteGuardTest {
    @Test fun mutesAroundTheRebuild() = assertTrue(MuteGuard.shouldMute(alreadyMuted = false))
    @Test fun leavesAUserMuteAlone() = assertFalse(MuteGuard.shouldMute(alreadyMuted = true))
}
