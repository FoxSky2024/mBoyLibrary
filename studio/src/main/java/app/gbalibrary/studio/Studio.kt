package app.gbalibrary.studio

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

enum class Kind(val label: String) { COLOR("Colores"), SIZE("Letra (sp)"), DIM("Medidas (dp)"), MS("Animaciones"), TEXT("Textos"), FLOAT("Proporciones y transparencias"), FWEIGHT("Grosor de letra") }

/** Un valor editable encontrado en el codigo: su posicion exacta en el archivo original. */
class Token(val key: String, val kind: Kind, val file: String, val line: Int, val start: Int, val end: Int, val orig: String, val ctx: String, val fn: String = "")

class LItem(val id: Long, label: String, x: Float, y: Float, w: Float, h: Float, val land: Boolean) {
    var label by mutableStateOf(label)
    var x by mutableStateOf(x)
    var y by mutableStateOf(y)
    var w by mutableStateOf(w)
    var h by mutableStateOf(h)
}

class FnInfo(val file: String, val name: String, val start: Int, val end: Int, val composable: Boolean, val private: Boolean)

/** Cierra el parentesis/llave que abre en [open], sin contar los de textos ni comentarios. -1 si no cierra. */
fun matchClose(t: String, open: Int): Int {
    val oc = t[open]; val cc = when (oc) { '(' -> ')'; '{' -> '}'; '[' -> ']'; else -> return -1 }
    var d = 0; var i = open
    while (i < t.length) {
        val c = t[i]
        when {
            c == '"' -> {
                if (t.startsWith("\"\"\"", i)) { val e = t.indexOf("\"\"\"", i + 3); if (e < 0) return -1; i = e + 2 }
                else { i++; while (i < t.length && t[i] != '"') { if (t[i] == '\\') i++; i++ } }
            }
            c == '\'' -> { i++; while (i < t.length && t[i] != '\'') { if (t[i] == '\\') i++; i++ } }
            c == '/' && i + 1 < t.length && t[i + 1] == '/' -> { while (i < t.length && t[i] != '\n') i++ }
            c == '/' && i + 1 < t.length && t[i + 1] == '*' -> { val e = t.indexOf("*/", i + 2); if (e < 0) return -1; i = e + 1 }
            c == oc -> d++
            c == cc -> { d--; if (d == 0) return i }
        }
        i++
    }
    return -1
}

object Studio {
    val files = LinkedHashMap<String, String>()
    var fnInfos by mutableStateOf<List<FnInfo>>(emptyList())
    var tokens by mutableStateOf<List<Token>>(emptyList())
    val edits = mutableStateMapOf<String, String>()
    val layout = mutableStateListOf<LItem>()
    val order = mutableStateListOf<String>()
    var notes by mutableStateOf("")
    var projectName by mutableStateOf("")
    var lastSave by mutableLongStateOf(0L)
    var lastBackup by mutableLongStateOf(0L)
    var backupMin by mutableIntStateOf(2)
    var message by mutableStateOf("")
    private var lastBackupHash = 0
    private var dirty = false

    private val defaultOrder = listOf("Inicio", "Pokédex", "Cajas", "Zonas", "Logros", "Mapa", "Música", "Video", "Ajustes")

    private val rx: List<Pair<Kind, Regex>> = listOf(
        Kind.COLOR to Regex("Color\\(0x([0-9A-Fa-f]{8})\\)"),
        Kind.SIZE to Regex("(\\d+(?:\\.\\d+)?)\\.sp\\b"),
        Kind.DIM to Regex("(\\d+(?:\\.\\d+)?)\\.dp\\b"),
        Kind.MS to Regex("(?:tween\\(\\s*(?:durationMillis\\s*=\\s*)?|durationMillis\\s*=\\s*|delayMillis\\s*=\\s*)(\\d+)"),
        Kind.FLOAT to Regex("(?:alpha\\s*=\\s*|\\.alpha\\(|\\.weight\\(|fillMax(?:Width|Height|Size)\\(|dampingRatio\\s*=\\s*|stiffness\\s*=\\s*)(\\d+(?:\\.\\d+)?)f\\b"),
        Kind.FWEIGHT to Regex("(?<![\\w.])FontWeight\\.(Thin|ExtraLight|Light|Normal|Medium|SemiBold|Bold|ExtraBold|Black)\\b"),
        Kind.TEXT to Regex("\\b(?:Text|MiniChip|AppButton|AppChip|Subtitle|Dim)\\(\\s*\"([^\"\\\\\\x24\\n]{2,80})\""),
    )

