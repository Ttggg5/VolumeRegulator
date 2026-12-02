package com.volumeregulator

import org.junit.Assert.assertEquals
import org.junit.Test

class OverlaySettingsTest {
    @Test
    fun defaultsAreCardTopRight() {
        val s = OverlaySettings()
        assertEquals(OverlaySettings.Style.CARD, s.style)
        assertEquals(OverlaySettings.Position.TOP_RIGHT, s.position)
        assertEquals(OverlaySettings.Animation.SLIDE, s.animation)
    }

    @Test
    fun roundTripsThroughMap() {
        val s = OverlaySettings(
            style = OverlaySettings.Style.VERTICAL,
            useSystemColor = false,
            colorIndex = 3,
            theme = OverlaySettings.Theme.LIGHT,
            glass = OverlaySettings.Glass.STRONG,
            backgroundAlpha = 40,
            position = OverlaySettings.Position.BOTTOM_CENTER,
            scale = 125,
            showIcon = false,
            showPercent = true,
            showDetail = true,
            durationMs = 3500,
            animation = OverlaySettings.Animation.SCALE,
            speed = OverlaySettings.Speed.SLOW,
        )
        assertEquals(s, OverlaySettings.fromMap(s.toMap()))
    }

    @Test
    fun unknownOrMissingValuesFallBackToDefaults() {
        val s = OverlaySettings.fromMap(mapOf("style" to "SPARKLY", "scale" to "abc", "show_icon" to null))
        assertEquals(OverlaySettings(), s)
    }

    @Test
    fun valuesAreClamped() {
        val s = OverlaySettings.fromMap(
            mapOf("scale" to "500", "bg_alpha" to "-3", "duration" to "10", "color" to "-1")
        )
        assertEquals(OverlaySettings.MAX_SCALE, s.scale)
        assertEquals(0, s.backgroundAlpha)
        assertEquals(OverlaySettings.MIN_DURATION_MS, s.durationMs)
        assertEquals(OverlaySettings.PALETTE.size - 1, s.colorIndex)
    }

    @Test
    fun cyclesThroughEnums() {
        assertEquals(OverlaySettings.Style.MINIMAL, OverlaySettings.next(OverlaySettings.Style.CARD))
        assertEquals(OverlaySettings.Style.CARD, OverlaySettings.next(OverlaySettings.Style.BIG_NUMBER))
    }

    @Test
    fun slidesInFromNearestEdge() {
        assertEquals(1 to 0, OverlaySettings.Position.RIGHT.slideFrom)
        assertEquals(0 to -1, OverlaySettings.Position.TOP_RIGHT.slideFrom)
        assertEquals(0 to 1, OverlaySettings.Position.BOTTOM_LEFT.slideFrom)
        assertEquals(0 to 1, OverlaySettings.Position.CENTER.slideFrom)
    }

    @Test
    fun phoneDefaultsAreUsedForMissingValues() {
        val s = OverlaySettings.fromMap(mapOf("color" to "2"), OverlaySettings.PHONE_DEFAULTS)
        assertEquals(OverlaySettings.Style.VERTICAL, s.style)
        assertEquals(OverlaySettings.Position.RIGHT, s.position)
        assertEquals(OverlaySettings.Theme.SYSTEM, s.theme)
        assertEquals(2, s.colorIndex)
    }
}
