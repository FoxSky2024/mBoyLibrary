package app.gbalibrary

import android.app.Application
import app.gbalibrary.data.DataDir
import app.gbalibrary.data.Settings

/**
 * Se ejecuta antes que cualquier pantalla: crea/elige la carpeta de datos persistente
 * (GBALibrary) y restaura los ajustes guardados en ella.
 */
class GbaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        DataDir.init(this)
        app.gbalibrary.data.Users.init(this)
        Settings.init(this)
        Settings.profileName.value = app.gbalibrary.data.Users.active().name
        app.gbalibrary.data.Pawb.init(this)
        app.gbalibrary.ui.DevStore.load(this)
        app.gbalibrary.ui.ShopCatalog.loadAssets(this)
    }
}
