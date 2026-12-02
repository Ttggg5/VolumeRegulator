package com.volumeregulator

import android.os.Handler
import android.os.Looper

/**
 * Plays a demo of the volume bar inside a settings screen: enter animation, a few
 * volume steps, the display time, the exit animation, then back to a static bar.
 */
class PreviewPlayer(private val bar: VolumeBarView) {
    private val handler = Handler(Looper.getMainLooper())
    private var level = START

    /** Shows the static preview value. */
    fun reset() {
        handler.removeCallbacksAndMessages(null)
        level = START
        bar.setValue(level, MAX, detail(), animate = false)
        BarAnimations.setShown(bar, bar.settings)
    }

    fun play(settings: OverlaySettings) {
        reset()
        BarAnimations.setHidden(bar, settings)
        BarAnimations.animateIn(bar, settings)
        var t = settings.speed.durationMs + 200
        repeat(STEPS) {
            handler.postDelayed({
                level += 3
                bar.setValue(level, MAX, detail())
            }, t)
            t += 220
        }
        handler.postDelayed({
            BarAnimations.animateOut(bar, settings) {
                handler.postDelayed({
                    level = START
                    bar.setValue(level, MAX, detail(), animate = false)
                    BarAnimations.setHidden(bar, settings)
                    BarAnimations.animateIn(bar, settings)
                }, 500)
            }
        }, t + settings.durationMs)
    }

    fun stop() = reset()

    private fun detail(): String {
        val sub = 5
        val index = (level + sub - 1) / sub
        val gain = -6f * (index * sub - level) / sub
        return VolumeOverlay.detailText(bar.context, VolumeEngine.Output(index, gain))
    }

    companion object {
        const val MAX = 75
        const val START = 40
        private const val STEPS = 4
    }
}
