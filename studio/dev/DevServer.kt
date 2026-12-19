package app.gbalibrary.dev

import android.app.Activity
import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.PixelCopy
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.ByteArrayInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Servidor local (solo 127.0.0.1) de la version Dev. GPokeSky Studio, en el mismo dispositivo, se empareja con un codigo
 * y despues puede: cambiar valores en vivo, saber que valores se usan en la pantalla actual, ver una captura y tocar la pantalla.
 */
object DevServer {
    const val PORT = 8765
    private var started = false
    private lateinit var app: Application
    @Volatile private var current: Activity? = null
    @Volatile private var lastFrame: ByteArray? = null
    private val main = Handler(Looper.getMainLooper())
    private val pin = (100000 + java.util.Random().nextInt(900000)).toString()

    private fun prefs() = app.getSharedPreferences("dev_server", Context.MODE_PRIVATE)

    fun start(application: Application) {
        if (started) return
        started = true
        app = application
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(a: Activity) {
                current = a
                if (prefs().getString("token", null) == null) main.postDelayed({ Toast.makeText(a, "Código de Studio: $pin", Toast.LENGTH_LONG).show() }, 800)
            }
            override fun onActivityPaused(a: Activity) { if (current === a) current = null }
            override fun onActivityCreated(a: Activity, b: android.os.Bundle?) {}
            override fun onActivityStarted(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, b: android.os.Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
        Thread {
            try {
                val ss = ServerSocket(PORT, 8, InetAddress.getByName("127.0.0.1"))
                while (true) {
                    val s = ss.accept()
                    Thread { try { handle(s) } catch (e: Throwable) { } finally { try { s.close() } catch (e: Throwable) { } } }.start()
                }
            } catch (e: Throwable) { }
        }.also { it.isDaemon = true }.start()
    }

    private fun readLine(ins: java.io.InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val c = ins.read()
            if (c < 0) return if (sb.isEmpty()) null else sb.toString()
            if (c == '\n'.code) return sb.toString().trimEnd('\r')
            sb.append(c.toChar())
        }
    }

    private fun handle(s: Socket) {
        s.soTimeout = 8000
        val ins = s.getInputStream()
        val req = readLine(ins) ?: return
        val parts = req.split(' ')
        if (parts.size < 2) return
        val method = parts[0]; val full = parts[1]
        val path = full.substringBefore('?')
        var len = 0; var token = ""
        while (true) {
            val h = readLine(ins) ?: break
            if (h.isEmpty()) break
            val i = h.indexOf(':'); if (i < 0) continue
            val k = h.substring(0, i).trim().lowercase(); val v = h.substring(i + 1).trim()
            if (k == "content-length") len = v.toIntOrNull() ?: 0
            if (k == "x-token") token = v
        }
        val body = if (len > 0) { val b = ByteArray(len); var r = 0; while (r < len) { val n = ins.read(b, r, len - r); if (n < 0) break; r += n }; String(b, 0, r, Charsets.UTF_8) } else ""
        val out = s.getOutputStream()
        fun send(code: Int, type: String, data: ByteArray) {
            out.write("HTTP/1.1 $code OK\r\nContent-Type: $type\r\nContent-Length: ${data.size}\r\nConnection: close\r\n\r\n".toByteArray()); out.write(data); out.flush()
        }
        fun json(o: Any, code: Int = 200) = send(code, "application/json", o.toString().toByteArray())

        if (path == "/pair" && method == "POST") {
            val o = JSONObject(body)
            if (o.optString("code") == pin) {
                val t = UUID.randomUUID().toString().replace("-", "")
                prefs().edit().putString("token", t).putString("name", o.optString("name", "dev")).apply()
                main.post { current?.let { Toast.makeText(it, "Studio conectado: ${o.optString("name", "dev")}", Toast.LENGTH_SHORT).show() } }
                json(JSONObject().put("token", t))
            } else json(JSONObject().put("error", "codigo incorrecto"), 403)
            return
        }
        if (path == "/ping") { json(JSONObject().put("ok", true).put("paired", prefs().getString("token", null) != null).put("authorized", token.isNotEmpty() && token == prefs().getString("token", null)).put("activity", current?.javaClass?.simpleName ?: "(en segundo plano)")); return }
        val saved = prefs().getString("token", null)
        if (saved == null || token != saved) { json(JSONObject().put("error", "sin autorizacion"), 401); return }

        when (path) {
            "/set" -> {
                val o = JSONObject(body)
                main.post { o.keys().forEach { k -> if (o.isNull(k)) Lv.over.remove(k) else Lv.over[k] = o.getString(k) } }
                json(JSONObject().put("ok", true))
            }
            "/clear" -> { main.post { Lv.over.clear() }; json(JSONObject().put("ok", true)) }
            "/state" -> json(JSONObject(Lv.over.toMap()))
            "/mark" -> { Lv.startRecording(); json(JSONObject().put("ok", true)) }
            "/active" -> json(JSONArray(Lv.activeKeys()))
            "/frame" -> {
                val f = capture() ?: lastFrame
                if (f == null) json(JSONObject().put("error", "sin imagen"), 404) else send(200, "image/jpeg", f)
            }
            "/touch" -> {
                val o = JSONObject(body)
                main.post { touch(o.getInt("a"), o.getDouble("x").toFloat(), o.getDouble("y").toFloat()) }
                json(JSONObject().put("ok", true))
            }
            else -> json(JSONObject().put("error", "no existe"), 404)
        }
    }

    private var downTime = 0L
    private fun touch(action: Int, fx: Float, fy: Float) {
        val a = current ?: return
        val v = a.window.decorView
        val x = fx * v.width; val y = fy * v.height
        val now = SystemClock.uptimeMillis()
        if (action == MotionEvent.ACTION_DOWN) downTime = now
        val e = MotionEvent.obtain(downTime, now, action, x, y, 0)
        v.dispatchTouchEvent(e); e.recycle()
    }

    private fun capture(): ByteArray? {
        val a = current ?: return null
        if (Build.VERSION.SDK_INT < 26) return null
        val v = a.window.decorView
        if (v.width <= 0 || v.height <= 0) return null
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        val latch = CountDownLatch(1)
        var ok = false
        try {
            PixelCopy.request(a.window, bmp, { r -> ok = r == PixelCopy.SUCCESS; latch.countDown() }, main)
            latch.await(1500, TimeUnit.MILLISECONDS)
        } catch (e: Throwable) { return null }
        if (!ok) return null
        val sc = 720f / bmp.width.coerceAtLeast(1)
        val small = if (sc < 1f) Bitmap.createScaledBitmap(bmp, 720, (bmp.height * sc).toInt().coerceAtLeast(1), true) else bmp
        val bo = ByteArrayOutputStream()
        small.compress(Bitmap.CompressFormat.JPEG, 70, bo)
        lastFrame = bo.toByteArray()
        return lastFrame
    }
}
