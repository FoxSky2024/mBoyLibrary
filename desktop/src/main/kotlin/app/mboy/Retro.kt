package app.mboy

import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import java.awt.image.BufferedImage
import java.io.File
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine

/** Enlace JNA con un nucleo libretro (.dll). Todo bool de C se declara Byte (1 byte). */
interface RetroLib : Library {
    interface EnvCb : Callback { fun invoke(cmd: Int, data: Pointer?): Byte }
    interface VideoCb : Callback { fun invoke(data: Pointer?, width: Int, height: Int, pitch: Long) }
    interface AudioCb : Callback { fun invoke(left: Short, right: Short) }
    interface AudioBatchCb : Callback { fun invoke(data: Pointer?, frames: Long): Long }
    interface PollCb : Callback { fun invoke() }
    interface InputCb : Callback { fun invoke(port: Int, device: Int, index: Int, id: Int): Short }

    fun retro_set_environment(cb: EnvCb)
    fun retro_set_video_refresh(cb: VideoCb)
    fun retro_set_audio_sample(cb: AudioCb)
    fun retro_set_audio_sample_batch(cb: AudioBatchCb)
    fun retro_set_input_poll(cb: PollCb)
    fun retro_set_input_state(cb: InputCb)
    fun retro_init()
    fun retro_deinit()
    fun retro_get_system_info(info: SystemInfo)
    fun retro_get_system_av_info(info: AvInfo)
    fun retro_load_game(game: GameInfo): Byte
    fun retro_unload_game()
    fun retro_run()
    fun retro_reset()
    fun retro_get_memory_data(id: Int): Pointer?
    fun retro_get_memory_size(id: Int): Long
}

class GameInfo : Structure() {
    @JvmField var path: String? = null
    @JvmField var data: Pointer? = null
    @JvmField var size: Long = 0
    @JvmField var meta: String? = null
    override fun getFieldOrder() = listOf("path", "data", "size", "meta")
}

class SystemInfo : Structure() {
    @JvmField var library_name: String? = null
    @JvmField var library_version: String? = null
    @JvmField var valid_extensions: String? = null
    @JvmField var need_fullpath: Byte = 0
    @JvmField var block_extract: Byte = 0
    override fun getFieldOrder() = listOf("library_name", "library_version", "valid_extensions", "need_fullpath", "block_extract")
}

class AvInfo : Structure() {
    @JvmField var base_width: Int = 0
    @JvmField var base_height: Int = 0
    @JvmField var max_width: Int = 0
    @JvmField var max_height: Int = 0
    @JvmField var aspect_ratio: Float = 0f
    @JvmField var fps: Double = 60.0
    @JvmField var sample_rate: Double = 44100.0
    override fun getFieldOrder() = listOf("base_width", "base_height", "max_width", "max_height", "aspect_ratio", "fps", "sample_rate")
}

/** Extension -> nombre del nucleo (carpeta cores/<nombre>_libretro.dll). */
object Cores {
    val byExt = mapOf(
        "gba" to "mgba", "agb" to "mgba", "gb" to "mgba", "gbc" to "mgba",
        "nds" to "melonds", "nes" to "fceumm", "sfc" to "snes9x", "smc" to "snes9x",
        "pce" to "mednafen_pce_fast", "sgx" to "mednafen_pce_fast",
        "chd" to "pcsx_rearmed", "pbp" to "pcsx_rearmed", "iso" to "pcsx_rearmed",
    )
    val systemOf = mapOf(
        "gba" to "GBA", "agb" to "GBA", "gb" to "GB", "gbc" to "GBC", "nds" to "DS", "nes" to "NES",
        "sfc" to "SNES", "smc" to "SNES", "pce" to "PCE", "sgx" to "PCE", "chd" to "PS1", "pbp" to "PS1", "iso" to "PS1",
    )