    private val fnRx = Regex("^(?:(?:private|internal|public|inline)\\s+)*(?:@\\w+\\s+)*fun\\s+(?:<[^>]*>\\s*)?(?:[\\w.<>]+\\.)?(\\w+)\\s*\\(")

    private val names = mapOf(
        "GameDock" to "Segunda pantalla (dock del juego)", "Audio" to "Música: reproductor y lista", "MusicScreen" to "Música: pantalla principal",
        "Achievements" to "Logros: aviso y lista", "Trophies" to "Trofeos y platinos", "PokeAchievements" to "Logros de Pokémon",
        "ProfileScreen" to "Perfil", "ProfileStats" to "Perfil: estadísticas", "ProfileLinks" to "Perfil: enlaces", "ProfileMock" to "Perfil: vista previa",
        "LibraryScreen" to "Biblioteca", "LibraryViewModel" to "Biblioteca: datos", "GameDetail" to "Ficha del juego", "GameMenu" to "Menú dentro del juego",
        "SettingsScreen" to "Ajustes", "SettingsParts" to "Ajustes: piezas", "ShopScreen" to "Tienda", "ShopCatalog" to "Tienda: catálogo", "ShopVisuals" to "Tienda: visuales",
        "ShelfView" to "Escaparate", "ShelfInspect" to "Escaparate: inspección", "ShelfPanel" to "Escaparate: panel", "ShelfSettings" to "Escaparate: ajustes",
        "Cart3D" to "Cartucho 3D", "Case3D" to "Caja 3D", "BoxArt3D" to "Portada 3D", "Cover3D" to "Portada 3D", "ControlsCanvas" to "Controles táctiles",
        "ControlLayout" to "Controles: disposición", "Gamepad" to "Mando", "PadSettingsUi" to "Mando: ajustes", "NewsScreen" to "Noticias", "Gallery" to "Galería de capturas",
        "BootScreen" to "Arranque", "LoadingScreen" to "Pantalla de carga", "EntrySplash" to "Entrada", "HomeBanners" to "Inicio: banners", "UserPicker" to "Usuarios",
        "StatHex" to "Hexágono de estadísticas", "PokeDetail" to "Pokémon: detalle", "PokePanel" to "Pokémon: panel", "PokeEncounters" to "Pokémon: zonas", "PokeSprite" to "Pokémon: sprites",
        "Theme" to "Tema y colores", "Design" to "Diseño base", "Panels" to "Paneles", "DockTheme" to "Segunda pantalla: tema", "Vinyl" to "Disco de música", "Keychain" to "Llaveros",
        "Stickers" to "Stickers", "Trailer" to "Tráiler", "Pip" to "Video flotante", "Season" to "Temporada", "DevScreen" to "Desarrollo", "UiEditor" to "Editor de interfaz",
        "PerfUi" to "Rendimiento", "StatusIndicators" to "Indicadores", "MenuNav" to "Menú principal", "VitrinaFx" to "Vitrina: efectos", "MainActivity" to "Actividad principal", "EmulatorActivity" to "Emulador",
    )

    fun screenOf(file: String): String {
        val base = file.substringAfterLast('/').removeSuffix(".kt")
        return names[base] ?: base.replace(Regex("([a-z])([A-Z])"), "$1 $2")
    }

    private val textExt = setOf("kt", "kts", "xml", "md", "json", "txt", "gradle", "properties", "yml", "yaml")

    private fun dir(ctx: Context) = File(ctx.filesDir, "project")
    private fun backups(ctx: Context) = File(ctx.filesDir, "backups")
    private fun stateFile(ctx: Context) = File(ctx.filesDir, "state.json")

    fun value(t: Token): String = edits[t.key] ?: t.orig
    fun changed(t: Token): Boolean = edits[t.key]?.let { it != t.orig } == true

    // ---------- proyecto ----------

