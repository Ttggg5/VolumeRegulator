package com.volumeregulator

import androidx.compose.ui.graphics.Color
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import com.android.resources.UiMode
import com.volumeregulator.phone.HomeState
import com.volumeregulator.tv.TvActions
import com.volumeregulator.tv.TvApp
import com.volumeregulator.tv.TvState
import com.volumeregulator.tv.TvTheme
import com.volumeregulator.update.Release
import com.volumeregulator.update.UpdateManager
import org.junit.Rule
import org.junit.Test

/** Screenshots of the TV (Compose for TV) UI at 1080p. */
class TvScreensSnapshotTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            screenWidth = 1920, screenHeight = 1080, density = Density.XHIGH, xdpi = 320, ydpi = 320,
            orientation = ScreenOrientation.LANDSCAPE, uiMode = UiMode.TELEVISION,
        ),
        theme = "android:Theme.DeviceDefault.NoActionBar",
    )

    private val actions = object : TvActions {
        override fun setEnabled(on: Boolean) = Unit
        override fun setLevel(level: Int) = Unit
        override fun step(delta: Int) = Unit
        override fun setSubSteps(n: Int) = Unit
        override fun setStepDb(db: Float) = Unit
        override fun setMode(mode: GlobalEffects.Mode) = Unit
        override fun setVolumeMode(mode: VolumeModes.Mode) = Unit
        override fun setFixedDb(db: Float) = Unit
        override fun setDeviceRule(on: Boolean) = Unit
        override fun reapplyEffects() = Unit
        override fun addDevice(name: String) = Unit
        override fun removeDevice(name: String) = Unit
        override fun testAttenuation() = Unit
        override fun setCompare(side: VolumeController.CompareSide?) = Unit
        override fun openAccessibility() = Unit
        override fun openAppInfo() = Unit
        override fun openAppearance() = Unit
        override fun setOverlay(s: OverlaySettings) = Unit
        override fun resetOverlay() = Unit
        override fun checkUpdate() = Unit
        override fun installUpdate() = Unit
        override fun skipUpdate() = Unit
        override fun clearDiagnostics() = Unit
        override fun openSettings(action: String) = Unit
    }

    private val state = TvState(
        home = HomeState(serviceEnabled = true, level = 43, maxLevel = 75, systemIndex = 9, maxIndex = 15, gainDb = -2.4f, bluetooth = true),
        version = "0.6.0",
    )

    private fun snap(state: TvState, page: Int, calibrating: Boolean = false) = paparazzi.snapshot {
        TvTheme(Color(0xFF8AB4F8)) { TvApp(state, actions, startPage = page, startCalibrating = calibrating) }
    }

    @Test fun volume() = snap(state, 0)
    @Test fun volumeSetupAndUpdate() = snap(
        state.copy(
            home = state.home.copy(serviceEnabled = false),
            update = UpdateManager.State.Available(Release("0.7.0", "新功能", "u", 1, "p")),
        ), 0,
    )
    @Test fun volumeFineTuningOff() = snap(state.copy(home = state.home.copy(enabled = false)), 0)
    @Test fun volumeFixedMode() = snap(state.copy(home = state.home.copy(volumeMode = VolumeModes.Mode.FIXED, fixedDb = -12f)), 0)
    @Test fun effectWithDevices() = snap(
        state.copy(home = state.home.copy(deviceRuleOn = true, allowedDevices = listOf("WH-1000XM5"), connectedBt = listOf("JBL Flip 6"), deviceAllowed = false)), 2,
    )
    @Test fun tuning() = snap(state, 1)
    @Test fun calibration() = snap(state.copy(home = state.home.copy(compareSide = VolumeController.CompareSide.UPPER, compareIndex = 9)), 1, calibrating = true)
    @Test fun appearance() = snap(state.copy(overlay = OverlaySettings(style = OverlaySettings.Style.SEGMENTED, useSystemColor = false)), 3)
    @Test fun update() = snap(state.copy(lastError = "12-02 10:00:00 overlay: IllegalStateException: test"), 4)
}
