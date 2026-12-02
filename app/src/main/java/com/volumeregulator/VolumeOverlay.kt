package com.volumeregulator

import android.animation.ValueAnimator
import android.app.Dialog
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ContextThemeWrapper
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import java.util.Locale

/**
 * Volume bar shown over other apps from the accessibility service.
 *
 * The bar lives in its own floating window so that, on Android 12+ devices with
 * cross-window blur, the window background can blur the content behind it
 * (frosted glass). Because the blurred area belongs to the window, enter / exit
 * transitions move and fade the window itself rather than the view.
 */
class VolumeOverlay(private val context: Context) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val store = OverlaySettingsStore(context)
    private val handler = Handler(Looper.getMainLooper())
    private val hideRunnable = Runnable { hide() }
    private val density = context.resources.displayMetrics.density
    private val themed = ContextThemeWrapper(context, R.style.OverlayWindow)

    private val bar = VolumeBarView(themed).apply { inWindow = true }
    private var dialog: Dialog? = null
    private var settings = OverlaySettings()

    /** Transition progress: 0 = hidden, 1 = fully shown. */
    private var progress = 0f
    private var animator: ValueAnimator? = null
    private var exiting = false

    fun show(level: Int, maxLevel: Int, output: VolumeEngine.Output) {
        val newSettings = store.load()
        val changed = newSettings != settings
        settings = newSettings
        if (changed) bar.settings = newSettings
        bar.realBlur = blurAvailable()
        val detail = detailText(context, output)

        val d = dialog
        if (d == null) {
            bar.setValue(level, maxLevel, detail, animate = false)
            if (!createWindow()) return
            progress = 0f
            applyProgress()
            animateTo(1f)
        } else {
            if (changed) configureWindow(d)
            bar.setValue(level, maxLevel, detail, animate = true)
            if (exiting) animateTo(1f)
        }
        handler.removeCallbacks(hideRunnable)
        handler.postDelayed(hideRunnable, settings.durationMs.toLong())
    }

    /** Plays the exit transition, then closes the window. */
    fun hide() {
        handler.removeCallbacks(hideRunnable)
        if (dialog == null || exiting) return
        animateTo(0f)
    }

    /** Closes the window immediately (service shutting down). */
    fun removeNow() {
        handler.removeCallbacks(hideRunnable)
        animator?.cancel()
        animator = null
        dialog?.let { runCatching { it.dismiss() } }
        dialog = null
        (bar.parent as? ViewGroup)?.removeView(bar)
        exiting = false
        progress = 0f
    }

    private fun blurAvailable(): Boolean =
        settings.glass != OverlaySettings.Glass.OFF &&
            Build.VERSION.SDK_INT >= 31 && windowManager.isCrossWindowBlurEnabled

    private fun createWindow(): Boolean {
        val d = Dialog(themed, R.style.OverlayWindow)
        (bar.parent as? ViewGroup)?.removeView(bar)
        d.setContentView(bar)
        d.setCancelable(false)
        val w = d.window ?: return false
        w.setType(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY)
        w.addFlags(
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        )
        w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        w.setLayout(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        configureWindow(d)
        return runCatching { d.show() }.onSuccess { dialog = d }.isSuccess
    }

    /** Applies position, shape and blur from the current settings. */
    private fun configureWindow(d: Dialog) {
        val w = d.window ?: return
        // The background shape defines the blurred area and its rounded corners.
        w.setBackgroundDrawable(GradientDrawable().apply {
            cornerRadius = bar.cornerRadiusPx()
            setColor(0x01000000)
        })
        val horizontal = when (settings.position.horizontal) {
            -1 -> Gravity.START
            1 -> Gravity.END
            else -> Gravity.CENTER_HORIZONTAL
        }
        val vertical = when (settings.position.vertical) {
            -1 -> Gravity.TOP
            1 -> Gravity.BOTTOM
            else -> Gravity.CENTER_VERTICAL
        }
        w.setGravity(horizontal or vertical)
        applyProgress()
    }

    private fun animateTo(end: Float) {
        animator?.cancel()
        exiting = end == 0f
        val duration = if (settings.animation == OverlaySettings.Animation.NONE) 0L
        else (settings.speed.durationMs * kotlin.math.abs(end - progress)).toLong()
        animator = ValueAnimator.ofFloat(progress, end).apply {
            this.duration = duration
            interpolator = if (end > progress) DecelerateInterpolator() else AccelerateInterpolator()
            addUpdateListener {
                progress = it.animatedValue as Float
                applyProgress()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: android.animation.Animator) { cancelled = true }
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    if (!cancelled && end == 0f) removeNow()
                }
            })
            start()
        }
    }

    /** Moves / fades / blurs the window according to [progress]. */
    private fun applyProgress() {
        val w = dialog?.window ?: return
        val p = progress
        val anim = settings.animation
        val lp = w.attributes
        val edge = (EDGE_DP * density).toInt()
        val pos = settings.position
        var x = if (pos.horizontal == 0) 0 else edge
        var y = if (pos.vertical == 0) 0 else edge
        if (anim == OverlaySettings.Animation.SLIDE) {
            val offset = (SLIDE_DP * density * (1 - p)).toInt()
            val (dx, dy) = pos.slideFrom
            // For an edge-anchored axis the offset is measured inward from that edge;
            // for a centred axis a positive value moves right / down.
            if (dx != 0) x += if (pos.horizontal == 0) dx * offset else -offset
            if (dy != 0) y += if (pos.vertical == 0) dy * offset else -offset
        }
        lp.x = x
        lp.y = y
        lp.alpha = if (anim == OverlaySettings.Animation.NONE) 1f else p
        w.attributes = lp

        val scale = if (anim == OverlaySettings.Animation.SCALE) 0.92f + 0.08f * p else 1f
        bar.scaleX = scale
        bar.scaleY = scale

        if (Build.VERSION.SDK_INT >= 31) {
            val radius = if (blurAvailable()) (settings.glass.radiusDp * density * p).toInt() else 0
            w.setBackgroundBlurRadius(radius)
        }
    }

    companion object {
        private const val EDGE_DP = 24f
        private const val SLIDE_DP = 48f

        fun detailText(context: Context, output: VolumeEngine.Output): String =
            String.format(
                Locale.US, "%s %d  ·  %+.1f dB",
                context.getString(R.string.system_index), output.systemIndex, output.gainDb,
            )
    }
}
