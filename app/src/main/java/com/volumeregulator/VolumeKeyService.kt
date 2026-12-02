package com.volumeregulator

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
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
        // Phones: leave calls, VoIP and ringing to the system (those use other streams).
        if (audio.mode != AudioManager.MODE_NORMAL) return false
        val direction = when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> 1
            KeyEvent.KEYCODE_VOLUME_DOWN -> -1
            else -> return false
        }
        if (event.action == KeyEvent.ACTION_DOWN) {
            // Holding the key speeds up after a short while.
            val steps = if (event.repeatCount > 10) 2 else 1
            controller.step(direction * steps)
            val e = controller.engine
            overlay?.show(controller.level, e.maxLevel, controller.currentOutput)
        }
        // Consume both DOWN and UP so the system does not change the volume itself.
        return true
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
