package com.volumeregulator.phone

import com.volumeregulator.GlobalEffects
import com.volumeregulator.VolumeController
import com.volumeregulator.VolumeModes

/** Snapshot of everything the phone home screen shows. */
data class HomeState(
    val serviceEnabled: Boolean = false,
    val needsRestrictedStep: Boolean = false,
    val enabled: Boolean = true,
    val level: Int = 0,
    val maxLevel: Int = 75,
    val systemIndex: Int = 0,
    val maxIndex: Int = 15,
    val gainDb: Float = 0f,
    val subSteps: Int = 5,
    val stepDb: Float = 6f,
    /** Step size reported by the system, or null if it has to be calibrated. */
    val measuredStepDb: Float? = null,
    val bluetooth: Boolean = false,
    val mode: GlobalEffects.Mode = GlobalEffects.Mode.GLOBAL,
    /** False while switched off or paused by the device rule (no effect is attached then). */
    val active: Boolean = true,
    val effectOk: Boolean = true,
    val effectError: String? = null,
    val sessionCount: Int = 0,
    val compareSide: VolumeController.CompareSide? = null,
    val compareIndex: Int = 2,
    val compareDb: Float = 6f,
    val modeSetting: VolumeModes.Setting = VolumeModes.Setting.AUTO,
    val volumeMode: VolumeModes.Mode = VolumeModes.Mode.FINE,
    val fixedDb: Float = VolumeModes.DEFAULT_DB,
    val deviceRuleOn: Boolean = false,
    val allowedDevices: List<String> = emptyList(),
    val connectedBt: List<String> = emptyList(),
    /** False when the device rule is on and no listed device is connected. */
    val deviceAllowed: Boolean = true,
) {
    val percent: Int get() = if (maxLevel == 0) 0 else Math.round(level * 100f / maxLevel)

    companion object {
        fun from(c: VolumeController, serviceEnabled: Boolean, needsRestrictedStep: Boolean): HomeState {
            val engine = c.engine
            val out = c.currentOutput
            val stepIndex = if (c.compareSide != null) c.compareIndex
            else out.systemIndex.coerceIn(2, engine.maxIndex.coerceAtLeast(2))
            return HomeState(
                serviceEnabled = serviceEnabled,
                needsRestrictedStep = needsRestrictedStep,
                enabled = c.enabled,
                level = c.level.coerceAtLeast(0),
                maxLevel = engine.maxLevel,
                systemIndex = out.systemIndex,
                maxIndex = engine.maxIndex,
                gainDb = out.gainDb,
                subSteps = c.subSteps,
                stepDb = c.stepDb,
                measuredStepDb = engine.measuredStepSizeDb(stepIndex),
                bluetooth = c.isBluetoothOutput(),
                mode = c.effectMode,
                active = c.active,
                effectOk = !c.active || c.effectMode == GlobalEffects.Mode.SESSIONS || c.effects.globalAttached,
                effectError = c.effects.lastError,
                sessionCount = c.effects.sessionCount,
                compareSide = c.compareSide,
                compareIndex = c.compareIndex,
                compareDb = engine.stepSizeDb(stepIndex),
                modeSetting = c.modeSetting,
                volumeMode = c.mode,
                fixedDb = c.fixedAttenuationDb,
                deviceRuleOn = c.deviceRuleOn,
                allowedDevices = c.allowedDevices.sorted(),
                connectedBt = c.connectedBluetoothNames(),
                deviceAllowed = c.deviceAllowed,
            )
        }
    }
}

/** User actions on the home screen. */
interface HomeActions {
    fun setEnabled(on: Boolean)
    fun setLevel(level: Int)
    fun step(delta: Int)
    fun setSubSteps(n: Int)
    fun setStepDb(db: Float)
    fun setMode(mode: GlobalEffects.Mode)
    /** Fine tuning or the fixed overall attenuation. */
    fun setVolumeMode(mode: VolumeModes.Mode)
    fun setFixedDb(db: Float)
    fun setDeviceRule(on: Boolean)
    /** Rebuild the audio effects (if the attenuation stopped working). */
    fun reapplyEffects()
    fun addDevice(name: String)
    fun removeDevice(name: String)
    fun testAttenuation()
    fun setCompare(side: VolumeController.CompareSide?)
    fun openAccessibility()
    fun openAppInfo()
    fun openAppearance()
}
