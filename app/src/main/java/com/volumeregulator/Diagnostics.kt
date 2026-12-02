package com.volumeregulator

import android.content.Context
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Remembers the last overlay / key handling error so it can be shown in settings. */
object Diagnostics {
    private const val PREFS = "diagnostics"
    private const val KEY_ERROR = "last_error"

    fun record(context: Context, where: String, e: Throwable) {
        Log.w("VolumeRegulator", where, e)
        val time = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(Date())
        val text = "$time $where: ${e.javaClass.simpleName}: ${e.message}"
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_ERROR, text).apply()
    }

    fun lastError(context: Context): String? =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ERROR, null)

    fun clear(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }
}
