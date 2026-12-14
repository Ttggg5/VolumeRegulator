package com.volumeregulator

/**
 * Rebuilding the effects leaves a few milliseconds without attenuation. The music
 * stream is muted around it (silence instead of a loud burst), unless the user had
 * already muted it, in which case the mute state is left alone. Pure, unit tested.
 */
object MuteGuard {
    const val UNMUTE_DELAY_MS = 60L

    fun shouldMute(alreadyMuted: Boolean): Boolean = !alreadyMuted
}
