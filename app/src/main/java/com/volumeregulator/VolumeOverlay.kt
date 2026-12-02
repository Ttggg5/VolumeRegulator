package com.volumeregulator

import android.content.Context
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import java.util.Locale

/**
 * Volume bar drawn over other apps from the accessibility service, with
 * configurable look ([OverlaySettings]) and enter / exit animations.
 */
class VolumeOverlay(private val context: Context) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val store = OverlaySettingsStore(context)
    private val handler = Handler(Looper.getMainLooper())
    private val hideRunnable = Runnable { hide() }
    private val density = context.resources.displayMetrics.density

    private val bar = VolumeBarView(context)
    private var attached = false
    private var exiting = false
    private var settings = OverlaySettings()
    private var params: WindowManager.LayoutParams? = null

    fun show(level: Int, maxLevel: Int, output: VolumeEngine.Output) {
        val newSettings = store.load()
        if (newSettings != settings) {
            settings = newSettings
            bar.settings = newSettings
        }
        val detail = detailText(context, output)

        if (!attached) {
            val lp = layoutParams(settings)
            bar.setValue(level, maxLevel, detail, animate = false)
            val ok = runCatching { windowManager.addView(bar, lp) }.isSuccess
            if (!ok) return
            attached = true
            params = lp
            animateIn(fromHidden = true)
        } else {
            val lp = layoutParams(settings)
            if (params?.gravity != lp.gravity || params?.x != lp.x || params?.y != lp.y) {
                runCatching { windowManager.updateViewLayout(bar, lp) }
                params = lp
            }
            bar.setValue(level, maxLevel, detail, animate = true)
            if (exiting) animateIn(fromHidden = false)
        }
        handler.removeCallbacks(hideRunnable)
        handler.postDelayed(hideRunnable, settings.durationMs.toLong())
    }

    /** Plays the exit animation, then removes the view. */
    fun hide() {
        handler.removeCallbacks(hideRunnable)
        if (!attached || exiting) return
        exiting = true
        BarAnimations.animateOut(bar, settings) { removeNow() }
    }

    /** Removes the view immediately (service shutting down). */
    fun removeNow() {
        handler.removeCallbacks(hideRunnable)
        bar.animate().cancel()
        if (attached) runCatching { windowManager.removeView(bar) }
        attached = false
        exiting = false
    }

    private fun animateIn(fromHidden: Boolean) {
        exiting = false
        if (fromHidden) BarAnimations.setHidden(bar, settings)
        BarAnimations.animateIn(bar, settings)
    }

    private fun layoutParams(s: OverlaySettings): WindowManager.LayoutParams {
        val horizontal = when (s.position.horizontal) {
            -1 -> Gravity.START
            1 -> Gravity.END
            else -> Gravity.CENTER_HORIZONTAL
        }
        val vertical = when (s.position.vertical) {
            -1 -> Gravity.TOP
            1 -> Gravity.BOTTOM
            else -> Gravity.CENTER_VERTICAL
        }
        val edge = (EDGE_DP * density).toInt()
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = horizontal or vertical
            x = if (s.position.horizontal == 0) 0 else edge
            y = if (s.position.vertical == 0) 0 else edge
        }
    }

    companion object {
        private const val EDGE_DP = 24f

        fun detailText(context: Context, output: VolumeEngine.Output): String =
            String.format(
                Locale.US, "%s %d  ·  %+.1f dB",
                context.getString(R.string.system_index), output.systemIndex, output.gainDb,
            )
    }
}
