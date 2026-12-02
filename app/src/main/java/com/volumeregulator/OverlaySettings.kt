package com.volumeregulator

/**
 * Appearance and animation settings of the volume bar overlay.
 * Pure Kotlin so it can be unit tested; persisted via [toMap] / [fromMap].
 */
data class OverlaySettings(
    val style: Style = Style.CARD,
    /** Use the system (Material You) accent colour instead of [colorIndex]. */
    val useSystemColor: Boolean = true,
    val colorIndex: Int = 0,
    val theme: Theme = Theme.DARK,
    val glass: Glass = Glass.MEDIUM,
    /** Fall back to Samsung's own blur when Android's cross-window blur is off. */
    val samsungBlur: Boolean = true,
    /** Drag the bar to change the volume (phones). */
    val dragToAdjust: Boolean = true,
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
    enum class Style { CARD, MINIMAL, VERTICAL, SEGMENTED, RING, ISLAND, BIG_NUMBER }

    enum class Animation { SLIDE, FADE, SCALE, NONE }

    enum class Theme { DARK, LIGHT, SYSTEM }

    /** Frosted-glass background; [radiusDp] is the blur radius of the content behind. */
    enum class Glass(val radiusDp: Int) { OFF(0), LIGHT(16), MEDIUM(32), STRONG(56) }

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

    /** Palette colour; the Android layer substitutes the system accent when [useSystemColor]. */
    val paletteColor: Int get() = PALETTE[colorIndex.mod(PALETTE.size)]

    /** Returns a copy with every value inside its allowed range. */
    fun clamped(): OverlaySettings = copy(
        colorIndex = colorIndex.mod(PALETTE.size),
        backgroundAlpha = backgroundAlpha.coerceIn(0, 100),
        scale = scale.coerceIn(MIN_SCALE, MAX_SCALE),
        durationMs = durationMs.coerceIn(MIN_DURATION_MS, MAX_DURATION_MS),
    )

    fun toMap(): Map<String, String> = mapOf(
        "style" to style.name,
        "system_color" to useSystemColor.toString(),
        "color" to colorIndex.toString(),
        "theme" to theme.name,
        "glass" to glass.name,
        "samsung_blur" to samsungBlur.toString(),
        "drag" to dragToAdjust.toString(),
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

        /** Defaults for TVs: card at the top right, dark. */
        val TV_DEFAULTS = OverlaySettings()

        /** Defaults for phones: vertical bar at the right edge, following the system theme. */
        val PHONE_DEFAULTS = OverlaySettings(
            style = Style.VERTICAL,
            position = Position.RIGHT,
            theme = Theme.SYSTEM,
        )

        fun fromMap(map: Map<String, String?>, defaults: OverlaySettings = TV_DEFAULTS): OverlaySettings {
            val d = defaults
            fun int(key: String, default: Int) = map[key]?.toIntOrNull() ?: default
            fun bool(key: String, default: Boolean) = map[key]?.toBooleanStrictOrNull() ?: default
            return OverlaySettings(
                style = enumOr(map["style"], d.style),
                useSystemColor = bool("system_color", d.useSystemColor),
                colorIndex = int("color", d.colorIndex),
                theme = enumOr(map["theme"], d.theme),
                glass = enumOr(map["glass"], d.glass),
                samsungBlur = bool("samsung_blur", d.samsungBlur),
                dragToAdjust = bool("drag", d.dragToAdjust),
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
