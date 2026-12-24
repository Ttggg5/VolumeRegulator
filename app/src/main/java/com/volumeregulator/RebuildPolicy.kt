package com.volumeregulator

import com.volumeregulator.ReattachScheduler.Event

/** Whether an event may rebuild the audio effects right now (pure, unit tested). */
object RebuildPolicy {
    enum class Decision { NOW, DEFER, SKIP }

    /**
     * Rebuilding takes the effect on the output mix apart and moves the media volume for
     * a moment, so it must not happen while the phone rings, during a call, or while the
     * app is switched off / paused.
     */
    fun decide(event: Event, isTv: Boolean, active: Boolean, callOngoing: Boolean): Decision = when {
        !active -> Decision.SKIP
        event == Event.MANUAL -> Decision.NOW
        // Only TVs close the audio output in standby. On phones the screen also turns on
        // for every incoming call and notification.
        !isTv && (event == Event.SCREEN_ON || event == Event.DREAM_STOPPED) -> Decision.SKIP
        callOngoing -> Decision.DEFER
        else -> Decision.NOW
    }
}
