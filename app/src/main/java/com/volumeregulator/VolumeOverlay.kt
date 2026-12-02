package com.volumeregulator

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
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
 *
 * The window is created once and kept: hiding only makes it transparent and
 * untouchable. A watchdog checks after every entrance that the bar was really drawn
 * and rebuilds the window if not.
 *
 * [onDrag] receives the new fine level while the user drags the bar.
 */
class VolumeOverlay(private val context: Context, private val onDrag: ((Int) -> Unit)? = null) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val store = OverlaySettingsStore(context)
    private val handler = Handler(Looper.getMainLooper())
    private val hideRunnable = Runnable { hide() }
    private val watchdogRunnable = Runnable { checkDrawn() }
    private val density = context.resources.displayMetrics.density
    private val themed = ContextThemeWrapper(context, R.style.OverlayWindow)

    private val bar = VolumeBarView(themed).apply {
        inWindow = true
        visibility = View.INVISIBLE
    }
    private var dialog: Dialog? = null
    private var settings = OverlaySettings()
    private var blurMethod = BlurMethod.NONE
    private val background = GradientDrawable().apply { setColor(0x01000000) }
    private var slideSize: Pair<Int, Int>? = null

    /** Transition progress: 0 = hidden, 1 = fully shown. */
    private var progress = 0f
    private val animator = FrameAnimator()
    private var exiting = false
    private var visible = false
    private var shownAt = 0L
    private var retried = false

    // Last values shown (for the watchdog retry and dragging).
    private var lastLevel = 0
    private var lastMax = 1
    private var lastOutput = VolumeEngine.Output(0, 0f)
    private var lastSegments = 0

    // Dragging.
    private var dragging = false
    private var dragStartX = 0f
    private var dragStartY = 0f
    private var dragStartLevel = 0

    init {
        bar.setOnTouchListener { _, e -> onTouch(e) }
    }

    /**
     * Shows or updates the bar. [segments] is the number of system steps (for the
     * segmented style). Returns false if the window could not be shown.
     */
    fun show(level: Int, maxLevel: Int, output: VolumeEngine.Output, segments: Int = 0): Boolean {
        lastLevel = level; lastMax = maxLevel; lastOutput = output; lastSegments = segments
        val newSettings = store.load()
        val changed = newSettings != settings
        settings = newSettings
        if (changed) bar.settings = newSettings
        val method = GlassSupport.method(context, settings)
        val methodChanged = method != blurMethod
        blurMethod = method
        bar.realBlur = method != BlurMethod.NONE
        val detail = detailText(context, output)

        // The system can remove the window behind our back (fold / unfold, display changes).
        val current = dialog
        if (current != null && !windowAlive(current)) {
            Diagnostics.event(context, "window lost, rebuilding")
            dispose()
        }
        val d = dialog ?: createWindow() ?: return false
        if (changed || methodChanged) {
            slideSize = null
            configureWindow(d)
        }

        bar.setValue(level, maxLevel, detail, segments, animate = visible && !exiting)
        if (!visible || exiting) enter(d)
        if (!dragging) {
            handler.removeCallbacks(hideRunnable)
            handler.postDelayed(hideRunnable, settings.durationMs.toLong())
        }
        return true
    }

    /** Plays the exit transition, then hides the (kept) window. */
    fun hide() {
        handler.removeCallbacks(hideRunnable)
        if (!visible || exiting || dragging) return
        exiting = true
        animateTo(0f) { setHidden() }
    }

    /** Closes the window (service shutting down or configuration change). */
    fun removeNow() = dispose()

    private fun enter(d: Dialog) {
        exiting = false
        if (!visible) {
            visible = true
            progress = 0f
            retried = false
            bar.visibility = View.VISIBLE
            updateTouchable(d)
            applySamsungBlur(d)
            applyProgress()
            Diagnostics.event(context, "show ${settings.style} ${settings.animation} level=$lastLevel/$lastMax")
        }
        shownAt = SystemClock.uptimeMillis()
        animateTo(1f, null)
        handler.removeCallbacks(watchdogRunnable)
        handler.postDelayed(watchdogRunnable, settings.speed.durationMs + WATCHDOG_MARGIN_MS)
    }

    private fun setHidden() {
        visible = false
        exiting = false
        progress = 0f
        val d = dialog ?: return
        applyProgress()
        bar.visibility = View.INVISIBLE
        updateTouchable(d)
        if (blurMethod == BlurMethod.SAMSUNG) SamsungBlur.apply(d.window?.decorView ?: return, 0, 0f)
    }

    /** After the entrance: was the bar really drawn? If not, rebuild and show again once. */
    private fun checkDrawn() {
        if (!visible || exiting) return
        val d = dialog
        val alive = d != null && windowAlive(d)
        val drawn = bar.lastDrawUptime >= shownAt
        if (alive && drawn && bar.isShown) return
        Diagnostics.event(context, "watchdog: alive=$alive drawn=$drawn shown=${bar.isShown}, rebuilding")
        if (retried) return
        dispose()
        retried = true
        show(lastLevel, lastMax, lastOutput, lastSegments)
        retried = true
    }

    private fun windowAlive(d: Dialog): Boolean =
        d.isShowing && d.window?.decorView?.isAttachedToWindow == true

    private fun dispose() {
        handler.removeCallbacks(hideRunnable)
        handler.removeCallbacks(watchdogRunnable)
        animator.cancel()
        dialog?.let { runCatching { it.dismiss() } }
        dialog = null
        (bar.parent as? ViewGroup)?.removeView(bar)
        bar.visibility = View.INVISIBLE
        visible = false
        exiting = false
        dragging = false
        progress = 0f
    }

    private fun createWindow(): Dialog? {
        val d = Dialog(themed, R.style.OverlayWindow)
        (bar.parent as? ViewGroup)?.removeView(bar)
        d.setContentView(bar)
        d.setCancelable(false)
        val w = d.window ?: return null
        w.setType(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY)
        w.addFlags(
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                // Touches outside the bar go to the app below.
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                // Allow the window to start beyond the screen edge for the slide-in.
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        )
        w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        w.setLayout(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        configureWindow(d)
        return runCatching { d.show() }
            .map { d }
            .onSuccess { dialog = it; Diagnostics.event(context, "window created") }
            .onFailure { Diagnostics.record(context, "overlay window", it) }
            .getOrNull()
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
        if (visible) {
            updateTouchable(d)
            applySamsungBlur(d)
        }
    }

    /** Touchable only while shown and drag-to-adjust is on. */
    private fun updateTouchable(d: Dialog) {
        val w = d.window ?: return
        if (visible && settings.dragToAdjust && onDrag != null) {
            w.clearFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
        } else {
            w.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
        }
    }

    /** Samsung's blur is set once per appearance; the window alpha fades it with the bar. */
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

    private fun animateTo(end: Float, onDone: (() -> Unit)?) {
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
            onEnd = onDone,
        )
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun onTouch(e: MotionEvent): Boolean {
        val drag = onDrag ?: return false
        if (!visible || !settings.dragToAdjust) return false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragging = true
                dragStartX = e.rawX
                dragStartY = e.rawY
                dragStartLevel = lastLevel
                handler.removeCallbacks(hideRunnable)
                if (exiting) dialog?.let { enter(it) }
            }
            MotionEvent.ACTION_MOVE -> {
                val delta = DragMath.axisDelta(settings.style, e.rawX - dragStartX, e.rawY - dragStartY)
                val length = if (settings.style == OverlaySettings.Style.VERTICAL) bar.height else bar.width
                val level = DragMath.levelFor(dragStartLevel, delta, length.toFloat(), lastMax)
                if (level != lastLevel) {
                    bar.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    drag(level)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false
                handler.removeCallbacks(hideRunnable)
                handler.postDelayed(hideRunnable, settings.durationMs.toLong())
            }
        }
        return true
    }

    /** Moves / fades / scales / blurs the window according to [progress]. */
    private fun applyProgress() {
        val d = dialog ?: return
        val w = d.window ?: return
        if (!d.isShowing) return
        val p = progress
        val anim = settings.animation

        // Scale: the bar (and so the window and its blurred area) shrinks as a whole.
        val scale = OverlayMotion.scale(anim, p)
        bar.animScale = scale
        background.cornerRadius = bar.cornerRadiusPx() * scale

        // Copy so the window sees a real change on every frame.
        val lp = WindowManager.LayoutParams().apply { copyFrom(w.attributes) }
        val (edgeX, edgeY) = edges()
        val (barW, barH) = if (anim == OverlaySettings.Animation.SLIDE) {
            slideSize ?: naturalSize().also { slideSize = it }
        } else 0 to 0
        val (x, y) = OverlayMotion.slideOffset(
            settings.position, if (anim == OverlaySettings.Animation.SLIDE) p else 1f,
            edgeX, edgeY, barW, barH, (SLIDE_DP * density).toInt(),
        )
        lp.x = x
        lp.y = y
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

    /**
     * Distance from the anchored screen edges: a margin plus the status bar,
     * navigation bar and display cutout on that side, so the bar never covers them.
     */
    private fun edges(): Pair<Int, Int> {
        val margin = (EDGE_DP * density).toInt()
        val insets = systemInsets()
        val pos = settings.position
        val x = margin + when (pos.horizontal) { -1 -> insets[0]; 1 -> insets[2]; else -> 0 }
        val y = margin + when (pos.vertical) { -1 -> insets[1]; 1 -> insets[3]; else -> 0 }
        return x to y
    }

    /** Left, top, right, bottom system bar + cutout insets in pixels. */
    @Suppress("DiscouragedApi", "InternalInsetResource")
    private fun systemInsets(): IntArray {
        if (Build.VERSION.SDK_INT >= 30) {
            val i = windowManager.currentWindowMetrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            )
            return intArrayOf(i.left, i.top, i.right, i.bottom)
        }
        val res = context.resources
        fun dimen(name: String): Int {
            val id = res.getIdentifier(name, "dimen", "android")
            return if (id != 0) res.getDimensionPixelSize(id) else 0
        }
        return intArrayOf(0, dimen("status_bar_height"), 0, dimen("navigation_bar_height"))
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
        private const val WATCHDOG_MARGIN_MS = 150L

        fun detailText(context: Context, output: VolumeEngine.Output): String =
            String.format(
                Locale.US, "%s %d  ·  %+.1f dB",
                context.getString(R.string.system_index), output.systemIndex, output.gainDb,
            )
    }
}
