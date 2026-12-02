package com.volumeregulator

import com.volumeregulator.OverlaySettings.Position
import com.volumeregulator.OverlaySettings.Style

/** Display names and sensible positions of the bar styles (shared by phone and TV UIs). */
object StyleNames {
    fun of(style: Style): String = when (style) {
        Style.CARD -> "圓角卡片"
        Style.MINIMAL -> "簡約細條"
        Style.VERTICAL -> "垂直條"
        Style.SEGMENTED -> "分段格"
        Style.RING -> "圓環"
        Style.ISLAND -> "膠囊島"
        Style.BIG_NUMBER -> "大數字"
    }

    /**
     * Position after switching from [old] to [new]: the vertical bar goes to a side
     * edge and the island to the top centre; leaving the vertical bar's side slot
     * moves a horizontal style to the top corner on that side.
     */
    fun positionFor(old: Style, new: Style, current: Position): Position = when {
        new == Style.VERTICAL -> if (current.horizontal < 0) Position.LEFT else Position.RIGHT
        new == Style.ISLAND -> Position.TOP_CENTER
        old == Style.VERTICAL && current == Position.LEFT -> Position.TOP_LEFT
        old == Style.VERTICAL && current == Position.RIGHT -> Position.TOP_RIGHT
        else -> current
    }
}
