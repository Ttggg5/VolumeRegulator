package com.volumeregulator

import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader
import android.content.res.Configuration
import android.os.Build
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The volume bar, drawn on a Canvas in one of three styles (card, minimal, vertical).
 * Value changes animate smoothly; the fill and percentage follow the animated value.
 */
class VolumeBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var settings: OverlaySettings = OverlaySettings()
        set(value) {
            field = value
            applyColors()
            requestLayout()
            invalidate()
        }

    /**
     * True when hosted in its own overlay window: no outer shadow margin, so the
     * window (and its background blur) matches the visible shape exactly.
     */
    var inWindow: Boolean = false
        set(value) {
            field = value
            applyColors()
            requestLayout()
        }

    /** True when the window behind is really blurred (cross-window blur available). */
    var realBlur: Boolean = false
        set(value) {
            field = value
            applyColors()
            invalidate()
        }

    /**
     * Transition scale of the whole bar (overlay "scale" animation). The view measures
     * and draws itself this much smaller, so its window, and the blur, shrink with it.
     */
    var animScale: Float = 1f
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
            invalidate()
        }

    /** Fill fraction currently drawn (animated towards [target]). */
    private var shown = 0f
    private var target = 0f
    private var detail: String = ""
    private val animator = FrameAnimator()

    private val density = resources.displayMetrics.density
    private val scaledDensity get() = density * resources.configuration.fontScale
    private val k get() = settings.scale / 100f
    private fun dp(v: Float) = v * density * k
    private fun sp(v: Float) = v * scaledDensity * k

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val iconStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val detailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    private val rect = RectF()   // scratch rect for tracks
    private val bounds = RectF() // content box inside the shadow margin
    private val path = Path()
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var light = false

    init {
        // Software layer so shadows and the glow blur render.
        setLayerType(LAYER_TYPE_SOFTWARE, null)
        applyColors()
    }

    /**
     * Shows [level] of [maxLevel]. [detailText] is the optional second line
     * (system step and extra attenuation).
     */
    fun setValue(level: Int, maxLevel: Int, detailText: String, animate: Boolean = true) {
        detail = detailText
        val newTarget = if (maxLevel <= 0) 0f else (level.toFloat() / maxLevel).coerceIn(0f, 1f)
        target = newTarget
        animator.cancel()
        if (!animate || !isAttachedToWindow) {
            shown = newTarget
            invalidate()
            return
        }
        animator.start(shown, newTarget, VALUE_ANIMATION_MS, DecelerateInterpolator(), onUpdate = {
            shown = it
            invalidate()
        })
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        shown = target
        super.onDetachedFromWindow()
    }

    /** Whether the bar uses the light theme right now. */
    fun isLight(): Boolean = when (settings.theme) {
        OverlaySettings.Theme.LIGHT -> true
        OverlaySettings.Theme.DARK -> false
        OverlaySettings.Theme.SYSTEM ->
            (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) != Configuration.UI_MODE_NIGHT_YES
    }

    /** Accent colour: the system (Material You) accent when chosen and available. */
    fun accentColor(): Int {
        val s = settings
        if (s.useSystemColor && Build.VERSION.SDK_INT >= 31) {
            return context.getColor(
                if (isLight()) android.R.color.system_accent1_600 else android.R.color.system_accent1_200
            )
        }
        val c = s.paletteColor
        // Pastel palette colours are too faint on a light background: darken them.
        return if (isLight()) blend(c, Color.BLACK, 0.35f) else c
    }

    private fun applyColors() {
        light = isLight()
        val accent = accentColor()
        val glass = settings.glass != OverlaySettings.Glass.OFF
        var alphaPct = settings.backgroundAlpha / 100f
        if (glass && realBlur) alphaPct *= 0.6f // the blur already separates the bar from the content
        val alpha = (alphaPct * 255).roundToInt()
        val (r, g, b) = if (light) Triple(0xF8, 0xF9, 0xFA) else Triple(0x20, 0x21, 0x24)
        bgPaint.color = Color.argb(alpha, r, g, b)
        if (inWindow) bgPaint.clearShadowLayer()
        else bgPaint.setShadowLayer(SHADOW_DP * density, 0f, 2 * density, Color.argb(alpha / 2, 0, 0, 0))
        val fg = if (light) 0xFF202124.toInt() else Color.WHITE
        trackPaint.color = if (light) Color.argb(0x26, 0, 0, 0) else Color.argb(0x40, 0xFF, 0xFF, 0xFF)
        fillPaint.color = accent
        glowPaint.color = accent
        glowPaint.maskFilter = BlurMaskFilter(6 * density, BlurMaskFilter.Blur.NORMAL)
        iconPaint.color = fg
        iconStroke.color = fg
        textPaint.color = fg
        detailPaint.color = if (light) Color.argb(0xB3, 0x20, 0x21, 0x24) else Color.argb(0xB3, 0xFF, 0xFF, 0xFF)
        borderPaint.color = if (light) Color.argb(0x1F, 0, 0, 0) else Color.argb(0x2E, 0xFF, 0xFF, 0xFF)
        borderPaint.strokeWidth = density
    }

    /** Corner radius of the visible shape, for the overlay window background / blur. */
    fun cornerRadiusPx(): Float = when (settings.style) {
        OverlaySettings.Style.CARD -> dp(22f)
        OverlaySettings.Style.MINIMAL -> if (settings.showDetail) dp(18f) else dp(16f)
        OverlaySettings.Style.VERTICAL -> dp(30f)
    }

    /** Draws the background shape, plus the glass border and highlight when enabled. */
    private fun drawBackground(canvas: Canvas, box: RectF, radius: Float) {
        canvas.drawRoundRect(box, radius, radius, bgPaint)
        if (settings.glass == OverlaySettings.Glass.OFF) return
        val top = if (light) Color.argb(0x40, 0xFF, 0xFF, 0xFF) else Color.argb(0x1A, 0xFF, 0xFF, 0xFF)
        highlightPaint.shader = LinearGradient(
            0f, box.top, 0f, box.top + box.height() * 0.6f,
            top, Color.TRANSPARENT, Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(box, radius, radius, highlightPaint)
        val inset = borderPaint.strokeWidth / 2
        rect.set(box.left + inset, box.top + inset, box.right - inset, box.bottom - inset)
        canvas.drawRoundRect(rect, radius - inset, radius - inset, borderPaint)
    }

    // Outer margin so the shadow / glow is not clipped (none inside an overlay window).
    private val margin get() = if (inWindow) 0f else SHADOW_DP * density * 1.5f

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val s = settings
        val (w, h) = when (s.style) {
            OverlaySettings.Style.CARD ->
                dp(320f) to dp(if (s.showDetail) 76f else 60f)
            OverlaySettings.Style.MINIMAL ->
                dp(260f) to dp(if (s.showDetail) 52f else 32f)
            OverlaySettings.Style.VERTICAL ->
                dp(60f) to dp(240f)
        }
        // Shrink (the track gets shorter) rather than overflow narrow phone screens.
        var width = (w + 2 * margin).roundToInt()
        if (MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED) {
            width = minOf(width, MeasureSpec.getSize(widthMeasureSpec))
        }
        var height = (h + 2 * margin).roundToInt()
        if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
            height = minOf(height, MeasureSpec.getSize(heightMeasureSpec))
        }
        setMeasuredDimension((width * animScale).roundToInt(), (height * animScale).roundToInt())
    }

    override fun onDraw(canvas: Canvas) {
        val m = margin
        val s = animScale.coerceAtLeast(0.01f)
        canvas.save()
        canvas.scale(s, s)
        // Draw at full size; the canvas scale shrinks it into the animated bounds.
        bounds.set(m, m, width / s - m, height / s - m)
        when (settings.style) {
            OverlaySettings.Style.CARD -> drawCard(canvas, bounds)
            OverlaySettings.Style.MINIMAL -> drawMinimal(canvas, bounds)
            OverlaySettings.Style.VERTICAL -> drawVertical(canvas, bounds)
        }
        canvas.restore()
    }

    private fun percentText(): String = String.format(Locale.US, "%d%%", (shown * 100).roundToInt())

    private fun drawCard(canvas: Canvas, box: RectF) {
        val s = settings
        drawBackground(canvas, box, cornerRadiusPx())

        val padH = dp(20f)
        val rowCenterY = if (s.showDetail) box.top + dp(30f) else box.centerY()
        var left = box.left + padH
        var right = box.right - padH

        if (s.showIcon) {
            val size = dp(24f)
            drawSpeaker(canvas, left, rowCenterY - size / 2, size)
            left += size + dp(14f)
        }
        if (s.showPercent) {
            textPaint.textSize = sp(16f)
            textPaint.textAlign = Paint.Align.RIGHT
            val textW = textPaint.measureText("100%")
            canvas.drawText(percentText(), right, baseline(textPaint, rowCenterY), textPaint)
            right -= textW + dp(14f)
        }
        drawHorizontalTrack(canvas, left, right, rowCenterY, dp(6f), glow = false)

        if (s.showDetail && detail.isNotEmpty()) {
            detailPaint.textSize = sp(12f)
            detailPaint.textAlign = Paint.Align.LEFT
            canvas.drawText(detail, left, box.bottom - dp(14f), detailPaint)
        }
    }

    private fun drawMinimal(canvas: Canvas, box: RectF) {
        val s = settings
        val withDetail = s.showDetail && detail.isNotEmpty()
        drawBackground(canvas, box, cornerRadiusPx())

        // Bar row (and the detail line below it, inside the same pill).
        val cy = if (withDetail) box.top + dp(17f) else box.centerY()
        var left = box.left + dp(14f)
        var right = box.right - dp(14f)
        if (s.showIcon) {
            val size = dp(16f)
            drawSpeaker(canvas, left, cy - size / 2, size)
            left += size + dp(10f)
        }
        if (s.showPercent) {
            textPaint.textSize = sp(12f)
            textPaint.textAlign = Paint.Align.RIGHT
            val textW = textPaint.measureText("100%")
            canvas.drawText(percentText(), right, baseline(textPaint, cy), textPaint)
            right -= textW + dp(10f)
        }
        drawHorizontalTrack(canvas, left, right, cy, dp(4f), glow = true)

        if (withDetail) {
            detailPaint.textSize = sp(11f)
            detailPaint.textAlign = Paint.Align.LEFT
            canvas.drawText(detail, left, box.bottom - dp(10f), detailPaint)
        }
    }

    private fun drawVertical(canvas: Canvas, box: RectF) {
        val s = settings
        drawBackground(canvas, box, cornerRadiusPx())

        var top = box.top + dp(18f)
        var bottom = box.bottom - dp(18f)
        if (s.showPercent) {
            textPaint.textSize = sp(13f)
            textPaint.textAlign = Paint.Align.CENTER
            canvas.drawText(percentText(), box.centerX(), baseline(textPaint, top + dp(8f)), textPaint)
            top += dp(26f)
        }
        if (s.showIcon) {
            val size = dp(22f)
            drawSpeaker(canvas, box.centerX() - size / 2, bottom - size, size)
            bottom -= size + dp(12f)
        }
        val w = dp(8f)
        val cx = box.centerX()
        rect.set(cx - w / 2, top, cx + w / 2, bottom)
        canvas.drawRoundRect(rect, w / 2, w / 2, trackPaint)
        if (shown > 0f) {
            val fillTop = bottom - (bottom - top) * shown
            rect.set(cx - w / 2, minOf(fillTop, bottom - w), cx + w / 2, bottom)
            canvas.drawRoundRect(rect, w / 2, w / 2, fillPaint)
        }
    }

    private fun drawHorizontalTrack(canvas: Canvas, left: Float, right: Float, cy: Float, h: Float, glow: Boolean) {
        if (right <= left) return
        rect.set(left, cy - h / 2, right, cy + h / 2)
        canvas.drawRoundRect(rect, h / 2, h / 2, trackPaint)
        if (shown <= 0f) return
        val fillRight = left + (right - left) * shown
        rect.set(left, cy - h / 2, maxOf(fillRight, left + h), cy + h / 2)
        if (glow) canvas.drawRoundRect(rect, h / 2, h / 2, glowPaint)
        canvas.drawRoundRect(rect, h / 2, h / 2, fillPaint)
    }

    /** Speaker icon with 0–2 sound waves, or a slash when muted. */
    private fun drawSpeaker(canvas: Canvas, x: Float, y: Float, size: Float) {
        val u = size / 24f
        path.reset()
        path.moveTo(x + 3 * u, y + 9 * u)
        path.lineTo(x + 7 * u, y + 9 * u)
        path.lineTo(x + 12 * u, y + 4 * u)
        path.lineTo(x + 12 * u, y + 20 * u)
        path.lineTo(x + 7 * u, y + 15 * u)
        path.lineTo(x + 3 * u, y + 15 * u)
        path.close()
        canvas.drawPath(path, iconPaint)

        iconStroke.strokeWidth = 2 * u
        val cy = y + 12 * u
        if (target <= 0f) {
            canvas.drawLine(x + 16 * u, cy - 4 * u, x + 22 * u, cy + 4 * u, iconStroke)
            canvas.drawLine(x + 22 * u, cy - 4 * u, x + 16 * u, cy + 4 * u, iconStroke)
            return
        }
        rect.set(x + 9 * u, cy - 5 * u, x + 19 * u, cy + 5 * u)
        canvas.drawArc(rect, -50f, 100f, false, iconStroke)
        if (shown >= 0.5f) {
            rect.set(x + 7 * u, cy - 9 * u, x + 23 * u, cy + 9 * u)
            canvas.drawArc(rect, -50f, 100f, false, iconStroke)
        }
    }

    private fun baseline(paint: Paint, centerY: Float): Float =
        centerY - (paint.descent() + paint.ascent()) / 2

    companion object {
        private const val SHADOW_DP = 8f

        private fun blend(from: Int, to: Int, t: Float): Int = Color.rgb(
            (Color.red(from) + (Color.red(to) - Color.red(from)) * t).roundToInt(),
            (Color.green(from) + (Color.green(to) - Color.green(from)) * t).roundToInt(),
            (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t).roundToInt(),
        )
        private const val VALUE_ANIMATION_MS = 180L
    }
}
