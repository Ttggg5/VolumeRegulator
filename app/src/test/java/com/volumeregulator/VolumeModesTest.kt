package com.volumeregulator

import com.volumeregulator.VolumeModes.Mode
import com.volumeregulator.VolumeModes.Setting
import org.junit.Assert.assertEquals
import org.junit.Test

class VolumeModesTest {
    @Test fun autoUsesFixedOnTvAndFineOnPhones() {
        assertEquals(Mode.FIXED, VolumeModes.resolve(Setting.AUTO, isTv = true))
        assertEquals(Mode.FINE, VolumeModes.resolve(Setting.AUTO, isTv = false))
    }

    @Test fun explicitSettingWins() {
        assertEquals(Mode.FINE, VolumeModes.resolve(Setting.FINE, isTv = true))
        assertEquals(Mode.FIXED, VolumeModes.resolve(Setting.FIXED, isTv = false))
    }

    @Test fun attenuationIsWholeDbWithinRange() {
        assertEquals(-12f, VolumeModes.clampDb(-11.6f), 0f)
        assertEquals(-40f, VolumeModes.clampDb(-55f), 0f)
        assertEquals(0f, VolumeModes.clampDb(3f), 0f)
    }
}
