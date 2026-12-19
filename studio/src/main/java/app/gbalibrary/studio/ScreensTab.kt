package app.gbalibrary.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.graphics.TransformOrigin
import kotlin.math.roundToInt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun Chip(text: String, sel: Boolean, onClick: () -> Unit) {
    Text(
        text, color = if (sel) Color.Black else Color.White, fontSize = 12.sp, maxLines = 1, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (sel) Accent else Panel).clickable { onClick() }.padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

@Composable
internal fun ScreensTab() {
    val fns = Studio.fnInfos.filter { it.composable }
    if (fns.isEmpty()) { Text("Carga primero el zip del código en Inicio.", color = Dim, modifier = Modifier.padding(16.dp)); return }
    val screens = remember(fns) { fns.groupBy { Studio.screenOf(it.file) }.toSortedMap() }
    var screen by remember { mutableStateOf(screens.keys.firstOrNull { it.startsWith("Segunda") } ?: screens.keys.first()) }
    if (screen !in screens) screen = screens.keys.first()
    val list = remember(screen, fns) { screens[screen].orEmpty().sortedWith(compareBy<FnInfo> { it.private }.thenByDescending { it.end - it.start }) }
    var fnName by remember(screen) { mutableStateOf(list.firstOrNull()?.name ?: "") }
    val fi = list.firstOrNull { it.name == fnName } ?: list.firstOrNull()
    var land by remember { mutableStateOf(false) }
    var sel by remember(screen, fnName) { mutableStateOf<Node?>(null) }
    var showAll by remember(screen, fnName) { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text("PANTALLA", color = Dim, fontSize = 10.sp, modifier = Modifier.padding(start = 12.dp, top = 4.dp))
        LazyRow(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(screens.keys.toList()) { n -> Chip(n, n == screen) { screen = n } }
        }
        Text("FUNCIÓN (parte de la pantalla)", color = Dim, fontSize = 10.sp, modifier = Modifier.padding(start = 12.dp, top = 4.dp))
        LazyRow(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(list) { f -> Chip(f.name, f.name == fi?.name) { fnName = f.name } }
        }
        Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Chip("Vertical", !land) { land = false }
            Chip("Horizontal", land) { land = true }
            Text("Toca una pieza para editarla", color = Dim, fontSize = 11.sp)
        }
        if (fi != null) Frame(fi, land, sel, Modifier.padding(horizontal = 10.dp)) { sel = it }
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val s = sel
            if (s != null) {
                val own = Studio.tokens.filter { it.file == s.file && it.start >= s.argStart && it.start < s.argEnd }
                Text("${s.name} · ${s.file.substringAfterLast('/')}:${s.line}", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                if (own.isEmpty()) Text("Esta pieza no tiene valores propios en su llamada; toca otra o abre la lista de la función.", color = Dim, fontSize = 12.sp)
                own.forEach { t -> TokenRow(t) }
            }
            if (fi != null) {
                TextButton(onClick = { showAll = !showAll }) { Text(if (showAll) "Ocultar valores de la función" else "Ver todos los valores de la función", fontSize = 12.sp) }
                if (showAll) Studio.tokens.filter { it.file == fi.file && it.start >= fi.start && it.start < fi.end && it.kind != Kind.MS }.take(60).forEach { t -> TokenRow(t) }
            }
        }
    }
}

/** Marco de telefono con la pantalla dibujada por el interprete, escalado para caber a lo ancho. */
@Composable
private fun Frame(fi: FnInfo, land: Boolean, sel: Node?, modifier: Modifier, onSel: (Node) -> Unit) {
    val nodes = remember(fi, Studio.tokens) { Interp.parseFn(fi) }
    val fw = if (land) 780 else 390
    val fh = if (land) 360 else 780
    val dens = LocalDensity.current.density
    Box(
        modifier.fillMaxWidth().layout { measurable, c ->
            val wPx = (fw * dens).roundToInt(); val hPx = (fh * dens).roundToInt()
            val p = measurable.measure(Constraints.fixed(wPx, hPx))
            val sc = minOf(c.maxWidth.toFloat() / wPx, 1.4f)
            layout((wPx * sc).roundToInt(), (hPx * sc).roundToInt()) {
                p.placeRelativeWithLayer(0, 0) { scaleX = sc; scaleY = sc; transformOrigin = TransformOrigin(0f, 0f) }
            }
        }.clip(RoundedCornerShape(16.dp)).background(Color(0xFF14111F)).border(2.dp, Dim, RoundedCornerShape(16.dp)),
    ) {
        val ctx = Interp.Ctx(sel, onSel, emptyList(), listOf(fi.name), 0)
        Column(Modifier.fillMaxSize()) {
            if (nodes.isEmpty()) Text("Esta función no dibuja piezas reconocibles (usa elementos propios o dinámicos).", color = Dim, fontSize = 12.sp, modifier = Modifier.padding(16.dp))
            nodes.forEach { Interp.Render(it, this, ctx) }
        }
    }
}
