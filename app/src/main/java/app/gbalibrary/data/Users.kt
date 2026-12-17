package app.gbalibrary.data

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Un usuario de la app (como los perfiles de una consola). */
data class AppUser(val id: String, val name: String, val color: Long)

/**
 * Usuarios estilo Xbox. Cada usuario tiene su propia biblioteca (juegos, favoritos, horas, progreso),
 * sus partidas (.sav), estados de guardado, capturas, foto y perfil/logros. Lo que se comparte son los
 * archivos de las ROM, las portadas, los ajustes y la tienda.
 *
 * El usuario principal ("main") usa exactamente las carpetas de siempre, asi que nada se migra;
 * los demas viven en GBALibrary/Users/<id>/.
 */
object Users {
    const val MAIN = "main"
    val PALETTE = listOf(0xFF3F8CFF, 0xFFE5484D, 0xFF30A46C, 0xFFF5A623, 0xFF8E4EC6, 0xFFE93D82, 0xFF12A594, 0xFF6E56CF)

    val list = mutableStateListOf<AppUser>()
    val activeId = mutableStateOf(MAIN)

    /** True cuando ya se eligio usuario en esta ejecucion (el selector solo sale una vez por arranque). */
    var picked = false

    /** Muestra el selector de usuario (al abrir la app o desde Ajustes). */
    val showPicker = mutableStateOf(false)

    private var prefs: android.content.SharedPreferences? = null

    @Synchronized
    fun init(ctx: Context) {
        if (prefs != null) return
        val app = ctx.applicationContext
        val p = app.getSharedPreferences("users", Context.MODE_PRIVATE)
        prefs = p
        list.clear()
        try {
            val arr = JSONArray(p.getString("list", "[]"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(AppUser(o.getString("id"), o.optString("name", "Jugador"), o.optLong("color", PALETTE[0])))
            }
        } catch (e: Exception) { list.clear() }
        if (list.none { it.id == MAIN }) {
            val first = app.getSharedPreferences("settings", Context.MODE_PRIVATE).getString("profileName", "Jugador") ?: "Jugador"
            list.add(0, AppUser(MAIN, first.ifBlank { "Jugador" }, PALETTE[0]))
            save()
        }
        val a = p.getString("active", MAIN) ?: MAIN
        activeId.value = if (list.any { it.id == a }) a else MAIN
    }

    private fun save() {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("name", it.name).put("color", it.color)) }
        prefs?.edit()?.putString("list", arr.toString())?.putString("active", activeId.value)?.apply()
    }

    fun active(): AppUser = list.firstOrNull { it.id == activeId.value } ?: list.first()
    fun isMain(): Boolean = activeId.value == MAIN

    /** Carpeta base de datos del usuario activo (la raiz de siempre para el principal). */
    fun baseDir(root: File, id: String = activeId.value): File =
        if (id == MAIN) root else File(File(root, "Users"), id).apply { mkdirs() }

    fun add(name: String, color: Long): AppUser {
        val u = AppUser(UUID.randomUUID().toString().replace("-", "").take(10), name.trim().ifBlank { "Jugador ${list.size + 1}" }.take(24), color)
        list.add(u)
        save()
        return u
    }

    fun rename(id: String, name: String) {
        val i = list.indexOfFirst { it.id == id }
        if (i < 0) return
        list[i] = list[i].copy(name = name.trim().take(24).ifBlank { list[i].name })
        save()
    }

    fun recolor(id: String, color: Long) {
        val i = list.indexOfFirst { it.id == id }
        if (i < 0) return
        list[i] = list[i].copy(color = color)
        save()
    }

    /** Cambia de usuario y recarga todo lo que es por usuario. */
    fun switchTo(ctx: Context, id: String) {
        val app = ctx.applicationContext
        if (list.none { it.id == id }) return
        activeId.value = id
        save()
        applyActive(app)
    }

    /** Aplica el usuario activo a lo que depende de el (biblioteca, perfil, nombre, foto). */
    fun applyActive(ctx: Context) {
        val app = ctx.applicationContext
        GameStore.get(app).reload()
        Profile.reload(app)
        Settings.profileName.value = active().name
        Settings.bumpAvatar()
    }

    /** Borra un usuario y todos sus datos (partidas, estados, biblioteca). No se puede borrar al principal. */
    fun delete(ctx: Context, id: String) {
        if (id == MAIN) return
        val wasActive = activeId.value == id
        try { File(File(DataDir.root(ctx), "Users"), id).deleteRecursively() } catch (e: Exception) { /* ignorado */ }
        try { ctx.applicationContext.getSharedPreferences("profile_$id", Context.MODE_PRIVATE).edit().clear().apply() } catch (e: Exception) { /* ignorado */ }
        list.removeAll { it.id == id }
        if (wasActive) activeId.value = MAIN
        save()
        if (wasActive) applyActive(ctx)
    }

    /** Cambio de nombre desde Ajustes/Perfil: se guarda en el usuario activo. */
    fun onProfileNameChanged(name: String) {
        val id = activeId.value
        val i = list.indexOfFirst { it.id == id }
        if (i >= 0) { list[i] = list[i].copy(name = name.take(24).ifBlank { list[i].name }); save() }
    }
}
