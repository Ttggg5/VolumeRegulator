package com.volumeregulator

/**
 * Timing of the hold-to-repeat volume keys (pure, unit tested). Accessibility key
 * filtering only sees the first DOWN and the UP, so the app repeats on its own.
 */
object KeyRepeat {
    const val INITIAL_DELAY_MS = 400L
    const val INTERVAL_MS = 80L
    const val ACCELERATE_AFTER_MS = 1500L
    /** Stop repeating if no UP arrives (safety). */
    const val MAX_HOLD_MS = 10_000L

    /** Fine steps per repeat after holding for [heldMs]. */
    fun stepsAt(heldMs: Long): Int = if (heldMs >= ACCELERATE_AFTER_MS) 2 else 1

    fun shouldStop(heldMs: Long): Boolean = heldMs >= MAX_HOLD_MS
}
