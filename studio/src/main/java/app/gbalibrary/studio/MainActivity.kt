package app.gbalibrary.studio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

internal val Bg = Color(0xFF14111F)
internal val Panel = Color(0xFF211B33)
internal val Accent = Color(0xFFB794F6)
internal val Dim = Color(0xFF9A93B5)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Studio.load(this)
        Live.load(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Accent, background = Bg, surface = Panel)) {
                Surface(Modifier.fillMaxSize(), color = Bg) { StudioApp() }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        Studio.saveState(this)
        Studio.backup(this)
        Live.save(this)
    }
}

@Composable
private fun StudioApp() {
    val ctx = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Inicio", "Pantallas", "En vivo", "Animaciones", "Maqueta", "Orden y notas", "Copias")

    // autoguardado en cada cambio y copia de seguridad cada N minutos
    LaunchedEffect(Unit) { while (true) { delay(1200); Studio.tickAutosave(ctx) } }
    LaunchedEffect(Studio.backupMin) { while (true) { delay(Studio.backupMin * 60_000L); Studio.saveState(ctx); Studio.backup(ctx) } }

    Column(Modifier.fillMaxSize().padding(top = 28.dp)) {
        ScrollableTabRow(selectedTabIndex = tab, containerColor = Bg, contentColor = Accent, edgePadding = 8.dp) {
            tabs.forEachIndexed { i, t -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t, fontSize = 13.sp, maxLines = 1) }) }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                0 -> HomeTab()
                1 -> ScreensTab()
                2 -> LiveTab()
                3 -> TimelineTab()
                4 -> MockupTab()
                5 -> OrderTab()
                else -> BackupsTab()
            }
        }
        if (Studio.message.isNotEmpty()) Text(Studio.message, color = Dim, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp), maxLines = 2)
    }
}

internal fun fmtTime(ms: Long) = if (ms == 0L) "—" else SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(ms))

@Composable
internal fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Panel).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
}

// ---------------- Inicio ----------------

@Composable
private fun HomeTab() {
    val ctx = LocalContext.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) Studio.importZip(ctx, uri) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri -> if (uri != null) Studio.export(ctx, uri) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("GPokeSky Studio", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
        Text("Editor visual hecho solo para el código de GPokeSky.", color = Dim, fontSize = 13.sp)
        Card {
            Text("1. Cargar el proyecto", color = Color.White, fontWeight = FontWeight.Bold)
            Text("Elige el zip del repositorio (en GitHub: Code > Download ZIP). Solo se leen archivos de texto.", color = Dim, fontSize = 12.sp)
            Button(onClick = { pick.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }) { Text("Cargar zip del código") }
            Text(if (Studio.files.isEmpty()) "Sin proyecto cargado" else "${Studio.projectName}: ${Studio.files.size} archivos · ${Studio.tokens.size} valores editables", color = Accent, fontSize = 12.sp)
        }
        Card {
            Text("2. Editar", color = Color.White, fontWeight = FontWeight.Bold)
            Text("Abre «Pantallas»: eliges una pantalla y una de sus funciones, ves cómo queda dibujada y tocas cada pieza para cambiarla. Cada cambio se guarda solo al instante y cada ${Studio.backupMin} min se crea una copia de seguridad (pestaña Copias).", color = Dim, fontSize = 12.sp)
            Text("Cambios hechos: ${Studio.changedTokens().size} · último guardado ${fmtTime(Studio.lastSave)} · última copia ${fmtTime(Studio.lastBackup)}", color = Accent, fontSize = 12.sp)
        }
        Card {
            Text("3. Exportar y entregar", color = Color.White, fontWeight = FontWeight.Bold)
            Text("Crea un zip con los archivos cambiados, CAMBIOS.md y el estado completo. Ese zip es el que me entregas.", color = Dim, fontSize = 12.sp)
            Button(onClick = {
                Studio.saveState(ctx); Studio.backup(ctx, force = true)
                save.launch("GPokeSky_Studio_" + SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date()) + ".zip")
            }) { Text("Exportar zip") }
        }
    }
}

// ---------------- Lista de valores (colores / letra y medidas / textos) ----------------

