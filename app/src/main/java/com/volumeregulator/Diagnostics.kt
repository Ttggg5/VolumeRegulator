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

    // ---- Event log: the last few events, to understand "the bar did not show". ----
    private const val KEY_EVENTS = "events"
    private const val MAX_EVENTS = 50
    private val events = ArrayDeque<String>()
    private var loaded = false

    fun event(context: Context, text: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        synchronized(events) {
            if (!loaded) {
                prefs.getString(KEY_EVENTS, null)?.lines()?.filter { it.isNotBlank() }?.let { events.addAll(it) }
                loaded = true
            }
            val time = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
            events.addLast("$time $text")
            while (events.size > MAX_EVENTS) events.removeFirst()
            prefs.edit().putString(KEY_EVENTS, events.joinToString("\n")).apply()
        }
    }

    /** Recent events, oldest first. */
    fun events(context: Context): String =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_EVENTS, "") ?: ""

    fun lastError(context: Context): String? =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ERROR, null)

    fun clear(context: Context) {
        synchronized(events) { events.clear(); loaded = true }
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }
}