    fun dirs(): List<File> {
        val list = mutableListOf<File>()
        System.getProperty("compose.application.resources.dir")?.let { list += File(it, "cores") }
        list += File(System.getProperty("user.dir"), "cores")
        runCatching { ProcessHandle.current().info().command().orElse(null)?.let { list += File(File(it).parentFile, "cores") } }
        list += File(Config.home, "cores")
        return list
    }

    fun find(core: String): File? = dirs().map { File(it, "${core}_libretro.dll") }.firstOrNull { it.exists() }
}

/** Ejecuta un juego con un nucleo libretro: video -> BufferedImage, audio -> javax.sound, teclado -> botones. */
class RetroHost(private val romPath: String, private val onFrame: (BufferedImage, Float) -> Unit, private val onError: (String) -> Unit) {
    @Volatile var keys = 0
    @Volatile private var running = false
    @Volatile var paused = false
    private var thread: Thread? = null

    fun start() {
        running = true
        thread = Thread({ runCatching { loop() }.onFailure { onError("Error del emulador: ${it.message}") } }, "retro").apply { isDaemon = true; start() }
    }

    fun stop() {
        running = false
        thread?.join(3000)
    }

    private fun loop() {
        val ext = romPath.substringAfterLast('.', "").lowercase()
        val coreName = Cores.byExt[ext] ?: return onError("Formato no soportado: .$ext")
        val dll = Cores.find(coreName)
            ?: return onError("Falta el núcleo $coreName. Colócalo en la carpeta cores (${Cores.dirs().first()}).")
        val lib = Native.load(dll.absolutePath, RetroLib::class.java)
        val sys = File(Config.home, "system").apply { mkdirs() }
        val saves = File(Config.home, "saves").apply { mkdirs() }
        val sysMem = cstr(sys.absolutePath)
        val saveMem = cstr(saves.absolutePath)
        var pixFmt = 0
        var line: SourceDataLine? = null
        var gotAudio = false
        var w = 0; var h = 0
        var aspect = 0f
        var img: BufferedImage? = null

        val env = object : RetroLib.EnvCb {
            override fun invoke(cmd: Int, data: Pointer?): Byte {
                if (data == null && cmd != 3) return 0
                return when (cmd) {
                    9 -> { data!!.setPointer(0, sysMem); 1 }
                    31 -> { data!!.setPointer(0, saveMem); 1 }
                    10 -> { pixFmt = data!!.getInt(0); 1 }
                    3 -> { data?.setByte(0, 1); 1 }
                    17 -> { data!!.setByte(0, 0); 1 }
                    else -> 0
                }
            }
        }
        val video = object : RetroLib.VideoCb {
            override fun invoke(data: Pointer?, width: Int, height: Int, pitch: Long) {
                if (data == null || width <= 0 || height <= 0) return
                if (img == null || w != width || h != height) { w = width; h = height; img = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB) }
                val px = IntArray(width)
                for (y in 0 until height) {
                    val off = y * pitch
                    if (pixFmt == 1) {
                        data.read(off, px, 0, width)
                    } else {
                        val s = ShortArray(width)
                        data.read(off, s, 0, width)
                        for (x in 0 until width) {
                            val v = s[x].toInt() and 0xFFFF
                            px[x] = if (pixFmt == 2) {
                                val r = (v shr 11) and 31; val g = (v shr 5) and 63; val b = v and 31
                                ((r * 255 / 31) shl 16) or ((g * 255 / 63) shl 8) or (b * 255 / 31)
                            } else {
                                val r = (v shr 10) and 31; val g = (v shr 5) and 31; val b = v and 31
                                ((r * 255 / 31) shl 16) or ((g * 255 / 31) shl 8) or (b * 255 / 31)
                            }
                        }
                    }
                    img!!.setRGB(0, y, width, 1, px, 0, width)
                }
                onFrame(img!!, if (aspect > 0f) aspect else width.toFloat() / height)
            }
        }
        val audioBatch = object : RetroLib.AudioBatchCb {
            override fun invoke(data: Pointer?, frames: Long): Long {
                if (data == null || frames <= 0) return frames
                gotAudio = true
                val bytes = data.getByteArray(0, (frames * 4).toInt())
                if (!paused) line?.write(bytes, 0, bytes.size)
                return frames
            }
        }
        val audio1 = object : RetroLib.AudioCb {
            override fun invoke(left: Short, right: Short) {
                gotAudio = true
                val b = byteArrayOf(left.toByte(), (left.toInt() shr 8).toByte(), right.toByte(), (right.toInt() shr 8).toByte())
                line?.write(b, 0, 4)
            }
        }
        val poll = object : RetroLib.PollCb { override fun invoke() {} }
        val input = object : RetroLib.InputCb {
            override fun invoke(port: Int, device: Int, index: Int, id: Int): Short {
                if (port != 0 || device != 1) return 0
                if (id == 256) return keys.toShort()
                return ((keys shr id) and 1).toShort()
            }
        }
        lib.retro_set_environment(env)
        lib.retro_init()
        lib.retro_set_video_refresh(video)
        lib.retro_set_audio_sample(audio1)
        lib.retro_set_audio_sample_batch(audioBatch)
        lib.retro_set_input_poll(poll)
        lib.retro_set_input_state(input)

