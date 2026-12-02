package com.volumeregulator

/**
 * "Follow the system volume" maths (pure, unit tested). Used where the system
 * handles the volume keys itself (Google TV): every system step the user makes
 * becomes one fine step of ours.
 */
object FollowMath {
    /** A change matching the index we set ourselves within this window is ours. */
    const val OWN_CHANGE_WINDOW_MS = 600L

    fun isOwnChange(newIndex: Int, lastSetIndex: Int, msSinceLastSet: Long): Boolean =
        newIndex == lastSetIndex && msSinceLastSet in 0..OWN_CHANGE_WINDOW_MS

    /**
     * New fine level after the system moved from [prevIndex] to [newIndex].
     * If the previous index is not the one our [level] implies (someone else changed
     * the volume earlier), start from that index instead.
     */
    fun targetLevel(level: Int, expectedIndex: Int, prevIndex: Int, newIndex: Int, subSteps: Int, maxLevel: Int): Int {
        val base = if (prevIndex == expectedIndex && level >= 0) level else prevIndex * subSteps
        return (base + (newIndex - prevIndex)).coerceIn(0, maxLevel)
    }
}
