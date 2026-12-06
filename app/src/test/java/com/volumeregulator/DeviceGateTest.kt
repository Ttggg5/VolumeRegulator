package com.volumeregulator

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceGateTest {
    @Test fun ruleOffIsAlwaysActive() = assertTrue(DeviceGate.isActive(false, emptySet(), emptyList()))

    @Test fun activeOnlyWithAListedDevice() {
        val allowed = setOf("WH-1000XM5")
        assertTrue(DeviceGate.isActive(true, allowed, listOf("WH-1000XM5")))
        assertTrue(DeviceGate.isActive(true, allowed, listOf("Car", " WH-1000XM5 ")))
        assertFalse(DeviceGate.isActive(true, allowed, listOf("JBL Flip")))
        assertFalse(DeviceGate.isActive(true, allowed, emptyList()))
    }

    @Test fun emptyListWithRuleOnIsInactive() = assertFalse(DeviceGate.isActive(true, emptySet(), listOf("JBL Flip")))
}
