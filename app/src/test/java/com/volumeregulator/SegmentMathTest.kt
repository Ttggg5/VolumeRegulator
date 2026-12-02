package com.volumeregulator

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class SegmentMathTest {
    @Test fun oneSegmentPerStep() = assertEquals(15, SegmentMath.count(15))
    @Test fun manyStepsAreMerged() {
        assertEquals(25, SegmentMath.count(25))
        assertEquals(20, SegmentMath.count(40))  // pairs of steps
        assertEquals(25, SegmentMath.count(100)) // groups of four
    }
    @Test fun fillsFullThenPartial() {
        assertArrayEquals(floatArrayOf(1f, 1f, 0.5f, 0f), SegmentMath.fills(0.625f, 4), 1e-4f)
        assertArrayEquals(floatArrayOf(0f, 0f), SegmentMath.fills(0f, 2), 1e-4f)
        assertArrayEquals(floatArrayOf(1f, 1f), SegmentMath.fills(1f, 2), 1e-4f)
    }
}
