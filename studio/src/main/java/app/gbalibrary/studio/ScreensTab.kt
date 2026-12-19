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

/** Una linea del codigo con valores editables = una pieza de la pantalla. */
private class Elem(val line: Int, val tokens: List<Token>)

private fun colorOf(t: Token): Color = Color((Studio.value(t).toLongOrNull(16) ?: 0xFFFFFFFF).toInt())
private fun num(t: Token): Float = Studio.value(t).toFloatOrNull() ?: t.orig.toFloatOrNull() ?: 0f

@Composable
internal fun ScreensTab() {
    val all = Studio.tokens.filter { it.kind != Kind.MS }
    if (all.isEmpty()) { Text("Carga primero el zip del código en Inicio.", color = Dim, modifier = Modifier.padding(16.dp)); return }
    val screens = remember(Studio.tokens) { all.groupBy { Studio.screenOf(it.file) }.toSortedMap() }
    var screen by remember { mutableStateOf(screens.keys.firstOrNull { it.startsWith("Segunda") } ?: screens.keys.first()) }
    if (screen !in screens) screen = screens.keys.first()
    val ofScreen = screens[screen].orEmpty()
    val fns = remember(screen, ofScreen) { ofScreen.groupBy { it.fn }.toList().sortedBy { it.second.first().line } }
    var fn by remember(screen) { mutableStateOf<String?>(fns.firstOrNull()?.first) }
    val inFn = ofScreen.filter { fn == null || it.fn == fn }
    val elems = remember(inFn) { inFn.groupBy { it.file to it.line }.map { (k, v) -> Elem(k.second, v) }.sortedBy { it.line } }
    var selKey by remember(screen, fn) { mutableStateOf<String?>(null) }
    val selElem = elems.firstOrNull { e -> e.tokens.any { it.key == selKey } } ?: elems.firstOrNull()

    Column(Modifier.fillMaxSize()) {
        Text("PANTALLA", color = Dim, fontSize = 10.sp, modifier = Modifier.padding(start = 12.dp, top = 4.dp))
        LazyRow(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(screens.keys.toList()) { n -> Chip("$n (${screens[n]!!.size})", n == screen) { screen = n } }
        }
        Text("FUNCIÓN", color = Dim, fontSize = 10.sp, modifier = Modifier.padding(start = 12.dp, top = 4.dp))
        LazyRow(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item { Chip("Toda la pantalla", fn == null) { fn = null } }
            items(fns) { (n, ts) -> Chip("$n (${ts.size})", fn == n) { fn = n } }
        }
        Text("Así queda dibujada (aproximado). Toca una pieza para editarla.", color = Dim, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
        Preview(elems, selElem, Modifier.fillMaxWidth().height(250.dp).padding(horizontal = 10.dp)) { selKey = it.tokens.first().key }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (selElem != null) {
                Text("Pieza seleccionada · ${selElem.tokens.first().file.substringAfterLast('/')}:${selElem.line}", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                selElem.tokens.forEach { t -> TokenRow(t) }
            }
        }
    }
}

@Composable
private fun Preview(elems: List<Elem>, sel: Elem?, modifier: Modifier, onPick: (Elem) -> Unit) {
    // fondo: el primer color usado en un background(...) de esta funcion
    val bgTok = elems.flatMap { it.tokens }.firstOrNull { it.kind == Kind.COLOR && it.ctx.contains("background") }
    val bg = bgTok?.let { colorOf(it) } ?: Color(0xFF0B0914)
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(bg).border(2.dp, Dim, RoundedCornerShape(14.dp))) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            elems.take(80).forEach { e ->
                val isSel = e === sel
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable { onPick(e) }
                        .border(if (isSel) 2.dp else 0.dp, if (isSel) Accent else Color.Transparent, RoundedCornerShape(6.dp)).padding(3.dp),
                ) { Piece(e) }
            }
            if (elems.size > 80) Text("… y ${elems.size - 80} piezas más (elige una función)", color = Dim, fontSize = 10.sp)
        }
    }
}

@Composable
private fun Piece(e: Elem) {
    val text = e.tokens.firstOrNull { it.kind == Kind.TEXT }
    val col = e.tokens.firstOrNull { it.kind == Kind.COLOR }
    val size = e.tokens.firstOrNull { it.kind == Kind.SIZE }
    val dims = e.tokens.filter { it.kind == Kind.DIM }
    when {
        text != null -> Text(
            Studio.value(text), color = col?.let { colorOf(it) } ?: Color.White, fontSize = (size?.let { num(it) } ?: 13f).coerceIn(5f, 48f).sp,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        size != null -> Text("Aa 123", color = col?.let { colorOf(it) } ?: Color.White, fontSize = num(size).coerceIn(5f, 48f).sp)
        col != null && dims.isNotEmpty() -> Box(
            Modifier.width(num(dims[0]).coerceIn(4f, 300f).dp).height(num(dims.getOrElse(1) { dims[0] }).coerceIn(4f, 140f).dp)
                .clip(RoundedCornerShape(6.dp)).background(colorOf(col)),
        )
        col != null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(26.dp).clip(RoundedCornerShape(6.dp)).background(colorOf(col)))
            Text(e.tokens.first().ctx, color = Dim, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        dims.isNotEmpty() -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.width(num(dims[0]).coerceIn(2f, 240f).dp).height(8.dp).clip(RoundedCornerShape(3.dp)).background(Accent.copy(alpha = 0.7f)))
            Text(e.tokens.first().ctx, color = Dim, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
