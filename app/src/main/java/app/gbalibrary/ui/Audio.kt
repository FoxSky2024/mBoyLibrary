package app.gbalibrary.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.ToneGenerator
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.documentfile.provider.DocumentFile
import android.provider.DocumentsContract
import app.gbalibrary.data.Settings
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Musica de fondo de la biblioteca: una CARPETA como playlist (mp3 / m4a / ogg ...), en orden o
 * aleatorio, en bucle. Tambien acepta el archivo suelto de la version anterior. Apagada por defecto.
 * Solo suena en la biblioteca (se pausa al entrar a un juego).
 */
object Music {
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private val EXT = setOf("mp3", "m4a", "ogg", "oga", "aac", "wav", "flac", "opus")

    // Estado observable (vinilo)
    val playing = mutableStateOf(false)
    val title = mutableStateOf("")
    val artist = mutableStateOf("")
    val art = mutableStateOf<ImageBitmap?>(null)
    val trackStamp = mutableIntStateOf(0)

    private var player: MediaPlayer? = null
    private var tracks: List<Uri> = emptyList()
    private var order: List<Int> = emptyList()
    private var pos = 0
    private var loadedKey = ""
    private var loading = false
    private var failures = 0
    private var appCtx: Context? = null

    /** El usuario pauso la musica a mano (boton flotante / menu del juego): sync() no la reanuda sola. */
    @Volatile var userPaused = false

    fun hasSource(): Boolean = Settings.musicOn.value && (Settings.musicFolder.value.isNotEmpty() || Settings.musicUri.value.isNotEmpty())

    fun applyVolume() {
        try { val v = volume(); player?.setVolume(v, v) } catch (e: Exception) { /* ignorado */ }
    }

    fun positionMs(): Int = try { player?.currentPosition ?: 0 } catch (e: Exception) { 0 }
    fun durationMs(): Int = try { player?.duration?.coerceAtLeast(0) ?: 0 } catch (e: Exception) { 0 }
    fun seekTo(ms: Int) { try { player?.seekTo(ms) } catch (e: Exception) { /* ignorado */ } }
    val repeat = mutableStateOf(false)
    fun setRepeat(v: Boolean) { repeat.value = v; try { player?.isLooping = v || tracks.size == 1 } catch (e: Exception) { /* ignorado */ } }
    fun queueTitles(max: Int): List<String> = (0 until minOf(max, order.size)).map { peek(it) }
    fun trackCount(): Int = order.size
    fun queueIndex(): Int = pos

    /** Pausa / reanuda a pedido del usuario. */
    fun toggle(ctx: Context) {
        if (playing.value) {
            userPaused = true
            pause()
        } else {
            userPaused = false
            sync(ctx)
        }
    }

    private fun currentKey(): String {
        val src = Settings.musicFolder.value.ifEmpty { Settings.musicUri.value }
        return src
    }

    private fun volume() = if (Settings.musicMuted.value) 0f else Settings.musicVolume.floatValue

    /** Aplica los ajustes actuales: arranca, cambia de carpeta, ajusta volumen o apaga. Hilo principal. */
    fun sync(ctx: Context) {
        appCtx = ctx.applicationContext
        val hasSource = Settings.musicFolder.value.isNotEmpty() || Settings.musicUri.value.isNotEmpty()
        if (!Settings.musicOn.value || !hasSource) {
            release()
            return
        }
        val key = currentKey()
        if (key != loadedKey) {
            release()
            loadedKey = key
            loadPlaylist(ctx.applicationContext, key)
            return
        }
        val mp = player
        if (mp != null) {
            try {
                val v = volume()
                mp.setVolume(v, v)
                if (!userPaused) {
                    if (!mp.isPlaying) mp.start()
                    playing.value = true
                }
            } catch (e: Exception) {
                skip(false)
            }
        }
    }

