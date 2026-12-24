package com.volumeregulator

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.volumeregulator.ReattachScheduler.Event

/**
 * Rebuilds the audio effects when the output they were attached to may be gone:
 * after standby / screen saver, when output devices change (Bluetooth reconnect,
 * HDMI) and when the system takes an effect away. [rebuild] runs on the main thread.
 */
class EffectWatchdog(
    private val context: Context,
    /** Called right away when an output device is added or removed. */
    private val onOutputsChanged: (String) -> Unit = {},
    private val rebuild: (Event, String) -> Unit,
) {
    private val handler = Handler(Looper.getMainLooper())
    private val audio = context.getSystemService(AudioManager::class.java)
    private val pending = mutableListOf<Long>()
    private var lastLostRebuild = 0L
    private var initialDevicesSeen = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_ON -> schedule(Event.SCREEN_ON, "screen on")
                Intent.ACTION_DREAMING_STOPPED -> schedule(Event.DREAM_STOPPED, "screen saver ended")
                Intent.ACTION_SCREEN_OFF -> Diagnostics.event(context, "screen off")
            }
        }
    }

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) {
            // The callback reports all current devices once right after registering.
            if (!initialDevicesSeen) {
                initialDevicesSeen = true
                return
            }
            if (added.any { it.isSink && OutputTypes.isAudioOutput(it.type) }) {
                onOutputsChanged("output added")
                schedule(Event.DEVICE_CHANGED, "output added")
            }
        }

        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) {
            if (removed.any { it.isSink && OutputTypes.isAudioOutput(it.type) }) {
                onOutputsChanged("output removed")
                schedule(Event.DEVICE_CHANGED, "output removed")
            }
        }
    }

    // System broadcasts only; nothing else may send them.
    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    fun start() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_DREAMING_STOPPED)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }
        audio.registerAudioDeviceCallback(deviceCallback, handler)
    }

    /** An effect lost control or was disabled (any thread). */
    fun onEffectLost(reason: String) {
        handler.post {
            val now = SystemClock.uptimeMillis()
            if (!ReattachScheduler.allowLost(now, lastLostRebuild)) return@post
            lastLostRebuild = now
            schedule(Event.EFFECT_LOST, reason)
        }
    }

    private fun schedule(event: Event, reason: String) {
        val now = SystemClock.uptimeMillis()
        pending.removeAll { it < now }
        for (at in ReattachScheduler.toSchedule(now, ReattachScheduler.delaysFor(event), pending)) {
            pending += at
            handler.postAtTime({
                pending.remove(at)
                rebuild(event, reason)
            }, at)
        }
    }
}
