package com.volumeregulator

import android.app.Dialog
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ContextThemeWrapper
import android.view.View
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
    private var blurMethod = BlurMethod.NONE
    private val background = GradientDrawable().apply { setColor(0x01000000) }
    private var slideSize: Pair<Int, Int>? = null

    /** Transition progress: 0 = hidden, 1 = fully shown. */
    private var progress = 0f
    private val animator = FrameAnimator()
    private var exiting = false

    fun show(level: Int, maxLevel: Int, output: VolumeEngine.Output) {
        val newSettings = store.load()
        val changed = newSettings != settings
        settings = newSettings
        if (changed) bar.settings = newSettings
        val method = GlassSupport.method(context, settings)
        val methodChanged = method != blurMethod
        blurMethod = method
        bar.realBlur = method != BlurMethod.NONE
        val detail = detailText(context, output)

        val d = dialog
        if (d == null) {
            bar.setValue(level, maxLevel, detail, animate = false)
            if (!createWindow()) return
            progress = 0f
            applyProgress()
            animateTo(1f)
        } else {
            if (changed || methodChanged) {
            slideSize = null
            configureWindow(d)
        }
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
        animator.cancel()
        dialog?.let { runCatching { it.dismiss() } }
        dialog = null
        (bar.parent as? ViewGroup)?.removeView(bar)
        exiting = false
        progress = 0f
    }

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
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                // Allow the window to start beyond the screen edge for the slide-in.
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        )
        w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        w.setLayout(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        configureWindow(d)
        val shown = runCatching { d.show() }.onSuccess { dialog = d }.isSuccess
        if (shown) applySamsungBlur(d)
        return shown
    }

    /** Applies position, shape and blur from the current settings. */
    private fun configureWindow(d: Dialog) {
        val w = d.window ?: return
        // The background shape defines the blurred area and its rounded corners.
        w.setBackgroundDrawable(background)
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
        if (d.isShowing) applySamsungBlur(d)
    }

    /** Samsung's blur is set once per window; the window alpha fades it with the bar. */
    private fun applySamsungBlur(d: Dialog) {
        val decor = d.window?.decorView ?: return
        if (blurMethod == BlurMethod.SAMSUNG) {
            val ok = SamsungBlur.apply(decor, (settings.glass.radiusDp * density).toInt(), bar.cornerRadiusPx())
            if (!ok) {
                blurMethod = BlurMethod.NONE
                bar.realBlur = false
            }
        } else if (SamsungBlur.isSupported) {
            SamsungBlur.apply(decor, 0, 0f)
        }
    }

    private fun animateTo(end: Float) {
        exiting = end == 0f
        slideSize = naturalSize()
        val duration = if (settings.animation == OverlaySettings.Animation.NONE) 0L
        else (settings.speed.durationMs * kotlin.math.abs(end - progress)).toLong()
        animator.start(
            from = progress,
            to = end,
            durationMs = duration,
            interpolator = if (end > progress) DecelerateInterpolator() else AccelerateInterpolator(),
            onUpdate = {
                progress = it
                applyProgress()
            },
            onEnd = { if (end == 0f) removeNow() },
        )
    }

    /** Moves / fades / scales / blurs the window according to [progress]. */
    private fun applyProgress() {
        val d = dialog ?: return
        val w = d.window ?: return
        val p = progress
        val anim = settings.animation

        // Scale: the bar (and so the window and its blurred area) shrinks as a whole.
        val scale = OverlayMotion.scale(anim, p)
        bar.animScale = scale
        background.cornerRadius = bar.cornerRadiusPx() * scale

        // Copy so the window sees a real change on every frame.
        val lp = WindowManager.LayoutParams().apply { copyFrom(w.attributes) }
        val edge = (EDGE_DP * density).toInt()
        if (anim == OverlaySettings.Animation.SLIDE) {
            val (barW, barH) = slideSize ?: naturalSize().also { slideSize = it }
            val (x, y) = OverlayMotion.slideOffset(settings.position, p, edge, barW, barH, (SLIDE_DP * density).toInt())
            lp.x = x
            lp.y = y
        } else {
            lp.x = if (settings.position.horizontal == 0) 0 else edge
            lp.y = if (settings.position.vertical == 0) 0 else edge
        }
        lp.alpha = OverlayMotion.alpha(anim, p)
        w.attributes = lp

        if (Build.VERSION.SDK_INT >= 31) {
            val radius = if (blurMethod == BlurMethod.SYSTEM) (settings.glass.radiusDp * density * p).toInt() else 0
            w.setBackgroundBlurRadius(radius)
        }
        if (blurMethod == BlurMethod.SAMSUNG && anim == OverlaySettings.Animation.SCALE && d.isShowing) {
            SamsungBlur.apply(w.decorView, (settings.glass.radiusDp * density).toInt(), background.cornerRadius)
        }
    }

    /** Full-size bar dimensions (independent of the scale animation). */
    private fun naturalSize(): Pair<Int, Int> {
        val dm = context.resources.displayMetrics
        val saved = bar.animScale
        bar.animScale = 1f
        bar.measure(
            View.MeasureSpec.makeMeasureSpec(dm.widthPixels, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(dm.heightPixels, View.MeasureSpec.AT_MOST),
        )
        val size = bar.measuredWidth to bar.measuredHeight
        bar.animScale = saved
        return size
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
