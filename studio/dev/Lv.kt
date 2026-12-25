package app.gbalibrary.dev

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.concurrent.ConcurrentHashMap

/**
 * Solo existe en la version "Dev": el script instrument.py cambia los valores del codigo (colores, tamanos, textos...)
 * por llamadas a este objeto. Studio puede sobrescribirlos en vivo y saber cuales se estan usando en pantalla.
 */
object Lv {
    /** clave "archivo#posicion" -> valor nuevo (texto). Es estado de Compose: al cambiar, la pantalla se redibuja. */
    val over = mutableStateMapOf<String, String>()
    private val seen = ConcurrentHashMap<String, Long>()
    @Volatile var recording = false

    private fun mark(k: String) { if (recording) seen[k] = System.nanoTime() }

    fun startRecording() { seen.clear(); recording = true }
    fun activeKeys(): List<String> = seen.keys.toList()

    fun color(k: String, d: Long): Color { mark(k); val o = over[k]; return if (o != null) Color(o.toLong(16).toInt()) else Color(d.toInt()) }
    fun dp(k: String, d: Float): Dp { mark(k); return (over[k]?.toFloatOrNull() ?: d).dp }
    fun sp(k: String, d: Float): TextUnit { mark(k); return (over[k]?.toFloatOrNull() ?: d).sp }
    fun ms(k: String, d: Int): Int { mark(k); return over[k]?.toIntOrNull() ?: d }
    fun f(k: String, d: Float): Float { mark(k); return over[k]?.toFloatOrNull() ?: d }
    fun t(k: String, d: String): String { mark(k); return over[k] ?: d }
    fun fw(k: String, d: String): FontWeight {
        mark(k)
        return when (over[k] ?: d) {
            "Thin" -> FontWeight.Thin; "ExtraLight" -> FontWeight.ExtraLight; "Light" -> FontWeight.Light; "Normal" -> FontWeight.Normal
            "Medium" -> FontWeight.Medium; "SemiBold" -> FontWeight.SemiBold; "Bold" -> FontWeight.Bold; "ExtraBold" -> FontWeight.ExtraBold
            else -> FontWeight.Black
        }
    }
}
