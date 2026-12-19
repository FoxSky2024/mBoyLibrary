package app.gbalibrary.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Una llamada a un composable encontrada en el codigo (Column, Text, Panel...). */
class Node(
    val name: String, val file: String, val callStart: Int, val argStart: Int, val argEnd: Int,
    val children: List<Node>, val line: Int,
)

/**
 * Mini interprete de Compose: lee el cuerpo de una funcion @Composable, arma el arbol de llamadas
 * (Column/Row/Box/Text/Spacer/... y las funciones propias, que se expanden) y lo dibuja con los valores actuales.
 * Lo dinamico (estado, condiciones, datos reales) no se evalua: se dibuja la primera rama con valores de ejemplo.
 */
object Interp {
    private val containers = setOf("Column", "Row", "Box", "BoxWithConstraints", "LazyColumn", "LazyRow", "FlowRow", "FlowColumn", "Surface", "Card", "Scaffold", "AnimatedVisibility", "Crossfade", "ElevatedCard", "OutlinedCard")
    private val buttons = setOf("Button", "OutlinedButton", "TextButton", "IconButton", "FilledTonalButton", "ExtendedFloatingActionButton", "FloatingActionButton")
    private val leaves = setOf("Text", "Spacer", "Image", "Icon", "AsyncImage", "CoverImage", "Canvas", "OutlinedTextField", "TextField", "Slider", "Switch", "Checkbox", "Divider", "HorizontalDivider", "CircularProgressIndicator", "LinearProgressIndicator", "RadioButton")
    private val skipBlocks = setOf("LaunchedEffect", "DisposableEffect", "SideEffect", "remember", "derivedStateOf", "pointerInput", "drawBehind", "drawWithContent", "graphicsLayer", "onSizeChanged", "clickable", "combinedClickable", "produceState", "snapshotFlow", "rememberCoroutineScope", "launch", "withContext", "onGloballyPositioned", "layout", "offset", "composed", "rememberLauncherForActivityResult", "remember", "mutableStateOf", "BackHandler", "SideEffect", "onDispose")

    private val cache = HashMap<String, List<Node>>()
    fun clear() = cache.clear()

    fun parseFn(fi: FnInfo): List<Node> = cache.getOrPut(fi.file + "#" + fi.name + "#" + fi.start) {
        val text = Studio.files[fi.file] ?: return@getOrPut emptyList()
        try { parse(text, fi.start, fi.end, fi.file) } catch (e: Throwable) { emptyList() }
    }

    private fun isIdStart(c: Char) = c.isLetter() || c == '_'
    private fun isId(c: Char) = c.isLetterOrDigit() || c == '_'

    private fun lineOf(text: String, pos: Int): Int { var n = 1; for (i in 0 until pos) if (text[i] == '\n') n++; return n }

