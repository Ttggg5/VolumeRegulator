package com.volumeregulator

import android.os.Build
import android.util.Log
import android.view.View

/**
 * Samsung One UI's own window blur (`View.semSetBlurInfo(SemBlurInfo)`), used when
 * Android's cross-window blur is disabled. Not a public API: called by reflection and
 * switched off for the process on the first failure.
 */
object SamsungBlur {
    private const val TAG = "SamsungBlur"
    private var broken = false

    private val infoClass by lazy { runCatching { Class.forName("android.view.SemBlurInfo") }.getOrNull() }
    private val builderClass by lazy { runCatching { Class.forName("android.view.SemBlurInfo\$Builder") }.getOrNull() }

    val isSupported: Boolean
        get() = !broken && Build.MANUFACTURER.equals("samsung", ignoreCase = true) &&
            infoClass != null && builderClass != null

    /** The last error, for the settings screen. */
    var lastError: String? = null
        private set

    /** Blurs what is behind [view]'s window region; radius 0 clears it. Returns success. */
    fun apply(view: View, radiusPx: Int, cornerRadiusPx: Float): Boolean {
        if (!isSupported) return false
        return try {
            val info = infoClass!!
            val setter = View::class.java.getMethod("semSetBlurInfo", info)
            if (radiusPx <= 0) {
                setter.invoke(view, null)
                return true
            }
            val mode = runCatching { info.getField("BLUR_MODE_WINDOW").getInt(null) }.getOrDefault(0)
            val builder = builderClass!!.getConstructor(Int::class.javaPrimitiveType).newInstance(mode)
            val b = builderClass!!
            b.getMethod("setRadius", Int::class.javaPrimitiveType).invoke(builder, radiusPx)
            runCatching { b.getMethod("setBackgroundColor", Int::class.javaPrimitiveType).invoke(builder, 0) }
            runCatching { b.getMethod("setBackgroundCornerRadius", Float::class.javaPrimitiveType).invoke(builder, cornerRadiusPx) }
            setter.invoke(view, b.getMethod("build").invoke(builder))
            lastError = null
            true
        } catch (e: Throwable) {
            broken = true
            lastError = "${e.javaClass.simpleName}: ${e.cause?.message ?: e.message}"
            Log.w(TAG, "Samsung blur unavailable", e)
            false
        }
    }
}
