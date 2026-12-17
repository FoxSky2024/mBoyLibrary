package app.gbalibrary.ui

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.webkit.WebView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import app.gbalibrary.data.Game
import app.gbalibrary.data.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Busca el id de YouTube del tráiler del juego (instancias publicas de Piped) y lo recuerda. */
object TrailerFinder {
    private val HOSTS = listOf("https://pipedapi.kavin.rocks", "https://api.piped.private.coffee", "https://pipedapi.adminforge.de")

    fun cleanTitle(t: String): String = t.replace(Regex("\\(.*?\\)|\\[.*?]"), " ").replace(Regex("\\s+"), " ").trim()

    fun find(ctx: Context, g: Game): String? {
        val prefs = ctx.getSharedPreferences("trailers", Context.MODE_PRIVATE)
        prefs.getString(g.id, null)?.let { if (it.isNotEmpty()) return it }
        val q = URLEncoder.encode(cleanTitle(g.title) + " trailer", "UTF-8")
        for (h in HOSTS) {
            try {
                val c = URL("$h/search?q=$q&filter=videos").openConnection() as HttpURLConnection
                c.connectTimeout = 5000; c.readTimeout = 6000
                val body = c.inputStream.bufferedReader().use { it.readText() }
                val items = JSONObject(body).optJSONArray("items") ?: continue
                for (i in 0 until items.length()) {
                    val it = items.getJSONObject(i)
                    val id = it.optString("url").substringAfter("v=", "")
                    val dur = it.optInt("duration", 0)
                    if (id.length == 11 && dur in 20..420) { prefs.edit().putString(g.id, id).apply(); return id }
                }
            } catch (e: Exception) { }
        }
        return null
    }

    fun unmetered(ctx: Context): Boolean = try {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        cm.activeNetworkInfo?.isConnected == true && !cm.isActiveNetworkMetered
    } catch (e: Exception) { false }
}

/** Tráiler de YouTube sin sonido, en bucle y a pantalla completa (se pone detras del contenido). Nada si no hay Wi-Fi o no se encuentra. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TrailerBackground(game: Game, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    if (!Settings.trailerBg.value) return
    val id by produceState<String?>(null, game.id) {
        value = withContext(Dispatchers.IO) {
            val cached = ctx.getSharedPreferences("trailers", Context.MODE_PRIVATE).getString(game.id, null)
            if (cached.isNullOrEmpty() && !TrailerFinder.unmetered(ctx)) null else TrailerFinder.find(ctx, game)
        }
    }
    val vid = id ?: return
    AndroidView(
        modifier = modifier,
        factory = { c ->
            WebView(c).apply {
                setBackgroundColor(android.graphics.Color.BLACK)
                settings.javaScriptEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                isClickable = false; isFocusable = false
                val html = "<html><head><meta name='viewport' content='width=device-width,initial-scale=1'><style>html,body{margin:0;height:100%;overflow:hidden;background:#000}" +
                    "iframe{position:absolute;top:50%;left:50%;width:100vw;height:56.25vw;min-height:100vh;min-width:177.78vh;transform:translate(-50%,-50%);border:0;pointer-events:none}</style></head><body>" +
                    "<iframe src='https://www.youtube-nocookie.com/embed/$vid?autoplay=1&mute=1&controls=0&loop=1&playlist=$vid&modestbranding=1&playsinline=1&rel=0&disablekb=1' allow='autoplay; encrypted-media'></iframe></body></html>"
                loadDataWithBaseURL("https://www.youtube-nocookie.com", html, "text/html", "utf-8", null)
            }
        },
        onRelease = { w -> try { w.loadUrl("about:blank"); w.destroy() } catch (e: Exception) { } },
    )
}