    /** Carga el zip del repositorio (solo archivos de texto) y busca los valores editables. */
    fun importZip(ctx: Context, uri: Uri): Boolean {
        val found = LinkedHashMap<String, ByteArray>()
        try {
            ctx.contentResolver.openInputStream(uri)?.use { ins ->
                ZipInputStream(ins).use { z ->
                    var e: ZipEntry? = z.nextEntry
                    while (e != null) {
                        val n = e.name
                        if (!e.isDirectory && !n.contains("..") && n.substringAfterLast('.', "") in textExt) {
                            val bo = ByteArrayOutputStream()
                            z.copyTo(bo)
                            if (bo.size() <= 3_000_000) found[n] = bo.toByteArray()
                        }
                        e = z.nextEntry
                    }
                }
            }
        } catch (ex: Exception) { message = "No se pudo leer el zip: ${ex.message}"; return false }
        if (found.isEmpty()) { message = "El zip no tiene archivos de código"; return false }
        // los zips de GitHub traen una carpeta raiz (repo-main/...)
        val top = found.keys.map { it.substringBefore('/', "") }.distinct()
        val prefix = if (top.size == 1 && top[0].isNotEmpty() && found.keys.all { it.contains('/') }) top[0] + "/" else ""
        dir(ctx).deleteRecursively()
        files.clear()
        for ((n, b) in found) {
            val rel = n.removePrefix(prefix)
            val f = File(dir(ctx), rel)
            f.parentFile?.mkdirs()
            f.writeBytes(b)
            files[rel] = String(b, Charsets.UTF_8)
        }
        projectName = prefix.trimEnd('/').ifEmpty { "proyecto" }
        edits.clear(); layout.clear(); order.clear(); order.addAll(defaultOrder); notes = ""
        scan()
        markDirty()
        saveState(ctx)
        message = "Proyecto cargado: ${files.size} archivos, ${tokens.size} valores editables"
        return true
    }

    fun load(ctx: Context) {
        if (files.isNotEmpty()) return
        val d = dir(ctx)
        if (d.exists()) {
            d.walkTopDown().filter { it.isFile }.forEach { f ->
                files[f.relativeTo(d).path.replace('\\', '/')] = f.readText(Charsets.UTF_8)
            }
            scan()
        }
        loadStateFile(stateFile(ctx))
        if (order.isEmpty()) order.addAll(defaultOrder)
        if (files.isNotEmpty() && projectName.isEmpty()) projectName = "proyecto"
    }

    private fun insideString(line: String, col: Int): Boolean {
        var n = 0; var i = 0
        while (i < col) {
            val c = line[i]
            if (c == '\\') { i += 2; continue }
            if (c == '\'' && i + 2 < line.length && line[i + 2] == '\'') { i += 3; continue }
            if (c == '"') n++
            i++
        }
        return n % 2 == 1
    }

    private fun scan() {
        val out = ArrayList<Token>()
        for ((rel, text) in files) {
            if (!rel.endsWith(".kt") || !rel.contains("/java/")) continue
            var lineNo = 1
            var lineStart = 0
            var idx = 0
            var curFn = "(general)"
            while (idx <= text.length) {
                val nl = text.indexOf('\n', idx).let { if (it < 0) text.length else it }
                val line = text.substring(lineStart, nl)
                val tr = line.trim()
                if (line.length - line.trimStart().length <= 4) fnRx.find(tr)?.let { curFn = it.groupValues[1] }
                if (!(tr.startsWith("//") || tr.startsWith("*") || tr.startsWith("/*") || tr.startsWith("import "))) {
                    for ((kind, re) in rx) {
                        for (m in re.findAll(line)) {
                            val g = m.groups[1] ?: continue
                            val s = lineStart + g.range.first
                            if (kind != Kind.TEXT && insideString(line, g.range.first)) continue
                            out.add(Token("$rel#$s", kind, rel, lineNo, s, lineStart + g.range.last + 1, g.value, tr.take(110), curFn))
                        }
                    }
                }
                lineNo++
                lineStart = nl + 1
                idx = nl + 1
            }
        }
        tokens = out
        scanFns()
    }

    private val fnDecl = Regex("(?m)^( {0,4})((?:@\\w+\\s+)*)((?:(?:private|internal|public|inline)\\s+)*)fun\\s+(?:<[^>]*>\\s*)?(?:[\\w.<>?]+\\.)?(\\w+)\\s*\\(")

