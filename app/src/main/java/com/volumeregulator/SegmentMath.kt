package com.volumeregulator

import kotlin.math.ceil

/** Segmented-style maths (unit tested). */
object SegmentMath {
    const val MAX_SEGMENTS = 25

    /** Segments to draw: one per system step, merged when there are too many. */
    fun count(systemSteps: Int): Int {
        val n = systemSteps.coerceAtLeast(1)
        if (n <= MAX_SEGMENTS) return n
        val group = ceil(n / MAX_SEGMENTS.toDouble()).toInt()
        return ceil(n / group.toDouble()).toInt()
    }

    /** Fill of each segment (0..1) for an overall fraction. */
    fun fills(fraction: Float, count: Int): FloatArray {
        val total = fraction.coerceIn(0f, 1f) * count
        return FloatArray(count) { i -> (total - i).coerceIn(0f, 1f) }
    }
}