@Composable
private fun TokenList(kinds: Set<Kind>) {
    val ctx = LocalContext.current
    var q by remember { mutableStateOf("") }
    var onlyChanged by remember { mutableStateOf(false) }
    val all = Studio.tokens
    val list = remember(all, q, onlyChanged, Studio.edits.size, kinds) {
        all.filter { it.kind in kinds && (q.isBlank() || it.file.contains(q, true) || it.ctx.contains(q, true)) && (!onlyChanged || Studio.changed(it)) }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(q, { q = it }, Modifier.weight(1f), singleLine = true, label = { Text("Buscar archivo o texto", fontSize = 11.sp) })
            TextButton(onClick = { onlyChanged = !onlyChanged }) { Text(if (onlyChanged) "Solo cambiados ✓" else "Solo cambiados", fontSize = 11.sp) }
        }
        Text("${list.size} valores", color = Dim, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 12.dp))
        if (all.isEmpty()) Text("Carga primero el zip del código en Inicio.", color = Dim, modifier = Modifier.padding(16.dp))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list.take(400), key = { it.key }) { t -> TokenRow(t) }
            if (list.size > 400) item { Text("Hay ${list.size - 400} más: usa el buscador para filtrar.", color = Dim, fontSize = 12.sp) }
        }
    }
}

@Composable
internal fun Where(t: Token) {
    Text(t.file.substringAfterLast('/') + ":" + t.line, color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    Text(t.ctx, color = Dim, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun TokenRow(t: Token) {
    val v = Studio.value(t)
    Card {
        Where(t)
        when (t.kind) {
            Kind.COLOR -> ColorEditor(t, v)
            Kind.SIZE -> {
                val n = v.toFloatOrNull() ?: t.orig.toFloat()
                Text("Aa Pokémon 123", color = Color.White, fontSize = n.coerceIn(4f, 60f).sp, maxLines = 1)
                NumberEditor(t, n, 4f..48f, "sp", 0.5f)
            }
            Kind.DIM -> {
                val n = v.toFloatOrNull() ?: t.orig.toFloat()
                Box(Modifier.width(n.coerceIn(1f, 300f).dp).height(10.dp).clip(RoundedCornerShape(3.dp)).background(Accent))
                NumberEditor(t, n, 0f..maxOf(200f, t.orig.toFloat() * 2f), "dp", 1f)
            }
            Kind.MS -> {}
            Kind.FLOAT -> {
                val n = v.toFloatOrNull() ?: t.orig.toFloat()
                val mx = maxOf(1f, t.orig.toFloat() * 2f)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Slider(n.coerceIn(0f, mx), { x -> Studio.set(t, "%.2f".format(Locale.US, (x / 0.05f).roundToInt() * 0.05f)) }, Modifier.weight(1f), valueRange = 0f..mx)
                    Text(Studio.value(t), color = Color.White, fontSize = 12.sp, modifier = Modifier.width(46.dp))
                }
            }
            Kind.FWEIGHT -> androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(listOf("Thin", "Light", "Normal", "Medium", "SemiBold", "Bold", "ExtraBold", "Black")) { w -> Chip(w, v == w) { Studio.set(t, w) } }
                }
            }
            Kind.TEXT -> {
                OutlinedTextField(v, { Studio.set(t, it) }, Modifier.fillMaxWidth(), singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp))
            }
        }
        if (Studio.changed(t)) TextButton(onClick = { Studio.set(t, t.orig) }) { Text("Restaurar original (${t.orig})", fontSize = 11.sp) }
    }
}

@Composable
private fun NumberEditor(t: Token, n: Float, range: ClosedFloatingPointRange<Float>, unit: String, step: Float) {
    fun put(x: Float) {
        val r = (x / step).roundToInt() * step
        Studio.set(t, if (r % 1f == 0f) r.toInt().toString() else "%.1f".format(Locale.US, r))
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { put(n - step) }) { Text("−") }
        Slider(n.coerceIn(range.start, range.endInclusive), { put(it) }, Modifier.weight(1f), valueRange = range)
        TextButton(onClick = { put(n + step) }) { Text("+") }
        Text("${Studio.value(t)} $unit", color = Color.White, fontSize = 12.sp, modifier = Modifier.width(62.dp))
    }
}