    private fun loadPlaylist(ctx: Context, key: String) {
        if (loading) return
        loading = true
        val folder = Settings.musicFolder.value
        val single = Settings.musicUri.value
        val shuffle = Settings.musicShuffle.value
        io.execute {
            val found = ArrayList<Uri>()
            val names = HashMap<String, String>()
            try {
                if (folder.isNotEmpty()) {
                    val treeUri = Uri.parse(folder)
                    val rootId = DocumentsContract.getTreeDocumentId(treeUri)
                    // una sola consulta por carpeta (mucho mas rapido que DocumentFile.listFiles)
                    fun walk(docId: String, depth: Int) {
                        if (depth > 6) return
                        val kids = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
                        val dirs = ArrayList<Pair<String, String>>()
                        val files = ArrayList<Triple<String, String, String>>()
                        try {
                            ctx.contentResolver.query(kids, arrayOf(
                                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                                DocumentsContract.Document.COLUMN_MIME_TYPE), null, null, null)?.use { c ->
                                while (c.moveToNext()) {
                                    val id = c.getString(0) ?: continue
                                    val name = c.getString(1) ?: ""
                                    val mime = c.getString(2) ?: ""
                                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) dirs.add(id to name)
                                    else if (name.substringAfterLast('.', "").lowercase() in EXT || mime.startsWith("audio/")) files.add(Triple(id, name, mime))
                                }
                            }
                        } catch (e: Exception) { /* carpeta ilegible */ }
                        files.sortedBy { it.second.lowercase() }.forEach { (id, name, _) ->
                            val u = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                            found.add(u); names[u.toString()] = name.substringBeforeLast('.')
                        }
                        dirs.sortedBy { it.second.lowercase() }.forEach { walk(it.first, depth + 1) }
                    }
                    walk(rootId, 0)
                } else if (single.isNotEmpty()) {
                    found.add(Uri.parse(single))
                }
            } catch (e: Exception) {
                // carpeta ilegible: lista vacia
            }
            main.post {
                loading = false
                if (loadedKey != key) {
                    // los ajustes cambiaron mientras se leia la carpeta
                    if (Settings.musicOn.value) sync(ctx)
                    return@post
                }
                tracks = found
                titleCache.putAll(names)
                failures = 0
                order = if (shuffle) found.indices.shuffled() else found.indices.toList()
                pos = 0
                if (tracks.isEmpty()) {
                    playing.value = false
                } else if (Settings.musicOn.value) {
                    play(ctx, order[pos], cassette = false)
                }
            }
        }
    }

    private fun play(ctx: Context, index: Int, cassette: Boolean) {
        val uri = tracks.getOrNull(index) ?: return
        val key = loadedKey
        fun start() {
            if (key != loadedKey || !Settings.musicOn.value) return
            try {
                player?.release()
                val mp = MediaPlayer()
                mp.setDataSource(ctx, uri)
                mp.setOnCompletionListener { skip(false) }
                mp.setOnErrorListener { _, _, _ ->
                    failures++
                    if (failures <= tracks.size) skip(false) else release()
                    true
                }
                mp.isLooping = tracks.size == 1 || repeat.value
                mp.prepare()
                val v = volume()
                mp.setVolume(v, v)
                player = mp
                if (!userPaused) {
                    mp.start()
                    playing.value = true
                }
                failures = 0
                readMetadata(ctx, uri)
            } catch (e: Exception) {
                failures++
                if (failures <= tracks.size) skip(false) else release()
            }
        }
        if (cassette) {
            try {
                player?.pause()
            } catch (e: Exception) {
                // ignorado
            }
            val ms = Cassette.play(volume())
            main.postDelayed({ start() }, ms)
        } else {
            start()
        }
    }

    /** Cambia de cancion sin el sonido de cassette (lo usa el disco: [delta] +1 siguiente, -1 anterior). */
    fun change(delta: Int) {
        val ctx = appCtx ?: return
        val n = order.size
        if (n == 0) return
        pos = ((pos + delta) % n + n) % n
        play(ctx, order[pos], false)
    }

    /** Nombre de la cancion vecina (para la vista previa al arrastrar el disco). */
    private val titleCache = HashMap<String, String>()

    fun peek(delta: Int): String {
        val ctx = appCtx ?: return ""
        val n = order.size
        if (n == 0) return ""
        val uri = tracks.getOrNull(order[((pos + delta) % n + n) % n]) ?: return ""
        return titleCache.getOrPut(uri.toString()) {
            try {
                DocumentFile.fromSingleUri(ctx, uri)?.name?.substringBeforeLast('.') ?: ""
            } catch (e: Exception) {
                ""
            }
        }
    }

    /** Activa / desactiva el modo aleatorio sin cortar la cancion actual. */
    fun setShuffle(v: Boolean) {
        Settings.setMusicShuffle(v)
        if (tracks.isEmpty()) return
        val cur = order.getOrNull(pos) ?: 0
        if (v) { order = listOf(cur) + tracks.indices.filter { it != cur }.shuffled(); pos = 0 }
        else { order = tracks.indices.toList(); pos = cur }
    }

    /** Siguiente cancion (con sonido de cambio de cassette). */
    fun next() {
        skip(false)
    }

    private fun skip(cassette: Boolean) {
        val ctx = appCtx ?: return
        if (tracks.isEmpty()) return
        pos++
        if (pos >= order.size) {
            pos = 0
            if (Settings.musicShuffle.value) order = tracks.indices.shuffled()
        }
        play(ctx, order[pos], cassette)
    }

    /** Clave de la cancion actual (para asociarle una imagen propia). */
    fun trackKey(): String = tracks.getOrNull(order.getOrNull(pos) ?: -1)?.toString() ?: ""

    private var defCover: ImageBitmap? = null
    private fun defaultCover(ctx: Context): ImageBitmap? {
        defCover?.let { return it }
        return try { BitmapFactory.decodeResource(ctx.resources, app.gbalibrary.R.drawable.default_cover)?.asImageBitmap().also { defCover = it } } catch (e: Exception) { null }
    }

    /** Vuelve a leer titulo / imagen de la cancion actual (tras ponerle una imagen). */
    fun reloadMeta(ctx: Context) {
        val uri = tracks.getOrNull(order.getOrNull(pos) ?: -1) ?: return
        readMetadata(ctx.applicationContext, uri)
    }

    @Volatile private var metaSeq = 0

    private fun readMetadata(ctx: Context, uri: Uri) {
        val seq = ++metaSeq
        // borra lo anterior al instante: nunca se queda el titulo/imagen de la cancion previa
        title.value = try { DocumentFile.fromSingleUri(ctx, uri)?.name?.substringBeforeLast('.') } catch (e: Exception) { null } ?: "Música"
        artist.value = ""
        art.value = null
        val fallback = try { DocumentFile.fromSingleUri(ctx, uri)?.name?.substringBeforeLast('.') } catch (e: Exception) { null }
        io.execute {
            var t: String? = null
            var a: String? = null
            var bmp: ImageBitmap? = null
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(ctx, uri)
                t = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                a = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                val pic = r.embeddedPicture
                if (pic != null) {
                    // maxima calidad: resolucion original (solo se reduce si pasa de 2048 px para no agotar memoria)
                    val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(pic, 0, pic.size, b)
                    var ss = 1
                    while (maxOf(b.outWidth, b.outHeight) / ss > 2048) ss *= 2
                    val o = BitmapFactory.Options().apply { inSampleSize = ss }
                    bmp = BitmapFactory.decodeByteArray(pic, 0, pic.size, o)?.asImageBitmap()
                }
            } catch (e: Exception) {
                // sin metadatos
            } finally {
                try { r.release() } catch (e: Exception) { /* ignorado */ }
            }
            val own = SongArt.load(ctx, uri.toString())
            if (own != null) bmp = own // la imagen que elegiste manda sobre la incrustada
            if (bmp == null) bmp = ArtFolder.pick(ctx, uri.toString(), t ?: "", fallback ?: "") // carpeta de imagenes, automatica
            if (bmp == null) bmp = defaultCover(ctx) // sin portada: la de por defecto
            main.post {
                if (seq != metaSeq) return@post // ya cambio de cancion
                title.value = t?.takeIf { it.isNotBlank() } ?: fallback ?: "Música"
                artist.value = a ?: ""
                art.value = bmp
                trackStamp.intValue = trackStamp.intValue + 1
            }
        }
    }

    /** Pausa (el vinilo se detiene y se esconde). */
    fun pause() {
        try {
            if (player?.isPlaying == true) player?.pause()
        } catch (e: Exception) {
            // ignorado
        }
        playing.value = false
    }

    fun release() {
        try {
            player?.release()
        } catch (e: Exception) {
            // ignorado
        }
        player = null
        loadedKey = ""
        tracks = emptyList()
        order = emptyList()
        playing.value = false
        main.removeCallbacksAndMessages(null)
    }
}

