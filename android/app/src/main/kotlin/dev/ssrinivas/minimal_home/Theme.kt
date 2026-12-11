package dev.ssrinivas.minimal_home

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface

/**
 * Terminal presets. The ids, colours, prompts and font metrics are the same as
 * the Flutter design, so a preset stored by the old build keeps looking right.
 */
data class TerminalStyle(
    val id: String,
    val label: String,
    val bg: Int,
    val fg: Int,
    val muted: Int,
    val line: Int,
    val surface: Int,
    val accent: Int,
    val font: String,
    val prompt: String,
    val scale: Float = 1f,
    val crt: Boolean = false,
) {
    companion object {
        val green = TerminalStyle(
            id = "green",
            label = "green",
            bg = 0xFF0A130C.toInt(),
            fg = 0xFFA8D5B2.toInt(),
            muted = 0xFF6A9A73.toInt(),
            line = 0xFF2B4632.toInt(),
            surface = 0xFF050A06.toInt(),
            accent = 0xFFA8D5B2.toInt(),
            font = "JetBrainsMono",
            prompt = ">",
            crt = true,
        )

        val amber = TerminalStyle(
            id = "amber",
            label = "amber",
            bg = 0xFF15100A.toInt(),
            fg = 0xFFD7B27A.toInt(),
            muted = 0xFF9A8058.toInt(),
            line = 0xFF4A3A27.toInt(),
            surface = 0xFF0A0805.toInt(),
            accent = 0xFFD7B27A.toInt(),
            font = "JetBrainsMono",
            prompt = "»",
            crt = true,
        )

        val dos = TerminalStyle(
            id = "dos",
            label = "dos",
            bg = 0xFF141414.toInt(),
            fg = 0xFFCFCFCF.toInt(),
            muted = 0xFF858585.toInt(),
            line = 0xFF333333.toInt(),
            surface = 0xFF0A0A0A.toInt(),
            accent = 0xFFCFCFCF.toInt(),
            font = "JetBrainsMono",
            prompt = ">",
            crt = true,
        )

        val solarized = TerminalStyle(
            id = "solarized",
            label = "solarized",
            bg = 0xFF002B36.toInt(),
            fg = 0xFF93A1A1.toInt(),
            muted = 0xFF586E75.toInt(),
            line = 0xFF073642.toInt(),
            surface = 0xFF002028.toInt(),
            accent = 0xFF268BD2.toInt(),
            font = "JetBrainsMono",
            prompt = "λ",
        )

        val ubuntu = TerminalStyle(
            id = "ubuntu",
            label = "ubuntu",
            bg = 0xFF2B1220.toInt(),
            fg = 0xFFE6E3DD.toInt(),
            muted = 0xFFA58E9E.toInt(),
            line = 0xFF4C2740.toInt(),
            surface = 0xFF1A0A14.toInt(),
            accent = 0xFFC97A55.toInt(),
            font = "JetBrainsMono",
            prompt = "\$",
        )

        val all = listOf(green, amber, dos, solarized, ubuntu)

        /** Solarized is the default for a fresh install. */
        fun byId(id: String?): TerminalStyle {
            val wanted = if (id == "vt220") "dos" else id
            return all.firstOrNull { it.id == wanted } ?: solarized
        }
    }
}

/**
 * Paper (light) palette or the active preset. Mirrors Flutter's `Palette`:
 * accent falls back to the foreground in paper mode so white glyphs don't
 * vanish on cream.
 */
class Palette(val light: Boolean, val style: TerminalStyle = TerminalStyle.solarized) {
    val bg: Int = if (light) 0xFFFBFAF7.toInt() else style.bg
    val fg: Int = if (light) 0xFF121211.toInt() else style.fg
    val muted: Int = if (light) 0xFF8C877D.toInt() else style.muted
    val line: Int = if (light) 0xFFDCD7CD.toInt() else style.line
    // The card is always a darker shade than the page, in both modes.
    val surface: Int = if (light) 0xFFF4F2ED.toInt() else style.surface
    val accent: Int = if (light) 0xFF121211.toInt() else style.accent
    val headerMuted: Int =
        if (light) muted else blend(style.muted, withAlpha(style.fg, 0.35f))
    val prompt: String = style.prompt
    val crt: Boolean = !light && style.crt

    /** Type size for the active font metrics. All active presets use 1.0. */
    fun scaled(sp: Float): Float = if (light) sp else sp * style.scale

    /** The terminal typography is lower case everywhere. */
    fun label(value: String): String = value.lowercase()

    fun typeface(context: Context, bold: Boolean = false): Typeface =
        Fonts.typeface(context, if (light) "JetBrainsMono" else style.font, bold)

    companion object {
        fun withAlpha(color: Int, alpha: Float): Int =
            Color.argb((Color.alpha(color) * alpha).toInt().coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

        /** src (with its own alpha) blended over dst. */
        fun blend(dst: Int, src: Int): Int {
            val sa = Color.alpha(src) / 255f
            val da = Color.alpha(dst) / 255f
            val outA = sa + da * (1f - sa)
            if (outA <= 0f) return Color.TRANSPARENT
            fun channel(s: Int, d: Int) = ((s * sa + d * da * (1f - sa)) / outA).toInt().coerceIn(0, 255)
            return Color.argb(
                (outA * 255f).toInt().coerceIn(0, 255),
                channel(Color.red(src), Color.red(dst)),
                channel(Color.green(src), Color.green(dst)),
                channel(Color.blue(src), Color.blue(dst)),
            )
        }
    }
}

/**
 * Bundled typefaces, loaded once. Only the active preset's face is touched on
 * the home path; the others load the first time they are selected.
 */
object Fonts {
    private val cache = HashMap<String, Typeface>()

    @Synchronized
    fun typeface(context: Context, family: String, bold: Boolean): Typeface {
        val key = family + if (bold) "#bold" else "#regular"
        cache[key]?.let { return it }
        val asset = when (family) {
            "JetBrainsMono" -> if (bold) "fonts/JetBrainsMono-Bold.ttf" else "fonts/JetBrainsMono-Regular.ttf"
            "IBMPlexMono" -> "fonts/IBMPlexMono-Regular.ttf"
            "UbuntuMono" -> "fonts/UbuntuMono-Regular.ttf"
            "VT323" -> "fonts/VT323-Regular.ttf"
            else -> if (bold) "fonts/JetBrainsMono-Bold.ttf" else "fonts/JetBrainsMono-Regular.ttf"
        }
        val face = runCatching { Typeface.createFromAsset(context.assets, asset) }
            .getOrDefault(Typeface.MONOSPACE)
        cache[key] = face
        return face
    }
}
