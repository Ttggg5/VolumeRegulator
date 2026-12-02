package com.volumeregulator

import android.content.Context
import android.os.Build
import android.view.WindowManager

object GlassSupport {
    /** Material You system colours exist from Android 12. */
    val hasSystemColors: Boolean get() = Build.VERSION.SDK_INT >= 31

    /** Whether overlay windows can blur what is behind them right now. */
    fun isAvailable(context: Context): Boolean =
        Build.VERSION.SDK_INT >= 31 &&
            context.getSystemService(WindowManager::class.java).isCrossWindowBlurEnabled
}
