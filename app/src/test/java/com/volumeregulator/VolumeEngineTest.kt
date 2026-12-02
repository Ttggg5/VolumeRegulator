package com.volumeregulator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeEngineTest {
    private val engine = VolumeEngine(maxIndex = 15, subSteps = 4, fallbackStepDb = 4f)

    @Test
    fun zeroIsSilentWithoutExtraGain() {
        assertEquals(VolumeEngine.Output(0, 0f), engine.outputFor(0))
    }

    @Test
    fun exactSystemStepsHaveNoExtraGain() {
        for (index in 1..15) {
            assertEquals(VolumeEngine.Output(index, 0f), engine.outputFor(index * 4))
        }
    }

    @Test
    fun subStepsAttenuateTowardsPreviousStep() {
        assertEquals(VolumeEngine.Output(2, -1f), engine.outputFor(7))
        assertEquals(VolumeEngine.Output(2, -2f), engine.outputFor(6))
        assertEquals(VolumeEngine.Output(2, -3f), engine.outputFor(5))
        assertEquals(VolumeEngine.Output(1, 0f), engine.outputFor(4))
    }

    @Test
    fun levelsAreClamped() {
        assertEquals(60, engine.maxLevel)
        assertEquals(VolumeEngine.Output(15, 0f), engine.outputFor(999))
        assertEquals(VolumeEngine.Output(0, 0f), engine.outputFor(-5))
    }

    @Test
    fun loudnessIsMonotonic() {
        // Approximate loudness = system level dB + extra gain; must never decrease.
        val curve = { i: Int -> -60f + i * 4f }
        val e = VolumeEngine(15, 5, 4f) { curve(it) }
        var previous = Float.NEGATIVE_INFINITY
        for (level in 1..e.maxLevel) {
            val out = e.outputFor(level)
            val loudness = curve(out.systemIndex) + out.gainDb
            assertTrue("level $level: $loudness < $previous", loudness > previous)
            previous = loudness
        }
    }

    @Test
    fun usesMeasuredStepSizeWhenAvailable() {
        val e = VolumeEngine(15, 2, 4f) { index -> -45f + index * 3f }
        assertEquals(3f, e.stepSizeDb(5), 1e-4f)
        assertEquals(VolumeEngine.Output(5, -1.5f), e.outputFor(9))
    }

    @Test
    fun fallsBackWhenCurveIsFlat() {
        // Bluetooth absolute volume often reports 0 dB for every index.
        val e = VolumeEngine(15, 2, 2.5f) { 0f }
        assertEquals(2.5f, e.stepSizeDb(5), 1e-4f)
        assertEquals(null, e.measuredStepSizeDb(5))
    }
}
