package com.volumeregulator

import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test

/**
 * Screenshot tests of the volume bar styles (rendered on the JVM with layoutlib).
 * Record: ./gradlew recordPaparazziDebug   Verify: ./gradlew verifyPaparazziDebug
 */
class VolumeBarSnapshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, theme = "android:Theme.DeviceDefault.NoActionBar")

    private fun snap(settings: OverlaySettings, level: Int, detail: String = "系統格 9  ·  -1.2 dB") {
        val context = paparazzi.context
        val bar = VolumeBarView(context).apply {
            this.settings = settings
            setValue(level, 75, detail, animate = false)
        }
        val root = FrameLayout(context).apply {
            setBackgroundResource(R.drawable.preview_background)
            addView(bar, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        }
        paparazzi.snapshot(root)
    }

    @Test fun cardDefault() = snap(OverlaySettings(), 44)
    @Test fun cardMuted() = snap(OverlaySettings(), 0)
    @Test fun cardLowWithDetail() = snap(OverlaySettings(showDetail = true, colorIndex = 2), 12)
    @Test fun cardLargeNoIcon() = snap(OverlaySettings(scale = 125, showIcon = false, colorIndex = 4), 60)
    @Test fun minimal() = snap(OverlaySettings(style = OverlaySettings.Style.MINIMAL), 50)
    @Test fun minimalDetail() = snap(OverlaySettings(style = OverlaySettings.Style.MINIMAL, showDetail = true, colorIndex = 1), 30)
    @Test fun vertical() = snap(OverlaySettings(style = OverlaySettings.Style.VERTICAL, colorIndex = 6), 55)
    @Test fun cardGlassLight() = snap(OverlaySettings(theme = OverlaySettings.Theme.LIGHT, useSystemColor = false), 44)
    @Test fun cardGlassDarkOff() = snap(OverlaySettings(glass = OverlaySettings.Glass.OFF, useSystemColor = false), 44)
    @Test fun segmented() = snap(OverlaySettings(style = OverlaySettings.Style.SEGMENTED, useSystemColor = false), 44)
    @Test fun segmentedLightDetail() = snap(OverlaySettings(style = OverlaySettings.Style.SEGMENTED, theme = OverlaySettings.Theme.LIGHT, showDetail = true, useSystemColor = false, colorIndex = 2), 23)
    @Test fun ring() = snap(OverlaySettings(style = OverlaySettings.Style.RING, useSystemColor = false), 44)
    @Test fun ringDetailLight() = snap(OverlaySettings(style = OverlaySettings.Style.RING, theme = OverlaySettings.Theme.LIGHT, showDetail = true, useSystemColor = false, colorIndex = 5), 60)
    @Test fun island() = snap(OverlaySettings(style = OverlaySettings.Style.ISLAND, useSystemColor = false), 44)
    @Test fun islandDetail() = snap(OverlaySettings(style = OverlaySettings.Style.ISLAND, showDetail = true, useSystemColor = false, colorIndex = 3), 70)
    @Test fun bigNumber() = snap(OverlaySettings(style = OverlaySettings.Style.BIG_NUMBER, useSystemColor = false), 44)
    @Test fun bigNumberDetailLight() = snap(OverlaySettings(style = OverlaySettings.Style.BIG_NUMBER, theme = OverlaySettings.Theme.LIGHT, showDetail = true, useSystemColor = false, colorIndex = 1), 9)
    @Test fun verticalTransparent() = snap(OverlaySettings(style = OverlaySettings.Style.VERTICAL, backgroundAlpha = 30), 20)
}
