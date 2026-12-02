package com.volumeregulator

import android.media.AudioManager

/** Decides when the volume keys are left to the system (pure, unit tested). */
object KeyPolicy {
    /**
     * Calls and ringing always go to the system (they use other streams). Many apps
     * leave the audio mode stuck in IN_COMMUNICATION after a voice chat, so that mode
     * only counts as a call while no media is playing.
     */
    fun leaveToSystem(mode: Int, musicActive: Boolean): Boolean = when (mode) {
        AudioManager.MODE_NORMAL -> false
        AudioManager.MODE_IN_COMMUNICATION -> !musicActive
        else -> true // ringtone, in call, call screening / redirect
    }
}
