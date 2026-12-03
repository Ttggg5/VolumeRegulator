package com.volumeregulator

import kotlin.math.roundToInt

/** Volume modes (pure, unit tested). */
object VolumeModes {
    /**
     * FINE: volume keys are intercepted and split into fine steps (needs the keys).
     * FIXED: keys stay with the system; the whole output is lowered by a fixed amount.
     */
    enum class Mode { FINE, FIXED }

    enum class Setting { AUTO, FINE, FIXED }

    const val MIN_DB = -40f
    const val MAX_DB = 0f
    const val DEFAULT_DB = -10f

    /** AUTO: Google TV handles volume keys before accessibility services, so TVs use FIXED. */
    fun resolve(setting: Setting, isTv: Boolean): Mode = when (setting) {
        Setting.FINE -> Mode.FINE
        Setting.FIXED -> Mode.FIXED
        Setting.AUTO -> if (isTv) Mode.FIXED else Mode.FINE
    }

    /** Whole decibels between −40 and 0. */
    fun clampDb(db: Float): Float = db.roundToInt().toFloat().coerceIn(MIN_DB, MAX_DB)
}