        val si = SystemInfo()
        lib.retro_get_system_info(si)
        val gi = GameInfo()
        gi.path = romPath
        val romMem: Memory?
        if (si.need_fullpath.toInt() != 0) {
            romMem = null
        } else {
            val bytes = File(romPath).readBytes()
            romMem = Memory(bytes.size.toLong()).also { it.write(0, bytes, 0, bytes.size) }
            gi.data = romMem
            gi.size = bytes.size.toLong()
        }
        if (lib.retro_load_game(gi).toInt() == 0) { lib.retro_deinit(); return onError("El núcleo no pudo cargar esta ROM") }
        val av = AvInfo()
        lib.retro_get_system_av_info(av)
        aspect = av.aspect_ratio
        val rate = if (av.sample_rate > 1000) av.sample_rate else 44100.0
        val fps = if (av.fps > 10) av.fps else 60.0
        runCatching {
            val fmt = AudioFormat(rate.toFloat(), 16, 2, true, false)
            line = AudioSystem.getSourceDataLine(fmt).also { it.open(fmt, (rate * 4 * 0.15).toInt()); it.start() }
        }

        // partida guardada (SRAM)
        val srm = File(saves, File(romPath).nameWithoutExtension + ".srm")
        fun memory(): Pair<Pointer, Int>? {
            val p = lib.retro_get_memory_data(0) ?: return null
            val n = lib.retro_get_memory_size(0).toInt()
            return if (n > 0) p to n else null
        }
        memory()?.let { (p, n) -> if (srm.exists()) { val d = srm.readBytes(); p.write(0, d, 0, minOf(d.size, n)) } }
        fun flush() { memory()?.let { (p, n) -> srm.writeBytes(p.getByteArray(0, n)) } }

        var last = System.nanoTime(); var sinceSave = 0
        val frameNs = (1e9 / fps).toLong()
        while (running) {
            if (paused) { Thread.sleep(30); continue }
            gotAudio = false
            lib.retro_run()
            if (++sinceSave >= (fps * 10).toInt()) { sinceSave = 0; flush() }
            if (!gotAudio) { // sin audio: se marca el ritmo con el reloj
                val wait = frameNs - (System.nanoTime() - last)
                if (wait > 0) Thread.sleep(wait / 1_000_000, (wait % 1_000_000).toInt())
            }
            last = System.nanoTime()
        }
        flush()
        lib.retro_unload_game()
        lib.retro_deinit()
        line?.run { stop(); close() }
        romMem?.let { }
    }
}

private fun cstr(text: String): Memory {
    val b = text.toByteArray(Charsets.UTF_8)
    return Memory(b.size + 1L).also { it.write(0, b, 0, b.size); it.setByte(b.size.toLong(), 0) }
}
