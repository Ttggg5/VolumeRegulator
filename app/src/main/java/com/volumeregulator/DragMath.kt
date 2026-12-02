package com.volumeregulator

import kotlin.math.roundToInt

/** Drag-to-adjust maths (pure, unit tested). Dragging the bar's full length spans the full range. */
object DragMath {
    fun levelFor(startLevel: Int, deltaPx: Float, lengthPx: Float, maxLevel: Int): Int {
        if (lengthPx <= 0f || maxLevel <= 0) return startLevel.coerceIn(0, maxOf(maxLevel, 0))
        return (startLevel + deltaPx / lengthPx * maxLevel).roundToInt().coerceIn(0, maxLevel)
    }

    /** Movement along the style's axis: right / up is louder. */
    fun axisDelta(style: OverlaySettings.Style, dx: Float, dy: Float): Float = when (style) {
        OverlaySettings.Style.VERTICAL -> -dy
        OverlaySettings.Style.RING, OverlaySettings.Style.BIG_NUMBER -> if (kotlin.math.abs(dx) >= kotlin.math.abs(dy)) dx else -dy
        else -> dx
    }
}