    private fun scanFns() {
        val out = ArrayList<FnInfo>()
        for ((rel, text) in files) {
            if (!rel.endsWith(".kt") || !rel.contains("/java/")) continue
            for (m in fnDecl.findAll(text)) {
                val p = m.range.last
                val pe = matchClose(text, p); if (pe < 0) continue
                var i = pe + 1
                while (i < text.length && text[i] != '{' && text[i] != '=' && text[i] != '\n') i++
                // cuerpo en bloque: la llave puede estar tras el tipo de retorno, en la misma linea
                if (i >= text.length || text[i] != '{') continue
                val e = matchClose(text, i); if (e < 0) continue
                val prev = text.substring(0, m.range.first).trimEnd().substringAfterLast('\n').trim()
                val comp = m.groupValues[2].contains("Composable") || prev == "@Composable"
                out.add(FnInfo(rel, m.groupValues[4], i + 1, e, comp, m.groupValues[3].contains("private")))
            }
        }
        fnInfos = out
        Interp.clear()
    }

    fun fnFor(name: String, file: String): FnInfo? = fnInfos.firstOrNull { it.name == name && it.file == file && it.composable } ?: fnInfos.firstOrNull { it.name == name && it.composable }

    /** Trozo [start, end) de un archivo con los cambios ya aplicados. */
    fun applyRange(file: String, start: Int, end: Int): String {
        val orig = files[file] ?: return ""
        val ts = tokens.filter { it.file == file && it.start >= start && it.end <= end && changed(it) }.sortedByDescending { it.start }
        if (ts.isEmpty()) return orig.substring(start, end)
        val sb = StringBuilder(orig.substring(start, end))
        for (t in ts) sb.replace(t.start - start, t.end - start, renderValue(t, edits[t.key] ?: t.orig))
        return sb.toString()
    }

    private fun renderValue(t: Token, v: String): String = when (t.kind) {
        Kind.TEXT -> v.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$").replace("\n", " ")
        else -> v
    }

    /** Texto del archivo con todos los cambios aplicados. */
    fun render(rel: String): String {
        val orig = files[rel] ?: return ""
        val ts = tokens.filter { it.file == rel && changed(it) }.sortedByDescending { it.start }
        if (ts.isEmpty()) return orig
        val sb = StringBuilder(orig)
        for (t in ts) sb.replace(t.start, t.end, renderValue(t, edits[t.key] ?: t.orig))
        return sb.toString()
    }

    fun changedTokens(): List<Token> = tokens.filter { changed(it) }

    // ---------- estado, autoguardado y copias ----------

    fun set(t: Token, v: String) { if (v == t.orig) edits.remove(t.key) else edits[t.key] = v; markDirty(); Live.push(t.key, if (v == t.orig) null else v) }
    fun markDirty() { dirty = true }

    private fun stateJson(): JSONObject {
        val o = JSONObject()
        o.put("project", projectName)
        val e = JSONObject(); edits.forEach { (k, v) -> e.put(k, v) }; o.put("edits", e)
        val l = JSONArray()
        layout.forEach { i -> l.put(JSONObject().put("id", i.id).put("label", i.label).put("x", i.x.toDouble()).put("y", i.y.toDouble()).put("w", i.w.toDouble()).put("h", i.h.toDouble()).put("land", i.land)) }
        o.put("layout", l)
        o.put("order", JSONArray(order.toList()))
        o.put("notes", notes)
        o.put("backupMin", backupMin)
        return o
    }

    private fun loadStateFile(f: File) {
        if (!f.exists()) return
        try { applyJson(JSONObject(f.readText())) } catch (e: Exception) { message = "Estado ilegible: ${e.message}" }
    }