@Composable
private fun ColorEditor(t: Token, hex: String) {
    val argb = hex.toLongOrNull(16)?.toInt() ?: 0xFF000000.toInt()
    val a = (argb ushr 24) and 255; val r = (argb shr 16) and 255; val g = (argb shr 8) and 255; val b = argb and 255
    fun put(a2: Int, r2: Int, g2: Int, b2: Int) = Studio.set(t, "%02X%02X%02X%02X".format(a2, r2, g2, b2))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(54.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF666666)).padding(2.dp).background(Color(argb)))
        Column(Modifier.weight(1f)) {
            OutlinedTextField(hex.uppercase(), { s -> val c = s.filter { it.isLetterOrDigit() }.take(8); if (c.length == 8 && c.toLongOrNull(16) != null) Studio.set(t, c.uppercase()) },
                singleLine = true, label = { Text("AARRGGBB", fontSize = 10.sp) }, textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp))
        }
    }
    @Composable fun ch(label: String, v: Int, col: Color, onV: (Int) -> Unit) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = col, fontSize = 11.sp, modifier = Modifier.width(18.dp))
            Slider(v.toFloat(), { onV(it.roundToInt()) }, Modifier.weight(1f).height(26.dp), valueRange = 0f..255f)
            Text("$v", color = Dim, fontSize = 11.sp, modifier = Modifier.width(28.dp))
        }
    }
    ch("A", a, Color.White) { put(it, r, g, b) }
    ch("R", r, Color(0xFFFF6B6B)) { put(a, it, g, b) }
    ch("G", g, Color(0xFF69DB7C)) { put(a, r, it, b) }
    ch("B", b, Color(0xFF74C0FC)) { put(a, r, g, it) }
}

// ---------------- Animaciones: linea de tiempo ----------------

@Composable
private fun TimelineTab() {
    val clips = remember(Studio.tokens) { Studio.tokens.filter { it.kind == Kind.MS } }
    var q by remember { mutableStateOf("") }
    var scr by remember { mutableStateOf<String?>(null) }
    val screens = remember(clips) { clips.map { Studio.screenOf(it.file) }.distinct().sorted() }
    val shown = clips.filter { (scr == null || Studio.screenOf(it.file) == scr) && (q.isBlank() || it.file.contains(q, true) || it.ctx.contains(q, true)) }.take(60)
    val maxMs = remember(clips, Studio.edits.size) { maxOf(1000f, (clips.maxOfOrNull { (Studio.value(it).toFloatOrNull() ?: 0f) } ?: 0f) * 1.15f) }
    val play = remember { Animatable(0f) }
    var playing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                scope.launch {
                    playing = true; play.snapTo(0f)
                    play.animateTo(maxMs, tween(maxMs.toInt(), easing = LinearEasing))
                    playing = false
                }
            }) { Text(if (playing) "Reproduciendo…" else "▶ Reproducir") }
            OutlinedTextField(q, { q = it }, Modifier.weight(1f), singleLine = true, label = { Text("Buscar", fontSize = 11.sp) })
        }
        androidx.compose.foundation.lazy.LazyRow(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item { Chip("Todas", scr == null) { scr = null } }
            items(screens) { n -> Chip(n, scr == n) { scr = n } }
        }
        Text("Arrastra el borde derecho de cada clip para cambiar su duración (${clips.size} animaciones). Escala: 0 – ${maxMs.toInt()} ms", color = Dim, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 12.dp))
        if (clips.isEmpty()) Text("Carga primero el zip del código en Inicio.", color = Dim, modifier = Modifier.padding(16.dp))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(shown, key = { it.key }) { t ->
                val ms = Studio.value(t).toFloatOrNull() ?: t.orig.toFloat()
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Panel).padding(8.dp)) {
                    Where(t)
                    BoxWithConstraints(Modifier.fillMaxWidth().height(30.dp).padding(top = 4.dp)) {
                        val trackPx = with(LocalDensity.current) { maxWidth.toPx() }
                        val w = maxWidth * (ms / maxMs).coerceIn(0.02f, 1f)
                        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(4.dp)).background(Color(0xFF2E2745)))
                        Box(Modifier.width(w).fillMaxSize().clip(RoundedCornerShape(4.dp)).background(if (Studio.changed(t)) Accent else Color(0xFF6D5BA8)))
                        if (playing || play.value > 0f) {
                            val prog = (play.value / ms).coerceIn(0f, 1f)
                            Box(Modifier.width(w * prog).fillMaxSize().clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.35f)))
                        }
                        Box(
                            Modifier.offset(x = w - 10.dp).width(14.dp).fillMaxSize().clip(RoundedCornerShape(4.dp)).background(Color.White)
                                .pointerInput(maxMs) {
                                    detectHorizontalDragGestures { change, dx ->
                                        change.consume()
                                        val cur = Studio.value(t).toFloatOrNull() ?: t.orig.toFloat()
                                        val nv = ((cur + dx / trackPx * maxMs) / 10f).roundToInt() * 10
                                        Studio.set(t, nv.coerceIn(0, 10000).toString())
                                    }
                                },
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${Studio.value(t)} ms", color = Color.White, fontSize = 12.sp)
                        Spacer(Modifier.weight(1f))
                        if (Studio.changed(t)) TextButton(onClick = { Studio.set(t, t.orig) }) { Text("Restaurar (${t.orig})", fontSize = 11.sp) }
                    }
                }
            }
        }
    }
}

