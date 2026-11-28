package app.mboy.creator

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

val RarityNames = listOf("comun", "raro", "epico", "legendario")
val RarityLabels = listOf("Común", "Raro", "Épico", "Legendario")

enum class Kind(val label: String, val dir: String) { KEYCHAIN("Llavero 3D", "keychains3d"), BANNER("Banner", "banners"), FRAME("Marco", "frames") }

/** Un objeto creado. Los llaveros guardan sus 4 vistas; banners y marcos guardan el PNG ya renderizado en un archivo. */
class Item(
    val id: String,
    var kind: Kind,
    var name: String = "nuevo",
    var rarity: Int = 0,
    var price: Int = 50,
    var fx: Int = 0,
    var round: Boolean = false,
    var depth: Int = 8,
    var views: Views = Views(),
    var frameBanner: Boolean = false,
) {
    val fileName: String get() = "${RarityNames[rarity]}_${price}_${slug(name)}"
}

fun slug(s: String): String {
    val t = s.trim().lowercase().replace(Regex("[^a-z0-9áéíóúñ]+"), "-").trim('-')
    return t.ifEmpty { "objeto" }
}

object Store {
    val items = androidx.compose.runtime.mutableStateListOf<Item>()
    private lateinit var dir: File

    fun init(ctx: Context) {
        dir = File(ctx.filesDir, "items").apply { mkdirs() }
        items.clear()
        val f = File(dir, "items.json")
        if (!f.exists()) return
        runCatching {
            val arr = JSONArray(f.readText())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val it = Item(o.getString("id"), Kind.valueOf(o.getString("kind")), o.optString("name", "nuevo"), o.optInt("rarity"), o.optInt("price", 50),
                    o.optInt("fx"), o.optBoolean("round", false), o.optInt("depth", 8), frameBanner = o.optBoolean("frameBanner"))
                val v = o.optJSONArray("views")
                if (v != null && v.length() == 4) {
                    val all = it.views.all()
                    for (k in 0 until 4) decodeInts(v.getString(k), all[k])
                }
                items += it
            }
        }
    }

    fun save() {
        val arr = JSONArray()
        items.forEach {
            val o = JSONObject().put("id", it.id).put("kind", it.kind.name).put("name", it.name).put("rarity", it.rarity)
                .put("price", it.price).put("fx", it.fx).put("round", it.round).put("depth", it.depth).put("frameBanner", it.frameBanner)
            if (it.kind == Kind.KEYCHAIN) o.put("views", JSONArray(it.views.all().map { v -> encodeInts(v) }))
            arr.put(o)
        }
        File(dir, "items.json").writeText(arr.toString())
    }

    fun newId() = System.currentTimeMillis().toString(36)
    fun png(item: Item) = File(dir, "${item.id}.png")
    fun delete(item: Item) { items.remove(item); png(item).delete(); save() }

    fun savePng(item: Item, bmp: Bitmap) {
        png(item).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        save()
    }

    private fun encodeInts(a: IntArray): String {
        val b = ByteBuffer.allocate(a.size * 4); a.forEach { b.putInt(it) }
        return Base64.encodeToString(b.array(), Base64.NO_WRAP)
    }

    private fun decodeInts(s: String, into: IntArray) {
        val b = ByteBuffer.wrap(Base64.decode(s, Base64.NO_WRAP))
        for (i in into.indices) if (b.remaining() >= 4) into[i] = b.getInt()
    }

    /** ZIP listo para pasarmelo: <tipo>/<rareza>_<precio>_<nombre>.png (+ .json en los llaveros 3D) y manifest.json. */
    fun exportZip(ctx: Context): File {
        val out = File(ctx.cacheDir, "mboy-creator-export.zip")
        val manifest = JSONArray()
        ZipOutputStream(out.outputStream()).use { z ->
            fun put(name: String, bytes: ByteArray) { z.putNextEntry(ZipEntry(name)); z.write(bytes); z.closeEntry() }
            fun pngBytes(b: Bitmap) = java.io.ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
            for (it in items) {
                val base = "${it.kind.dir}/${it.fileName}"
                when (it.kind) {
                    Kind.KEYCHAIN -> {
                        val slices = carve(it.views, it.round, it.depth)
                        put("$base.png", pngBytes(stripBitmap(slices)))
                        put("$base.json", JSONObject().put("name", it.name).put("rarity", RarityNames[it.rarity]).put("price", it.price)
                            .put("fx", it.fx).put("fxName", FxNames[it.fx]).put("slices", S).put("sliceSize", S)
                            .put("layout", "tira horizontal, suelo = primera rebanada").toString(2).toByteArray())
                    }
                    else -> {
                        val f = png(it)
                        if (!f.exists()) continue
                        put("$base.png", f.readBytes())
                    }
                }
                manifest.put(JSONObject().put("kind", it.kind.name).put("file", "$base.png").put("name", it.name)
                    .put("rarity", RarityNames[it.rarity]).put("price", it.price).put("fx", it.fx))
            }
            put("manifest.json", manifest.toString(2).toByteArray())
        }
        return out
    }
}
