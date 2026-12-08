package com.volumeregulator

import android.media.audiofx.DynamicsProcessing
import android.util.Log

/**
 * Holds the DynamicsProcessing effects used for software attenuation.
 *
 * Two modes:
 *  - GLOBAL: one effect on audio session 0 (the output mix). Deprecated by Android
 *    but still honoured by many devices; affects all apps.
 *  - SESSIONS: one effect per player session announced through
 *    AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION. Only covers players
 *    that send that broadcast.
 */
class GlobalEffects(
    /** Called (on any thread) when an effect lost control or was switched off by the system. */
    private val onLost: (String) -> Unit = {},
) {
    enum class Mode { GLOBAL, SESSIONS }

    private val effects = mutableMapOf<Int, DynamicsProcessing>()
    private val knownSessions = mutableSetOf<Int>()
    private var gainDb = 0f

    var mode: Mode = Mode.GLOBAL
        private set

    var lastError: String? = null
        private set

    val globalAttached: Boolean get() = effects.containsKey(GLOBAL_SESSION)
    val sessionCount: Int get() = effects.keys.count { it != GLOBAL_SESSION }

    fun setMode(newMode: Mode) {
        mode = newMode
        rebuild()
    }

    /**
     * Creates the effects again with the current gain. Needed when the audio output was
     * closed and reopened (TV standby, Bluetooth reconnect): the old effects stay on the
     * old output and no longer change anything.
     *
     * Make before break: the new effects are attenuating before the old ones are released,
     * so there is never a moment without attenuation (which was heard as a short loud burst).
     */
    fun reattach() = rebuild()

    /** True when every effect still has control and is enabled. */
    fun isHealthy(): Boolean = effects.values.all { dp ->
        runCatching { dp.hasControl() && dp.enabled }.getOrDefault(false)
    }

    private fun rebuild() {
        val old = effects.toMap()
        // The old effects lose control to the new ones: that is expected, not a loss.
        old.values.forEach { dp ->
            runCatching {
                dp.setControlStatusListener(null)
                dp.setEnableStatusListener(null)
            }
        }
        effects.clear()
        val targets = when (mode) {
            Mode.GLOBAL -> listOf(GLOBAL_SESSION)
            Mode.SESSIONS -> knownSessions.toList()
        }
        for (session in targets) {
            val fresh = create(session)
            if (fresh != null) {
                effects[session] = fresh
            } else {
                // Keep the old effect rather than leaving the session without attenuation.
                old[session]?.let { effects[session] = it; listen(session, it) }
            }
        }
        old.forEach { (session, dp) -> if (effects[session] !== dp) runCatching { dp.release() } }
    }

    fun onSessionOpened(sessionId: Int) {
        if (sessionId <= 0) return
        knownSessions += sessionId
        if (mode == Mode.SESSIONS) attach(sessionId)
    }

    fun onSessionClosed(sessionId: Int) {
        knownSessions -= sessionId
        effects.remove(sessionId)?.let { runCatching { it.release() } }
    }

    fun setGain(db: Float) {
        gainDb = db
        if (mode == Mode.GLOBAL && !globalAttached) attach(GLOBAL_SESSION)
        effects.values.forEach { apply(it) }
    }

    fun releaseAll() {
        effects.values.forEach { runCatching { it.release() } }
        effects.clear()
    }

    private fun attach(sessionId: Int) {
        if (effects.containsKey(sessionId)) return
        create(sessionId)?.let { effects[sessionId] = it }
    }

    /** A new effect that is already attenuating (gain set before it is enabled), or null. */
    private fun create(sessionId: Int): DynamicsProcessing? = try {
        val config = DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
            2,     // channel count
            false, 0, // pre-EQ
            false, 0, // multi-band compressor
            false, 0, // post-EQ
            false,    // limiter
        ).build()
        val dp = DynamicsProcessing(Int.MAX_VALUE, sessionId, config)
        apply(dp)
        listen(sessionId, dp)
        lastError = null
        dp
    } catch (e: Exception) {
        lastError = "${e.javaClass.simpleName}: ${e.message}"
        Log.w(TAG, "Cannot attach effect to session $sessionId", e)
        null
    }

    private fun listen(sessionId: Int, dp: DynamicsProcessing) {
        dp.setControlStatusListener { _, granted -> if (!granted) onLost("control lost (session $sessionId)") }
        dp.setEnableStatusListener { _, enabled -> if (!enabled) onLost("effect disabled (session $sessionId)") }
    }

    private fun apply(dp: DynamicsProcessing) {
        try {
            dp.setInputGainAllChannelsTo(gainDb)
            if (!dp.enabled) dp.enabled = true
        } catch (e: Exception) {
            lastError = "${e.javaClass.simpleName}: ${e.message}"
            Log.w(TAG, "Cannot set gain", e)
        }
    }

    companion object {
        private const val TAG = "GlobalEffects"
        const val GLOBAL_SESSION = 0
    }
}
