package com.volumeregulator

import kotlin.math.max
import kotlin.math.min

/**
 * Maps a fine-grained volume level onto (system volume index, extra attenuation in dB).
 *
 * The system only offers [maxIndex] steps. Each system step is split into [subSteps]
 * fine steps: the system index is set to the step at or above the target, and the
 * remaining difference is removed with a negative software gain.
 *
 * Example with subSteps = 4: fine levels 5..8 all use system index 2; level 8 plays
 * at 0 dB, level 7 at -1/4 of the step size, level 6 at -2/4, level 5 at -3/4.
 */
class VolumeEngine(
    val maxIndex: Int,
    val subSteps: Int,
    /** Step size in dB used when the real size of a system step is unknown. */
    private val fallbackStepDb: Float,
    /**
     * Returns the output level of a system index in dB (e.g. from
     * AudioManager.getStreamVolumeDb), or null if unknown.
     */
    private val dbForIndex: (Int) -> Float? = { null },
) {
    data class Output(val systemIndex: Int, val gainDb: Float)

    init {
        require(maxIndex >= 1) { "maxIndex must be >= 1" }
        require(subSteps >= 1) { "subSteps must be >= 1" }
        require(fallbackStepDb > 0f) { "fallbackStepDb must be > 0" }
    }

    val maxLevel: Int get() = maxIndex * subSteps

    fun clamp(level: Int): Int = min(max(level, 0), maxLevel)

    /** The fine level that corresponds exactly to a system index (0 dB extra gain). */
    fun levelForIndex(index: Int): Int = min(max(index, 0), maxIndex) * subSteps

    fun outputFor(level: Int): Output {
        val l = clamp(level)
        if (l == 0) return Output(0, 0f)
        val index = (l + subSteps - 1) / subSteps // ceil(l / subSteps), in 1..maxIndex
        val remaining = index * subSteps - l       // fine steps below the system step, 0..subSteps-1
        if (remaining == 0) return Output(index, 0f)
        val gain = -stepSizeDb(index) * remaining / subSteps
        return Output(index, gain)
    }

    /** Size in dB of the step from index-1 to index. */
    fun stepSizeDb(index: Int): Float = measuredStepSizeDb(index) ?: fallbackStepDb

    /**
     * Step size reported by the system volume curve, or null when the system cannot
     * tell (e.g. Bluetooth absolute volume reports a flat 0 dB curve).
     */
    fun measuredStepSizeDb(index: Int): Float? {
        val upper = dbForIndex(index)
        val lower = if (index > 1) dbForIndex(index - 1) else null
        if (upper != null && lower != null) {
            val delta = upper - lower
            if (delta.isFinite() && delta in 0.1f..30f) return delta
        }
        return null
    }
}
