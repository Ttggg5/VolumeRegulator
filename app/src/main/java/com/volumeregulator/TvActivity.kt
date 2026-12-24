package com.volumeregulator

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.volumeregulator.tv.TvActions
import com.volumeregulator.tv.TvApp
import com.volumeregulator.tv.TvState
import com.volumeregulator.tv.TvTheme
import com.volumeregulator.phone.HomeState
import com.volumeregulator.update.UpdateManager

/** TV UI (Compose for TV, remote / D-pad). */
class TvActivity : ComponentActivity() {
    private lateinit var controller: VolumeController
    private lateinit var store: OverlaySettingsStore
    private var state by mutableStateOf(TvState())
    private var unlistenBlur: () -> Unit = {}

    private val controllerListener: () -> Unit = { refresh() }
    private val updateListener: (UpdateManager.State) -> Unit = { state = state.copy(update = it) }

    private val actions = object : TvActions {
        override fun setEnabled(on: Boolean) { controller.enabled = on }
        override fun setLevel(level: Int) = controller.moveTo(level)
        override fun step(delta: Int) { controller.step(delta) }
        override fun setSubSteps(n: Int) { if (n != controller.subSteps) controller.subSteps = n }
        override fun setStepDb(db: Float) { if (db != controller.stepDb) controller.stepDb = db }
        override fun setMode(mode: GlobalEffects.Mode) { if (mode != controller.effectMode) controller.effectMode = mode }
        override fun setVolumeMode(mode: VolumeModes.Mode) {
            val setting = if (mode == VolumeModes.Mode.FIXED) VolumeModes.Setting.FIXED else VolumeModes.Setting.FINE
            if (controller.mode != mode || controller.modeSetting != setting) controller.modeSetting = setting
        }
        override fun setFixedDb(db: Float) { if (db != controller.fixedAttenuationDb) controller.fixedAttenuationDb = db }
        override fun reapplyEffects() = controller.reapplyEffects(ReattachScheduler.Event.MANUAL, "manual")
        override fun setDeviceRule(on: Boolean) { if (on != controller.deviceRuleOn) controller.deviceRuleOn = on }
        override fun addDevice(name: String) = controller.addDevice(name)
        override fun removeDevice(name: String) = controller.removeDevice(name)
        override fun testAttenuation() = controller.testAttenuation()
        override fun setCompare(side: VolumeController.CompareSide?) = controller.setCompare(side)
        override fun openAccessibility() = openSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        override fun openAppInfo() = Unit
        override fun openAppearance() = Unit
        override fun setOverlay(s: OverlaySettings) {
            store.save(s.clamped())
            state = state.copy(overlay = s.clamped())
        }
        override fun resetOverlay() = setOverlay(store.defaults)
        override fun checkUpdate() = UpdateManager.check(this@TvActivity)
        override fun installUpdate() {
            (UpdateManager.state as? UpdateManager.State.Available)?.let { UpdateManager.install(this@TvActivity, it.release) }
        }
        override fun skipUpdate() {
            (UpdateManager.state as? UpdateManager.State.Available)?.let { UpdateManager.skip(this@TvActivity, it.release) }
        }
        override fun clearDiagnostics() {
            Diagnostics.clear(this@TvActivity)
            refresh()
        }
        override fun openSettings(action: String) {
            runCatching { startActivity(Intent(action)) }
                .onFailure { runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) } }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        controller = VolumeController.get(this)
        store = OverlaySettingsStore(this)
        state = state.copy(overlay = store.load(), version = UpdateManager.currentVersion, hasSystemColors = GlassSupport.hasSystemColors)
        val accent = if (Build.VERSION.SDK_INT >= 31) Color(getColor(android.R.color.system_accent1_200)) else Color(0xFF8AB4F8)
        setContent { TvTheme(accent) { TvApp(state, actions) } }
        UpdateManager.maybeCheck(this)
    }

    override fun onResume() {
        super.onResume()
        controller.addListener(controllerListener)
        UpdateManager.addListener(updateListener)
        controller.syncWithSystem()
        unlistenBlur = GlassSupport.listen(this) { refresh() }
        refresh()
    }

    override fun onPause() {
        controller.endCompare()
        controller.removeListener(controllerListener)
        UpdateManager.removeListener(updateListener)
        unlistenBlur()
        unlistenBlur = {}
        super.onPause()
    }

    private fun refresh() {
        state = state.copy(
            home = HomeState.from(controller, VolumeKeyService.isEnabled(this), needsRestrictedStep = false),
            blur = GlassSupport.status(this),
            lastError = Diagnostics.lastError(this),
            events = Diagnostics.events(this),
            serviceStatus = Diagnostics.serviceStatus(this),
        )
    }
}
