package app.mboy.creator

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.geometry.Offset

/** Trazo a mano alzada en coordenadas del bitmap final. */
class StrokeData(val color: Int, val width: Float, val erase: Boolean) { val pts = ArrayList<Offset>() }

/** Capa de dibujo con retroceder / avanzar. */
class Doodle {
    val strokes = mutableStateListOf<StrokeData>()
    private val redoList = ArrayList<StrokeData>()
    fun add(s: StrokeData) { strokes.add(s); redoList.clear() }
    fun undo() { if (strokes.isNotEmpty()) redoList.add(strokes.removeAt(strokes.lastIndex)) }
    fun redo() { if (redoList.isNotEmpty()) strokes.add(redoList.removeAt(redoList.lastIndex)) }
    fun clear() { strokes.clear(); redoList.clear() }
    val canUndo get() = strokes.isNotEmpty()
    val canRedo get() = redoList.isNotEmpty()
}

/** Dibuja los trazos sobre un bitmap transparente (la goma borra solo lo dibujado). */
fun renderDoodle(d: Doodle, w: Int, h: Int): Bitmap? {
    if (d.strokes.isEmpty()) return null
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; style = Paint.Style.STROKE }
    for (s in d.strokes) {
        p.strokeWidth = s.width
        p.color = s.color
        p.xfermode = if (s.erase) PorterDuffXfermode(PorterDuff.Mode.CLEAR) else null
        if (s.pts.size == 1) {
            p.style = Paint.Style.FILL
            c.drawCircle(s.pts[0].x, s.pts[0].y, s.width / 2f, p)
            p.style = Paint.Style.STROKE
        } else if (s.pts.size > 1) {
            val path = Path().apply { moveTo(s.pts[0].x, s.pts[0].y); for (i in 1 until s.pts.size) lineTo(s.pts[i].x, s.pts[i].y) }
            c.drawPath(path, p)
        }
    }
    return bmp
}
