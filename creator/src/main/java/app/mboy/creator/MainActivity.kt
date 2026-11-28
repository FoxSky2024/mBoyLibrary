package app.mboy.creator

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Store.init(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFFB388FF))) {
                Surface(Modifier.fillMaxSize(), color = Color(0xFF101018)) { Root() }
            }
        }
    }
}

@Composable
fun Root() {
    var editing by remember { mutableStateOf<Item?>(null) }
    val e = editing
    BackHandler(e != null) { editing = null }
    when {
        e == null -> Home { editing = it }
        e.kind == Kind.KEYCHAIN -> KeychainEditor(e) { editing = null }
        e.kind == Kind.BANNER -> BannerEditor(e) { editing = null }
        else -> FrameEditor(e) { editing = null }
    }
}

@Composable
fun Home(onOpen: (Item) -> Unit) {
    val ctx = LocalContext.current
    var confirm by remember { mutableStateOf<Item?>(null) }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("mBoy Creator", style = MaterialTheme.typography.headlineSmall, color = Color.White)
        Text("Crea llaveros 3D, banners y marcos. Al terminar pulsa Exportar y envía el ZIP.", color = Color(0xFF9AA5B1), style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Kind.values().forEach { k ->
                Button({
                    val it = Item(Store.newId(), k, "nuevo")
                    Store.items += it; Store.save(); onOpen(it)
                }, Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) { Text("+ ${k.label}", style = MaterialTheme.typography.labelMedium) }
            }
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(Store.items.toList(), key = { it.id }) { it ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF1B1B28)).clickable { onOpen(it) }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(it.name, color = Color.White)
                        Text("${it.kind.label} · ${RarityLabels[it.rarity]} · ${it.price} Pawb", color = Color(0xFF9AA5B1), style = MaterialTheme.typography.labelSmall)
                    }
                    TextButton({ confirm = it }) { Text("Borrar") }
                }
            }
            if (Store.items.isEmpty()) item { Text("Aún no hay nada. Crea tu primer objeto con los botones de arriba.", color = Color(0xFF9AA5B1)) }
        }
        Button({
            runCatching {
                val f = Store.exportZip(ctx)
                val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "application/zip"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                ctx.startActivity(Intent.createChooser(send, "Exportar"))
            }
        }, Modifier.fillMaxWidth(), enabled = Store.items.isNotEmpty()) { Text("Exportar todo (ZIP)") }
    }
    confirm?.let { c ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Borrar ${c.name}") },
            confirmButton = { TextButton({ Store.delete(c); confirm = null }) { Text("Borrar") } },
            dismissButton = { TextButton({ confirm = null }) { Text("Cancelar") } },
        )
    }
}
