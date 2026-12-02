package com.volumeregulator

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.AudioEffect
import android.os.Build
import android.os.Handler
import android.os.Looper

/**
 * Process-wide owner of the fine volume state. Lives as long as the process; the
 * accessibility service keeps the process alive in the background.
 * All methods must be called on the main thread.
 */
class VolumeController private constructor(context: Context) {
    private val app = context.applicationContext
    private val audio = app.getSystemService(AudioManager::class.java)
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val handler = Handler(Looper.getMainLooper())
    val effects = GlobalEffects()

    private val listeners = mutableSetOf<() -> Unit>()

    var enabled: Boolean = prefs.getBoolean(KEY_ENABLED, true)
        set(value) {
            field = value
            prefs.edit().putBoolean(KEY_ENABLED, value).apply()
            if (value) apply() else effects.setGain(0f)
            notifyChanged()
        }

    var subSteps: Int = prefs.getInt(KEY_SUB_STEPS, 5)
        set(value) {
            val v = value.coerceIn(1, MAX_SUB_STEPS)
            // Keep the same system index when the subdivision changes.
            val index = engine.outputFor(level).systemIndex
            field = v
            prefs.edit().putInt(KEY_SUB_STEPS, v).apply()
            level = engine.levelForIndex(index)
            apply()
        }

    var stepDb: Float = prefs.getFloat(KEY_STEP_DB, 3f)
        set(value) {
            field = value.coerceIn(0.5f, 20f)
            prefs.edit().putFloat(KEY_STEP_DB, field).apply()
            apply()
        }

    var effectMode: GlobalEffects.Mode =
        runCatching { GlobalEffects.Mode.valueOf(prefs.getString(KEY_MODE, null)!!) }
            .getOrDefault(GlobalEffects.Mode.GLOBAL)
        set(value) {
            field = value
            prefs.edit().putString(KEY_MODE, value.name).apply()
            effects.setMode(value)
            apply()
        }

    var level: Int = prefs.getInt(KEY_LEVEL, -1)
        private set(value) {
            field = value
            prefs.edit().putInt(KEY_LEVEL, value).apply()
        }

    val engine: VolumeEngine
        get() = VolumeEngine(
            maxIndex = audio.getStreamMaxVolume(STREAM),
            subSteps = subSteps,
            fallbackStepDb = stepDb,
            dbForIndex = { index -> systemDbForIndex(index) },
        )

    val currentOutput: VolumeEngine.Output get() = engine.outputFor(level)

    private val sessionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val session = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1)
            when (intent.action) {
                AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> effects.onSessionOpened(session)
                AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> effects.onSessionClosed(session)
            }
            if (enabled) effects.setGain(currentOutput.gainDb)
            notifyChanged()
        }
    }

    init {
        registerSessionReceiver()
        effects.setMode(effectMode)
        syncWithSystem()
        if (enabled) apply()
    }

    // Player apps send these broadcasts, so the receiver must be exported.
    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    private fun registerSessionReceiver() {
        val filter = IntentFilter().apply {
            addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
            addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            app.registerReceiver(sessionReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            app.registerReceiver(sessionReceiver, filter)
        }
    }

    /** Moves the volume by [fineSteps] fine steps. Returns the new level. */
    fun step(fineSteps: Int): Int {
        syncWithSystem()
        level = engine.clamp(level + fineSteps)
        apply()
        return level
    }

    /**
     * If something else changed the system volume (another app, the system UI),
     * adopt that index as the new level.
     */
    fun syncWithSystem() {
        val systemIndex = audio.getStreamVolume(STREAM)
        val e = engine
        if (level < 0 || e.outputFor(level).systemIndex != systemIndex) {
            level = e.levelForIndex(systemIndex)
        }
    }

    /** Plays the given extra attenuation briefly so the user can hear if effects work. */
    fun testAttenuation(db: Float = -20f, durationMs: Long = 2500) {
        effects.setGain(db)
        notifyChanged()
        handler.postDelayed({
            effects.setGain(if (enabled) currentOutput.gainDb else 0f)
            notifyChanged()
        }, durationMs)
    }

    fun addListener(l: () -> Unit) { listeners += l }
    fun removeListener(l: () -> Unit) { listeners -= l }

    private fun apply() {
        if (!enabled) {
            notifyChanged()
            return
        }
        val out = engine.outputFor(level)
        val current = audio.getStreamVolume(STREAM)
        // Order the two changes so the sound never jumps louder in between.
        if (out.systemIndex > current) {
            effects.setGain(out.gainDb)
            audio.setStreamVolume(STREAM, out.systemIndex, 0)
        } else {
            if (out.systemIndex != current) audio.setStreamVolume(STREAM, out.systemIndex, 0)
            effects.setGain(out.gainDb)
        }
        notifyChanged()
    }

    private fun notifyChanged() = listeners.toList().forEach { it() }

    private fun systemDbForIndex(index: Int): Float? {
        val device = activeOutputType() ?: return null
        return runCatching { audio.getStreamVolumeDb(STREAM, index, device) }
            .getOrNull()
            ?.takeIf { it.isFinite() }
    }

    private fun activeOutputType(): Int? {
        val types = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { it.type }.toSet()
        return OUTPUT_PRIORITY.firstOrNull { it in types }
    }

    companion object {
        const val STREAM = AudioManager.STREAM_MUSIC
        const val MAX_SUB_STEPS = 20

        private const val KEY_ENABLED = "enabled"
        private const val KEY_SUB_STEPS = "sub_steps"
        private const val KEY_STEP_DB = "step_db"
        private const val KEY_MODE = "effect_mode"
        private const val KEY_LEVEL = "level"

        private val OUTPUT_PRIORITY = listOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_HDMI,
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
        )

        @Volatile private var instance: VolumeController? = null

        fun get(context: Context): VolumeController =
            instance ?: synchronized(this) {
                instance ?: VolumeController(context).also { instance = it }
            }
    }
}
