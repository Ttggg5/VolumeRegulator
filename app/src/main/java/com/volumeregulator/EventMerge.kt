package com.volumeregulator

/**
 * Event log line merging (pure, unit tested): a repeat of the previous event
 * replaces it with a counter, e.g. "12:00:01.000 key to system ×3".
 * Lines are "<time> <text>" or "<time> <text> ×<n>".
 */
object EventMerge {
    private val COUNT = Regex(" ×(\\d+)$")

    fun append(lines: MutableList<String>, time: String, text: String) {
        val last = lines.lastOrNull()
        if (last != null) {
            val body = last.substringAfter(' ', "")
            val count = COUNT.find(body)?.groupValues?.get(1)?.toIntOrNull()
            val lastText = if (count != null) body.replace(COUNT, "") else body
            if (lastText == text) {
                lines[lines.size - 1] = "$time $text ×${(count ?: 1) + 1}"
                return
            }
        }
        lines.add("$time $text")
    }
}
