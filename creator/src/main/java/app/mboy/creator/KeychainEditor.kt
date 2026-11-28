package app.mboy.creator

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

private val ViewNames = listOf("Frente", "Atrás")
private val ViewHelp = listOf(
    "Dibuja el objeto de frente con píxeles grandes (cada uno es un cubo). Los lados salen solos.",
    "Dibuja la parte de atrás. Si la dejas vacía se usa el frente más oscuro. Los lados salen solos.",
)
private val ToolNames = listOf("Lápiz", "Borrador", "Relleno", "Lazo", "Varita", "Mover")

class MoveState { var base: IntArray? = null; var floating: List<Pair<Int, Int>> = emptyList(); var start: Offset = Offset.Zero }

/** Historial de deshacer / rehacer de las 4 vistas. */
class History {
    private val undoList = ArrayList<List<IntArray>>()
    private val redoList = ArrayList<List<IntArray>>()
    private fun snap(v: Views) = v.all().map { it.copyOf() }
    private fun restore(v: Views, s: List<IntArray>) { v.all().forEachIndexed { i, a -> s[i].copyInto(a) } }
    fun push(v: Views) { undoList.add(snap(v)); if (undoList.size > 80) undoList.removeAt(0); redoList.clear() }
    val canUndo get() = undoList.isNotEmpty()
    val canRedo get() = redoList.isNotEmpty()
    fun undo(v: Views) { if (undoList.isEmpty()) return; redoList.add(snap(v)); restore(v, undoList.removeAt(undoList.lastIndex)) }
    fun redo(v: Views) { if (redoList.isEmpty()) return; undoList.add(snap(v)); restore(v, redoList.removeAt(redoList.lastIndex)) }
}

private fun floodFill(a: IntArray, x: Int, y: Int, c: Int, allowed: (Int) -> Boolean) {
    val target = a[y * S + x]
    if (target == c) return
    val stack = ArrayDeque<Int>(); stack.add(y * S + x)
    while (stack.isNotEmpty()) {
        val i = stack.removeAt(stack.lastIndex)
        if (a[i] != target || !allowed(i)) continue
        a[i] = c
        val cx = i % S; val cy = i / S
        if (cx > 0) stack.add(i - 1)
        if (cx < S - 1) stack.add(i + 1)
        if (cy > 0) stack.add(i - S)
        if (cy < S - 1) stack.add(i + S)
    }
}

private fun similar(a: Int, b: Int, tol: Int): Boolean {
    val ta = (a ushr 24) < 128; val tb = (b ushr 24) < 128
    if (ta || tb) return ta && tb
    val d = abs((a shr 16 and 255) - (b shr 16 and 255)) + abs((a shr 8 and 255) - (b shr 8 and 255)) + abs((a and 255) - (b and 255))
    return d <= tol * 3
}

private fun inPolygon(pts: List<Offset>, px: Float, py: Float): Boolean {
    var inside = false
    var j = pts.size - 1
    for (i in pts.indices) {
        val a = pts[i]; val b = pts[j]
        if ((a.y > py) != (b.y > py) && px < (b.x - a.x) * (py - a.y) / (b.y - a.y) + a.x) inside = !inside
        j = i
    }
    return inside
}

