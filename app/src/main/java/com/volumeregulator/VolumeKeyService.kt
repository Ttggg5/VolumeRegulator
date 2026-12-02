package com.volumeregulator

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.res.Configuration
import android.media.AudioManager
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
        overlay = VolumeOverlay(this)
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (!::controller.isInitialized || !controller.enabled) return false
        val direction = when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> 1
            KeyEvent.KEYCODE_VOLUME_DOWN -> -1
            else -> return false
        }
        if (KeyPolicy.leaveToSystem(audio.mode, audio.isMusicActive)) return false
        if (event.action == KeyEvent.ACTION_DOWN) {
            try {
                // Holding the key speeds up after a short while.
                val steps = if (event.repeatCount > 10) 2 else 1
                controller.step(direction * steps)
            } catch (e: Exception) {
                // Never let an exception crash the service: Android would switch it off.
                Diagnostics.record(this, "step", e)
                return false
            }
            showOverlay()
        }
        // Consume both DOWN and UP so the system does not change the volume itself.
        return true
    }

    private fun showOverlay() {
        try {
            val shown = overlay?.show(controller.level, controller.engine.maxLevel, controller.currentOutput,
                controller.engine.maxIndex) ?: false
            if (!shown) showSystemUi()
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

    override fun onInterrupt() = Unit

    override fun onDestroy() {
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
