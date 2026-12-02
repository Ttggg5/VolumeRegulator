package com.volumeregulator

import com.volumeregulator.OverlaySettings.Animation
import com.volumeregulator.OverlaySettings.Position
import org.junit.Assert.assertEquals
import org.junit.Test

class OverlayMotionTest {
    private fun offset(pos: Position, p: Float) =
        OverlayMotion.slideOffset(pos, p, edgeX = 50, edgeY = 50, barWidth = 100, barHeight = 400, smallPx = 80)

    @Test
    fun shownPositionIsTheEdgeMargin() {
        assertEquals(50 to 0, offset(Position.RIGHT, 1f))
        assertEquals(50 to 50, offset(Position.TOP_RIGHT, 1f))
        assertEquals(0 to 0, offset(Position.CENTER, 1f))
    }

    @Test
    fun sideBarStartsFullyOffScreen() {
        // x is measured inward from the right edge: -width means just beyond it.
        assertEquals(-100 to 0, offset(Position.RIGHT, 0f))
        assertEquals(-100 to 0, offset(Position.LEFT, 0f))
    }

    @Test
    fun cornerBarSlidesVertically() {
        assertEquals(50 to -400, offset(Position.TOP_RIGHT, 0f))
        assertEquals(50 to -400, offset(Position.BOTTOM_LEFT, 0f))
        assertEquals(50 to -175, offset(Position.TOP_LEFT, 0.5f))
    }

    @Test
    fun centredAxisMovesASmallAmount() {
        assertEquals(0 to 80, offset(Position.CENTER, 0f))
        assertEquals(0 to -400, offset(Position.TOP_CENTER, 0f))
    }

    @Test
    fun motionStylesBecomeOpaqueEarly() {
        assertEquals(1f, OverlayMotion.alpha(Animation.SLIDE, 0.5f), 1e-4f)
        assertEquals(0.5f, OverlayMotion.alpha(Animation.FADE, 0.5f), 1e-4f)
        assertEquals(1f, OverlayMotion.alpha(Animation.NONE, 0f), 1e-4f)
    }

    @Test
    fun scaleGrowsFromSixtyPercent() {
        assertEquals(0.6f, OverlayMotion.scale(Animation.SCALE, 0f), 1e-4f)
        assertEquals(1f, OverlayMotion.scale(Animation.SCALE, 1f), 1e-4f)
        assertEquals(1f, OverlayMotion.scale(Animation.SLIDE, 0f), 1e-4f)
    }

    @Test
    fun topBarClearsTheStatusBar() {
        // edgeY includes the status bar height: the shown position is below it,
        // and the slide starts just above the top of the screen.
        val (x, y) = OverlayMotion.slideOffset(Position.TOP_CENTER, 1f, 50, 140, 300, 60, 80)
        assertEquals(0 to 140, x to y)
        assertEquals(0 to -60, OverlayMotion.slideOffset(Position.TOP_CENTER, 0f, 50, 140, 300, 60, 80))
    }
}
