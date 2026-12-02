package com.volumeregulator

import android.content.Context
import android.content.pm.PackageManager

/** Persists [OverlaySettings] in SharedPreferences. */
class OverlaySettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("overlay", Context.MODE_PRIVATE)

    private val isTv = context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)

    /** Defaults for this kind of device (used until the user changes something). */
    val defaults: OverlaySettings
        get() = if (isTv) OverlaySettings.TV_DEFAULTS else OverlaySettings.PHONE_DEFAULTS

    fun load(): OverlaySettings =
        OverlaySettings.fromMap(prefs.all.mapValues { it.value?.toString() }, defaults)

    fun save(settings: OverlaySettings) {
        val editor = prefs.edit().clear()
        settings.clamped().toMap().forEach { (k, v) -> editor.putString(k, v) }
        editor.apply()
    }
}
