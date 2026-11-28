package app.mboy

import java.io.File
import java.util.Properties

/** Ajustes guardados en ~/.mboylibrary/config.properties. */
object Config {
    val home = File(System.getProperty("user.home"), ".mboylibrary").apply { mkdirs() }
    private val file = File(home, "config.properties")
    private val props = Properties().also { p -> runCatching { if (file.exists()) file.inputStream().use { p.load(it) } } }

    var romDir: String
        get() = props.getProperty("romDir", "")
        set(v) { props.setProperty("romDir", v); runCatching { file.outputStream().use { props.store(it, null) } } }
}
