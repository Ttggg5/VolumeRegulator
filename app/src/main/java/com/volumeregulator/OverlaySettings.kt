package com.volumeregulator

/**
 * Appearance and animation settings of the volume bar overlay.
 * Pure Kotlin so it can be unit tested; persisted via [toMap] / [fromMap].
 */
data class OverlaySettings(
    val style: Style = Style.CARD,
    val colorIndex: Int = 0,
    val backgroundAlpha: Int = 85,
    val position: Position = Position.TOP_RIGHT,
    val scale: Int = 100,
    val showIcon: Boolean = true,
    val showPercent: Boolean = true,
    val showDetail: Boolean = false,
    val durationMs: Int = 2000,
    val animation: Animation = Animation.SLIDE,
    val speed: Speed = Speed.NORMAL,
) {
    enum class Style { CARD, MINIMAL, VERTICAL }

    enum class Animation { SLIDE, FADE, SCALE, NONE }

    enum class Speed(val durationMs: Long) { FAST(150), NORMAL(250), SLOW(400) }

    /** Horizontal: -1 start, 0 center, 1 end. Vertical: -1 top, 0 center, 1 bottom. */
    enum class Position(val horizontal: Int, val vertical: Int) {
        TOP_LEFT(-1, -1), TOP_CENTER(0, -1), TOP_RIGHT(1, -1),
        LEFT(-1, 0), CENTER(0, 0), RIGHT(1, 0),
        BOTTOM_LEFT(-1, 1), BOTTOM_CENTER(0, 1), BOTTOM_RIGHT(1, 1);

        /**
         * Direction the bar slides in from, as (dx, dy) unit offsets: from the nearest
         * screen edge; the centre slides up from slightly below.
         */
        val slideFrom: Pair<Int, Int>
            get() = when {
                horizontal != 0 && vertical == 0 -> horizontal to 0
                vertical != 0 -> 0 to vertical
                else -> 0 to 1
            }
    }

    val accentColor: Int get() = PALETTE[colorIndex.mod(PALETTE.size)]

    /** Returns a copy with every value inside its allowed range. */
    fun clamped(): OverlaySettings = copy(
        colorIndex = colorIndex.mod(PALETTE.size),
        backgroundAlpha = backgroundAlpha.coerceIn(0, 100),
        scale = scale.coerceIn(MIN_SCALE, MAX_SCALE),
        durationMs = durationMs.coerceIn(MIN_DURATION_MS, MAX_DURATION_MS),
    )

    fun toMap(): Map<String, String> = mapOf(
        "style" to style.name,
        "color" to colorIndex.toString(),
        "bg_alpha" to backgroundAlpha.toString(),
        "position" to position.name,
        "scale" to scale.toString(),
        "show_icon" to showIcon.toString(),
        "show_percent" to showPercent.toString(),
        "show_detail" to showDetail.toString(),
        "duration" to durationMs.toString(),
        "animation" to animation.name,
        "speed" to speed.name,
    )

    companion object {
        const val MIN_SCALE = 75
        const val MAX_SCALE = 150
        const val SCALE_STEP = 25
        const val MIN_DURATION_MS = 1000
        const val MAX_DURATION_MS = 5000
        const val DURATION_STEP_MS = 500

        /** Accent colours (ARGB): blue, cyan, green, yellow, orange, red, pink, white. */
        val PALETTE = intArrayOf(
            0xFF8AB4F8.toInt(),
            0xFF78D9EC.toInt(),
            0xFF81C995.toInt(),
            0xFFFDD663.toInt(),
            0xFFFCAD70.toInt(),
            0xFFF28B82.toInt(),
            0xFFFF8BCB.toInt(),
            0xFFF1F3F4.toInt(),
        )

        fun fromMap(map: Map<String, String?>): OverlaySettings {
            val d = OverlaySettings()
            fun int(key: String, default: Int) = map[key]?.toIntOrNull() ?: default
            fun bool(key: String, default: Boolean) = map[key]?.toBooleanStrictOrNull() ?: default
            return OverlaySettings(
                style = enumOr(map["style"], d.style),
                colorIndex = int("color", d.colorIndex),
                backgroundAlpha = int("bg_alpha", d.backgroundAlpha),
                position = enumOr(map["position"], d.position),
                scale = int("scale", d.scale),
                showIcon = bool("show_icon", d.showIcon),
                showPercent = bool("show_percent", d.showPercent),
                showDetail = bool("show_detail", d.showDetail),
                durationMs = int("duration", d.durationMs),
                animation = enumOr(map["animation"], d.animation),
                speed = enumOr(map["speed"], d.speed),
            ).clamped()
        }

        private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
            enumValues<E>().firstOrNull { it.name == name } ?: default

        /** Next value of an enum, wrapping around (for "tap to cycle" buttons). */
        inline fun <reified E : Enum<E>> next(value: E): E {
            val values = enumValues<E>()
            return values[(value.ordinal + 1) % values.size]
        }
    }
}
