package com.volumeregulator

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.RectF
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test

/** The adaptive launcher icon under common launcher masks, plus the themed (monochrome) icon. */
class IconSnapshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, theme = "android:Theme.DeviceDefault.NoActionBar")

    private enum class Mask { CIRCLE, SQUIRCLE, SQUARE, THEMED }

    private class IconView(context: Context, private val mask: Mask) : View(context) {
        private val bg = context.getDrawable(R.drawable.ic_launcher_background)!!
        private val fg = context.getDrawable(R.drawable.ic_launcher_foreground)!!
        private val mono = context.getDrawable(R.drawable.ic_launcher_monochrome)!!

        override fun onDraw(canvas: Canvas) {
            val s = width.toFloat()
            val path = Path()
            when (mask) {
                Mask.CIRCLE, Mask.THEMED -> path.addCircle(s / 2, s / 2, s / 2, Path.Direction.CW)
                Mask.SQUIRCLE -> path.addRoundRect(RectF(0f, 0f, s, s), s * 0.3f, s * 0.3f, Path.Direction.CW)
                Mask.SQUARE -> path.addRoundRect(RectF(0f, 0f, s, s), s * 0.08f, s * 0.08f, Path.Direction.CW)
            }
            canvas.save()
            canvas.clipPath(path)
            // The 108dp layer is larger than the visible 72dp: scale so 72dp fills the view.
            val layer = (s * 108f / 72f).toInt()
            val off = -(layer - width) / 2
            if (mask == Mask.THEMED) {
                canvas.drawColor(Color.parseColor("#E8DEF8"))
                mono.setBounds(off, off, off + layer, off + layer)
                mono.setTint(Color.parseColor("#4A4458"))
                mono.setTintMode(PorterDuff.Mode.SRC_IN)
                mono.draw(canvas)
            } else {
                bg.setBounds(off, off, off + layer, off + layer)
                fg.setBounds(off, off, off + layer, off + layer)
                bg.draw(canvas)
                fg.draw(canvas)
            }
            canvas.restore()
        }
    }

    @Test fun launcherIcons() {
        val ctx = paparazzi.context
        val px = (80 * ctx.resources.displayMetrics.density).toInt()
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#F1F3F4"))
            setPadding(px / 4, px / 4, px / 4, px / 4)
            Mask.entries.forEach { m ->
                addView(IconView(ctx, m), LinearLayout.LayoutParams(px, px).apply { marginEnd = px / 6 })
            }
        }
        paparazzi.snapshot(FrameLayout(ctx).apply { addView(row) })
    }
}
