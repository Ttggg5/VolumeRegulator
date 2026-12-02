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
    private const val EDGE_DP = 16f

    private fun animatorOf(view: View): FrameAnimator =
        (view.getTag(R.id.bar_animator) as? FrameAnimator) ?: FrameAnimator().also { view.setTag(R.id.bar_animator, it) }

    private fun duration(s: OverlaySettings) =
        if (s.animation == OverlaySettings.Animation.NONE) 0L else s.speed.durationMs

    /** Applies transition progress p (0 = hidden, 1 = shown) to the view. */
    /** Same motion as the overlay window ([OverlayMotion]), applied to view properties. */
    private fun applyProgress(view: View, s: OverlaySettings, p: Float) {
        val density = view.resources.displayMetrics.density
        val anim = s.animation
        val pos = s.position
        view.alpha = OverlayMotion.alpha(anim, p)
        if (anim == OverlaySettings.Animation.SLIDE) {
            // Slide in from beyond the edge of the preview area (it clips like the screen).
            val (dx, dy) = pos.slideFrom
            val edge = EDGE_DP * density
            val small = SLIDE_DP * density
            view.translationX = when {
                dx == 0 -> 0f
                pos.horizontal == 0 -> dx * small * (1 - p)
                else -> dx * (edge + view.width) * (1 - p)
            }
            view.translationY = when {
                dy == 0 -> 0f
                pos.vertical == 0 -> dy * small * (1 - p)
                else -> dy * (edge + view.height) * (1 - p)
            }
        } else {
            view.translationX = 0f
            view.translationY = 0f
        }
        val scale = OverlayMotion.scale(anim, p)
        // Grow from the anchored corner / edge, like the overlay window.
        view.pivotX = when (pos.horizontal) { -1 -> 0f; 1 -> view.width.toFloat(); else -> view.width / 2f }
        view.pivotY = when (pos.vertical) { -1 -> 0f; 1 -> view.height.toFloat(); else -> view.height / 2f }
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
