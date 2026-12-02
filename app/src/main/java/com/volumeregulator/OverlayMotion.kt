package com.volumeregulator

import kotlin.math.min
import kotlin.math.roundToInt

/** Pure maths of the overlay window transitions (unit tested). */
object OverlayMotion {
    const val SCALE_FROM = 0.6f

    /**
     * Window offset (LayoutParams x / y, relative to the gravity edge) at progress
     * [p] (0 = hidden, 1 = shown). A bar anchored to an edge slides in from fully
     * off-screen beyond that edge; a centred axis moves by [smallPx].
     */
    fun slideOffset(
        position: OverlaySettings.Position,
        p: Float,
        edgeX: Int,
        edgeY: Int,
        barWidth: Int,
        barHeight: Int,
        smallPx: Int,
    ): Pair<Int, Int> {
        var x = if (position.horizontal == 0) 0 else edgeX
        var y = if (position.vertical == 0) 0 else edgeY
        val rest = 1 - p
        val (dx, dy) = position.slideFrom
        if (dx != 0) {
            x = if (position.horizontal == 0) x + (dx * smallPx * rest).roundToInt()
            else x - ((edgeX + barWidth) * rest).roundToInt()
        }
        if (dy != 0) {
            y = if (position.vertical == 0) y + (dy * smallPx * rest).roundToInt()
            else y - ((edgeY + barHeight) * rest).roundToInt()
        }
        return x to y
    }

    /** Window alpha: motion styles become opaque early so the movement is what you see. */
    fun alpha(animation: OverlaySettings.Animation, p: Float): Float = when (animation) {
        OverlaySettings.Animation.NONE -> 1f
        OverlaySettings.Animation.FADE -> p
        OverlaySettings.Animation.SLIDE -> min(1f, p / 0.4f)
        OverlaySettings.Animation.SCALE -> min(1f, p / 0.5f)
    }

    fun scale(animation: OverlaySettings.Animation, p: Float): Float =
        if (animation == OverlaySettings.Animation.SCALE) SCALE_FROM + (1 - SCALE_FROM) * p else 1f
}
