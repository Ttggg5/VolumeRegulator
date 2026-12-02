package com.volumeregulator

import android.animation.TimeInterpolator
import android.view.Choreographer

/**
 * Minimal frame-driven animator. Unlike ValueAnimator / ViewPropertyAnimator it does
 * not follow the system animator duration scale, so the bar's transitions still
 * play when "Remove animations" (One UI) or an animation scale of 0 is set.
 * The user can still turn motion off in the app ("No animation").
 */
class FrameAnimator {
    private var callback: Choreographer.FrameCallback? = null

    val isRunning: Boolean get() = callback != null

    fun start(
        from: Float,
        to: Float,
        durationMs: Long,
        interpolator: TimeInterpolator,
        onUpdate: (Float) -> Unit,
        onEnd: (() -> Unit)? = null,
    ) {
        cancel()
        if (durationMs <= 0L || from == to) {
            onUpdate(to)
            onEnd?.invoke()
            return
        }
        val choreographer = Choreographer.getInstance()
        var startNanos = -1L
        val cb = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (callback !== this) return
                if (startNanos < 0) startNanos = frameTimeNanos
                val t = ((frameTimeNanos - startNanos) / 1_000_000f / durationMs).coerceIn(0f, 1f)
                onUpdate(from + (to - from) * interpolator.getInterpolation(t))
                if (t < 1f) {
                    choreographer.postFrameCallback(this)
                } else {
                    callback = null
                    onEnd?.invoke()
                }
            }
        }
        callback = cb
        choreographer.postFrameCallback(cb)
    }

    /** Stops without calling onEnd. */
    fun cancel() {
        callback?.let { Choreographer.getInstance().removeFrameCallback(it) }
        callback = null
    }
}
