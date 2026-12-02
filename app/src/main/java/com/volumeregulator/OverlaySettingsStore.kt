package com.volumeregulator

import android.content.Context

/** Persists [OverlaySettings] in SharedPreferences. */
class OverlaySettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("overlay", Context.MODE_PRIVATE)

    fun load(): OverlaySettings =
        OverlaySettings.fromMap(prefs.all.mapValues { it.value?.toString() })

    fun save(settings: OverlaySettings) {
        val editor = prefs.edit().clear()
        settings.clamped().toMap().forEach { (k, v) -> editor.putString(k, v) }
        editor.apply()
    }
}
