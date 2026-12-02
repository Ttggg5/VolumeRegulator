package com.volumeregulator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FollowMathTest {
    @Test fun oneSystemStepIsOneFineStep() {
        // level 40 = index 8 (5 sub-steps); the system went 8 -> 9: we go to 41.
        assertEquals(41, FollowMath.targetLevel(40, 8, 8, 9, 5, 75))
        assertEquals(39, FollowMath.targetLevel(40, 8, 8, 7, 5, 75))
    }

    @Test fun startsFromTheSystemIfItChangedBehindOurBack() {
        // We thought index 8, but the previous index was 3 (another app): start at 15.
        assertEquals(16, FollowMath.targetLevel(40, 8, 3, 4, 5, 75))
    }

    @Test fun isClamped() {
        assertEquals(75, FollowMath.targetLevel(75, 15, 15, 15, 5, 75))
        assertEquals(0, FollowMath.targetLevel(1, 1, 1, 0, 5, 75))
    }

    @Test fun recognisesOwnChanges() {
        assertTrue(FollowMath.isOwnChange(9, 9, 100))
        assertFalse(FollowMath.isOwnChange(9, 9, 2000))
        assertFalse(FollowMath.isOwnChange(10, 9, 100))
    }
}
