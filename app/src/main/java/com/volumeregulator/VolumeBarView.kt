package com.volumeregulator

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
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

    /** Fill fraction currently drawn (animated towards [target]). */
    private var shown = 0f
    private var target = 0f
    private var detail: String = ""
    private var animator: ValueAnimator? = null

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
    private val pillRect = RectF()
    private val path = Path()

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
        animator?.cancel()
        if (!animate || !isAttachedToWindow) {
            shown = newTarget
            invalidate()
            return
        }
        animator = ValueAnimator.ofFloat(shown, newTarget).apply {
            duration = VALUE_ANIMATION_MS
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                shown = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        shown = target
        super.onDetachedFromWindow()
    }

    private fun applyColors() {
        val accent = settings.accentColor
        val alpha = (settings.backgroundAlpha / 100f * 255).roundToInt()
        bgPaint.color = Color.argb(alpha, 0x20, 0x21, 0x24)
        bgPaint.setShadowLayer(SHADOW_DP * density, 0f, 2 * density, Color.argb(alpha / 2, 0, 0, 0))
        trackPaint.color = Color.argb(0x40, 0xFF, 0xFF, 0xFF)
        fillPaint.color = accent
        glowPaint.color = accent
        glowPaint.maskFilter = BlurMaskFilter(6 * density, BlurMaskFilter.Blur.NORMAL)
        iconPaint.color = Color.WHITE
        iconStroke.color = Color.WHITE
        textPaint.color = Color.WHITE
        detailPaint.color = Color.argb(0xB3, 0xFF, 0xFF, 0xFF)
    }

    // Outer margin so the shadow / glow is not clipped.
    private val margin get() = SHADOW_DP * density * 1.5f

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val s = settings
        val (w, h) = when (s.style) {
            OverlaySettings.Style.CARD ->
                dp(320f) to dp(if (s.showDetail) 76f else 60f)
            OverlaySettings.Style.MINIMAL ->
                dp(260f) to dp(if (s.showDetail) 50f else 32f)
            OverlaySettings.Style.VERTICAL ->
                dp(60f) to dp(240f)
        }
        // Shrink (the track gets shorter) rather than overflow narrow phone screens.
        var width = (w + 2 * margin).roundToInt()
        if (MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED) {
            width = minOf(width, MeasureSpec.getSize(widthMeasureSpec))
        }
        setMeasuredDimension(width, (h + 2 * margin).roundToInt())
    }

    override fun onDraw(canvas: Canvas) {
        val m = margin
        bounds.set(m, m, width - m, height - m)
        when (settings.style) {
            OverlaySettings.Style.CARD -> drawCard(canvas, bounds)
            OverlaySettings.Style.MINIMAL -> drawMinimal(canvas, bounds)
            OverlaySettings.Style.VERTICAL -> drawVertical(canvas, bounds)
        }
    }

    private fun percentText(): String = String.format(Locale.US, "%d%%", (shown * 100).roundToInt())

    private fun drawCard(canvas: Canvas, box: RectF) {
        val s = settings
        canvas.drawRoundRect(box, dp(22f), dp(22f), bgPaint)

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
        val pill = pillRect.apply { set(box.left, box.top, box.right, box.top + dp(32f)) }
        canvas.drawRoundRect(pill, pill.height() / 2, pill.height() / 2, bgPaint)

        val cy = pill.centerY()
        var left = pill.left + dp(14f)
        var right = pill.right - dp(14f)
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

        if (s.showDetail && detail.isNotEmpty()) {
            detailPaint.textSize = sp(11f)
            detailPaint.textAlign = Paint.Align.CENTER
            detailPaint.setShadowLayer(3 * density, 0f, density, Color.BLACK)
            canvas.drawText(detail, pill.centerX(), box.bottom - dp(3f), detailPaint)
            detailPaint.clearShadowLayer()
        }
    }

    private fun drawVertical(canvas: Canvas, box: RectF) {
        val s = settings
        canvas.drawRoundRect(box, box.width() / 2, box.width() / 2, bgPaint)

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
        private const val VALUE_ANIMATION_MS = 180L
    }
}
