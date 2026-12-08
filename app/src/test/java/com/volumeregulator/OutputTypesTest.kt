package com.volumeregulator

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OutputTypesTest {
    @Test fun realOutputsCount() {
        assertTrue(OutputTypes.isAudioOutput(8))  // Bluetooth A2DP
        assertTrue(OutputTypes.isAudioOutput(9))  // HDMI
        assertTrue(OutputTypes.isAudioOutput(2))  // speaker
    }

    @Test fun virtualDevicesAreIgnored() {
        assertFalse(OutputTypes.isAudioOutput(25)) // remote submix (casting / recording)
        assertFalse(OutputTypes.isAudioOutput(18)) // telephony
        assertFalse(OutputTypes.isAudioOutput(21)) // bus
    }
}
