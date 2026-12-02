package com.volumeregulator

import android.view.View
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator

/** Enter / exit transitions of the volume bar, shared by the overlay and the preview. */
object BarAnimations {
    private const val SLIDE_DP = 48f
    private const val SCALE_FROM = 0.85f

    private fun duration(s: OverlaySettings) =
        if (s.animation == OverlaySettings.Animation.NONE) 0L else s.speed.durationMs

    /** Puts [view] in the state the enter animation starts from. */
    fun setHidden(view: View, s: OverlaySettings) {
        val d = SLIDE_DP * view.resources.displayMetrics.density
        val (dx, dy) = s.position.slideFrom
        view.alpha = if (s.animation == OverlaySettings.Animation.NONE) 1f else 0f
        view.translationX = if (s.animation == OverlaySettings.Animation.SLIDE) dx * d else 0f
        view.translationY = if (s.animation == OverlaySettings.Animation.SLIDE) dy * d else 0f
        val scale = if (s.animation == OverlaySettings.Animation.SCALE) SCALE_FROM else 1f
        view.scaleX = scale
        view.scaleY = scale
    }

    /** Animates [view] to fully visible, from wherever it currently is. */
    fun animateIn(view: View, s: OverlaySettings, onEnd: (() -> Unit)? = null) {
        view.animate().cancel()
        val anim = view.animate()
            .setDuration(duration(s))
            .setInterpolator(DecelerateInterpolator())
            .alpha(1f).translationX(0f).translationY(0f).scaleX(1f).scaleY(1f)
        if (onEnd != null) anim.withEndAction(onEnd)
        anim.start()
    }

    /** Animates [view] to the hidden state, then calls [onEnd]. */
    fun animateOut(view: View, s: OverlaySettings, onEnd: () -> Unit) {
        view.animate().cancel()
        val d = SLIDE_DP * view.resources.displayMetrics.density
        val (dx, dy) = s.position.slideFrom
        val anim = view.animate()
            .setDuration(duration(s))
            .setInterpolator(AccelerateInterpolator())
        when (s.animation) {
            OverlaySettings.Animation.SLIDE -> anim.alpha(0f).translationX(dx * d).translationY(dy * d)
            OverlaySettings.Animation.FADE -> anim.alpha(0f)
            OverlaySettings.Animation.SCALE -> anim.alpha(0f).scaleX(SCALE_FROM).scaleY(SCALE_FROM)
            OverlaySettings.Animation.NONE -> anim.alpha(1f)
        }
        anim.withEndAction(onEnd).start()
    }
}
