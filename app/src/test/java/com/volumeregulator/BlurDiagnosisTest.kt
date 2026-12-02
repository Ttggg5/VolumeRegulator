package com.volumeregulator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BlurDiagnosisTest {
    private fun diagnose(
        sdk: Int = 36, cross: Boolean = false, power: Boolean = false,
        blursOff: Boolean = false, reduce: Boolean = false, samsung: Boolean = false,
    ) = BlurStatus.diagnose(sdk, cross, power, blursOff, reduce, samsung)

    @Test
    fun crossWindowBlurWins() {
        val s = diagnose(cross = true, samsung = true)
        assertTrue(s.reasons.isEmpty())
        assertEquals(BlurMethod.SYSTEM, s.method(allowSamsung = true))
    }

    @Test
    fun oldAndroidHasNoBlur() {
        val s = diagnose(sdk = 30, samsung = true)
        assertEquals(listOf(BlurReason.API_TOO_OLD), s.reasons)
        assertEquals(BlurMethod.NONE, s.method(allowSamsung = true))
    }

    @Test
    fun listsEveryUserFixableReason() {
        val s = diagnose(power = true, blursOff = true, reduce = true)
        assertEquals(
            listOf(BlurReason.POWER_SAVE, BlurReason.WINDOW_BLURS_DISABLED, BlurReason.REDUCE_TRANSPARENCY),
            s.reasons,
        )
    }

    @Test
    fun unknownReasonIsSystemDisabled() {
        assertEquals(listOf(BlurReason.SYSTEM_DISABLED), diagnose().reasons)
    }

    @Test
    fun samsungFallbackWhenAllowed() {
        val s = diagnose(samsung = true)
        assertEquals(BlurMethod.SAMSUNG, s.method(allowSamsung = true))
        assertEquals(BlurMethod.NONE, s.method(allowSamsung = false))
    }
}
