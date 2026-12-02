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
            compareSide = null
            field = value
            prefs.edit().putBoolean(KEY_ENABLED, value).apply()
            if (value) apply() else effects.setGain(0f)
            notifyChanged()
        }

    var subSteps: Int = prefs.getInt(KEY_SUB_STEPS, 5)
        set(value) {
            compareSide = null
            val v = value.coerceIn(1, MAX_SUB_STEPS)
            // Keep the same system index when the subdivision changes.
            val index = engine.outputFor(level).systemIndex
            field = v
            prefs.edit().putInt(KEY_SUB_STEPS, v).apply()
            level = engine.levelForIndex(index)
            apply()
        }

    var stepDb: Float = prefs.getFloat(KEY_STEP_DB, DEFAULT_STEP_DB)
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
            compareSide = null
            effects.setMode(value)
            apply()
        }

    /** How volume keys are handled; AUTO = follow the system on TVs, intercept elsewhere. */
    enum class KeyMode { AUTO, INTERCEPT, FOLLOW }

    var keyMode: KeyMode =
        runCatching { KeyMode.valueOf(prefs.getString(KEY_KEY_MODE, null)!!) }.getOrDefault(KeyMode.AUTO)
        set(value) {
            field = value
            prefs.edit().putString(KEY_KEY_MODE, value.name).apply()
            notifyChanged()
        }

    private val isTv = app.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK)

    /**
     * Google TV handles volume keys before accessibility services see them, so there
     * the app follows system volume changes instead of intercepting keys.
     */
    val effectiveKeyMode: KeyMode
        get() = when (keyMode) {
            KeyMode.AUTO -> if (isTv) KeyMode.FOLLOW else KeyMode.INTERCEPT
            else -> keyMode
        }

    // The last system index we set ourselves (to ignore our own change broadcasts).
    var lastSetIndex = -1
        private set
    var lastSetUptime = 0L
        private set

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

    /** Calibration A/B comparison; null when not comparing. */
    enum class CompareSide { LOWER, UPPER }

    var compareSide: CompareSide? = null
        private set

    /** System index k compared as "k-1 at 0 dB" vs "k minus one step size". */
    var compareIndex: Int = 2
        private set

    /** True when the step size comes from the system curve instead of [stepDb]. */
    fun isStepSizeMeasured(index: Int = currentOutput.systemIndex.coerceAtLeast(2)): Boolean =
        engine.measuredStepSizeDb(index) != null

    fun isBluetoothOutput(): Boolean = activeOutputType() == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP

    private val sessionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val session = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1)
            when (intent.action) {
                AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> effects.onSessionOpened(session)
                AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> effects.onSessionClosed(session)
            }
            if (enabled) apply() else notifyChanged()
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

    /**
     * Switches between "one system step lower" and "this step minus [stepDb]".
     * When both sound equally loud, [stepDb] matches the real size of a step.
     */
    fun toggleCompare() {
        val maxIndex = audio.getStreamMaxVolume(STREAM)
        if (!enabled || maxIndex < 2) return
        compareSide = when (compareSide) {
            null -> {
                syncWithSystem()
                compareIndex = currentOutput.systemIndex.coerceIn(2, maxIndex)
                CompareSide.LOWER
            }
            CompareSide.LOWER -> CompareSide.UPPER
            CompareSide.UPPER -> CompareSide.LOWER
        }
        apply()
    }

    /** Selects a calibration side directly (phone UI); null leaves calibration. */
    fun setCompare(side: CompareSide?) {
        if (side == null) return endCompare()
        val maxIndex = audio.getStreamMaxVolume(STREAM)
        if (!enabled || maxIndex < 2) return
        if (compareSide == null) {
            syncWithSystem()
            compareIndex = currentOutput.systemIndex.coerceIn(2, maxIndex)
        }
        compareSide = side
        apply()
    }

    /** Sets an absolute fine level (phone slider). */
    fun moveTo(newLevel: Int) {
        endCompare()
        val clamped = engine.clamp(newLevel)
        if (clamped == level && audio.getStreamVolume(STREAM) == currentOutput.systemIndex) return
        level = clamped
        apply()
    }

    /** Leaves calibration and restores the normal volume. */
    fun endCompare() {
        if (compareSide == null) return
        compareSide = null
        apply()
    }

    /**
     * The system changed the music volume from [prevIndex] to [newIndex] (keys handled by
     * the system): turn every system step into one fine step. Returns true if handled.
     */
    fun followSystemChange(prevIndex: Int, newIndex: Int): Boolean {
        if (!enabled || prevIndex == newIndex) return false
        endCompare()
        val e = engine
        val expected = if (level >= 0) e.outputFor(level).systemIndex else -1
        level = FollowMath.targetLevel(level, expected, prevIndex, newIndex, subSteps, e.maxLevel)
        apply()
        return true
    }

    /** Moves the volume by [fineSteps] fine steps. Returns the new level. */
    fun step(fineSteps: Int): Int {
        endCompare()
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
            if (enabled) apply() else effects.setGain(0f)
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
        val out = when (compareSide) {
            null -> engine.outputFor(level)
            CompareSide.LOWER -> VolumeEngine.Output(compareIndex - 1, 0f)
            CompareSide.UPPER -> VolumeEngine.Output(compareIndex, -engine.stepSizeDb(compareIndex))
        }
        val current = audio.getStreamVolume(STREAM)
        // Order the two changes so the sound never jumps louder in between.
        if (out.systemIndex > current) {
            effects.setGain(out.gainDb)
            val actual = setSystemIndex(out.systemIndex)
            if (actual != out.systemIndex && compareSide == null) {
                // The system refused to go louder (e.g. the headphone "safe volume" limit
                // on phones). Stay at the index it allowed, without extra attenuation.
                level = engine.levelForIndex(actual)
                effects.setGain(0f)
            }
        } else {
            if (out.systemIndex != current) setSystemIndex(out.systemIndex)
            effects.setGain(out.gainDb)
        }
        notifyChanged()
    }

    /** Sets the system index and returns the index actually applied. */
    private fun setSystemIndex(index: Int): Int {
        lastSetIndex = index
        lastSetUptime = android.os.SystemClock.uptimeMillis()
        audio.setStreamVolume(STREAM, index, 0)
        var actual = audio.getStreamVolume(STREAM)
        if (actual < index) {
            // Retry with the system UI so a "safe volume" warning can be shown and confirmed.
            audio.setStreamVolume(STREAM, index, AudioManager.FLAG_SHOW_UI)
            actual = audio.getStreamVolume(STREAM)
        }
        return actual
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
        const val DEFAULT_STEP_DB = 6f

        private const val KEY_ENABLED = "enabled"
        private const val KEY_SUB_STEPS = "sub_steps"
        private const val KEY_STEP_DB = "step_db"
        private const val KEY_MODE = "effect_mode"
        private const val KEY_LEVEL = "level"
        private const val KEY_KEY_MODE = "key_mode"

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
