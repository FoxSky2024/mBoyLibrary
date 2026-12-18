package app.gbalibrary

import app.gbalibrary.data.Pawb
import android.content.Intent
import android.Manifest
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import app.gbalibrary.ui.preloadImages
import androidx.compose.runtime.setValue
import app.gbalibrary.data.DataDir
import app.gbalibrary.data.Persist
import app.gbalibrary.ui.UiScale
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import android.view.KeyEvent
import android.view.MotionEvent
import app.gbalibrary.data.Archive
import app.gbalibrary.data.Settings
import app.gbalibrary.input.PadInput
import app.gbalibrary.ui.GbaTheme
import app.gbalibrary.ui.LibraryActions
import app.gbalibrary.ui.LibraryApp
import app.gbalibrary.ui.LibraryViewModel
import app.gbalibrary.ui.MenuNav
import app.gbalibrary.ui.Pip
import app.gbalibrary.ui.Music
import app.gbalibrary.ui.NavKey
import android.os.SystemClock

class MainActivity : ComponentActivity() {
    private val vm: LibraryViewModel by viewModels()

    // Juego al que se le va a poner portada/fondo cuando el selector devuelva la imagen.
    private var pendingGameId: String? = null

    /** True al abrir un juego con la musica local activada: onPause no la corta. */
    private var keepMusic = false

