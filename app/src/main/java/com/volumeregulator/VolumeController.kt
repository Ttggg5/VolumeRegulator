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
    val effects = GlobalEffects { reason ->
        // Callbacks can arrive while the controller is still starting up.
        if (::watchdog.isInitialized) watchdog.onEffectLost(reason)
    }
    private lateinit var watchdog: EffectWatchdog

    private val listeners = mutableSetOf<() -> Unit>()

    // Rebuild state. Declared before init: syncWithSystem() reads it during startup.
    /** System step to restore after a rebuild, or -1 when the volume was not lowered. */
    private var guardedIndex = -1
    /** The step we lowered to; if the volume is something else by then, leave it alone. */
    private var loweredIndex = -1
    private val restoreRunnable = Runnable { releaseVolumeGuard() }
    /** A rebuild waiting for ringing / a call to end. */
    private var deferred: Pair<ReattachScheduler.Event, String>? = null
    private val deferredRunnable = Runnable { runDeferred() }

    var enabled: Boolean = prefs.getBoolean(KEY_ENABLED, true)
        set(value) {
            compareSide = null
            val turnedOn = value && !field
            field = value
            prefs.edit().putBoolean(KEY_ENABLED, value).apply()
            // Turning it back on rebuilds the effects, in case the old one went stale.
            if (turnedOn && active) {
                reapplyEffects(ReattachScheduler.Event.MANUAL, "switched on")
            } else {
                apply()
            }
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

    private val isTv = app.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK)

    /** Fine tuning (intercept keys) or the fallback that lowers the whole output. */
    var modeSetting: VolumeModes.Setting =
        runCatching { VolumeModes.Setting.valueOf(prefs.getString(KEY_VOLUME_MODE, null)!!) }
            .getOrDefault(VolumeModes.Setting.AUTO)
        set(value) {
            compareSide = null
            field = value
            prefs.edit().putString(KEY_VOLUME_MODE, value.name).apply()
            apply()
        }

    val mode: VolumeModes.Mode get() = VolumeModes.resolve(modeSetting, isTv)

    /** Attenuation of the whole output in FIXED mode (−40..0 dB). */
    var fixedAttenuationDb: Float = VolumeModes.clampDb(prefs.getFloat(KEY_FIXED_DB, VolumeModes.DEFAULT_DB))
        set(value) {
            field = VolumeModes.clampDb(value)
            prefs.edit().putFloat(KEY_FIXED_DB, field).apply()
            apply()
        }

    // ---- "Only with these Bluetooth devices" ----

    var deviceRuleOn: Boolean = prefs.getBoolean(KEY_DEVICE_RULE, false)
        set(value) {
            field = value
            prefs.edit().putBoolean(KEY_DEVICE_RULE, value).apply()
            onOutputsChanged("rule ${if (value) "on" else "off"}")
        }

    var allowedDevices: Set<String> = prefs.getStringSet(KEY_DEVICES, emptySet())?.toSet() ?: emptySet()
        private set(value) {
            field = value
            prefs.edit().putStringSet(KEY_DEVICES, value).apply()
            onOutputsChanged("device list changed")
        }

    fun addDevice(name: String) { allowedDevices = allowedDevices + DeviceGate.normalize(name) }
    fun removeDevice(name: String) { allowedDevices = allowedDevices - name }

    /** Names of the connected Bluetooth audio outputs. */
    fun connectedBluetoothNames(): List<String> =
        audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .filter { it.type in BLUETOOTH_OUTPUTS }
            .map { it.productName?.toString().orEmpty() }
            .filter { it.isNotBlank() }
            .distinct()

    /** Whether the device rule currently allows the app to act (true when the rule is off). */
    val deviceAllowed: Boolean
        get() = DeviceGate.isActive(deviceRuleOn, allowedDevices, connectedBluetoothNames())

    /** The user's switch and the device rule together. */
    val active: Boolean get() = enabled && deviceAllowed

    private var lastDeviceAllowed: Boolean? = null

    /** Outputs changed (Bluetooth connected / disconnected): re-evaluate the device rule. */
    fun onOutputsChanged(reason: String) {
        val allowed = deviceAllowed
        if (deviceRuleOn && allowed != lastDeviceAllowed) {
            Diagnostics.event(app, "device gate: ${if (allowed) "on" else "off"} ($reason; ${connectedBluetoothNames().joinToString().ifEmpty { "no Bluetooth" }})")
        }
        lastDeviceAllowed = allowed
        if (!allowed) compareSide = null
        applyAutomatic()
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
            applyAutomatic()
        }
    }

    init {
        registerSessionReceiver()
        effects.setMode(effectMode)
        watchdog = EffectWatchdog(app, onOutputsChanged = { reason -> onOutputsChanged(reason) }) { event, reason ->
            reapplyEffects(event, reason)
        }
        runCatching { watchdog.start() }.onFailure { Diagnostics.record(app, "effect watchdog", it) }
        logModeChanges()
        syncWithSystem()
        apply()
    }

    /** Ringing or a call, by the same rule that hands the volume keys to the system. */
    private val callOngoing: Boolean get() = KeyPolicy.leaveToSystem(audio.mode, audio.isMusicActive)

    private fun audioState() =
        "mode=${audio.mode} ringer=${audio.ringerMode} media=${audio.getStreamVolume(STREAM)}"

    /** Logs call / ringing changes and runs a waiting rebuild once they are over (Android 12+). */
    private fun logModeChanges() {
        if (Build.VERSION.SDK_INT < 31) return
        runCatching {
            audio.addOnModeChangedListener(app.mainExecutor) {
                Diagnostics.event(app, "audio mode: ${audioState()}")
                if (deferred != null) scheduleDeferred(500L)
            }
        }.onFailure { Diagnostics.record(app, "mode listener", it) }
    }

    private fun scheduleDeferred(delayMs: Long) {
        handler.removeCallbacks(deferredRunnable)
        handler.postDelayed(deferredRunnable, delayMs)
    }

    private fun runDeferred() {
        val (event, reason) = deferred ?: return
        if (callOngoing) return scheduleDeferred(DEFER_CHECK_MS)
        deferred = null
        reapplyEffects(event, "$reason, after call")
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
        if (!active || maxIndex < 2 || mode == VolumeModes.Mode.FIXED) return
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
        if (mode == VolumeModes.Mode.FIXED) return
        val maxIndex = audio.getStreamMaxVolume(STREAM)
        if (!active || maxIndex < 2) return
        if (compareSide == null) {
            syncWithSystem()
            compareIndex = currentOutput.systemIndex.coerceIn(2, maxIndex)
        }
        compareSide = side
        apply()
    }

    /** Sets an absolute fine level (phone slider). */
    fun moveTo(newLevel: Int) {
        if (mode == VolumeModes.Mode.FIXED) return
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
     * Rebuilds the audio effects and applies the current attenuation again (after
     * standby, an output change or when the system took an effect away).
     */
    fun reapplyEffects(event: ReattachScheduler.Event, reason: String) {
        try {
            when (RebuildPolicy.decide(event, isTv, active, callOngoing)) {
                RebuildPolicy.Decision.SKIP -> {
                    Diagnostics.event(app, "reattach skipped: $reason (${audioState()})")
                    return
                }
                RebuildPolicy.Decision.DEFER -> {
                    deferred = event to reason
                    scheduleDeferred(DEFER_CHECK_MS)
                    Diagnostics.event(app, "reattach waits for call: $reason (${audioState()})")
                    return
                }
                RebuildPolicy.Decision.NOW -> {
                    // This rebuild also covers one that was waiting for a call to end.
                    deferred = null
                    handler.removeCallbacks(deferredRunnable)
                }
            }
            // A lost / disabled report may be stale: only rebuild if an effect is really unhealthy.
            if (event == ReattachScheduler.Event.EFFECT_LOST && effects.isHealthy()) {
                applyAutomatic()
                Diagnostics.event(app, "reattach skipped: $reason, effects healthy")
                return
            }
            // Lower the volume to the lowest non-zero step for the short gap (not mute:
            // some headphones beep at volume 0); restore it afterwards.
            var guardNote = ""
            if (guardedIndex < 0) {
                val current = audio.getStreamVolume(STREAM)
                val target = VolumeGuard.guardIndex(current, audio.getStreamMinVolume(STREAM), audio.isStreamMute(STREAM))
                if (target != null) {
                    guardedIndex = current
                    loweredIndex = target
                    audio.setStreamVolume(STREAM, target, 0)
                    guardNote = ", lowered $current→$target"
                }
            } else {
                guardNote = ", already lowered"
            }
            try {
                effects.reattach()
                // apply() runs after the volume is restored (it may set the system step itself).
                if (guardedIndex < 0) applyAutomatic()
            } finally {
                if (guardedIndex >= 0) {
                    handler.removeCallbacks(restoreRunnable)
                    handler.postDelayed(restoreRunnable, VolumeGuard.RESTORE_DELAY_MS)
                }
            }
            Diagnostics.event(app, "reattach (fresh): $reason (${effects.lastError ?: "ok"}$guardNote; ${audioState()})")
        } catch (e: Exception) {
            Diagnostics.record(app, "reattach", e)
            releaseVolumeGuard()
        }
    }

    /** Restores the volume lowered around a rebuild (also called when the service stops). */
    fun releaseVolumeGuard() {
        handler.removeCallbacks(restoreRunnable)
        val index = guardedIndex
        if (index < 0) return
        guardedIndex = -1
        // Only undo our own change: someone may have moved the volume in the meantime.
        if (audio.getStreamVolume(STREAM) == loweredIndex) runCatching { setSystemIndex(index) }
        applyAutomatic()
    }

    /**
     * Applies the attenuation after something other than the user's own adjustment. The
     * system volume wins: it may have been changed or muted without the app noticing, and
     * writing the remembered level back would make a silenced phone audible again.
     */
    private fun applyAutomatic() {
        if (guardedIndex >= 0) return // runs again when the volume is restored
        if (active && mode == VolumeModes.Mode.FINE && compareSide == null) {
            if (audio.isStreamMute(STREAM)) {
                effects.setGain(engine.outputFor(level).gainDb)
                notifyChanged()
                return
            }
            syncWithSystem()
        }
        apply()
    }

    /** Moves the volume by [fineSteps] fine steps. Returns the new level. */
    fun step(fineSteps: Int): Int {
        if (mode == VolumeModes.Mode.FIXED) return level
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
        // The step is lowered on purpose during an effect rebuild; don't adopt it.
        if (guardedIndex >= 0) return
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
            apply()
            notifyChanged()
        }, durationMs)
    }

    fun addListener(l: () -> Unit) { listeners += l }
    fun removeListener(l: () -> Unit) { listeners -= l }

    private fun apply() {
        if (!active) {
            // Off or paused: no effect at all on the output, not even a neutral one.
            effects.releaseAll()
            notifyChanged()
            return
        }
        if (mode == VolumeModes.Mode.FIXED) {
            // The system keeps its volume steps; only the whole output is lowered.
            effects.setGain(fixedAttenuationDb)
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
        private const val DEFER_CHECK_MS = 5000L

        private const val KEY_LEVEL = "level"
        private const val KEY_DEVICE_RULE = "device_rule"
        private const val KEY_DEVICES = "devices"
        private const val KEY_VOLUME_MODE = "volume_mode"
        private const val KEY_FIXED_DB = "fixed_db"

        private val BLUETOOTH_OUTPUTS = setOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_HEARING_AID,
        )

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
