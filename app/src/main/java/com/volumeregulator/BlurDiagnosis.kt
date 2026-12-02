package com.volumeregulator

/** Why real (cross-window) blur is unavailable. Pure logic, unit tested. */
enum class BlurReason { API_TOO_OLD, POWER_SAVE, WINDOW_BLURS_DISABLED, REDUCE_TRANSPARENCY, SYSTEM_DISABLED }

enum class BlurMethod { SYSTEM, SAMSUNG, NONE }

data class BlurStatus(
    /** Android's own cross-window blur is usable now. */
    val crossWindow: Boolean,
    /** Reasons cross-window blur is off (empty when [crossWindow]). */
    val reasons: List<BlurReason>,
    /** Samsung's own blur API exists on this device. */
    val samsungSupported: Boolean,
) {
    /** The blur the overlay will use, given whether the user allows the Samsung fallback. */
    fun method(allowSamsung: Boolean): BlurMethod = when {
        crossWindow -> BlurMethod.SYSTEM
        allowSamsung && samsungSupported && BlurReason.API_TOO_OLD !in reasons -> BlurMethod.SAMSUNG
        else -> BlurMethod.NONE
    }

    companion object {
        fun diagnose(
            sdk: Int,
            crossWindowEnabled: Boolean,
            powerSave: Boolean,
            windowBlursDisabled: Boolean,
            reduceTransparency: Boolean,
            samsungSupported: Boolean,
        ): BlurStatus {
            if (sdk < 31) return BlurStatus(false, listOf(BlurReason.API_TOO_OLD), samsungSupported)
            if (crossWindowEnabled) return BlurStatus(true, emptyList(), samsungSupported)
            val reasons = buildList {
                if (powerSave) add(BlurReason.POWER_SAVE)
                if (windowBlursDisabled) add(BlurReason.WINDOW_BLURS_DISABLED)
                if (reduceTransparency) add(BlurReason.REDUCE_TRANSPARENCY)
                if (isEmpty()) add(BlurReason.SYSTEM_DISABLED)
            }
            return BlurStatus(false, reasons, samsungSupported)
        }
    }
}
