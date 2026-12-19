package app.gbalibrary.studio

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun LiveTab() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var showFrame by remember { mutableStateOf(false) }
    var onlyActive by remember { mutableStateOf(true) }
    var q by remember { mutableStateOf("") }
    LaunchedEffect(showFrame, Live.connected) { while (showFrame && Live.connected) { Live.fetchFrame(); delay(700) } }

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card {
            Text("Conexión con GPokeSky Dev", color = Color.White, fontWeight = FontWeight.Bold)
            Text("1) Instala «GPokeSky Dev» (release dev-latest) y ábrela: sale un código de 6 cifras.\n2) Escríbelo aquí y pulsa Conectar. Queda guardado como tu cuenta dev.\n3) Abre las dos apps en pantalla dividida para ver cada cambio en vivo.", color = Dim, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(Live.devName, { Live.devName = it }, Modifier.weight(1f), singleLine = true, label = { Text("Cuenta dev", fontSize = 11.sp) })
                OutlinedTextField(code, { code = it.filter { c -> c.isDigit() }.take(6) }, Modifier.weight(1f), singleLine = true, label = { Text("Código", fontSize = 11.sp) })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { scope.launch { Live.connect(ctx, code); Live.save(ctx); if (Live.connected) Live.pushAll() } }) { Text(if (Live.connected) "Reconectar" else "Conectar") }
                if (Live.token.isNotEmpty()) TextButton(onClick = { Live.disconnect(ctx) }) { Text("Olvidar cuenta") }
            }
            Text(Live.status, color = if (Live.connected) Color(0xFF69DB7C) else Dim, fontSize = 12.sp)
        }
        if (Live.connected) {
            Card {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Switch(Live.autoPush, { Live.autoPush = it })
                    Text("Enviar cada cambio al emulador al instante", color = Color.White, fontSize = 13.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { scope.launch { Live.pushAll() } }) { Text("Enviar todo", fontSize = 12.sp) }
                    OutlinedButton(onClick = { scope.launch { Live.clearLive() } }) { Text("Quitar en vivo", fontSize = 12.sp) }
                }
            }
            Card {
                Text("¿Qué se usa en la pantalla del emulador?", color = Color.White, fontWeight = FontWeight.Bold)
                Text("Pulsa «Empezar», abre en el emulador la pantalla que quieres pulir y pulsa «Ver valores». Solo salen los valores que esa pantalla ha usado.", color = Dim, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { scope.launch { Live.startRecording() } }) { Text("Empezar", fontSize = 12.sp) }
                    Button(onClick = { scope.launch { Live.fetchActive() } }, enabled = Live.recording) { Text("Ver valores (${Live.active.size})", fontSize = 12.sp) }
                }
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Switch(onlyActive, { onlyActive = it })
                    Text("Solo los de la pantalla actual", color = Color.White, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
                }
                OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Filtrar por texto o archivo", fontSize = 11.sp) })
            }
            val list = Studio.tokens.filter { t ->
                (!onlyActive || t.key in Live.active) && (q.isBlank() || t.file.contains(q, true) || t.ctx.contains(q, true) || Studio.value(t).contains(q, true))
            }.take(120)
            Text("${list.size} valores${if (list.size == 120) " (primeros 120)" else ""}", color = Dim, fontSize = 11.sp)
            list.groupBy { Studio.screenOf(it.file) }.forEach { (screen, ts) ->
                Text(screen, color = Accent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                ts.forEach { t ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        TokenRow(t)
                        TextButton(onClick = { Live.flash(t) }) { Text("Destacar en el emulador", fontSize = 11.sp) }
                    }
                }
            }
            Card {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Switch(showFrame, { showFrame = it })
                    Text("Ver y tocar la pantalla del emulador aquí", color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp))
                }
                Text("Solo se actualiza mientras GPokeSky Dev está a la vista (pantalla dividida o ventana flotante).", color = Dim, fontSize = 11.sp)
                val fr = Live.frame
                if (showFrame && fr != null) {
                    var sz by remember { mutableStateOf(IntSize(1, 1)) }
                    Image(
                        fr, null,
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color.Black).onSizeChanged { sz = it }
                            .pointerInput(Unit) { detectTapGestures { o -> Live.touch(0, o.x / sz.width, o.y / sz.height); Live.touch(1, o.x / sz.width, o.y / sz.height) } }
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { o -> Live.touch(0, o.x / sz.width, o.y / sz.height) },
                                    onDragEnd = { },
                                ) { c, _ -> Live.touch(2, c.position.x / sz.width, c.position.y / sz.height) }
                            },
                    )
                }
            }
        }
    }
}
