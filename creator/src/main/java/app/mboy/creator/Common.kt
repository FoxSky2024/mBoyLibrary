package app.mboy.creator

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val Palette = listOf(
    0xFF000000, 0xFF424242, 0xFF9E9E9E, 0xFFFFFFFF, 0xFFB71C1C, 0xFFF44336, 0xFFFF8A65, 0xFFFF9800,
    0xFFFFC107, 0xFFFFEB3B, 0xFFCDDC39, 0xFF8BC34A, 0xFF4CAF50, 0xFF1B5E20, 0xFF00BFA5, 0xFF00BCD4,
    0xFF03A9F4, 0xFF2196F3, 0xFF0D47A1, 0xFF3F51B5, 0xFF673AB7, 0xFF9C27B0, 0xFFE91E63, 0xFFF8BBD0,
    0xFF795548, 0xFF4E342E, 0xFFD7CCC8, 0xFFFFCC80, 0xFF80DEEA, 0xFFB388FF, 0xFFA5D6A7, 0xFF263238,
).map { it.toInt() }

fun decodeScaled(ctx: Context, uri: Uri, maxSide: Int): Bitmap? = runCatching {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
    var sample = 1
    while (maxOf(o.outWidth, o.outHeight) / (sample * 2) >= maxSide) sample *= 2
    ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
}.getOrNull()

@Composable
fun RarityRow(rarity: Int, onChange: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        RarityLabels.forEachIndexed { i, l -> FilterChip(rarity == i, { onChange(i) }, { Text(l) }) }
    }
}

@Composable
fun MetaFields(item: Item, onChange: () -> Unit) {
    var name by androidx.compose.runtime.remember(item.id) { androidx.compose.runtime.mutableStateOf(item.name) }
    var price by androidx.compose.runtime.remember(item.id) { androidx.compose.runtime.mutableStateOf(item.price.toString()) }
    var rarity by androidx.compose.runtime.remember(item.id) { androidx.compose.runtime.mutableIntStateOf(item.rarity) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it; item.name = it; onChange() }, label = { Text("Nombre") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(price, { price = it.filter(Char::isDigit).take(5); item.price = price.toIntOrNull() ?: 0; onChange() },
                label = { Text("Precio") }, singleLine = true, modifier = Modifier.width(110.dp))
        }
        RarityRow(rarity) { rarity = it; item.rarity = it; onChange() }
        Text("Archivo: ${item.fileName}.png", style = MaterialTheme.typography.labelSmall, color = Color(0xFF9AA5B1))
    }
}

@Composable
fun Screen(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(Color(0xFF101018)).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onBack) { Text("‹ Atrás") }
            Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF1B1B28)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
fun ColorSwatches(selected: Int, onPick: (Int) -> Unit) {
    val rows = Palette.chunked(16)
    var more by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { c ->
                    Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(4.dp)).background(Color(c)).clickable { onPick(c) }) {
                        if (c == selected) Box(Modifier.align(Alignment.Center).size(8.dp).clip(RoundedCornerShape(4.dp)).background(Color.White))
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(28.dp).clip(RoundedCornerShape(6.dp)).background(Color(selected)))
            TextButton({ more = !more }) { Text(if (more) "Menos colores" else "Más colores") }
        }
        if (more) {
            val hsv = FloatArray(3)
            android.graphics.Color.colorToHSV(selected, hsv)
            fun emit(h: Float, sa: Float, v: Float) = onPick(android.graphics.Color.HSVToColor(floatArrayOf(h, sa, v)))
            Text("Tono", color = Color.White, style = MaterialTheme.typography.labelSmall)
            Slider(hsv[0], { emit(it, hsv[1], hsv[2]) }, valueRange = 0f..359f)
            Text("Saturación", color = Color.White, style = MaterialTheme.typography.labelSmall)
            Slider(hsv[1], { emit(hsv[0], it, hsv[2]) }, valueRange = 0f..1f)
            Text("Brillo", color = Color.White, style = MaterialTheme.typography.labelSmall)
            Slider(hsv[2], { emit(hsv[0], hsv[1], it) }, valueRange = 0f..1f)
        }
    }
}