@Composable
fun KeychainEditor(item: Item, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val hist = remember(item.id) { History() }
    var version by remember { mutableIntStateOf(0) }
    var round by remember { mutableStateOf(item.round) }
    var depth by remember { mutableIntStateOf(item.depth) }
    var fx by remember { mutableIntStateOf(item.fx) }
    var viewIdx by remember { mutableIntStateOf(0) }
    var tool by remember { mutableIntStateOf(0) }
    var color by remember { mutableIntStateOf(Palette[5]) }
    var tol by remember { mutableFloatStateOf(24f) }
    var contiguous by remember { mutableStateOf(true) }
    var addSel by remember { mutableStateOf(false) }
    var sel by remember(viewIdx) { mutableStateOf(BooleanArray(S * S)) }
    val lasso = remember { mutableStateListOf<Offset>() }
    // visor 3D
    var yaw by remember { mutableFloatStateOf(30f) }
    var pitch by remember { mutableFloatStateOf(52f) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var roll by remember { mutableFloatStateOf(0f) }
    var auto by remember { mutableStateOf(true) }
    var now by remember { mutableLongStateOf(0L) }

    LaunchedEffect(Unit) {
        var last = 0L
        while (true) withFrameNanos { t ->
            if (last != 0L && auto) yaw = (yaw + (t - last) / 1e9f * 40f) % 360f
            last = t; now = t
        }
    }
    val views = item.views
    val slices: List<ImageBitmap> = remember(version, round, depth) { slicesToBitmaps(carve(views, round, depth)).map { it.asImageBitmapC() } }
    fun touch() { version++; Store.save() }
    val arr = views.all()[viewIdx]
    val hasSel = sel.any { it }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val bmp = decodeScaled(ctx, uri, 256) ?: return@rememberLauncherForActivityResult
        val k = minOf(S.toFloat() / bmp.width, S.toFloat() / bmp.height)
        val w = maxOf(1, (bmp.width * k).toInt()); val h = maxOf(1, (bmp.height * k).toInt())
        val sc = android.graphics.Bitmap.createScaledBitmap(bmp, w, h, false)
        hist.push(views)
        arr.fill(0)
        val ox = (S - w) / 2; val oy = (S - h) / 2
        val px = IntArray(w * h); sc.getPixels(px, 0, w, 0, 0, w, h)
        for (y in 0 until h) for (x in 0 until w) arr[(y + oy) * S + x + ox] = px[y * w + x]
        touch()
    }

    Screen("Llavero 3D", onBack) {
        MetaFields(item) { Store.save() }
        Card {
            Box(
                Modifier.fillMaxWidth().height(280.dp).background(Color(0xFF0E0E16))
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, z, r ->
                            auto = false
                            yaw = (yaw + pan.x * 0.6f) % 360f
                            pitch = (pitch - pan.y * 0.4f).coerceIn(-88f, 88f)
                            zoom = (zoom * z).coerceIn(0.4f, 4f)
                            roll += r
                        }
                    }
                    .pointerInput(Unit) { detectTapGestures(onDoubleTap = { yaw = 30f; pitch = 52f; zoom = 1f; roll = 0f }) },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(280.dp).graphicsLayer { rotationZ = roll }, contentAlignment = Alignment.Center) {
                    Stack3D(slices, yaw, Modifier.fillMaxSize(), pitch, zoom)
                    if (fx != 0) Canvas(Modifier.size(200.dp * zoom.coerceIn(0.6f, 1.4f))) { drawFx(fx, now / 1e9f, -1f) }
                }
            }
            Text("1 dedo: girar en todas direcciones · 2 dedos: zoom y rotar · doble toque: restablecer", style = MaterialTheme.typography.labelSmall, color = Color(0xFF9AA5B1))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Switch(auto, { auto = it }); Text("Auto-girar", color = Color.White)
                Spacer(Modifier.weight(1f))
                OutlinedButton({ yaw = 0f; pitch = 8f; zoom = 1f; roll = 0f; auto = false }, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("Frente") }
                OutlinedButton({ yaw = 0f; pitch = 88f; zoom = 1f; roll = 0f; auto = false }, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("Arriba") }
            }
            Text("Zoom ${(zoom * 100).roundToInt()}%", color = Color.White, style = MaterialTheme.typography.labelSmall)
            Slider(zoom, { zoom = it }, valueRange = 0.4f..4f)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FxNames.forEachIndexed { i, n -> FilterChip(fx == i, { fx = i; item.fx = i; Store.save() }, { Text(n, style = MaterialTheme.typography.labelSmall) }) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(round, { round = it; item.round = it; touch() }); Spacer(Modifier.width(8.dp)); Text("Redondear (forma de cojín)", color = Color.White)
            }
            Text("Grosor: $depth cubos", color = Color.White, style = MaterialTheme.typography.labelSmall)
            Slider(depth.toFloat(), { depth = it.roundToInt(); item.depth = depth; touch() }, valueRange = 2f..20f)
        }
        Card {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ViewNames.forEachIndexed { i, n -> FilterChip(viewIdx == i, { viewIdx = i }, { Text(n) }) }
            }
            Text(ViewHelp[viewIdx], style = MaterialTheme.typography.labelSmall, color = Color(0xFF9AA5B1))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ hist.undo(views); sel = BooleanArray(S * S); touch() }, enabled = hist.canUndo, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("↶ Retroceder") }
                OutlinedButton({ hist.redo(views); sel = BooleanArray(S * S); touch() }, enabled = hist.canRedo, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Avanzar ↷") }
            }

            val cell = remember { mutableStateOf(0f) }
            fun cellOf(p: Offset): Pair<Int, Int>? {
                val cs = cell.value; if (cs <= 0f) return null
                val x = (p.x / cs).toInt(); val y = (p.y / cs).toInt()
                return if (x in 0 until S && y in 0 until S) x to y else null
            }
            fun ok(i: Int) = !sel.any { it } || sel[i]
            val mv = remember { MoveState() }

            fun wand(x: Int, y: Int) {
                val target = arr[y * S + x]
                val out = if (addSel) sel.copyOf() else BooleanArray(S * S)
                if (contiguous) {
                    val seen = BooleanArray(S * S)
                    val st = ArrayDeque<Int>(); st.add(y * S + x)
                    while (st.isNotEmpty()) {
                        val i = st.removeAt(st.lastIndex)
                        if (seen[i] || !similar(arr[i], target, tol.toInt())) continue
                        seen[i] = true; out[i] = true
                        val cx = i % S; val cy = i / S
                        if (cx > 0) st.add(i - 1)
                        if (cx < S - 1) st.add(i + 1)
                        if (cy > 0) st.add(i - S)
                        if (cy < S - 1) st.add(i + S)
                    }
                } else for (i in 0 until S * S) if (similar(arr[i], target, tol.toInt())) out[i] = true
                sel = out
            }

            Canvas(
                Modifier.fillMaxWidth().aspectRatio(1f).background(Color(0xFF2A2A36))
                    .pointerInput(viewIdx, tool, color, tol, contiguous, addSel) {
                        detectTapGestures { p ->
                            val (x, y) = cellOf(p) ?: return@detectTapGestures
                            when (tool) {
                                0 -> if (ok(y * S + x)) { hist.push(views); arr[y * S + x] = color }
                                1 -> if (ok(y * S + x)) { hist.push(views); arr[y * S + x] = 0 }
                                2 -> { hist.push(views); floodFill(arr, x, y, color) { ok(it) } }
                                4 -> wand(x, y)
                                3 -> sel = BooleanArray(S * S)
                            }
                            touch()
                        }
                    }
                    .pointerInput(viewIdx, tool, color, tol, contiguous, addSel) {
                        detectDragGestures(
                            onDragStart = { p ->
                                when (tool) {
                                    0, 1 -> { hist.push(views); cellOf(p)?.let { (x, y) -> if (ok(y * S + x)) arr[y * S + x] = if (tool == 0) color else 0 } }
                                    3 -> { lasso.clear(); val cs = cell.value; if (cs > 0f) lasso.add(Offset(p.x / cs, p.y / cs)) }
                                    5 -> if (sel.any { it }) {
                                        hist.push(views)
                                        val fl = ArrayList<Pair<Int, Int>>()
                                        for (i in 0 until S * S) if (sel[i]) { fl.add(i to arr[i]); arr[i] = 0 }
                                        mv.floating = fl; mv.base = arr.copyOf(); mv.start = p
                                    }
                                }
                                version++
                            },
                            onDrag = { c, _ ->
                                c.consume()
                                val p = c.position
                                when (tool) {
                                    0, 1 -> cellOf(p)?.let { (x, y) -> if (ok(y * S + x)) arr[y * S + x] = if (tool == 0) color else 0 }
                                    3 -> { val cs = cell.value; if (cs > 0f) lasso.add(Offset(p.x / cs, p.y / cs)) }
                                    5 -> mv.base?.let { base ->
                                        val cs = cell.value
                                        if (cs > 0f) {
                                            val dx = ((p.x - mv.start.x) / cs).roundToInt(); val dy = ((p.y - mv.start.y) / cs).roundToInt()
                                            base.copyInto(arr)
                                            val ns = BooleanArray(S * S)
                                            for ((i, col) in mv.floating) {
                                                val nx = i % S + dx; val ny = i / S + dy
                                                if (nx in 0 until S && ny in 0 until S) { if ((col ushr 24) > 0) arr[ny * S + nx] = col; ns[ny * S + nx] = true }
                                            }
                                            sel = ns
                                        }
                                    }
                                }
                                version++
                            },
                            onDragEnd = {
                                if (tool == 3 && lasso.size >= 3) {
                                    val pts = lasso.toList()
                                    val out = if (addSel) sel.copyOf() else BooleanArray(S * S)
                                    for (y in 0 until S) for (x in 0 until S) if (inPolygon(pts, x + 0.5f, y + 0.5f)) out[y * S + x] = true
                                    sel = out
                                }
                                lasso.clear(); mv.base = null; mv.floating = emptyList()
                                touch()
                            },
                            onDragCancel = { lasso.clear(); mv.base = null; mv.floating = emptyList(); touch() },
                        )
                    },
            ) {
                @Suppress("UNUSED_VARIABLE") val v = version
                val cs = size.width / S; cell.value = cs
                for (y in 0 until S) for (x in 0 until S) {
                    val c = arr[y * S + x]
                    if ((c ushr 24) > 0) drawRect(Color(c), Offset(x * cs, y * cs), Size(cs, cs))
                    else if ((x + y) % 2 == 0) drawRect(Color(0x14FFFFFF), Offset(x * cs, y * cs), Size(cs, cs))
                }
                for (i in 0..S) {
                    val a = i * cs; val col = if (i % 8 == 0) Color(0x55FFFFFF) else Color(0x18FFFFFF)
                    drawLine(col, Offset(a, 0f), Offset(a, size.height), 1f); drawLine(col, Offset(0f, a), Offset(size.width, a), 1f)
                }
                // seleccion: tinte y borde
                for (y in 0 until S) for (x in 0 until S) if (sel[y * S + x]) {
                    drawRect(Color(0x553B82F6), Offset(x * cs, y * cs), Size(cs, cs))
                    val b = Color(0xFF7FB2FF)
                    if (y == 0 || !sel[(y - 1) * S + x]) drawLine(b, Offset(x * cs, y * cs), Offset((x + 1) * cs, y * cs), 3f)
                    if (y == S - 1 || !sel[(y + 1) * S + x]) drawLine(b, Offset(x * cs, (y + 1) * cs), Offset((x + 1) * cs, (y + 1) * cs), 3f)
                    if (x == 0 || !sel[y * S + x - 1]) drawLine(b, Offset(x * cs, y * cs), Offset(x * cs, (y + 1) * cs), 3f)
                    if (x == S - 1 || !sel[y * S + x + 1]) drawLine(b, Offset((x + 1) * cs, y * cs), Offset((x + 1) * cs, (y + 1) * cs), 3f)
                }
                if (lasso.size > 1) {
                    val path = Path().apply { moveTo(lasso[0].x * cs, lasso[0].y * cs); for (i in 1 until lasso.size) lineTo(lasso[i].x * cs, lasso[i].y * cs) }
                    drawPath(path, Color.White, style = Stroke(3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ToolNames.take(3).forEachIndexed { i, n -> FilterChip(tool == i, { tool = i }, { Text(n) }) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ToolNames.drop(3).forEachIndexed { i, n -> FilterChip(tool == i + 3, { tool = i + 3 }, { Text(n) }) }
            }
            when (tool) {
                3 -> Text("Lazo: dibuja con el dedo una línea cerrada alrededor de lo que quieres seleccionar.", style = MaterialTheme.typography.labelSmall, color = Color(0xFF9AA5B1))
                4 -> {
                    Text("Varita: toca un píxel para seleccionar los de color parecido.", style = MaterialTheme.typography.labelSmall, color = Color(0xFF9AA5B1))
                    Text("Tolerancia ${tol.roundToInt()}", color = Color.White, style = MaterialTheme.typography.labelSmall)
                    Slider(tol, { tol = it }, valueRange = 0f..120f)
                    Row(verticalAlignment = Alignment.CenterVertically) { Switch(contiguous, { contiguous = it }); Spacer(Modifier.width(8.dp)); Text("Solo píxeles conectados", color = Color.White) }
                }
                5 -> Text("Mover: primero selecciona con lazo o varita; luego arrastra para mover lo seleccionado.", style = MaterialTheme.typography.labelSmall, color = Color(0xFF9AA5B1))
            }
            if (tool == 3 || tool == 4) Row(verticalAlignment = Alignment.CenterVertically) { Switch(addSel, { addSel = it }); Spacer(Modifier.width(8.dp)); Text("Añadir a la selección", color = Color.White) }
            if (hasSel) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton({ hist.push(views); for (i in 0 until S * S) if (sel[i]) arr[i] = 0; touch() }, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("Borrar") }
                    OutlinedButton({ hist.push(views); for (i in 0 until S * S) if (sel[i]) arr[i] = color; touch() }, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("Rellenar") }
                    OutlinedButton({ sel = BooleanArray(S * S) { !sel[it] }; version++ }, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("Invertir") }
                    OutlinedButton({ sel = BooleanArray(S * S); version++ }, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("Quitar") }
                }
                Text("Con selección, lápiz, borrador y relleno solo actúan dentro de ella.", style = MaterialTheme.typography.labelSmall, color = Color(0xFF9AA5B1))
            }
            ColorSwatches(color) { color = it; if (tool == 1) tool = 0 }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton({ picker.launch("image/*") }) { Text("Importar imagen") }
                OutlinedButton({ hist.push(views); arr.fill(0); sel = BooleanArray(S * S); touch() }) { Text("Limpiar") }
            }
            if (viewIdx == 1) OutlinedButton({
                hist.push(views)
                val f = views.front
                for (y in 0 until S) for (x in 0 until S) views.back[y * S + x] = f[y * S + (S - 1 - x)]
                touch()
            }) { Text("Espejar desde Frente") }
        }
        Spacer(Modifier.height(24.dp))
    }
}

fun android.graphics.Bitmap.asImageBitmapC(): ImageBitmap = this.asImageBitmap()