    private fun parse(text: String, from: Int, to: Int, file: String): List<Node> {
        val out = ArrayList<Node>()
        var i = from
        while (i < to) {
            val c = text[i]
            if (c == '"') { // texto
                if (text.startsWith("\"\"\"", i)) { val e = text.indexOf("\"\"\"", i + 3); i = if (e < 0) to else e + 3 }
                else { i++; while (i < to && text[i] != '"') { if (text[i] == '\\') i++; i++ }; i++ }
                continue
            }
            if (c == '/' && i + 1 < to && text[i + 1] == '/') { while (i < to && text[i] != '\n') i++; continue }
            if (c == '/' && i + 1 < to && text[i + 1] == '*') { val e = text.indexOf("*/", i + 2); i = if (e < 0) to else e + 2; continue }
            if (c == '\'') { i++; while (i < to && text[i] != '\'') { if (text[i] == '\\') i++; i++ }; i++; continue }
            if (!isIdStart(c) || (i > from && (isId(text[i - 1]) || text[i - 1] == '.'))) { i++; continue }
            var j = i
            while (j < to && isId(text[j])) j++
            val id = text.substring(i, j)
            var k = j
            while (k < to && (text[k] == ' ' || text[k] == '\t')) k++
            val hasArgs = k < to && text[k] == '('
            val argsEnd = if (hasArgs) matchClose(text, k) else -1
            // continuacion del "else": se ignora (solo se dibuja la primera rama)
            if (id == "else") {
                var m = j
                while (m < to && text[m].isWhitespace()) m++
                if (text.startsWith("if", m) && m + 2 < to && !isId(text[m + 2])) {
                    var p = m + 2
                    while (p < to && text[p] != '(') p++
                    val pe = if (p < to) matchClose(text, p) else -1
                    var q = if (pe < 0) to else pe + 1
                    while (q < to && text[q].isWhitespace()) q++
                    i = if (q < to && text[q] == '{') (matchClose(text, q).let { if (it < 0) to else it + 1 }) else q
                } else if (m < to && text[m] == '{') {
                    i = matchClose(text, m).let { if (it < 0) to else it + 1 }
                } else i = j
                continue
            }
            if (id in skipBlocks) {
                var e = j
                if (hasArgs && argsEnd > 0) e = argsEnd + 1
                var q = e
                while (q < to && (text[q] == ' ' || text[q] == '\t')) q++
                if (q < to && text[q] == '{') e = matchClose(text, q).let { if (it < 0) to else it + 1 }
                i = maxOf(e, j)
                continue
            }
            if (id == "content" && hasArgs && argsEnd > 0) {
                out.add(Node("Slot", file, i, k + 1, argsEnd, emptyList(), lineOf(text, i)))
                i = argsEnd + 1
                continue
            }
            val first = id[0]
            val userFn = if (first.isUpperCase() && id !in containers && id !in leaves && id !in buttons) Studio.fnFor(id, file) else null
            val isNode = first.isUpperCase() && (id in containers || id in leaves || id in buttons || userFn != null) && (hasArgs || id in containers || id in buttons || userFn != null)
            if (!isNode) { i = j; continue }
            var after = if (hasArgs && argsEnd > 0) argsEnd + 1 else j
            var q = after
            while (q < to && (text[q] == ' ' || text[q] == '\t')) q++
            var kids: List<Node> = emptyList()
            if (q < to && text[q] == '{') {
                val e = matchClose(text, q)
                if (e > 0) {
                    if (id !in leaves) kids = parse(text, q + 1, e, file)
                    after = e + 1
                }
            }
            val aS = if (hasArgs && argsEnd > 0) k + 1 else j
            val aE = if (hasArgs && argsEnd > 0) argsEnd else j
            out.add(Node(id, file, i, aS, aE, kids, lineOf(text, i)))
            i = after
        }
        return out
    }

    // ------------------------------------------------------------ evaluacion de valores

    private val pal = mapOf(
        "bg" to 0xFF14111F, "card" to 0xFF211B33, "panel" to 0xFF211B33, "accent" to 0xFFB794F6, "text" to 0xFFFFFFFF, "dim" to 0xFF9A93B5,
        "onAccent" to 0xFF000000, "surface" to 0xFF211B33, "primary" to 0xFFB794F6, "onSurface" to 0xFFFFFFFF, "background" to 0xFF14111F,
    )
    private val named = mapOf(
        "White" to Color.White, "Black" to Color.Black, "Transparent" to Color.Transparent, "Red" to Color.Red, "Green" to Color.Green,
        "Blue" to Color.Blue, "Gray" to Color.Gray, "Yellow" to Color.Yellow, "Cyan" to Color.Cyan, "Magenta" to Color.Magenta, "DarkGray" to Color.DarkGray, "LightGray" to Color.LightGray,
    )
    private val rxHex = Regex("Color\\(0x([0-9A-Fa-f]{8})\\)")
    private val rxNamed = Regex("Color\\.(\\w+)")
    private val rxPal = Regex("\\b(?:p|pal|palette|colors|LocalPalette\\.current|MaterialTheme\\.colorScheme)\\.(\\w+)")
    private val rxAlpha = Regex("\\.copy\\(\\s*alpha\\s*=\\s*([0-9.]+)f?")
    private val rxDp = Regex("(\\d+(?:\\.\\d+)?)\\.dp")
    private val rxSp = Regex("(\\d+(?:\\.\\d+)?)\\.sp")
    private val rxF = Regex("(\\d+(?:\\.\\d+)?)f")

    fun color(expr: String): Color? {
        var c: Color? = null
        rxHex.find(expr)?.let { c = Color(it.groupValues[1].toLong(16).toInt()) }
        if (c == null) rxNamed.find(expr)?.let { m -> named[m.groupValues[1]]?.let { c = it } }
        if (c == null) rxPal.find(expr)?.let { m -> pal[m.groupValues[1]]?.let { c = Color(it.toInt()) } }
        val a = rxAlpha.find(expr)?.groupValues?.get(1)?.toFloatOrNull()
        return if (c != null && a != null) c!!.copy(alpha = a.coerceIn(0f, 1f)) else c
    }