/** Sonido sintetizado de "cambio de cassette": clic, motor de cinta y golpe final. */
object Cassette {
    private const val RATE = 22050

    private val pcm: ShortArray by lazy {
        val n = (RATE * 0.42).toInt()
        val rnd = Random(7)
        val out = ShortArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / RATE
            var v = 0.0
            // clic inicial
            if (t < 0.05) v += (rnd.nextDouble() * 2 - 1) * exp(-t * 90) * 0.9
            // motor / cinta girando
            if (t in 0.05..0.32) {
                val env = if (t < 0.09) (t - 0.05) / 0.04 else if (t > 0.28) (0.32 - t) / 0.04 else 1.0
                v += (rnd.nextDouble() * 2 - 1) * 0.12 * env + sin(2 * PI * 95 * t) * 0.10 * env * (0.6 + 0.4 * sin(2 * PI * 18 * t))
            }
            // golpe de la tapa
            if (t >= 0.33) {
                val tt = t - 0.33
                v += sin(2 * PI * 130 * tt) * exp(-tt * 45) * 0.8 + (rnd.nextDouble() * 2 - 1) * exp(-tt * 120) * 0.5
            }
            out[i] = (v.coerceIn(-1.0, 1.0) * 28000).toInt().toShort()
        }
        out
    }

    /** Reproduce el sonido y devuelve cuanto dura (ms) para esperar antes de la nueva cancion. */
    fun play(volume: Float): Long {
        if (volume <= 0f) return 0L
        try {
            val data = pcm
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                )
                .setAudioFormat(
                    AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
                )
                .setBufferSizeInBytes(data.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(data, 0, data.size)
            track.setVolume(volume.coerceIn(0f, 1f))
            track.play()
            Handler(Looper.getMainLooper()).postDelayed({
                try { track.release() } catch (e: Exception) { /* ignorado */ }
            }, 700)
            return 430L
        } catch (e: Exception) {
            return 0L
        }
    }
}

