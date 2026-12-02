package com.volumeregulator

import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.WindowManager
import java.util.function.Consumer

object GlassSupport {
    /** Material You system colours exist from Android 12. */
    val hasSystemColors: Boolean get() = Build.VERSION.SDK_INT >= 31

    /** Whether Android's cross-window blur works right now, and if not, why. */
    fun status(context: Context): BlurStatus {
        val wm = context.getSystemService(WindowManager::class.java)
        val cr = context.contentResolver
        fun flag(read: () -> Int): Boolean = runCatching { read() == 1 }.getOrDefault(false)
        return BlurStatus.diagnose(
            sdk = Build.VERSION.SDK_INT,
            crossWindowEnabled = Build.VERSION.SDK_INT >= 31 && wm.isCrossWindowBlurEnabled,
            powerSave = context.getSystemService(PowerManager::class.java).isPowerSaveMode,
            windowBlursDisabled = flag { Settings.Global.getInt(cr, "disable_window_blurs") },
            // One UI: Accessibility > Visibility enhancements > Reduce transparency and blur.
            reduceTransparency = flag { Settings.System.getInt(cr, "accessibility_reduce_transparency") } ||
                flag { Settings.Secure.getInt(cr, "accessibility_reduce_transparency") },
            samsungSupported = SamsungBlur.isSupported,
        )
    }

    /** Blur method the overlay will use for these settings. */
    fun method(context: Context, settings: OverlaySettings): BlurMethod =
        if (settings.glass == OverlaySettings.Glass.OFF) BlurMethod.NONE
        else status(context).method(settings.samsungBlur)

    /** Calls [onChange] when cross-window blur is switched on or off (Android 12+). Returns an unregister function. */
    fun listen(context: Context, onChange: () -> Unit): () -> Unit {
        if (Build.VERSION.SDK_INT < 31) return {}
        val wm = context.getSystemService(WindowManager::class.java)
        val listener = Consumer<Boolean> { onChange() }
        wm.addCrossWindowBlurEnabledListener(context.mainExecutor, listener)
        return { wm.removeCrossWindowBlurEnabledListener(listener) }
    }
}
