package com.volumeregulator

/** "Only with these Bluetooth devices" rule (pure, unit tested). */
object DeviceGate {
    fun normalize(name: String): String = name.trim()

    /** Active when the rule is off, or when any connected Bluetooth output is on the list. */
    fun isActive(ruleOn: Boolean, allowed: Set<String>, connected: List<String>): Boolean {
        if (!ruleOn) return true
        val names = allowed.map(::normalize).toSet()
        return connected.any { normalize(it) in names }
    }
}
