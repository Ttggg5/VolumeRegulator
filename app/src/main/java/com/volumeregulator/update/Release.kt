package com.volumeregulator.update

import org.json.JSONObject

/** A release offered as an update (pure parsing / comparison, unit tested). */
data class Release(
    val version: String,
    val notes: String,
    val apkUrl: String,
    val apkSize: Long,
    val pageUrl: String,
) {
    companion object {
        /** Parses GitHub's "latest release" JSON; null if it has no APK asset. */
        fun fromGitHubJson(json: String): Release? {
            val o = JSONObject(json)
            val tag = o.optString("tag_name").ifEmpty { return null }
            val assets = o.optJSONArray("assets") ?: return null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.optString("name").endsWith(".apk", ignoreCase = true)) {
                    return Release(
                        version = tag.removePrefix("v"),
                        notes = o.optString("body"),
                        apkUrl = a.getString("browser_download_url"),
                        apkSize = a.optLong("size"),
                        pageUrl = o.optString("html_url"),
                    )
                }
            }
            return null
        }
    }
}

/** Dotted version comparison: "0.10.0" > "0.9.3"; a "-suffix" counts as older. */
object Versions {
    fun compare(a: String, b: String): Int {
        val (pa, sa) = split(a)
        val (pb, sb) = split(b)
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val c = (pa.getOrElse(i) { 0 }).compareTo(pb.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return when {
            sa == sb -> 0
            sa == null -> 1   // 1.0.0 > 1.0.0-dev
            sb == null -> -1
            else -> sa.compareTo(sb)
        }
    }

    fun isNewer(candidate: String, current: String) = compare(candidate, current) > 0

    private fun split(v: String): Pair<List<Int>, String?> {
        val clean = v.trim().removePrefix("v")
        val dash = clean.indexOf('-')
        val core = if (dash >= 0) clean.substring(0, dash) else clean
        val suffix = if (dash >= 0) clean.substring(dash + 1) else null
        return core.split('.').map { it.toIntOrNull() ?: 0 } to suffix
    }
}