    private fun keep(uri: Uri) {
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: SecurityException) {
            // Sin permiso persistente: funciona esta sesion, habra que volver a elegirlo despues.
        }
    }

    private val pickFolder =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) {
                keep(uri)
                vm.addFolder(uri)
            }
        }

    private val pickFiles =
        registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (uris.isNotEmpty()) {
                uris.forEach { keep(it) }
                vm.addFiles(uris)
            }
        }

    private val pickCoverImage =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            val id = pendingGameId
            if (uri != null && id != null) vm.importCover(id, uri)
        }

    private val pickGameBgImage =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            val id = pendingGameId
            if (uri != null && id != null) vm.importGameBackground(id, uri)
        }

    private val pickAvatarImage =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) vm.importAvatar(uri)
        }

    private val pickLibraryBgImage =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) vm.importLibraryBackground(uri)
        }

    /** Selector de fotos del sistema: abre en Imagenes / Galeria, no en Descargas. */
    private fun launchImage(l: androidx.activity.result.ActivityResultLauncher<androidx.activity.result.PickVisualMediaRequest>) =
        l.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

    private var pendingSongKey = ""
    private val pickSongImageFile =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            val key = pendingSongKey
            if (uri != null && key.isNotEmpty()) {
                val c = applicationContext
                Thread {
                    val ok = app.gbalibrary.data.Covers.import(c, uri, app.gbalibrary.ui.SongArt.file(c, key), 1536)
                    runOnUiThread { if (ok) Music.reloadMeta(c) else Toast.makeText(c, "No se pudo usar esa imagen", Toast.LENGTH_SHORT).show() }
                }.start()
            }
        }

    private val pickPipVideoFile =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) Pip.showVideo(uri.toString())
        }

    private val pickMusicFile =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                keep(uri)
                Settings.setMusicUri(uri.toString())
                Settings.setMusicOn(true)
            }
        }

    private val pickArtFolder =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) {
                keep(uri)
                Settings.setMusicArtFolder(uri.toString())
                app.gbalibrary.ui.ArtFolder.invalidate()
                Music.reloadMeta(applicationContext)
            }
        }

    private val pickMusicFolder =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) {
                keep(uri)
                Settings.setMusicFolder(uri.toString())
                Settings.setMusicOn(true)
            }
        }

    private var includeRomsPending = false
    private var askStorage by mutableStateOf(false)

    private val exportLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
            if (uri != null) vm.exportBackup(uri, includeRomsPending)
        }

    private val importLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) vm.importBackup(uri)
        }

    private val legacyPermLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { onStorageMaybeGranted() }

    private val manageAllLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { onStorageMaybeGranted() }

    private fun onStorageMaybeGranted() {
        if (DataDir.refresh(this)) vm.reloadFromDisk()
    }

    private fun requestStorage() {
        if (DataDir.hasStoragePermission(this)) { onStorageMaybeGranted(); return }
        if (Build.VERSION.SDK_INT >= 30) {
            val i = Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
            try { manageAllLauncher.launch(i) } catch (e: Exception) {
                try { manageAllLauncher.launch(Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) } catch (e2: Exception) {
                    Toast.makeText(this, "No se pudo abrir la pantalla de permisos", Toast.LENGTH_LONG).show()
                }
            }
        } else {
            legacyPermLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    private fun openDataFolder() {
        val path = DataDir.root(this).path
        try {
            val uri = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Documents/GBALibrary")
            startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, DocumentsContract.Document.MIME_TYPE_DIR).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Toast.makeText(this, "Carpeta de datos: $path", Toast.LENGTH_LONG).show()
        }
    }

    // Modo inmersivo: las barras del sistema se esconden solas unos segundos despues de entrar o de mostrarse (deslizar desde el borde).
    private val immersiveHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val hideBars = Runnable {
        val c = androidx.core.view.WindowInsetsControllerCompat(window, window.decorView)
        c.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        c.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
    }

    private fun scheduleHideBars(delayMs: Long = 3000L) {
        immersiveHandler.removeCallbacks(hideBars)
        immersiveHandler.postDelayed(hideBars, delayMs)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) scheduleHideBars()
    }

    private fun handleLink(i: Intent?) {
        val u = i?.data
        if (u != null && u.scheme == "mboy") app.gbalibrary.ui.Incoming.uri.value = u
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLink(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        // la interfaz ocupa toda la pantalla, tambien tras el recorte de la camara
        window.attributes = window.attributes.also {
            it.layoutInDisplayCutoutMode =
                if (android.os.Build.VERSION.SDK_INT >= 30) android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                else android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        Settings.init(this) // GbaApp ya lo hizo; es idempotente
        Pawb.init(this)
        Pawb.dailyBonus().let { if (it > 0) Toast.makeText(this, "+$it Pawb de bonus diario", Toast.LENGTH_SHORT).show() }
        app.gbalibrary.data.Profile.init(this)
        app.gbalibrary.data.Feeds.init(this)
        handleLink(intent)
        @Suppress("DEPRECATION")
        window.decorView.setOnSystemUiVisibilityChangeListener { vis ->
            if (vis and android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION == 0) scheduleHideBars()
        }
        PadInput.init(this)
        Archive.clearCache(this) // restos de una sesion anterior
        val actions = LibraryActions(
            addFolder = { pickFolder.launch(null) },
            addFiles = { pickFiles.launch(arrayOf("*/*")) },
            pickCover = { id -> pendingGameId = id; launchImage(pickCoverImage) },
            pickGameBackground = { id -> pendingGameId = id; launchImage(pickGameBgImage) },
            pickAvatar = { launchImage(pickAvatarImage) },
            pickLibraryBackground = { launchImage(pickLibraryBgImage) },
            pickMusic = { pickMusicFile.launch(arrayOf("audio/*")) },
            pickPipVideo = { pickPipVideoFile.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
            pickMusicFolder = { pickMusicFolder.launch(null) },
            pickArtFolder = { pickArtFolder.launch(null) },
            pickSongImage = { pendingSongKey = Music.trackKey(); if (pendingSongKey.isNotEmpty()) launchImage(pickSongImageFile) },
            openDataFolder = { openDataFolder() },
            requestStorage = { requestStorage() },
            exportBackup = { withRoms ->
                includeRomsPending = withRoms
                exportLauncher.launch("GBALibrary-backup.zip")
            },
            importBackup = { importLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
        )
        val flags = getSharedPreferences("app_flags", MODE_PRIVATE)
        if (!DataDir.hasStoragePermission(this) && !flags.getBoolean("storage_asked", false)) askStorage = true
        setContent {
            GbaTheme {
              UiScale {
                androidx.compose.foundation.layout.Box {
                    LibraryApp(
                        vm = vm,
                        actions = actions,
                        onPlay = { game -> play(game, "") },
                        onPlaySlot = { game, slot -> play(game, slot) },
                    )
                    // arranque de la app: 5 s de pantalla de carga (precarga de objetos), solo una vez por proceso
                    var starting by remember { mutableStateOf(!app.gbalibrary.ui.Boot.shown) }
                    if (starting) {
                        val appCtx = applicationContext
                        app.gbalibrary.ui.LoadingScreen(5000, onDone = { app.gbalibrary.ui.Boot.shown = true; starting = false },
                            preload = { app.gbalibrary.ui.ShopCatalog.preloadImages(appCtx) })
                    }
                    // selector de usuario: una vez por arranque si hay mas de un usuario, o cuando se pide desde Ajustes
                    androidx.compose.runtime.LaunchedEffect(starting) {
                        if (!starting && !app.gbalibrary.data.Users.picked) app.gbalibrary.data.Users.showPicker.value = true
                    }
                    if (!starting && app.gbalibrary.data.Users.showPicker.value) {
                        app.gbalibrary.ui.UserPicker(onDone = { app.gbalibrary.data.Users.showPicker.value = false })
                    }
                if (askStorage && !starting && app.gbalibrary.data.Users.picked) {
                    AlertDialog(
                        onDismissRequest = { },
                        icon = { app.gbalibrary.ui.MascotBox() },
                        title = { Text("Guardar tus datos de forma permanente") },
                        text = { Text("Para que juegos, partidas, estados y portadas sobrevivan a una reinstalación, la app usa la carpeta Documentos/GBALibrary. Android pide el permiso de acceso a archivos. Puedes hacerlo después en Ajustes.") },
                        confirmButton = { TextButton(onClick = { askStorage = false; flags.edit().putBoolean("storage_asked", true).apply(); requestStorage() }) { Text("Conceder") } },
                        dismissButton = { TextButton(onClick = { askStorage = false; flags.edit().putBoolean("storage_asked", true).apply() }) { Text("Más tarde") } },
                    )
                }
                    bootGame?.let { g ->
                        app.gbalibrary.ui.BootScreen(
                            game = g,
                            onDone = { launchAny(g, bootSlot) }, // la pantalla de carga se queda hasta que el juego abre (onResume la quita)
                            onCancel = { bootGame = null },
                        )
                    }
                }
              }
            }
        }
    }

    // ---- Pantalla de arranque + juegos de sistemas con emulador externo ----
    private var bootGame by mutableStateOf<app.gbalibrary.data.Game?>(null)
    private var bootSlot = ""
    private var extGameId: String? = null
    private var extStartedAt = 0L

    private fun play(g: app.gbalibrary.data.Game, slot: String) {
        if (Settings.bootScreen.value) { bootSlot = slot; bootGame = g } else launchAny(g, slot)
    }

    private fun launchAny(g: app.gbalibrary.data.Game, slot: String) {
        if (g.external.isEmpty()) launchGame(g.id, slot) else launchExternal(g)
    }

    private fun launchExternal(g: app.gbalibrary.data.Game) {
        val console = app.gbalibrary.data.Systems.externalById(g.external) ?: return
        when (val r = app.gbalibrary.emu.ExternalLauncher.launch(this, g, console)) {
            is app.gbalibrary.emu.ExternalResult.Ok -> {
                Music.pause()
                val now = System.currentTimeMillis()
                app.gbalibrary.data.GameStore.get(applicationContext).addLaunch(g.id, now)
                extGameId = g.id
                extStartedAt = SystemClock.elapsedRealtime()
            }
            is app.gbalibrary.emu.ExternalResult.NoEmulatorAvailable ->
                Toast.makeText(this, "No hay emulador de ${console.name} para Android todavía", Toast.LENGTH_LONG).show()
            is app.gbalibrary.emu.ExternalResult.NotInstalled -> {
                val e = console.emulators.first()
                Toast.makeText(this, "Instala ${e.label} para jugar a ${console.name}", Toast.LENGTH_LONG).show()
                app.gbalibrary.emu.ExternalLauncher.openStorePage(this, e)
            }
            is app.gbalibrary.emu.ExternalResult.Failed ->
                Toast.makeText(this, r.reason, Toast.LENGTH_LONG).show()
        }
    }

    /** Al volver del emulador externo: suma el tiempo jugado a la ficha del juego. */
    private fun endExternalSession() {
        val id = extGameId ?: return
        extGameId = null
        val secs = (SystemClock.elapsedRealtime() - extStartedAt) / 1000
        if (secs > 0) app.gbalibrary.data.GameStore.get(applicationContext).addPlay(id, secs, System.currentTimeMillis())
    }

    private fun launchGame(gameId: String, slot: String) {
        // Con "seguir escuchando dentro del juego" la musica no se pausa al entrar.
        if (Settings.musicInGame.value) keepMusic = true else Music.pause()
        startActivity(
            Intent(this, EmulatorActivity::class.java)
                .putExtra(EmulatorActivity.EXTRA_GAME_ID, gameId)
                .putExtra(EmulatorActivity.EXTRA_LOAD_SLOT, slot)
        )
    }

    override fun onResume() {
        bootGame = null
        super.onResume()
        endExternalSession()
        if (DataDir.refresh(this)) vm.reloadFromDisk()
        Music.userPaused = false
        Music.sync(this)
    }

    override fun onPause() {
        super.onPause()
        Persist.flush(this)
        if (keepMusic) keepMusic = false else Music.pause()
    }

    override fun onDestroy() {
        immersiveHandler.removeCallbacks(hideBars)
        super.onDestroy()
        if (isFinishing) {
            Music.release()
            Archive.clearCache(this) // limpia la cache de ROMs descomprimidas al salir
        }
    }

    // Ajustes > Mando: captura de botones (remapear) y modo "Probar mando".
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (PadInput.feedKey(keyCode, true)) return true
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (PadInput.feedKey(keyCode, false)) return true
        return super.onKeyUp(keyCode, event)
    }

    // ---- Navegacion de menus con mando / teclado (estilo Steam Big Picture) ----

    /** Pulsa una tecla "falsa" en la ventana principal (sin pasar de nuevo por dispatchKeyEvent). */
    private fun synthKey(code: Int, down: Boolean) {
        val t = SystemClock.uptimeMillis()
        window.superDispatchKeyEvent(KeyEvent(t, t, if (down) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP, code, 0))
    }

    private fun navToDpad(k: NavKey) = when (k) {
        NavKey.UP -> KeyEvent.KEYCODE_DPAD_UP
        NavKey.DOWN -> KeyEvent.KEYCODE_DPAD_DOWN
        NavKey.LEFT -> KeyEvent.KEYCODE_DPAD_LEFT
        else -> KeyEvent.KEYCODE_DPAD_RIGHT
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (PadInput.busy) return super.dispatchKeyEvent(event) // remapeo / prueba de mando
        val k = MenuNav.fromKey(event.keyCode)
        if (k == NavKey.NONE) return super.dispatchKeyEvent(event)
        val pad = PadInput.isPadKey(event)
        val down = event.action == KeyEvent.ACTION_DOWN
        // Con el cursor en un campo de texto, el teclado fisico escribe (el mando siempre navega).
        if (!pad && MenuNav.textFocus && MenuNav.mode == MenuNav.Mode.HOME) return super.dispatchKeyEvent(event)
        if (down) MenuNav.active.value = true

        return when (MenuNav.mode) {
            MenuNav.Mode.HOME, MenuNav.Mode.DETAIL -> {
                // En Detalle las flechas siguen el foco normal de Compose; todo lo demas lo maneja la pantalla.
                if (MenuNav.mode == MenuNav.Mode.DETAIL && MenuNav.isDirection(k)) return super.dispatchKeyEvent(event)
                if (down && (event.repeatCount == 0 || (MenuNav.isDirection(k) && MenuNav.repeatAllowed(SystemClock.uptimeMillis())))) {
                    MenuNav.send(k)
                }
                true
            }
            MenuNav.Mode.FOCUS -> {
                if (!pad) return super.dispatchKeyEvent(event)
                when (k) {
                    NavKey.OK -> synthKey(KeyEvent.KEYCODE_DPAD_CENTER, down)
                    NavKey.BACK -> if (down && event.repeatCount == 0) onBackPressedDispatcher.onBackPressed()
                    NavKey.START -> {}
                    else -> return super.dispatchKeyEvent(event) // D-Pad nativo: mueve el foco de Compose
                }
                true
            }
        }
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (PadInput.isGamepad(event.device)) {
            if (PadInput.feedMotion(event)) return true
            // Stick izquierdo / hat = mover el foco del menu.
            if (event.action == MotionEvent.ACTION_MOVE) {
                var x = event.getAxisValue(MotionEvent.AXIS_HAT_X)
                var y = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
                if (x == 0f && y == 0f) {
                    x = event.getAxisValue(MotionEvent.AXIS_X)
                    y = event.getAxisValue(MotionEvent.AXIS_Y)
                }
                val k = MenuNav.stick(x, y, SystemClock.uptimeMillis())
                if (k != NavKey.NONE) {
                    MenuNav.active.value = true
                    if (MenuNav.mode == MenuNav.Mode.HOME) {
                        MenuNav.send(k)
                    } else {
                        val code = navToDpad(k)
                        synthKey(code, true)
                        synthKey(code, false)
                    }
                }
                return true
            }
        }
        return super.onGenericMotionEvent(event)
    }
}
