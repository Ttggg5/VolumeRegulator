package com.volumeregulator

import android.view.View
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator

/**
 * Enter / exit transitions of the volume bar view (used by the settings previews;
 * the overlay window animates itself in [VolumeOverlay]).
 */
object BarAnimations {
    private const val SLIDE_DP = 48f
    private const val SCALE_FROM = 0.85f

    private fun animatorOf(view: View): FrameAnimator =
        (view.getTag(R.id.bar_animator) as? FrameAnimator) ?: FrameAnimator().also { view.setTag(R.id.bar_animator, it) }

    private fun duration(s: OverlaySettings) =
        if (s.animation == OverlaySettings.Animation.NONE) 0L else s.speed.durationMs

    /** Applies transition progress p (0 = hidden, 1 = shown) to the view. */
    private fun applyProgress(view: View, s: OverlaySettings, p: Float) {
        val d = SLIDE_DP * view.resources.displayMetrics.density
        val (dx, dy) = s.position.slideFrom
        val anim = s.animation
        view.alpha = if (anim == OverlaySettings.Animation.NONE) 1f else p
        view.translationX = if (anim == OverlaySettings.Animation.SLIDE) dx * d * (1 - p) else 0f
        view.translationY = if (anim == OverlaySettings.Animation.SLIDE) dy * d * (1 - p) else 0f
        val scale = if (anim == OverlaySettings.Animation.SCALE) SCALE_FROM + (1 - SCALE_FROM) * p else 1f
        view.scaleX = scale
        view.scaleY = scale
    }

    private fun progressOf(view: View): Float = (view.getTag(R.id.bar_progress) as? Float) ?: 1f

    private fun setProgress(view: View, s: OverlaySettings, p: Float) {
        view.setTag(R.id.bar_progress, p)
        applyProgress(view, s, p)
    }

    /** Puts [view] in the state the enter animation starts from. */
    fun setHidden(view: View, s: OverlaySettings) {
        cancel(view)
        setProgress(view, s, 0f)
    }

    /** Shows [view] immediately. */
    fun setShown(view: View, s: OverlaySettings) {
        cancel(view)
        setProgress(view, s, 1f)
    }

    fun cancel(view: View) = animatorOf(view).cancel()

    /** Animates [view] to fully visible, from wherever it currently is. */
    fun animateIn(view: View, s: OverlaySettings, onEnd: (() -> Unit)? = null) {
        animatorOf(view).start(progressOf(view), 1f, duration(s), DecelerateInterpolator(),
            onUpdate = { setProgress(view, s, it) }, onEnd = onEnd)
    }

    /** Animates [view] to the hidden state, then calls [onEnd]. */
    fun animateOut(view: View, s: OverlaySettings, onEnd: () -> Unit) {
        animatorOf(view).start(progressOf(view), 0f, duration(s), AccelerateInterpolator(),
            onUpdate = { setProgress(view, s, it) }, onEnd = onEnd)
    }
}