    private fun dp(s: String): Dp? = rxDp.find(s)?.groupValues?.get(1)?.toFloatOrNull()?.dp

    /** Parte "a, b = c, d" por comas de primer nivel. */
    fun splitTop(s: String): List<String> {
        val out = ArrayList<String>()
        var d = 0; var st = 0; var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '"') { i++; while (i < s.length && s[i] != '"') { if (s[i] == '\\') i++; i++ } }
            else if (c == '(' || c == '{' || c == '[') d++
            else if (c == ')' || c == '}' || c == ']') d--
            else if (c == ',' && d == 0) { out.add(s.substring(st, i)); st = i + 1 }
            i++
        }
        if (s.substring(st).isNotBlank()) out.add(s.substring(st))
        return out
    }

    private val rxNamedArg = Regex("^\\s*(\\w+)\\s*=\\s*(?!=)(.*)$", RegexOption.DOT_MATCHES_ALL)

    class Args(val pos: List<String>, val named: Map<String, String>)

    fun args(s: String): Args {
        val pos = ArrayList<String>(); val nm = LinkedHashMap<String, String>()
        for (p in splitTop(s)) {
            val m = rxNamedArg.find(p)
            if (m != null && !p.trimStart().startsWith("Modifier")) nm[m.groupValues[1]] = m.groupValues[2].trim() else pos.add(p.trim())
        }
        return Args(pos, nm)
    }

    private fun modifierChain(a: Args): String? =
        a.named["modifier"] ?: a.pos.firstOrNull { it.startsWith("Modifier") || it.startsWith("modifier") }

    private fun shapeOf(expr: String): Shape {
        if (expr.contains("CircleShape")) return CircleShape
        if (expr.contains("RoundedCornerShape")) { val r = dp(expr); return RoundedCornerShape(r ?: 8.dp) }
        return RectangleShape
    }

    /** Cadena Modifier.a(..).b(..) -> modificador real. */
    private fun buildModifier(chain: String?, scope: Any?): Modifier = try { buildModifier0(chain, scope) } catch (e: Throwable) { Modifier }

    private fun buildModifier0(chain: String?, scope: Any?): Modifier {
        var m: Modifier = Modifier
        if (chain == null) return m
        var i = chain.indexOfFirst { it == '.' }
        while (i in 0 until chain.length) {
            var j = i + 1
            while (j < chain.length && isId(chain[j])) j++
            val name = chain.substring(i + 1, j)
            var k = j
            while (k < chain.length && chain[k].isWhitespace()) k++
            var arg = ""
            var next = j
            if (k < chain.length && chain[k] == '(') {
                val e = matchClose(chain, k)
                if (e < 0) break
                arg = chain.substring(k + 1, e); next = e + 1
            }
            // lambda final (offset { }, drawBehind { }...): se salta
            var q = next
            while (q < chain.length && chain[q].isWhitespace()) q++
            if (q < chain.length && chain[q] == '{') { val e = matchClose(chain, q); next = if (e < 0) chain.length else e + 1 }
            val a = args(arg)
            m = when (name) {
                "fillMaxSize" -> m.fillMaxSize(rxF.find(arg)?.groupValues?.get(1)?.toFloatOrNull() ?: 1f)
                "fillMaxWidth" -> m.fillMaxWidth(rxF.find(arg)?.groupValues?.get(1)?.toFloatOrNull() ?: 1f)
                "fillMaxHeight" -> m.fillMaxHeight(rxF.find(arg)?.groupValues?.get(1)?.toFloatOrNull() ?: 1f)
                "width", "requiredWidth" -> dp(arg)?.let { m.width(it) } ?: m
                "height", "requiredHeight" -> dp(arg)?.let { m.height(it) } ?: m
                "size", "requiredSize" -> {
                    val all = rxDp.findAll(arg).map { it.groupValues[1].toFloat().dp }.toList()
                    when (all.size) { 0 -> m; 1 -> m.size(all[0]); else -> m.size(all[0], all[1]) }
                }
                "padding" -> m.padding(padOf(a))
                "background" -> {
                    val c = color(arg)
                    if (c != null) m.background(c, shapeOf(arg)) else m
                }
                "clip" -> m.clip(shapeOf(arg))
                "border" -> {
                    val w = dp(arg) ?: 1.dp
                    val c = color(arg)
                    if (c != null) m.border(w, c, shapeOf(arg)) else m
                }
                "alpha" -> m.alpha(rxF.find(arg)?.groupValues?.get(1)?.toFloatOrNull() ?: arg.trim().toFloatOrNull() ?: 1f)
                "aspectRatio" -> {
                    val parts = arg.split('/')
                    val r = if (parts.size == 2) (rxF.find(parts[0])?.groupValues?.get(1)?.toFloatOrNull() ?: parts[0].trim().toFloatOrNull() ?: 1f) / (rxF.find(parts[1])?.groupValues?.get(1)?.toFloatOrNull() ?: parts[1].trim().toFloatOrNull() ?: 1f)
                    else (rxF.find(arg)?.groupValues?.get(1)?.toFloatOrNull() ?: arg.trim().toFloatOrNull() ?: 1f)
                    if (r > 0.01f) m.aspectRatio(r) else m
                }
                "weight" -> {
                    val w = rxF.find(arg)?.groupValues?.get(1)?.toFloatOrNull() ?: arg.trim().toFloatOrNull() ?: 1f
                    when (scope) {
                        is ColumnScope -> with(scope) { m.weight(w) }
                        is RowScope -> with(scope) { m.weight(w) }
                        else -> m
                    }
                }
                else -> m
            }
            i = chain.indexOf('.', next).let { if (it < 0) -1 else it }
            if (i < 0) break
        }
        return m
    }

    private fun padOf(a: Args): androidx.compose.foundation.layout.PaddingValues {
        val allD = a.pos.map { dp(it) }
        if (a.named.isEmpty()) {
            return when (allD.size) {
                1 -> androidx.compose.foundation.layout.PaddingValues(allD[0] ?: 0.dp)
                2 -> androidx.compose.foundation.layout.PaddingValues(horizontal = allD[0] ?: 0.dp, vertical = allD[1] ?: 0.dp)
                4 -> androidx.compose.foundation.layout.PaddingValues(allD[0] ?: 0.dp, allD[1] ?: 0.dp, allD[2] ?: 0.dp, allD[3] ?: 0.dp)
                else -> androidx.compose.foundation.layout.PaddingValues(0.dp)
            }
        }
        fun g(vararg k: String): Dp? { for (x in k) a.named[x]?.let { v -> dp(v)?.let { return it } }; return null }
        val all = g("all") ?: 0.dp
        val h = g("horizontal") ?: all; val v = g("vertical") ?: all
        return androidx.compose.foundation.layout.PaddingValues(g("start", "left") ?: h, g("top") ?: v, g("end", "right") ?: h, g("bottom") ?: v)
    }

    // ------------------------------------------------------------ dibujo

    class Ctx(val sel: Node?, val onSel: (Node) -> Unit, val slot: List<Node>, val stack: List<String>, val depth: Int)

    private fun arrangement(expr: String?): Arrangement.HorizontalOrVertical? {
        if (expr == null) return null
        return when {
            expr.contains("spacedBy") -> Arrangement.spacedBy(dp(expr) ?: 0.dp)
            expr.contains("SpaceBetween") -> Arrangement.SpaceBetween
            expr.contains("SpaceEvenly") -> Arrangement.SpaceEvenly
            expr.contains("SpaceAround") -> Arrangement.SpaceAround
            else -> null
        }
    }

    private fun fontWeight(e: String?): FontWeight? = when {
        e == null -> null
        e.contains("Black") -> FontWeight.Black
        e.contains("ExtraBold") -> FontWeight.ExtraBold
        e.contains("Bold") -> FontWeight.Bold
        e.contains("SemiBold") -> FontWeight.SemiBold
        e.contains("Medium") -> FontWeight.Medium
        else -> null
    }

    private fun textOf(a: Args): String {
        val raw = a.named["text"] ?: a.pos.firstOrNull { it.startsWith("\"") } ?: return "texto"
        val t = raw.trim().removePrefix("\"\"\"").removePrefix("\"").removeSuffix("\"\"\"").removeSuffix("\"")
        return t.replace(Regex("\\$\\{[^}]*\\}"), "•").replace(Regex("\\$\\w+"), "•").replace("\\n", " ")
    }

    @Composable
    fun Render(n: Node, scope: Any?, ctx: Ctx) {
        val argText = Studio.applyRange(n.file, n.argStart, n.argEnd)
        val a = args(argText)
        val selected = ctx.sel === n
        var mod = buildModifier(modifierChain(a), scope)
        val selMod = if (selected) Modifier.border(2.dp, Color(0xFFFFD43B), RoundedCornerShape(3.dp)) else Modifier
        val tap = Modifier.clickable { ctx.onSel(n) }
        val m = mod.then(selMod).then(tap)
        when {
            n.name == "Text" -> {
                val size = rxSp.find(a.named["fontSize"] ?: "")?.groupValues?.get(1)?.toFloatOrNull() ?: 14f
                Text(
                    textOf(a), m, color = a.named["color"]?.let { color(it) } ?: Color.White, fontSize = size.sp,
                    fontWeight = fontWeight(a.named["fontWeight"]), maxLines = a.named["maxLines"]?.trim()?.toIntOrNull() ?: 4, overflow = TextOverflow.Ellipsis,
                )
            }
            n.name == "Slot" -> ctx.slot.forEach { Render(it, scope, Ctx(ctx.sel, ctx.onSel, emptyList(), emptyList(), ctx.depth)) }
            n.name == "Spacer" -> Spacer(m)
            n.name in leaves -> {
                // imagenes, iconos, lienzos y controles: marcador del tamano indicado
                val hasSize = modifierChain(a)?.let { it.contains("size(") || it.contains("width(") || it.contains("fillMax") } == true
                Box(
                    (if (hasSize) m else m.size(if (n.name == "Divider" || n.name == "HorizontalDivider") 1.dp else 28.dp))
                        .background(Color(0x33FFFFFF), RoundedCornerShape(4.dp)),
                    contentAlignment = Alignment.Center,
                ) { if (n.name in setOf("Image", "AsyncImage", "CoverImage", "Icon")) Text("▣", color = Color(0x88FFFFFF), fontSize = 12.sp) }
            }
            n.name in buttons -> Box(
                m.background(color(a.named["containerColor"] ?: a.named["colors"] ?: "") ?: Color(0xFF6D5BA8), RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) { Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { n.children.forEach { Render(it, this, Ctx(ctx.sel, ctx.onSel, ctx.slot, ctx.stack, ctx.depth)) } } }
            n.name in containers -> {
                val bg = (a.named["color"] ?: a.named["containerColor"])?.let { color(it) }
                val cm = if (bg != null) m.background(bg) else m
                when (n.name) {
                    "Column", "LazyColumn", "FlowColumn" -> Column(
                        cm, verticalArrangement = arrangement(a.named["verticalArrangement"]) ?: Arrangement.Top,
                        horizontalAlignment = if (a.named["horizontalAlignment"]?.contains("Center") == true) Alignment.CenterHorizontally else if (a.named["horizontalAlignment"]?.contains("End") == true) Alignment.End else Alignment.Start,
                    ) { n.children.forEach { Render(it, this, ctx) } }
                    "Row", "LazyRow", "FlowRow" -> Row(
                        cm, horizontalArrangement = arrangement(a.named["horizontalArrangement"]) ?: Arrangement.Start,
                        verticalAlignment = if (a.named["verticalAlignment"]?.contains("Center") == true) Alignment.CenterVertically else if (a.named["verticalAlignment"]?.contains("Bottom") == true) Alignment.Bottom else Alignment.Top,
                    ) { n.children.forEach { Render(it, this, ctx) } }
                    else -> Box(cm, contentAlignment = alignOf(a.named["contentAlignment"])) { n.children.forEach { Render(it, this, ctx) } }
                }
            }
            else -> {
                // funcion propia: se expande su cuerpo; el contenido que se le pasa va donde llame a content()
                val fi = Studio.fnFor(n.name, n.file)
                if (fi != null && ctx.depth < 6 && n.name !in ctx.stack) {
                    val body = parseFn(fi)
                    val inner = Ctx(ctx.sel, ctx.onSel, n.children, ctx.stack + n.name, ctx.depth + 1)
                    body.forEach { Render(it, scope, inner) }
                }
            }
        }
    }

    private fun alignOf(e: String?): Alignment = when {
        e == null -> Alignment.TopStart
        e.contains("BottomEnd") -> Alignment.BottomEnd
        e.contains("BottomCenter") -> Alignment.BottomCenter
        e.contains("BottomStart") -> Alignment.BottomStart
        e.contains("TopEnd") -> Alignment.TopEnd
        e.contains("TopCenter") -> Alignment.TopCenter
        e.contains("CenterEnd") -> Alignment.CenterEnd
        e.contains("CenterStart") -> Alignment.CenterStart
        e.contains("Center") -> Alignment.Center
        else -> Alignment.TopStart
    }
}
