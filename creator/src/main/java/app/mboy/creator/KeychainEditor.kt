package app.mboy.creator

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val ViewNames = listOf("Frente", "Atrás", "Lado", "Arriba")
private val ViewHelp = listOf(
    "Mira el objeto de frente. Es la vista principal: con solo esta ya sale un 3D redondeado.",
    "Opcional: el objeto visto por detrás (se espeja solo).",
    "Opcional: de perfil. Izquierda = frente del objeto, derecha = parte de atrás.",
    "Opcional: desde arriba. Arriba de la imagen = parte de atrás.",
)

private fun fill(a: IntArray, x: Int, y: Int, c: Int) {
    val target = a[y * S + x]
    if (target == c) return
    val stack = ArrayDeque<Int>(); stack.add(y * S + x)
    while (stack.isNotEmpty()) {
        val i = stack.removeLast()
        if (a[i] != target) continue
        a[i] = c
        val cx = i % S; val cy = i / S
        if (cx > 0) stack.add(i - 1); if (cx < S - 1) stack.add(i + 1)
        if (cy > 0) stack.add(i - S); if (cy < S - 1) stack.add(i + S)
    }
}

@Composable
fun KeychainEditor(item: Item, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    var round by remember { mutableStateOf(item.round) }
    var fx by remember { mutableIntStateOf(item.fx) }
    var viewIdx by remember { mutableIntStateOf(0) }
    var tool by remember { mutableIntStateOf(0) } // 0 lapiz, 1 borrador, 2 relleno
    var color by remember { mutableIntStateOf(Palette[5]) }
    var yaw by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(0L) }

    LaunchedEffect(Unit) {
        var last = 0L
        while (true) withFrameNanos { t ->
            if (last != 0L && !dragging) yaw = (yaw + (t - last) / 1e9f * 45f) % 360f
            last = t; now = t
        }
    }
    val views = item.views
    val slices = remember(version, round) { slicesToBitmaps(carve(views, round)).map { it.asImageBitmapC() } }
    fun touch() { version++; Store.save() }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val bmp = decodeScaled(ctx, uri, 256) ?: return@rememberLauncherForActivityResult
        val k = minOf(S.toFloat() / bmp.width, S.toFloat() / bmp.height)
        val w = maxOf(1, (bmp.width * k).toInt()); val h = maxOf(1, (bmp.height * k).toInt())
        val sc = android.graphics.Bitmap.createScaledBitmap(bmp, w, h, false)
        val target = views.all()[viewIdx]
        target.fill(0)
        val ox = (S - w) / 2; val oy = (S - h) / 2
        val px = IntArray(w * h); sc.getPixels(px, 0, w, 0, 0, w, h)
        for (y in 0 until h) for (x in 0 until w) target[(y + oy) * S + x + ox] = px[y * w + x]
        touch()
    }

    Screen("Llavero 3D", onBack) {
        MetaFields(item) { Store.save() }
        Card {
            Box(Modifier.fillMaxWidth().height(230.dp).background(Color(0xFF0E0E16)).pointerInput(Unit) {
                detectDragGestures(onDragStart = { dragging = true }, onDragEnd = { dragging = false }, onDragCancel = { dragging = false }) { c, d -> c.consume(); yaw = (yaw + d.x * 0.6f) % 360f }
            }, contentAlignment = Alignment.Center) {
                Stack3D(slices, yaw, Modifier.size(230.dp))
                if (fx != 0) Canvas(Modifier.size(180.dp)) { drawFx(fx, now / 1e9f, -1f) }
            }
            Text("Arrastra para girarlo. 32 rebanadas.", style = MaterialTheme.typography.labelSmall, color = Color(0xFF9AA5B1))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FxNames.forEachIndexed { i, n -> FilterChip(fx == i, { fx = i; item.fx = i; Store.save() }, { Text(n, style = MaterialTheme.typography.labelSmall) }) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(round, { round = it; item.round = it; touch() }); Spacer(Modifier.width(8.dp)); Text("Redondear (forma de cojín)", color = Color.White)
            }
        }
        Card {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ViewNames.forEachIndexed { i, n -> FilterChip(viewIdx == i, { viewIdx = i }, { Text(n) }) }
            }
            Text(ViewHelp[viewIdx], style = MaterialTheme.typography.labelSmall, color = Color(0xFF9AA5B1))
            val arr = views.all()[viewIdx]
            val cell = remember { mutableStateOf(0f) }
            fun paint(p: Offset) {
                val cs = cell.value; if (cs <= 0f) return
                val x = (p.x / cs).toInt(); val y = (p.y / cs).toInt()
                if (x !in 0 until S || y !in 0 until S) return
                when (tool) {
                    0 -> arr[y * S + x] = color
                    1 -> arr[y * S + x] = 0
                    else -> fill(arr, x, y, color)
                }
                version++
            }
            Canvas(
                Modifier.fillMaxWidth().aspectRatio(1f).background(Color(0xFF2A2A36))
                    .pointerInput(viewIdx, tool, color) { detectTapGestures { paint(it); Store.save() } }
                    .pointerInput(viewIdx, tool, color) {
                        detectDragGestures(onDragEnd = { Store.save() }) { c, _ -> c.consume(); if (tool != 2) paint(c.position) }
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
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Lápiz", "Borrador", "Relleno").forEachIndexed { i, n -> FilterChip(tool == i, { tool = i }, { Text(n) }) }
            }
            ColorSwatches(color) { color = it; if (tool == 1) tool = 0 }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton({ picker.launch("image/*") }) { Text("Importar imagen") }
                OutlinedButton({ arr.fill(0); touch() }) { Text("Limpiar") }
            }
            if (viewIdx == 1) OutlinedButton({
                val f = views.front
                for (y in 0 until S) for (x in 0 until S) views.back[y * S + x] = f[y * S + (S - 1 - x)]
                touch()
            }) { Text("Espejar desde Frente") }
        }
        Spacer(Modifier.height(24.dp))
    }
}

fun android.graphics.Bitmap.asImageBitmapC(): androidx.compose.ui.graphics.ImageBitmap = this.asImageBitmap()
