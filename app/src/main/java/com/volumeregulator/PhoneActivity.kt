package com.volumeregulator

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.volumeregulator.phone.HomeActions
import com.volumeregulator.phone.HomeState
import com.volumeregulator.phone.PhoneAppearanceScreen
import com.volumeregulator.phone.PhoneHomeScreen
import com.volumeregulator.phone.PhoneTheme
import com.volumeregulator.phone.UpdateActions
import com.volumeregulator.update.UpdateManager

/** Phone UI (Material 3, Compose). TVs use [TvActivity]. */
class PhoneActivity : ComponentActivity() {
    private lateinit var controller: VolumeController
    private lateinit var store: OverlaySettingsStore

    private var homeState by mutableStateOf(HomeState())
    private var overlaySettings by mutableStateOf(OverlaySettings.PHONE_DEFAULTS)
    private var blurStatus by mutableStateOf(BlurStatus(false, emptyList(), false))
    private var unlistenBlur: () -> Unit = {}

    private val listener: () -> Unit = { refresh() }

    private val actions = object : HomeActions {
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
        override fun openAccessibility() {
            runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        override fun openAppInfo() {
            runCatching {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
            }
        }
        override fun openAppearance() { appearanceOpen = true }
    }
    private var appearanceOpen by mutableStateOf(false)
    private var updateState by mutableStateOf<UpdateManager.State>(UpdateManager.State.Idle)
    private var lastError by mutableStateOf<String?>(null)
    private var events by mutableStateOf("")
    private var serviceStatus by mutableStateOf("")
    private val updateListener: (UpdateManager.State) -> Unit = { updateState = it }

    private val updateActions = object : UpdateActions {
        override fun check() = UpdateManager.check(this@PhoneActivity)
        override fun install() {
            (UpdateManager.state as? UpdateManager.State.Available)?.let { UpdateManager.install(this@PhoneActivity, it.release) }
        }
        override fun skip() {
            (UpdateManager.state as? UpdateManager.State.Available)?.let { UpdateManager.skip(this@PhoneActivity, it.release) }
        }
        override fun clearError() {
            Diagnostics.clear(this@PhoneActivity)
            lastError = null
            events = ""
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        controller = VolumeController.get(this)
        store = OverlaySettingsStore(this)
        overlaySettings = store.load()
        appearanceOpen = savedInstanceState?.getBoolean(KEY_APPEARANCE) ?: false
        UpdateManager.maybeCheck(this)

        setContent {
            PhoneTheme {
                BackHandler(enabled = appearanceOpen) { appearanceOpen = false }
                AnimatedContent(
                    targetState = appearanceOpen,
                    transitionSpec = {
                        if (targetState) {
                            (slideInHorizontally { it / 3 } + fadeIn()) togetherWith fadeOut()
                        } else {
                            fadeIn() togetherWith (slideOutHorizontally { it / 3 } + fadeOut())
                        }
                    },
                    label = "screen",
                ) { appearance ->
                    if (appearance) {
                        PhoneAppearanceScreen(
                            settings = overlaySettings,
                            blurStatus = blurStatus,
                            onOpenSettings = ::openSettings,
                            hasSystemColors = GlassSupport.hasSystemColors,
                            onChange = ::saveOverlay,
                            onReset = { saveOverlay(store.defaults) },
                            onBack = { appearanceOpen = false },
                        )
                    } else {
                        PhoneHomeScreen(
                            homeState, actions,
                            update = updateState, updates = updateActions,
                            version = UpdateManager.currentVersion, lastError = lastError, events = events, serviceStatus = serviceStatus,
                        )
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_APPEARANCE, appearanceOpen)
    }

    override fun onResume() {
        super.onResume()
        controller.addListener(listener)
        UpdateManager.addListener(updateListener)
        lastError = Diagnostics.lastError(this)
        events = Diagnostics.events(this)
        serviceStatus = Diagnostics.serviceStatus(this)
        controller.syncWithSystem()
        blurStatus = GlassSupport.status(this)
        unlistenBlur = GlassSupport.listen(this) { blurStatus = GlassSupport.status(this) }
        refresh()
    }

    override fun onPause() {
        controller.endCompare()
        controller.removeListener(listener)
        UpdateManager.removeListener(updateListener)
        unlistenBlur()
        unlistenBlur = {}
        super.onPause()
    }

    private fun openSettings(action: String) {
        runCatching { startActivity(Intent(action)) }
            .onFailure { runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) } }
    }

    private fun saveOverlay(s: OverlaySettings) {
        overlaySettings = s.clamped()
        store.save(overlaySettings)
    }

    private fun refresh() {
        val serviceEnabled = VolumeKeyService.isEnabled(this)
        homeState = HomeState.from(
            controller,
            serviceEnabled = serviceEnabled,
            needsRestrictedStep = !serviceEnabled && Build.VERSION.SDK_INT >= 33,
        )
    }

    companion object {
        private const val KEY_APPEARANCE = "appearance_open"

        fun isTv(context: android.content.Context) =
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    }
}
