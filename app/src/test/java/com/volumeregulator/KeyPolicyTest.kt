package com.volumeregulator

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Audio modes by value (AudioManager.MODE_*), since the test classpath stubs AudioManager. */
class KeyPolicyTest {
    private val normal = 0
    private val ringtone = 1
    private val inCall = 2
    private val inCommunication = 3

    @Test fun normalModeIsHandled() = assertFalse(KeyPolicy.leaveToSystem(normal, false))
    @Test fun callsGoToSystem() = assertTrue(KeyPolicy.leaveToSystem(inCall, true))
    @Test fun ringingGoesToSystem() = assertTrue(KeyPolicy.leaveToSystem(ringtone, false))
    @Test fun voipCallGoesToSystem() = assertTrue(KeyPolicy.leaveToSystem(inCommunication, false))
    @Test fun stuckCommunicationModeWithMediaIsHandled() = assertFalse(KeyPolicy.leaveToSystem(inCommunication, true))
}
