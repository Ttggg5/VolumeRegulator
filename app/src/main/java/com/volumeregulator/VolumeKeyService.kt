package com.volumeregulator

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.res.Configuration
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

/**
 * Intercepts the remote's volume keys and turns them into fine volume steps.
 * Also keeps the app process (and thus the audio effect) alive in the background.
 */
class VolumeKeyService : AccessibilityService() {
    private lateinit var controller: VolumeController
    private var overlay: VolumeOverlay? = null
    private val audio by lazy { getSystemService(AudioManager::class.java) }

    override fun onServiceConnected() {
        controller = VolumeController.get(this)
        overlay = VolumeOverlay(this) { level ->
            // Dragging the bar.
            runCatching { controller.moveTo(level) }.onFailure { Diagnostics.record(this, "drag", it) }
            showOverlay()
        }
        Diagnostics.serviceState(this, true)
        Diagnostics.event(this, "mode ${controller.mode}, fixed ${controller.fixedAttenuationDb} dB")
    }

    // ---- Hold to repeat (accessibility only sees the first DOWN and the UP). ----
    private val handler = Handler(Looper.getMainLooper())
    private var repeatKey = 0
    private var repeatDirection = 0
    private var downAt = 0L
    private val repeatRunnable = object : Runnable {
        override fun run() {
            val held = SystemClock.uptimeMillis() - downAt
            if (repeatKey == 0 || KeyRepeat.shouldStop(held)) return stopRepeat()
            if (!adjust(repeatDirection * KeyRepeat.stepsAt(held))) return stopRepeat()
            handler.postDelayed(this, KeyRepeat.INTERVAL_MS)
        }
    }

    private fun stopRepeat() {
        handler.removeCallbacks(repeatRunnable)
        repeatKey = 0
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val direction = when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> 1
            KeyEvent.KEYCODE_VOLUME_DOWN -> -1
            else -> return false
        }
        if (!::controller.isInitialized) {
            if (event.action == KeyEvent.ACTION_DOWN) Diagnostics.event(this, "key to system: service not ready")
            return false
        }
        if (!controller.enabled) {
            if (event.action == KeyEvent.ACTION_DOWN) Diagnostics.event(this, "key to system: fine tuning is off")
            return false
        }
        if (!controller.deviceAllowed && repeatKey == 0) {
            if (event.action == KeyEvent.ACTION_DOWN) Diagnostics.event(this, "key to system: device not in list")
            return false
        }
        if (controller.mode == VolumeModes.Mode.FIXED && repeatKey == 0) {
            // Fallback mode: the system handles the keys; the whole output is just lowered.
            if (event.action == KeyEvent.ACTION_DOWN) Diagnostics.event(this, "key to system: fixed mode")
            return false
        }
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                // Our own repeat drives holding; ignore system repeats if a device sends them.
                if (event.repeatCount > 0 || repeatKey == event.keyCode) return true
                if (KeyPolicy.leaveToSystem(audio.mode, audio.isMusicActive)) {
                    Diagnostics.event(this, "key to system: call mode ${audio.mode}")
                    return false
                }
                stopRepeat()
                Diagnostics.event(this, if (direction > 0) "key: volume up" else "key: volume down")
                if (!adjust(direction)) return false
                repeatKey = event.keyCode
                repeatDirection = direction
                downAt = SystemClock.uptimeMillis()
                handler.postDelayed(repeatRunnable, KeyRepeat.INITIAL_DELAY_MS)
                return true
            }
            KeyEvent.ACTION_UP -> {
                // Consume exactly the UPs whose DOWN we consumed (the system must see
                // matching pairs, or it would think the key is stuck).
                val wasOurs = repeatKey == event.keyCode
                if (wasOurs) stopRepeat()
                return wasOurs
            }
        }
        return true
    }

    /** One adjustment and the bar update; false if it failed (the key then goes to the system). */
    private fun adjust(steps: Int): Boolean {
        try {
            controller.step(steps)
        } catch (e: Exception) {
            // Never let an exception crash the service: Android would switch it off.
            Diagnostics.record(this, "step", e)
            return false
        }
        showOverlay()
        return true
    }

    private fun showOverlay() {
        try {
            val shown = overlay?.show(controller.level, controller.engine.maxLevel, controller.currentOutput,
                controller.engine.maxIndex) ?: false
            if (!shown) {
                Diagnostics.event(this, "overlay failed, system UI")
                showSystemUi()
            }
        } catch (e: Exception) {
            Diagnostics.record(this, "overlay", e)
            overlay?.removeNow()
            showSystemUi()
        }
    }

    /** Fallback so the user still sees the volume when our bar cannot be shown. */
    private fun showSystemUi() {
        runCatching {
            audio.adjustStreamVolume(VolumeController.STREAM, AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Fold / unfold, rotation, theme: rebuild the bar window on the next key press.
        overlay?.removeNow()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = stopRepeat()

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        Diagnostics.serviceState(this, false)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        stopRepeat()
        if (::controller.isInitialized) controller.releaseVolumeGuard()
        overlay?.removeNow()
        overlay = null
        super.onDestroy()
    }

    companion object {
        fun isEnabled(context: Context): Boolean {
            val expected = ComponentName(context, VolumeKeyService::class.java)
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ) ?: return false
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == expected }
        }
    }
}