/** Sonidos cortos de la interfaz (solo si estan activados en Ajustes). */
object Sfx {
    private var tone: ToneGenerator? = null

    private fun play(type: Int, ms: Int) {
        if (!Settings.uiSounds.value) return
        try {
            if (tone == null) tone = ToneGenerator(AudioManager.STREAM_MUSIC, 35)
            tone?.startTone(type, ms)
        } catch (e: Exception) {
            tone = null
        }
    }

    fun click() = play(ToneGenerator.TONE_PROP_BEEP, 40)
    fun enter() = play(ToneGenerator.TONE_PROP_ACK, 120)
}

/** Clic corto del disco (res/raw/disc_click.wav), volumen bajo. */
object DiscClick {
    private var pool: android.media.SoundPool? = null
    private var id = 0
    private var ready = false

    fun init(ctx: Context) {
        if (pool != null) return
        val p = android.media.SoundPool.Builder()
            .setMaxStreams(2)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            )
            .build()
        p.setOnLoadCompleteListener { _, _, status -> ready = status == 0 }
        id = p.load(ctx.applicationContext, app.gbalibrary.R.raw.disc_click, 1)
        pool = p
    }

    fun play() {
        if (ready) pool?.play(id, 0.3f, 0.3f, 1, 0, 1f)
    }
}


/** Imagenes propias de las canciones (carpeta songart, una por cancion). */
/** Carpeta de imagenes para canciones sin portada: busca una con el nombre de la cancion y si no, elige una fija por cancion. */
object ArtFolder {
    private var cacheKey = ""
    private var files: List<Pair<String, Uri>> = emptyList()

    fun invalidate() { cacheKey = "" }

    private fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    fun pick(ctx: Context, songKey: String, title: String, fileName: String): ImageBitmap? {
        val folder = Settings.musicArtFolder.value
        if (folder.isBlank()) return null
        return try {
            if (cacheKey != folder) {
                files = DocumentFile.fromTreeUri(ctx, Uri.parse(folder))?.listFiles().orEmpty()
                    .filter { f -> f.isFile && (f.type?.startsWith("image/") == true || (f.name ?: "").lowercase().let { it.endsWith(".jpg") || it.endsWith(".jpeg") || it.endsWith(".png") || it.endsWith(".webp") }) }
                    .sortedBy { it.name ?: "" }
                    .map { (it.name ?: "").substringBeforeLast('.') to it.uri }
                cacheKey = folder
            }
            if (files.isEmpty()) return null
            val nt = norm(title); val nf = norm(fileName)
            val hit = files.firstOrNull { val n = norm(it.first); n.isNotEmpty() && (n == nf || n == nt) }
                ?: files.firstOrNull { val n = norm(it.first); n.length >= 4 && (nf.contains(n) || nt.contains(n)) }
                ?: files[(songKey.hashCode() and 0x7fffffff) % files.size]
            val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(hit.second)?.use { BitmapFactory.decodeStream(it, null, b) }
            var ss = 1
            while (maxOf(b.outWidth, b.outHeight) / ss > 1536) ss *= 2
            val o = BitmapFactory.Options().apply { inSampleSize = ss }
            ctx.contentResolver.openInputStream(hit.second)?.use { BitmapFactory.decodeStream(it, null, o) }?.asImageBitmap()
        } catch (e: Exception) { null }
    }
}

object SongArt {
    fun file(ctx: Context, key: String): java.io.File {
        val d = java.io.File(ctx.filesDir, "songart")
        d.mkdirs()
        return java.io.File(d, "${key.hashCode().toUInt()}.jpg")
    }

    fun load(ctx: Context, key: String): ImageBitmap? {
        val f = file(ctx, key)
        if (!f.exists()) return null
        return try { BitmapFactory.decodeFile(f.path)?.asImageBitmap() } catch (e: Exception) { null }
    }

    fun clear(ctx: Context, key: String) { file(ctx, key).delete() }
}
