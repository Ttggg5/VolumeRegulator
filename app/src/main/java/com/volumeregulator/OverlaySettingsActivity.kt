package com.volumeregulator

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import java.util.Locale

/** Lets the user customise the volume bar, with a live, animated preview. */
class OverlaySettingsActivity : Activity() {
    private lateinit var store: OverlaySettingsStore
    private var settings = OverlaySettings()

    private lateinit var previewArea: FrameLayout
    private lateinit var holder: FrameLayout
    private lateinit var preview: VolumeBarView
    private lateinit var player: PreviewPlayer

    private lateinit var bgAlphaValue: TextView
    private lateinit var scaleValue: TextView
    private lateinit var durationValue: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_overlay_settings)
        store = OverlaySettingsStore(this)
        settings = store.load()

        previewArea = findViewById(R.id.preview_area)
        holder = findViewById(R.id.preview_holder)
        preview = findViewById(R.id.preview)
        previewArea.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> fitPreview() }
        holder.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> fitPreview() }

        player = PreviewPlayer(preview)
        findViewById<Button>(R.id.play_preview).setOnClickListener { player.play(settings) }
        click(R.id.cycle_style) {
            val style = OverlaySettings.next(it.style)
            // The vertical bar looks best at a side edge.
            val position = when {
                style == OverlaySettings.Style.VERTICAL && it.position.horizontal == 0 -> OverlaySettings.Position.RIGHT
                style == OverlaySettings.Style.VERTICAL -> sideOf(it.position)
                else -> it.position
            }
            it.copy(style = style, position = position)
        }
        click(R.id.cycle_color) { nextColor(it) }
        click(R.id.cycle_theme) { it.copy(theme = OverlaySettings.next(it.theme)) }
        click(R.id.cycle_glass) { it.copy(glass = OverlaySettings.next(it.glass)) }
        click(R.id.cycle_position) { it.copy(position = OverlaySettings.next(it.position)) }
        click(R.id.cycle_animation) { it.copy(animation = OverlaySettings.next(it.animation)) }
        click(R.id.cycle_speed) { it.copy(speed = OverlaySettings.next(it.speed)) }
        click(R.id.toggle_icon) { it.copy(showIcon = !it.showIcon) }
        click(R.id.toggle_percent) { it.copy(showPercent = !it.showPercent) }
        click(R.id.toggle_detail) { it.copy(showDetail = !it.showDetail) }
        click(R.id.reset) { store.defaults }

        bgAlphaValue = stepper(R.id.row_bg_alpha, R.string.overlay_bg_alpha,
            { it.copy(backgroundAlpha = it.backgroundAlpha - 10) },
            { it.copy(backgroundAlpha = it.backgroundAlpha + 10) })
        scaleValue = stepper(R.id.row_scale, R.string.overlay_scale,
            { it.copy(scale = it.scale - OverlaySettings.SCALE_STEP) },
            { it.copy(scale = it.scale + OverlaySettings.SCALE_STEP) })
        durationValue = stepper(R.id.row_duration, R.string.overlay_duration,
            { it.copy(durationMs = it.durationMs - OverlaySettings.DURATION_STEP_MS) },
            { it.copy(durationMs = it.durationMs + OverlaySettings.DURATION_STEP_MS) })

        player.reset()
        render()
    }

    override fun onPause() {
        player.stop()
        super.onPause()
    }

    private fun update(change: (OverlaySettings) -> OverlaySettings) {
        settings = change(settings).clamped()
        store.save(settings)
        render()
    }

    private fun click(id: Int, change: (OverlaySettings) -> OverlaySettings) {
        findViewById<Button>(id).setOnClickListener { update(change) }
    }

    private fun stepper(
        rowId: Int, labelRes: Int,
        minus: (OverlaySettings) -> OverlaySettings,
        plus: (OverlaySettings) -> OverlaySettings,
    ): TextView {
        val row = findViewById<View>(rowId)
        row.findViewById<TextView>(R.id.label).setText(labelRes)
        row.findViewById<Button>(R.id.minus).setOnClickListener { update(minus) }
        row.findViewById<Button>(R.id.plus).setOnClickListener { update(plus) }
        return row.findViewById(R.id.value)
    }

    private fun render() {
        val s = settings
        preview.settings = s
        (holder.layoutParams as FrameLayout.LayoutParams).let {
            it.gravity = gravityOf(s.position)
            val m = (8 * resources.displayMetrics.density).toInt()
            it.setMargins(m, m, m, m)
            holder.layoutParams = it
        }
        fitPreview()

        setText(R.id.cycle_style, getString(R.string.overlay_style, getString(styleName(s.style))))
        setText(R.id.cycle_color, getString(R.string.overlay_color, colorName(this, s)))
        setText(R.id.cycle_theme, getString(R.string.overlay_theme, getString(themeName(s.theme))))
        setText(R.id.cycle_glass, getString(R.string.overlay_glass, getString(glassName(s.glass))))
        val blur = GlassSupport.status(this)
        val hint = findViewById<TextView>(R.id.glass_hint)
        hint.visibility = if (s.glass != OverlaySettings.Glass.OFF && !blur.crossWindow) View.VISIBLE else View.GONE
        hint.text = blurHintText(this, blur, blur.method(s.samsungBlur))
        preview.realBlur = s.glass != OverlaySettings.Glass.OFF && blur.method(s.samsungBlur) != BlurMethod.NONE
        setText(R.id.cycle_position, getString(R.string.overlay_position, getString(positionName(s.position))))
        setText(R.id.cycle_animation, getString(R.string.overlay_animation, getString(animationName(s.animation))))
        setText(R.id.cycle_speed, getString(R.string.overlay_speed, getString(speedName(s.speed))))
        setText(R.id.toggle_icon, getString(R.string.overlay_icon, onOff(s.showIcon)))
        setText(R.id.toggle_percent, getString(R.string.overlay_percent, onOff(s.showPercent)))
        setText(R.id.toggle_detail, getString(R.string.overlay_detail, onOff(s.showDetail)))
        bgAlphaValue.text = s.backgroundAlpha.toString()
        scaleValue.text = s.scale.toString()
        durationValue.text = String.format(Locale.US, "%.1f", s.durationMs / 1000f)
    }

    /** Scales the holder down so the bar fits inside the preview area. */
    private fun fitPreview() {
        val areaW = previewArea.width - previewArea.paddingLeft - previewArea.paddingRight
        val areaH = previewArea.height
        val w = holder.width
        val h = holder.height
        if (areaW <= 0 || w <= 0 || h <= 0) return
        val m = 16 * resources.displayMetrics.density
        val fit = minOf(1f, (areaW - m) / w, (areaH - m) / h)
        holder.pivotX = when (settings.position.horizontal) { -1 -> 0f; 1 -> w.toFloat(); else -> w / 2f }
        holder.pivotY = when (settings.position.vertical) { -1 -> 0f; 1 -> h.toFloat(); else -> h / 2f }
        holder.scaleX = fit
        holder.scaleY = fit
    }

    private fun setText(id: Int, text: String) {
        findViewById<Button>(id).text = text
    }

    private fun onOff(b: Boolean) = getString(if (b) R.string.on else R.string.off)

    companion object {
        /** Cycles system colour (Android 12+) → palette colours → system colour. */
        fun nextColor(s: OverlaySettings): OverlaySettings = when {
            s.useSystemColor -> s.copy(useSystemColor = false, colorIndex = 0)
            s.colorIndex >= OverlaySettings.PALETTE.size - 1 ->
                if (GlassSupport.hasSystemColors) s.copy(useSystemColor = true) else s.copy(colorIndex = 0)
            else -> s.copy(colorIndex = s.colorIndex + 1)
        }

        fun colorName(context: android.content.Context, s: OverlaySettings): String =
            if (s.useSystemColor && GlassSupport.hasSystemColors) context.getString(R.string.color_system)
            else context.resources.getStringArray(R.array.color_names)[s.colorIndex]

        fun themeName(t: OverlaySettings.Theme) = when (t) {
            OverlaySettings.Theme.DARK -> R.string.theme_dark
            OverlaySettings.Theme.LIGHT -> R.string.theme_light
            OverlaySettings.Theme.SYSTEM -> R.string.theme_system
        }

        fun glassName(g: OverlaySettings.Glass) = when (g) {
            OverlaySettings.Glass.OFF -> R.string.glass_off
            OverlaySettings.Glass.LIGHT -> R.string.glass_light
            OverlaySettings.Glass.MEDIUM -> R.string.glass_medium
            OverlaySettings.Glass.STRONG -> R.string.glass_strong
        }

        /** Explains why real blur is off and what the overlay uses instead. */
        fun blurHintText(context: android.content.Context, status: BlurStatus, method: BlurMethod): String {
            val reasons = status.reasons.joinToString("\n") { "• " + context.getString(reasonText(it)) }
            val fallback = context.getString(
                if (method == BlurMethod.SAMSUNG) R.string.blur_using_samsung else R.string.blur_using_translucent
            )
            return context.getString(R.string.blur_off_title) + "\n" + reasons + "\n" + fallback
        }

        fun reasonText(r: BlurReason) = when (r) {
            BlurReason.API_TOO_OLD -> R.string.blur_reason_api
            BlurReason.POWER_SAVE -> R.string.blur_reason_power
            BlurReason.WINDOW_BLURS_DISABLED -> R.string.blur_reason_dev
            BlurReason.REDUCE_TRANSPARENCY -> R.string.blur_reason_reduce
            BlurReason.SYSTEM_DISABLED -> R.string.blur_reason_system
        }

        fun gravityOf(p: OverlaySettings.Position): Int {
            val h = when (p.horizontal) { -1 -> Gravity.START; 1 -> Gravity.END; else -> Gravity.CENTER_HORIZONTAL }
            val v = when (p.vertical) { -1 -> Gravity.TOP; 1 -> Gravity.BOTTOM; else -> Gravity.CENTER_VERTICAL }
            return h or v
        }

        private fun sideOf(p: OverlaySettings.Position) =
            if (p.horizontal < 0) OverlaySettings.Position.LEFT else OverlaySettings.Position.RIGHT

        fun styleName(s: OverlaySettings.Style) = when (s) {
            OverlaySettings.Style.CARD -> R.string.style_card
            OverlaySettings.Style.MINIMAL -> R.string.style_minimal
            OverlaySettings.Style.VERTICAL -> R.string.style_vertical
        }

        fun positionName(p: OverlaySettings.Position) = when (p) {
            OverlaySettings.Position.TOP_LEFT -> R.string.pos_top_left
            OverlaySettings.Position.TOP_CENTER -> R.string.pos_top_center
            OverlaySettings.Position.TOP_RIGHT -> R.string.pos_top_right
            OverlaySettings.Position.LEFT -> R.string.pos_left
            OverlaySettings.Position.CENTER -> R.string.pos_center
            OverlaySettings.Position.RIGHT -> R.string.pos_right
            OverlaySettings.Position.BOTTOM_LEFT -> R.string.pos_bottom_left
            OverlaySettings.Position.BOTTOM_CENTER -> R.string.pos_bottom_center
            OverlaySettings.Position.BOTTOM_RIGHT -> R.string.pos_bottom_right
        }

        fun animationName(a: OverlaySettings.Animation) = when (a) {
            OverlaySettings.Animation.SLIDE -> R.string.anim_slide
            OverlaySettings.Animation.FADE -> R.string.anim_fade
            OverlaySettings.Animation.SCALE -> R.string.anim_scale
            OverlaySettings.Animation.NONE -> R.string.anim_none
        }

        fun speedName(s: OverlaySettings.Speed) = when (s) {
            OverlaySettings.Speed.FAST -> R.string.speed_fast
            OverlaySettings.Speed.NORMAL -> R.string.speed_normal
            OverlaySettings.Speed.SLOW -> R.string.speed_slow
        }
    }
}
