package com.tianse.skycolor.data

/** Visual constants shared by the GPU Home renderer and CPU widget renderer. */
object SkySceneStyle {
    const val GLOW_INNER_ALPHA = 0.72f
    const val GLOW_MIDDLE_ALPHA = 0.26f
    const val GLOW_MIDDLE_STOP = 0.34f
    const val GLOW_RADIUS_SCALE = 1.20f

    private const val BRIGHT_FIELD_SCRIM_ALPHA = 0.08f
    private const val DARK_FIELD_SCRIM_ALPHA = 0.10f

    fun scrimArgb(useDarkInk: Boolean): Int {
        val alpha = ((if (useDarkInk) BRIGHT_FIELD_SCRIM_ALPHA else DARK_FIELD_SCRIM_ALPHA) * 255f)
            .toInt()
            .coerceIn(0, 255)
        val rgb = if (useDarkInk) 0x00FFFFFF else 0x00000000
        return (alpha shl 24) or rgb
    }

    /** Intermediate atmospheric colors prevent pale halo and saturated sky from meeting abruptly. */
    fun mixArgb(a: Int, b: Int, amount: Float): Int {
        val t = amount.coerceIn(0f, 1f)
        fun channel(shift: Int): Int {
            val from = (a ushr shift) and 0xFF
            val to = (b ushr shift) and 0xFF
            return (from + (to - from) * t).toInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }
}
