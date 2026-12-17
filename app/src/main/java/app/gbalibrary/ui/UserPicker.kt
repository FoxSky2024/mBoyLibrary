package app.gbalibrary.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gbalibrary.data.AppUser
import app.gbalibrary.data.Covers
import app.gbalibrary.data.DataDir
import app.gbalibrary.data.Settings
import app.gbalibrary.data.Users
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Foto del usuario (si la tiene) o un circulo de color con su inicial. */
@Composable
fun UserAvatar(u: AppUser, sizeDp: Int, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val stamp = Settings.avatarStamp.intValue
    val bmp by produceState<ImageBitmap?>(null, u.id, stamp) {
        value = withContext(Dispatchers.IO) { Covers.load(DataDir.avatarFile(ctx, u.id)) }
    }
    Box(modifier.size(sizeDp.dp).clip(CircleShape).background(Color(u.color)), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(u.name.take(1).uppercase(), color = Color.White, fontSize = (sizeDp * 0.42f).sp, fontWeight = FontWeight.Bold)
    }
}

/** Dialogo para crear un usuario (nombre + color). */
@Composable
fun NewUserDialog(onDismiss: () -> Unit, onCreate: (String, Long) -> Unit) {
    val p = LocalPalette.current
    var name by remember { mutableStateOf("") }
    var color by remember { mutableStateOf(Users.PALETTE[(Users.list.size) % Users.PALETTE.size]) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nuevo usuario") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it.take(24) }, label = { Text("Nombre") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Users.PALETTE.forEach { c ->
                        Box(
                            Modifier.size(34.dp).clip(CircleShape).background(Color(c))
                                .then(if (c == color) Modifier.border(3.dp, p.text, CircleShape) else Modifier)
                                .clickable { color = c },
                        )
                    }
                }
                Text("Tendrá su propia biblioteca, partidas, estados y logros. Las ROM se comparten.", color = p.dim, fontSize = 12.sp)
            }
        },
        confirmButton = { TextButton(onClick = { onCreate(name, color) }) { Text("Crear") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

/** Pantalla "¿Quién juega?" a pantalla completa, como los perfiles de una consola. */
@Composable
fun UserPicker(onDone: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    var creating by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(p.bg).clickable(enabled = false) {}, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(22.dp)) {
            Text("¿Quién juega?", color = p.text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally),
            ) {
                Users.list.forEach { u ->
                    val sel = u.id == Users.activeId.value
                    Column(
                        Modifier.width(104.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                            .clickable {
                                Sfx.enter()
                                if (!sel) Users.switchTo(ctx, u.id)
                                Users.picked = true
                                onDone()
                            }.padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(Modifier.then(if (sel) Modifier.border(BorderStroke(3.dp, p.accent), CircleShape) else Modifier).padding(3.dp)) { UserAvatar(u, 86) }
                        Text(u.name, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
                Column(
                    Modifier.width(104.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp)).clickable { creating = true }.padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(Modifier.padding(3.dp).size(86.dp).clip(CircleShape).background(p.card), contentAlignment = Alignment.Center) {
                        Text("+", color = p.text, fontSize = 40.sp)
                    }
                    Text("Nuevo", color = p.dim, fontSize = 14.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
    if (creating) {
        NewUserDialog(onDismiss = { creating = false }) { n, c ->
            val u = Users.add(n, c)
            creating = false
            Users.switchTo(ctx, u.id)
            Users.picked = true
            onDone()
        }
    }
}
