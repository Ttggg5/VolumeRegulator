package com.volumeregulator

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import java.util.Locale

/** Small volume bar drawn over other apps from the accessibility service. */
class VolumeOverlay(private val context: Context) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val hideRunnable = Runnable { hide() }

    private val density = context.resources.displayMetrics.density
    private fun dp(v: Int) = (v * density).toInt()

    private val label = TextView(context).apply {
        setTextColor(Color.WHITE)
        textSize = 18f
    }
    private val detail = TextView(context).apply {
        setTextColor(Color.LTGRAY)
        textSize = 12f
    }
    private val bar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
        layoutParams = LinearLayout.LayoutParams(dp(260), dp(10)).apply { topMargin = dp(8) }
    }
    private val root = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(14), dp(20), dp(14))
        background = GradientDrawable().apply {
            setColor(0xDD202124.toInt())
            cornerRadius = dp(16).toFloat()
        }
        addView(label)
        addView(bar)
        addView(detail)
    }
    private var attached = false

    fun show(level: Int, maxLevel: Int, output: VolumeEngine.Output) {
        bar.max = maxLevel
        bar.progress = level
        val percent = if (maxLevel == 0) 0f else level * 100f / maxLevel
        label.text = context.getString(R.string.overlay_volume, level, maxLevel)
        detail.text = String.format(
            Locale.US, "%.1f%%  ·  %s %d  ·  %+.1f dB",
            percent, context.getString(R.string.system_index), output.systemIndex, output.gainDb,
        )
        if (!attached) {
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.END
                x = dp(32)
                y = dp(32)
            }
            runCatching { windowManager.addView(root, params) }.onSuccess { attached = true }
        }
        handler.removeCallbacks(hideRunnable)
        handler.postDelayed(hideRunnable, 2000)
    }

    fun hide() {
        handler.removeCallbacks(hideRunnable)
        if (attached) {
            runCatching { windowManager.removeView(root) }
            attached = false
        }
    }
}
