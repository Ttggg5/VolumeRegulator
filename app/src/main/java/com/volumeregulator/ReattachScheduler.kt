package com.volumeregulator

/** When to rebuild the audio effects after system events (pure, unit tested). */
object ReattachScheduler {
    enum class Event { SCREEN_ON, DREAM_STOPPED, DEVICE_CHANGED, EFFECT_LOST, MANUAL }

    /** Pending rebuilds closer than this are merged into one. */
    const val MERGE_WINDOW_MS = 300L

    /** Effect-lost callbacks are rate limited to avoid a rebuild loop. */
    const val LOST_MIN_INTERVAL_MS = 2000L

    /**
     * Delays after the event. After waking up, Bluetooth headphones often reconnect
     * a few seconds later, so the effects are rebuilt more than once.
     */
    fun delaysFor(event: Event): List<Long> = when (event) {
        Event.SCREEN_ON, Event.DREAM_STOPPED -> listOf(0L, 1000L, 5000L)
        Event.DEVICE_CHANGED -> listOf(500L)
        Event.EFFECT_LOST -> listOf(300L)
        Event.MANUAL -> listOf(0L)
    }

    /** Times (uptime ms) to schedule, skipping those within the merge window of pending ones. */
    fun toSchedule(now: Long, delays: List<Long>, pending: Collection<Long>): List<Long> {
        val result = mutableListOf<Long>()
        for (d in delays) {
            val at = now + d
            val taken = (pending + result).any { kotlin.math.abs(it - at) < MERGE_WINDOW_MS }
            if (!taken) result += at
        }
        return result
    }

    fun allowLost(now: Long, lastLostRebuild: Long): Boolean =
        lastLostRebuild <= 0 || now - lastLostRebuild >= LOST_MIN_INTERVAL_MS
}
