package com.volumeregulator

/**
 * Rebuilding the effects leaves a few milliseconds without attenuation. Instead of
 * muting (some headphones beep at volume 0), the music volume is lowered to the
 * lowest non-zero step for that moment and then restored. Pure, unit tested.
 */
object VolumeGuard {
    const val RESTORE_DELAY_MS = 80L

    /** The lowest step that is not silence. */
    fun lowestStep(streamMinIndex: Int): Int = maxOf(1, streamMinIndex)

    /**
     * Step to drop to during the rebuild, or null to leave the volume alone (muted, or
     * already at / below the lowest step, where an unattenuated moment is quiet anyway).
     */
    fun guardIndex(current: Int, streamMinIndex: Int, muted: Boolean): Int? {
        val lowest = lowestStep(streamMinIndex)
        return if (muted || current <= lowest) null else lowest
    }
}
