package com.volumeregulator

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.NightMode
import com.volumeregulator.phone.CalibrationContent
import com.volumeregulator.phone.HomeActions
import com.volumeregulator.phone.HomeState
import com.volumeregulator.phone.PhoneAppearanceScreen
import com.volumeregulator.phone.PhoneHomeScreen
import com.volumeregulator.phone.PhoneTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import org.junit.Rule
import org.junit.Test

/** Screenshots of the phone (Compose) UI. */
class PhoneScreensSnapshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, theme = "android:Theme.DeviceDefault.NoActionBar")

    private val noop = object : HomeActions {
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
    }

    private val state = HomeState(
        serviceEnabled = true, level = 43, maxLevel = 75, systemIndex = 9, maxIndex = 15,
        gainDb = -2.4f, subSteps = 5, stepDb = 6f, bluetooth = true,
    )

    private fun dark(dark: Boolean) {
        paparazzi.unsafeUpdateConfig(
            deviceConfig = DeviceConfig.PIXEL_5.copy(nightMode = if (dark) NightMode.NIGHT else NightMode.NOTNIGHT)
        )
    }

    @Test fun homeLight() {
        dark(false)
        paparazzi.snapshot { PhoneTheme(dark = false, dynamic = false) { PhoneHomeScreen(state, noop) } }
    }

    @Test fun homeFixedMode() {
        dark(false)
        paparazzi.snapshot {
            PhoneTheme(dark = false, dynamic = false) {
                PhoneHomeScreen(state.copy(volumeMode = VolumeModes.Mode.FIXED, fixedDb = -12f), noop)
            }
        }
    }

    @Test fun homeDevicesPaused() {
        dark(false)
        paparazzi.unsafeUpdateConfig(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 4200))
        paparazzi.snapshot {
            PhoneTheme(dark = false, dynamic = false) {
                PhoneHomeScreen(
                    state.copy(volumeMode = VolumeModes.Mode.FIXED, deviceRuleOn = true, allowedDevices = listOf("WH-1000XM5"),
                        connectedBt = listOf("JBL Flip 6"), deviceAllowed = false),
                    noop,
                )
            }
        }
    }

    @Test fun homeDarkSetup() {
        dark(true)
        paparazzi.snapshot {
            PhoneTheme(dark = true, dynamic = false) {
                PhoneHomeScreen(state.copy(serviceEnabled = false, needsRestrictedStep = true), noop)
            }
        }
    }

    @Test fun calibration() {
        dark(false)
        paparazzi.snapshot {
            PhoneTheme(dark = false, dynamic = false) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    CalibrationContent(state.copy(compareSide = VolumeController.CompareSide.UPPER, compareIndex = 9), noop) {}
                }
            }
        }
    }

    @Test fun appearanceLight() {
        dark(false)
        paparazzi.snapshot {
            PhoneTheme(dark = false, dynamic = false) {
                PhoneAppearanceScreen(OverlaySettings.PHONE_DEFAULTS, blurStatus = BlurStatus(true, emptyList(), false), onOpenSettings = {}, hasSystemColors = false, onChange = {}, onReset = {}, onBack = {})
            }
        }
    }

    @Test fun appearanceDarkCard() {
        dark(true)
        paparazzi.snapshot {
            PhoneTheme(dark = true, dynamic = false) {
                PhoneAppearanceScreen(
                    OverlaySettings(style = OverlaySettings.Style.CARD, position = OverlaySettings.Position.TOP_CENTER, theme = OverlaySettings.Theme.DARK, useSystemColor = false),
                    blurStatus = BlurStatus(true, emptyList(), false), onOpenSettings = {}, hasSystemColors = false, onChange = {}, onReset = {}, onBack = {},
                )
            }
        }
    }

    @Test fun appearanceBlurHelpTall() {
        paparazzi.unsafeUpdateConfig(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 4200))
        paparazzi.snapshot {
            PhoneTheme(dark = false, dynamic = false) {
                PhoneAppearanceScreen(
                    OverlaySettings.PHONE_DEFAULTS,
                    blurStatus = BlurStatus(false, listOf(BlurReason.POWER_SAVE, BlurReason.SYSTEM_DISABLED), samsungSupported = true),
                    onOpenSettings = {}, hasSystemColors = false, onChange = {}, onReset = {}, onBack = {},
                )
            }
        }
    }
}
