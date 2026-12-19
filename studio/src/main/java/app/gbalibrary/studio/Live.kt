package app.gbalibrary.studio

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Conexion con GPokeSky Dev (en el mismo dispositivo, por 127.0.0.1). Cuenta dev = nombre + token que entrega el emulador al emparejar. */
object Live {
    var port by mutableIntStateOf(8765)
    var devName by mutableStateOf("Dev")
    var token by mutableStateOf("")
    var connected by mutableStateOf(false)
    var status by mutableStateOf("Sin conexión")
    var activity by mutableStateOf("")
    var autoPush by mutableStateOf(true)
    var frame by mutableStateOf<ImageBitmap?>(null)
    var active by mutableStateOf<Set<String>>(emptySet())
    var recording by mutableStateOf(false)

    private val pending = LinkedHashMap<String, String?>()
    private var sender = false
    private val scope = CoroutineScope(Dispatchers.IO)

    private fun f(ctx: Context) = File(ctx.filesDir, "live.json")

    fun load(ctx: Context) {
        try {
            val o = JSONObject(f(ctx).readText())
            port = o.optInt("port", 8765); devName = o.optString("name", "Dev"); token = o.optString("token", "")
        } catch (e: Exception) { }
    }

    fun save(ctx: Context) {
        try { f(ctx).writeText(JSONObject().put("port", port).put("name", devName).put("token", token).toString()) } catch (e: Exception) { }
    }

    private fun call(method: String, path: String, body: String? = null): Pair<Int, ByteArray> {
        val c = URL("http://127.0.0.1:$port$path").openConnection() as HttpURLConnection
        c.connectTimeout = 2500; c.readTimeout = 4000; c.requestMethod = method
        if (token.isNotEmpty()) c.setRequestProperty("X-Token", token)
        if (body != null) { c.doOutput = true; c.setRequestProperty("Content-Type", "application/json"); c.outputStream.use { it.write(body.toByteArray()) } }
        val code = c.responseCode
        val data = (if (code < 400) c.inputStream else c.errorStream)?.use { it.readBytes() } ?: ByteArray(0)
        c.disconnect()
        return code to data
    }

    /** Comprueba la conexion; si no esta emparejado y hay codigo, se empareja. */
    suspend fun connect(ctx: Context, code: String) {
        status = "Conectando…"
        withContext(Dispatchers.IO) {
            try {
                var (c, d) = call("GET", "/ping")
                var o = JSONObject(String(d))
                if (!o.optBoolean("authorized")) {
                    if (code.isBlank()) { connected = false; status = "Falta el código que sale al abrir GPokeSky Dev"; return@withContext }
                    val (pc, pd) = call("POST", "/pair", JSONObject().put("code", code.trim()).put("name", devName).toString())
                    if (pc != 200) { connected = false; status = "Código incorrecto (o ya hay otro dispositivo emparejado)"; return@withContext }
                    token = JSONObject(String(pd)).getString("token"); save(ctx)
                    val r = call("GET", "/ping"); o = JSONObject(String(r.second))
                }
                connected = true; activity = o.optString("activity")
                status = "Conectado como $devName · ${activity}"
            } catch (e: Exception) { connected = false; status = "No se encuentra GPokeSky Dev (¿está abierta?): ${e.message}" }
        }
    }

    fun disconnect(ctx: Context) { connected = false; token = ""; save(ctx); status = "Desconectado" }

    /** Envia un valor (o null para quitarlo); se agrupan los cambios cada 120 ms. */
    fun push(key: String, value: String?) {
        if (!connected || !autoPush) return
        synchronized(pending) {
            pending[key] = value
            if (sender) return
            sender = true
        }
        scope.launch {
            delay(120)
            val batch = synchronized(pending) { val b = LinkedHashMap(pending); pending.clear(); sender = false; b }
            sendBatch(batch)
        }
    }

    private fun sendBatch(b: Map<String, String?>) {
        try {
            val o = JSONObject(); b.forEach { (k, v) -> o.put(k, v ?: JSONObject.NULL) }
            call("POST", "/set", o.toString())
        } catch (e: Exception) { connected = false; status = "Se perdió la conexión: ${e.message}" }
    }

    suspend fun pushAll() = withContext(Dispatchers.IO) { sendBatch(HashMap<String, String?>(Studio.edits.toMap())) }

    suspend fun clearLive() = withContext(Dispatchers.IO) { try { call("POST", "/clear", "{}") } catch (e: Exception) { } }

    suspend fun startRecording() = withContext(Dispatchers.IO) { try { call("POST", "/mark", "{}"); recording = true; active = emptySet() } catch (e: Exception) { status = "Error: ${e.message}" } }

    suspend fun fetchActive() = withContext(Dispatchers.IO) {
        try { val (_, d) = call("GET", "/active"); val a = JSONArray(String(d)); active = (0 until a.length()).map { a.getString(it) }.toSet() } catch (e: Exception) { status = "Error: ${e.message}" }
    }

    suspend fun fetchFrame() = withContext(Dispatchers.IO) {
        try {
            val (c, d) = call("GET", "/frame")
            if (c == 200) BitmapFactory.decodeByteArray(d, 0, d.size)?.let { frame = it.asImageBitmap() }
        } catch (e: Exception) { }
    }

    fun touch(action: Int, x: Float, y: Float) {
        if (!connected) return
        scope.launch { try { call("POST", "/touch", JSONObject().put("a", action).put("x", x.toDouble()).put("y", y.toDouble()).toString()) } catch (e: Exception) { } }
    }

    /** Hace destacar un valor en la pantalla del emulador durante un instante. */
    fun flash(t: Token) {
        if (!connected) return
        val loud = when (t.kind) {
            Kind.COLOR -> "FFFF00FF"
            Kind.SIZE, Kind.DIM -> ((Studio.value(t).toFloatOrNull() ?: 8f) * 1.6f + 6f).toString()
            Kind.TEXT -> "◉ " + Studio.value(t)
            Kind.FLOAT -> "1.0"
            else -> return
        }
        scope.launch {
            sendBatch(mapOf(t.key to loud)); delay(1100)
            sendBatch(mapOf(t.key to Studio.edits[t.key]))
        }
    }
}
