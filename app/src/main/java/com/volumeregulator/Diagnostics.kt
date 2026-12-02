package com.volumeregulator

import android.content.Context
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Remembers the last overlay / key handling error so it can be shown in settings. */
object Diagnostics {
    private const val TAG = "VolumeRegulator"
    private const val PREFS = "diagnostics"
    // Kept apart from the clearable diagnostics.
    private const val STATUS_PREFS = "service_status"
    private const val KEY_ERROR = "last_error"

    fun record(context: Context, where: String, e: Throwable) {
        Log.w(TAG, where, e)
        val time = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(Date())
        val text = "$time $where: ${e.javaClass.simpleName}: ${e.message}"
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_ERROR, text).apply()
    }

    // ---- Event log: the last few events, to understand "the bar did not show". ----
    private const val KEY_EVENTS = "events"
    private const val MAX_EVENTS = 50
    private val events = ArrayList<String>()
    private var loaded = false

    fun event(context: Context, text: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        synchronized(events) {
            if (!loaded) {
                prefs.getString(KEY_EVENTS, null)?.lines()?.filter { it.isNotBlank() }?.let { events.addAll(it) }
                loaded = true
            }
            Log.i(TAG, text)
            val time = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(Date())
            EventMerge.append(events, time, text)
            while (events.size > MAX_EVENTS) events.removeAt(0)
            prefs.edit().putString(KEY_EVENTS, events.joinToString("\n")).apply()
        }
    }

    /** Recent events, oldest first. */
    fun events(context: Context): String =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_EVENTS, "") ?: ""

    fun lastError(context: Context): String? =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ERROR, null)

    /** Records that the key service connected / disconnected (not cleared with diagnostics). */
    fun serviceState(context: Context, connected: Boolean) {
        val time = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(Date())
        context.applicationContext.getSharedPreferences(STATUS_PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("connected", connected).putString("time", time).apply()
        event(context, if (connected) "service connected" else "service disconnected")
    }

    /** "已連線（時間）" / "未連線" for the settings screens. */
    fun serviceStatus(context: Context): String {
        val p = context.applicationContext.getSharedPreferences(STATUS_PREFS, Context.MODE_PRIVATE)
        val time = p.getString("time", null) ?: return "服務尚未連線過"
        return if (p.getBoolean("connected", false)) "服務已連線（$time）" else "服務已中斷（$time）"
    }

    fun clear(context: Context) {
        synchronized(events) { events.clear(); loaded = true }
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }
}
