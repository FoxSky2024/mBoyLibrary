package app.mboy

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import java.awt.image.BufferedImage
import java.io.File
import javax.swing.JFileChooser

class Game(val path: String, val title: String, val system: String)

private val SYSTEM_COLORS = mapOf(
    "GBA" to Color(0xFF5E35B1), "GB" to Color(0xFF7CB342), "GBC" to Color(0xFF00897B), "DS" to Color(0xFF8E24AA),
    "NES" to Color(0xFFC62828), "SNES" to Color(0xFF6A5ACD), "PCE" to Color(0xFFEF6C00), "PS1" to Color(0xFF546E7A),
)

fun scan(dir: String): List<Game> {
    if (dir.isBlank()) return emptyList()
    val root = File(dir)
    if (!root.isDirectory) return emptyList()
    return root.walkTopDown().maxDepth(5).filter { it.isFile && it.extension.lowercase() in Cores.systemOf }
        .map { Game(it.absolutePath, it.nameWithoutExtension.replace(Regex("\\s*[\\[(][^\\])]*[\\])]"), "").trim(), Cores.systemOf.getValue(it.extension.lowercase())) }
        .sortedBy { it.title.lowercase() }.toList()
}

fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = "mBoy Library", state = rememberWindowState(size = DpSize(1100.dp, 720.dp))) {
        MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFFB388FF))) {
            Surface(Modifier.fillMaxSize(), color = Color(0xFF101018)) { App() }
        }
    }
}

@Composable
fun App() {
    var playing by remember { mutableStateOf<Game?>(null) }
    val g = playing
    if (g == null) LibraryScreen { playing = it } else EmulatorScreen(g) { playing = null }
}

@Composable
fun LibraryScreen(onPlay: (Game) -> Unit) {
    var dir by remember { mutableStateOf(Config.romDir) }
    var games by remember { mutableStateOf(scan(dir)) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("Todos") }
    val chips = listOf("Todos") + games.map { it.system }.distinct()
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("mBoy Library", fontSize = 24.sp, fontWeight = FontWeight.Black, color = Color.White)
            Spacer(Modifier.weight(1f))
            OutlinedTextField(query, { query = it }, singleLine = true, placeholder = { Text("Buscar") }, modifier = Modifier.width(240.dp))
            Button({
                val fc = JFileChooser().apply { fileSelectionMode = JFileChooser.DIRECTORIES_ONLY; dialogTitle = "Carpeta de ROMs" }
                if (fc.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                    dir = fc.selectedFile.absolutePath; Config.romDir = dir; games = scan(dir)
                }
            }) { Text("Carpeta de ROMs") }
            OutlinedButton({ games = scan(dir) }) { Text("Reescanear") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            chips.forEach { c -> FilterChip(filter == c, { filter = c }, { Text(c) }) }
        }
        val shown = games.filter { (filter == "Todos" || it.system == filter) && it.title.contains(query, true) }
        if (games.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(if (dir.isBlank()) "Elige tu carpeta de ROMs para empezar" else "No se encontraron juegos en $dir", color = Color(0xFF9AA5B1))
            }
        } else {
            LazyVerticalGrid(GridCells.Adaptive(170.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(shown) { g ->
                    val col = SYSTEM_COLORS[g.system] ?: Color.Gray
                    Column(
                        Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFF1B1B28)).clickable { onPlay(g) }.padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(8.dp)).background(col.copy(alpha = 0.35f)),
                            contentAlignment = Alignment.Center,
                        ) { Text(g.system, color = Color.White, fontWeight = FontWeight.Black, fontSize = 26.sp) }
                        Text(g.title, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

private fun joyBit(k: Key): Int = when (k) {
    Key.Z -> 0; Key.A -> 1; Key.ShiftRight, Key.Backspace -> 2; Key.Enter -> 3
    Key.DirectionUp -> 4; Key.DirectionDown -> 5; Key.DirectionLeft -> 6; Key.DirectionRight -> 7
    Key.X -> 8; Key.S -> 9; Key.Q -> 10; Key.W -> 11
    else -> -1
}

@Composable
fun EmulatorScreen(game: Game, onExit: () -> Unit) {
    var frame by remember { mutableStateOf<BufferedImage?>(null) }
    var aspect by remember { mutableStateOf(4f / 3f) }
    var error by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableStateOf(0) }
    val host = remember(game) { RetroHost(game.path, { img, a -> frame = img; aspect = a; tick++ }, { error = it }) }
    val focus = remember { FocusRequester() }
    DisposableEffect(host) { host.start(); onDispose { host.stop() } }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Box(
        Modifier.fillMaxSize().background(Color.Black).focusRequester(focus).focusable().onKeyEvent { e ->
            if (e.key == Key.Escape) { if (e.type == KeyEventType.KeyUp) onExit(); return@onKeyEvent true }
            val b = joyBit(e.key)
            if (b < 0) return@onKeyEvent false
            host.keys = if (e.type == KeyEventType.KeyDown) host.keys or (1 shl b) else host.keys and (1 shl b).inv()
            true
        },
        contentAlignment = Alignment.Center,
    ) {
        val img = frame
        if (img != null) {
            val bmp = remember(tick) { img.toComposeImageBitmap() }
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val w = minOf(maxWidth.value, maxHeight.value * aspect)
                Canvas(Modifier.size(w.dp, (w / aspect).dp)) {
                    drawImage(bmp, dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.None)
                }
            }
        }
        error?.let {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(it, color = Color(0xFFFF8A80)); Button(onExit) { Text("Volver") }
            }
        }
        Text("Esc: salir · Flechas · Z=B X=A A=Y S=X Q/W=L/R · Enter=Start · Shift der.=Select", color = Color(0x88FFFFFF), fontSize = 11.sp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(6.dp))
    }
}