// ---------------- Maqueta: posicion y tamano de elementos ----------------

private val presets = listOf("Pantalla del juego", "Segunda pantalla", "D-pad", "Botón A", "Botón B", "L", "R", "Start/Select", "Menú", "Música", "Mapa", "Barra de estado", "Otro")

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun MockupTab() {
    var land by remember { mutableStateOf(true) }
    var sel by remember { mutableStateOf<Long?>(null) }
    val items = Studio.layout.filter { it.land == land }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { land = true }, colors = ButtonDefaults.buttonColors(containerColor = if (land) Accent else Panel)) { Text("Horizontal") }
            Button(onClick = { land = false }, colors = ButtonDefaults.buttonColors(containerColor = if (!land) Accent else Panel)) { Text("Vertical") }
        }
        Text("Añade cajas, arrástralas y cambia su tamaño con la esquina. Lo que dibujes aquí me llega en el zip como instrucciones de posición.", color = Dim, fontSize = 12.sp)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val frameW = maxWidth
            val ratio = if (land) 20f / 9f else 9f / 20f
            val frameModifier = if (land) Modifier.fillMaxWidth().aspectRatio(ratio) else Modifier.width(frameW * 0.5f).aspectRatio(ratio)
            Box(frameModifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFF0B0914)).border(2.dp, Dim, RoundedCornerShape(10.dp))) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val pw = with(LocalDensity.current) { maxWidth.toPx() }
                    val ph = with(LocalDensity.current) { maxHeight.toPx() }
                    items.forEach { li ->
                        val isSel = sel == li.id
                        Box(
                            Modifier.offset { IntOffset((li.x * pw).roundToInt(), (li.y * ph).roundToInt()) }
                                .width(maxWidth * li.w).height(maxHeight * li.h)
                                .clip(RoundedCornerShape(6.dp)).background(Accent.copy(alpha = if (isSel) 0.55f else 0.3f))
                                .border(if (isSel) 2.dp else 1.dp, if (isSel) Color.White else Accent, RoundedCornerShape(6.dp))
                                .clickable { sel = li.id }
                                .pointerInput(li.id) {
                                    detectDragGestures(onDragStart = { sel = li.id }) { c, d ->
                                        c.consume()
                                        li.x = (li.x + d.x / pw).coerceIn(0f, 1f - li.w)
                                        li.y = (li.y + d.y / ph).coerceIn(0f, 1f - li.h)
                                        Studio.markDirty()
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(li.label, color = Color.White, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Box(
                                Modifier.align(Alignment.BottomEnd).size(18.dp).background(Color.White, RoundedCornerShape(topStart = 6.dp))
                                    .pointerInput(li.id) {
                                        detectDragGestures { c, d ->
                                            c.consume()
                                            li.w = (li.w + d.x / pw).coerceIn(0.04f, 1f - li.x)
                                            li.h = (li.h + d.y / ph).coerceIn(0.04f, 1f - li.y)
                                            Studio.markDirty()
                                        }
                                    },
                            )
                        }
                    }
                }
            }
        }
        Text("Añadir:", color = Color.White, fontSize = 12.sp)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            presets.forEach { p ->
                OutlinedButton(onClick = {
                    val id = System.nanoTime()
                    Studio.layout.add(LItem(id, p, 0.35f, 0.35f, 0.25f, 0.25f, land)); sel = id; Studio.markDirty()
                }) { Text(p, fontSize = 11.sp) }
            }
        }
        val cur = items.firstOrNull { it.id == sel }
        if (cur != null) Card {
            OutlinedTextField(cur.label, { cur.label = it; Studio.markDirty() }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Nombre", fontSize = 11.sp) })
            Text("x ${(cur.x * 100).roundToInt()}%  y ${(cur.y * 100).roundToInt()}%  ancho ${(cur.w * 100).roundToInt()}%  alto ${(cur.h * 100).roundToInt()}%", color = Dim, fontSize = 12.sp)
            TextButton(onClick = { Studio.layout.remove(cur); sel = null; Studio.markDirty() }) { Text("Eliminar caja") }
        }
    }
}

