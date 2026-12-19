package app.gbalibrary.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import app.gbalibrary.data.Settings

/** Estilos de la segunda pantalla: (nombre, fondo, tarjetas, acento). El ultimo es el personalizado. */
object DockStyles {
    class Preset(val name: String, val bg: Int, val card: Int, val acc: Int)

    val presets = listOf(
        Preset("Púrpura", 0xFF1E1233.toInt(), 0xFF3A2368.toInt(), 0xFFB388FF.toInt()),
        Preset("Oscuro", 0xFF14141A.toInt(), 0xFF26262F.toInt(), 0xFF9AA5B1.toInt()),
        Preset("Verde GBA", 0xFF0F2A12.toInt(), 0xFF1E4D22.toInt(), 0xFF9BBC0F.toInt()),
        Preset("Rojo", 0xFF260B0E.toInt(), 0xFF4A1519.toInt(), 0xFFFF5252.toInt()),
        Preset("Azul", 0xFF070B1F.toInt(), 0xFF132050.toInt(), 0xFF00E5FF.toInt()),
        Preset("Claro", 0xFFEEF1F5.toInt(), 0xFFDDE4EC.toInt(), 0xFF1E6FB8.toInt()),
    )
    val CUSTOM get() = presets.size
    val fonts = listOf("Predeterminada", "Monoespaciada", "Serif", "Sans", "Cursiva", "Minecraft")

    fun colors(): Triple<Color, Color, Color> {
        val i = Settings.dockPreset.intValue
        return if (i in presets.indices) presets[i].let { Triple(Color(it.bg), Color(it.card), Color(it.acc)) }
        else Triple(Color(Settings.dockBgC.intValue), Color(Settings.dockCardC.intValue), Color(Settings.dockAccC.intValue))
    }

    fun palette(): Palette {
        val (bg, card, acc) = colors()
        val bgs = listOf(bg, card)
        val text = readableOn(bg).let { if (it == Color.White) Color(0xFFF2EEFF) else Color(0xFF1B2733) }
        return Palette("Dock", bg, bg, card, acc.ensureContrast(listOf(bg), 3f), acc, text.ensureContrast(bgs, 7f),
            lerp2(text, bg).ensureContrast(bgs, 4.5f), light = bg.luminanceOver())
    }

    private fun lerp2(a: Color, b: Color) = androidx.compose.ui.graphics.lerp(a, b, 0.35f)
    private fun Color.luminanceOver() = this.luminance() > 0.5f

    val Minecraft = FontFamily(androidx.compose.ui.text.font.Font(app.gbalibrary.R.font.minecraft))

    fun family(): FontFamily? = when (Settings.dockFont.intValue) {
        1 -> FontFamily.Monospace
        2 -> FontFamily.Serif
        3 -> FontFamily.SansSerif
        4 -> FontFamily.Cursive
        5 -> Minecraft
        else -> null
    }
}

/** Aplica fuente, tamano de letra y colores de la segunda pantalla a su contenido. */
@Composable
fun DockThemed(content: @Composable () -> Unit) {
    val d = LocalDensity.current
    val fam = DockStyles.family()
    val base = LocalTextStyle.current
    CompositionLocalProvider(
        LocalPalette provides DockStyles.palette(),
        LocalDensity provides Density(d.density, d.fontScale * Settings.dockFontScale.floatValue),
        LocalTextStyle provides (if (fam != null) base.merge(TextStyle(fontFamily = fam)) else base),
    ) { content() }
}
