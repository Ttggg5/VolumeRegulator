package com.volumeregulator

import com.volumeregulator.OverlaySettings.Style
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GestureMathTest {
    @Test fun repeatsOneStepThenAccelerates() {
        assertEquals(1, KeyRepeat.stepsAt(500))
        assertEquals(2, KeyRepeat.stepsAt(1500))
        assertTrue(KeyRepeat.shouldStop(10_000))
        assertFalse(KeyRepeat.shouldStop(9_999))
    }

    @Test fun fullLengthDragSpansFullRange() {
        assertEquals(75, DragMath.levelFor(0, 300f, 300f, 75))
        assertEquals(0, DragMath.levelFor(75, -300f, 300f, 75))
        assertEquals(50, DragMath.levelFor(40, 40f, 300f, 75))
    }

    @Test fun dragIsClamped() {
        assertEquals(75, DragMath.levelFor(70, 900f, 300f, 75))
        assertEquals(0, DragMath.levelFor(5, -900f, 300f, 75))
        assertEquals(10, DragMath.levelFor(10, 50f, 0f, 75))
    }

    @Test fun axisFollowsTheStyle() {
        assertEquals(30f, DragMath.axisDelta(Style.CARD, 30f, -80f), 0f)
        assertEquals(80f, DragMath.axisDelta(Style.VERTICAL, 30f, -80f), 0f) // up is louder
        assertEquals(80f, DragMath.axisDelta(Style.RING, 30f, -80f), 0f)
        assertEquals(30f, DragMath.axisDelta(Style.RING, 30f, -10f), 0f)
    }
}