    private fun applyJson(o: JSONObject) {
        edits.clear(); layout.clear(); order.clear()
        o.optJSONObject("edits")?.let { e -> e.keys().forEach { k -> edits[k] = e.getString(k) } }
        o.optJSONArray("layout")?.let { a ->
            for (i in 0 until a.length()) {
                val j = a.getJSONObject(i)
                layout.add(LItem(j.getLong("id"), j.getString("label"), j.getDouble("x").toFloat(), j.getDouble("y").toFloat(), j.getDouble("w").toFloat(), j.getDouble("h").toFloat(), j.getBoolean("land")))
            }
        }
        o.optJSONArray("order")?.let { a -> for (i in 0 until a.length()) order.add(a.getString(i)) }
        notes = o.optString("notes", "")
        backupMin = o.optInt("backupMin", 2)
        projectName = o.optString("project", projectName)
    }

    /** Guardado automatico (cada cambio). */
    fun saveState(ctx: Context) {
        try {
            stateFile(ctx).writeText(stateJson().toString())
            lastSave = System.currentTimeMillis()
            dirty = false
        } catch (e: Exception) { message = "No se pudo guardar: ${e.message}" }
    }

    /** Copia de seguridad con fecha; solo si hubo cambios desde la anterior (salvo force). Conserva las 40 ultimas. */
    fun backup(ctx: Context, force: Boolean = false) {
        val s = stateJson().toString()
        val h = s.hashCode()
        if (!force && h == lastBackupHash) return
        try {
            val d = backups(ctx); d.mkdirs()
            val name = "copia_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".json"
            File(d, name).writeText(s)
            lastBackupHash = h
            lastBackup = System.currentTimeMillis()
            d.listFiles()?.sortedBy { it.name }?.dropLast(40)?.forEach { it.delete() }
        } catch (e: Exception) { message = "No se pudo crear la copia: ${e.message}" }
    }

    fun listBackups(ctx: Context): List<File> = backups(ctx).listFiles()?.sortedByDescending { it.name } ?: emptyList()

    fun restore(ctx: Context, f: File) {
        backup(ctx, force = true) // lo actual no se pierde
        try { applyJson(JSONObject(f.readText())); saveState(ctx); message = "Copia restaurada" } catch (e: Exception) { message = "No se pudo restaurar: ${e.message}" }
    }

    fun tickAutosave(ctx: Context) { if (dirty) saveState(ctx) }

    // ---------- exportar ----------

    fun summary(): String {
        val sb = StringBuilder("# Cambios de GPokeSky Studio\n\n")
        val ch = changedTokens()
        sb.append("Valores cambiados: ${ch.size}\n\n")
        ch.groupBy { it.file }.forEach { (f, ts) ->
            sb.append("## $f\n")
            ts.sortedBy { it.line }.forEach { t -> sb.append("- l.${t.line} [${t.kind.label}] ${t.orig} -> ${value(t)}   (${t.ctx.take(70)})\n") }
            sb.append('\n')
        }
        if (order.isNotEmpty()) { sb.append("## Orden de pestañas/menús\n"); order.forEachIndexed { i, s -> sb.append("${i + 1}. $s\n") }; sb.append('\n') }
        if (layout.isNotEmpty()) {
            sb.append("## Maqueta (posiciones en % de la pantalla)\n")
            layout.forEach { i -> sb.append("- ${if (i.land) "horizontal" else "vertical"} ${i.label}: x=${(i.x * 100).toInt()} y=${(i.y * 100).toInt()} ancho=${(i.w * 100).toInt()} alto=${(i.h * 100).toInt()}\n") }
            sb.append('\n')
        }
        if (notes.isNotBlank()) sb.append("## Notas\n$notes\n")
        return sb.toString()
    }

    /** Zip para entregar: los archivos cambiados con la ruta del repo, CAMBIOS.md y el estado completo. */
    fun export(ctx: Context, uri: Uri): Boolean {
        return try {
            ctx.contentResolver.openOutputStream(uri)?.use { os ->
                ZipOutputStream(os).use { z ->
                    fun put(name: String, bytes: ByteArray) { z.putNextEntry(ZipEntry(name)); z.write(bytes); z.closeEntry() }
                    put("CAMBIOS.md", summary().toByteArray())
                    put("studio_estado.json", stateJson().toString(2).toByteArray())
                    changedTokens().map { it.file }.distinct().forEach { rel -> put("archivos/$rel", render(rel).toByteArray(Charsets.UTF_8)) }
                }
            }
            message = "Exportado"
            true
        } catch (e: Exception) { message = "No se pudo exportar: ${e.message}"; false }
    }
}
