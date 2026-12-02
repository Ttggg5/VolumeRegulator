package com.volumeregulator

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.SystemClock

/**
 * Follows system music-volume changes (used on Google TV, where the system handles
 * the volume keys before accessibility services see them). Each change the user
 * makes is turned into one fine step by [VolumeController.followSystemChange].
 */
class VolumeFollower(
    private val context: Context,
    private val controller: VolumeController,
    private val onFollowed: () -> Unit,
) {
    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            if (intent.getIntExtra(EXTRA_STREAM_TYPE, -1) != VolumeController.STREAM) return
            if (controller.effectiveKeyMode != VolumeController.KeyMode.FOLLOW) return
            val newIndex = intent.getIntExtra(EXTRA_VALUE, -1)
            val prevIndex = intent.getIntExtra(EXTRA_PREV_VALUE, -1)
            if (newIndex < 0 || prevIndex < 0 || newIndex == prevIndex) return
            val sinceOwn = SystemClock.uptimeMillis() - controller.lastSetUptime
            if (FollowMath.isOwnChange(newIndex, controller.lastSetIndex, sinceOwn)) return
            try {
                if (controller.followSystemChange(prevIndex, newIndex)) {
                    Diagnostics.event(context, "follow: system $prevIndex→$newIndex, level ${controller.level}")
                    onFollowed()
                } else {
                    Diagnostics.event(context, "follow: ignored (fine tuning off)")
                }
            } catch (e: Exception) {
                Diagnostics.record(context, "follow", e)
            }
        }
    }

    // The volume broadcast is sent by the system to registered receivers only.
    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    fun start() {
        if (registered) return
        val filter = IntentFilter(ACTION_VOLUME_CHANGED)
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }
        registered = true
    }

    fun stop() {
        if (!registered) return
        runCatching { context.unregisterReceiver(receiver) }
        registered = false
    }

    companion object {
        // AudioManager's (hidden) volume-changed broadcast and extras.
        const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
        const val EXTRA_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"
        const val EXTRA_VALUE = "android.media.EXTRA_VOLUME_STREAM_VALUE"
        const val EXTRA_PREV_VALUE = "android.media.EXTRA_PREV_VOLUME_STREAM_VALUE"
    }
}