// ---------------- Orden y notas ----------------

@Composable
private fun OrderTab() {
    var newItem by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Orden de pestañas y menús", color = Color.White, fontWeight = FontWeight.Bold)
        Text("Reordena con las flechas; el orden llega en CAMBIOS.md.", color = Dim, fontSize = 12.sp)
        Studio.order.forEachIndexed { i, s ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Panel).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}. $s", color = Color.White, modifier = Modifier.weight(1f))
                TextButton(onClick = { if (i > 0) { val x = Studio.order.removeAt(i); Studio.order.add(i - 1, x); Studio.markDirty() } }) { Text("▲") }
                TextButton(onClick = { if (i < Studio.order.size - 1) { val x = Studio.order.removeAt(i); Studio.order.add(i + 1, x); Studio.markDirty() } }) { Text("▼") }
                TextButton(onClick = { Studio.order.removeAt(i); Studio.markDirty() }) { Text("✕") }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(newItem, { newItem = it }, Modifier.weight(1f), singleLine = true, label = { Text("Nuevo elemento", fontSize = 11.sp) })
            Button(onClick = { if (newItem.isNotBlank()) { Studio.order.add(newItem.trim()); newItem = ""; Studio.markDirty() } }) { Text("Añadir") }
        }
        Text("Notas para mí", color = Color.White, fontWeight = FontWeight.Bold)
        OutlinedTextField(Studio.notes, { Studio.notes = it; Studio.markDirty() }, Modifier.fillMaxWidth().height(160.dp), label = { Text("Ideas, referencias, cosas por pulir", fontSize = 11.sp) })
    }
}

// ---------------- Copias de seguridad ----------------

@Composable
private fun BackupsTab() {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val list = remember(tick, Studio.lastBackup) { Studio.listBackups(ctx) }
    Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Copia automática cada:", color = Color.White, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(1, 2, 5, 10, 30).forEach { m ->
                Button(onClick = { Studio.backupMin = m; Studio.markDirty() }, colors = ButtonDefaults.buttonColors(containerColor = if (Studio.backupMin == m) Accent else Panel)) { Text("$m min", fontSize = 12.sp) }
            }
        }
        Text("Se guardan las 40 últimas y solo si hubo cambios. Última: ${fmtTime(Studio.lastBackup)}", color = Dim, fontSize = 12.sp)
        Button(onClick = { Studio.saveState(ctx); Studio.backup(ctx, force = true); tick++ }) { Text("Crear copia ahora") }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(list, key = { it.name }) { f ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Panel).padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(f.name.removePrefix("copia_").removeSuffix(".json"), color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { Studio.restore(ctx, f); tick++ }) { Text("Restaurar") }
                    TextButton(onClick = { f.delete(); tick++ }) { Text("✕") }
                }
            }
        }
    }
}
