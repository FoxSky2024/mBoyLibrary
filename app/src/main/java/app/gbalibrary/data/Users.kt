package app.gbalibrary.data

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Un usuario de la app (como los perfiles de una consola). */
data class AppUser(val id: String, val name: String, val color: Long, val dir: String = id)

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
                list.add(AppUser(o.getString("id"), o.optString("name", "Jugador"), o.optLong("color", PALETTE[0]), o.optString("dir", o.getString("id"))))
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

    /** Lista de usuarios en GBALibrary/Users/users.json, para recuperarlos al reinstalar. */
    fun writeIndex(ctx: Context) {
        val users = File(DataDir.root(ctx), "Users").apply { mkdirs() }
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("name", it.name).put("color", it.color).put("dir", it.dir)) }
        File(users, "users.json").writeText(JSONObject().put("active", activeId.value).put("users", arr).toString(1))
    }

    /** Instalacion nueva con datos existentes: recupera usuarios, activo y los datos de cada uno desde su carpeta. */
    fun restoreIndex(ctx: Context): Boolean {
        return try {
            val f = File(File(DataDir.root(ctx), "Users"), "users.json")
            if (!f.exists()) return false
            val j = JSONObject(f.readText())
            val arr = j.getJSONArray("users")
            val loaded = ArrayList<AppUser>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                loaded.add(AppUser(o.getString("id"), o.optString("name", "Jugador"), o.optLong("color", PALETTE[0]), o.optString("dir", o.getString("id"))))
            }
            if (loaded.none { it.id == MAIN }) return false
            list.clear(); list.addAll(loaded)
            val a = j.optString("active", MAIN)
            activeId.value = if (list.any { it.id == a }) a else MAIN
            save()
            // perfil de cada usuario y ajustes del activo
            for (u in list) Persist.loadUser(ctx, u.id, everything = false)
            Persist.loadUser(ctx, activeId.value, everything = false)
            true
        } catch (e: Exception) { false }
    }

    private fun save() {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("name", it.name).put("color", it.color).put("dir", it.dir)) }
        prefs?.edit()?.putString("list", arr.toString())?.putString("active", activeId.value)?.apply()
    }

    fun active(): AppUser = list.firstOrNull { it.id == activeId.value } ?: list.first()
    fun isMain(): Boolean = activeId.value == MAIN

    /** Carpeta base de datos del usuario activo (la raiz de siempre para el principal). */
    fun baseDir(root: File, id: String = activeId.value): File =
        if (id == MAIN) root else configDir(root, id)

    private fun folderName(name: String): String =
        name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().trim('.').take(24).ifBlank { "Jugador" }

    private fun wantedDir(u: AppUser): String {
        val base = folderName(u.name)
        return if (list.any { it.id != u.id && it.dir.equals(base, true) }) base + "-" + u.id.take(4) else base
    }

    /**
     * Carpeta propia del usuario: GBALibrary/Users/<nombre>/ (para todos, tambien el principal, cuyas partidas siguen en la raiz).
     * Guarda sus ajustes, fondo, foto y, en los demas usuarios, partidas y biblioteca. Si cambia el nombre se renombra la carpeta.
     */
    @Synchronized
    fun configDir(root: File, id: String = activeId.value): File {
        val users = File(root, "Users")
        val i = list.indexOfFirst { it.id == id }
        if (i < 0) return File(users, id).apply { mkdirs() }
        var u = list[i]
        val want = wantedDir(u)
        if (u.dir != want) {
            val from = File(users, u.dir); val to = File(users, want)
            users.mkdirs()
            if (!to.exists() && (!from.exists() || from.renameTo(to))) { u = u.copy(dir = want); list[i] = u; save() }
        }
        return File(users, u.dir).apply { mkdirs() }
    }

    fun add(name: String, color: Long): AppUser {
        val id = UUID.randomUUID().toString().replace("-", "").take(10)
        val u = AppUser(id, name.trim().ifBlank { "Jugador ${list.size + 1}" }.take(24), color, id)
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
        if (id != activeId.value) {
            Persist.saveUser(app, activeId.value) // ajustes, fondo y banner del que se va
            activeId.value = id
            save()
            Persist.loadUser(app, id)             // los del que entra (o valores de fabrica si es nuevo)
        }
        applyActive(app)
    }

    /** Aplica el usuario activo a lo que depende de el (biblioteca, perfil, nombre, foto). */
    fun applyActive(ctx: Context) {
        val app = ctx.applicationContext
        GameStore.get(app).reload()
        Settings.reload(app)
        Settings.dockBgStamp.intValue++
        Profile.reload(app)
        Settings.profileName.value = active().name
        Settings.bumpAvatar()
    }

    /** Borra un usuario y todos sus datos (partidas, estados, biblioteca). No se puede borrar al principal. */
    fun delete(ctx: Context, id: String) {
        if (id == MAIN) return
        val wasActive = activeId.value == id
        try { configDir(DataDir.root(ctx), id).deleteRecursively() } catch (e: Exception) { /* ignorado */ }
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
