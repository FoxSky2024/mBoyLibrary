@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package app.gbalibrary.ui

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gbalibrary.data.Settings
import app.gbalibrary.emu.Engine
import kotlin.math.roundToInt

/**
 * Dibuja todos los controles tactiles del [layout]. Con [editing] se pueden arrastrar y
 * seleccionar (sin enviar teclas); [engine] puede ser null (vista previa en Ajustes).
 */
@Composable
fun ControlsCanvas(
    layout: ControlLayout,
    engine: Engine?,
    editing: Boolean,
    showPad: Boolean,
    onMenu: () -> Unit,
    onQuick: () -> Unit,
    speedLabel: String = "1x",
    onQuickLoad: () -> Unit = {},
    onSpeedTap: () -> Unit = {},
    onSpeedHold: (Boolean) -> Unit = {},
) {
    val live = !editing && engine != null
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val sw = constraints.maxWidth.toFloat()
        val sh = constraints.maxHeight.toFloat()
        val ds = app.gbalibrary.emu.Native.hasXY
        if (ds) layout.ensureDsButtons()
        layout.ensureQuickButtons()
        val dens = LocalDensity.current.density
        val shown = layout.items.toList().filter { item ->
            !((item.kind == Kind.X || item.kind == Kind.Y) && !ds && !editing) &&
                (item.kind == Kind.MENU || showPad || editing) && !(item.hidden && !editing)
        }
        val db = DockLayout.bottom.floatValue
        val adj = if (db > 0f && !editing) arrangeBelowDock(shown, sw, sh, db, dens) else null
        for (item in shown) {
            PlacedItem(item, layout, engine, sw, sh, editing, live, onMenu, onQuick, speedLabel, onQuickLoad, onSpeedTap, onSpeedHold, adj?.get(item))
        }
    }
}

/**
 * Con la segunda pantalla bajo el juego, los controles de la mitad baja se meten en el hueco de debajo y se apartan
 * entre si para que nunca se encimen (L/R, cruceta, A/B, Select/Start). Devuelve el centro en px de cada uno.
 */
private fun arrangeBelowDock(items: List<PadItem>, sw: Float, sh: Float, db: Float, dens: Float): java.util.IdentityHashMap<PadItem, Pair<Float, Float>> {
    class B(val it: PadItem, val w: Float, val h: Float, var x: Float, var y: Float)
    val top = db * sh
    val gap = 4f * dens
    val list = items.filter { it.y >= 0.5f }.map {
        val k = Settings.padSize.floatValue * it.size
        val w = Kind.baseW(it.kind) * k * dens; val h = Kind.baseH(it.kind) * k * dens
        B(it, w, h, it.x * sw, top + (it.y - 0.5f) / 0.5f * (0.97f * sh - top))
    }
    repeat(60) {
        for (i in list.indices) for (j in i + 1 until list.size) {
            val a = list[i]; val b = list[j]
            val dx = a.x - b.x; val dy = a.y - b.y
            val ox = (a.w + b.w) / 2f + gap - kotlin.math.abs(dx)
            val oy = (a.h + b.h) / 2f + gap - kotlin.math.abs(dy)
            if (ox > 0f && oy > 0f) {
                if (ox < oy) { val s = if (dx >= 0f) 1f else -1f; a.x += s * ox / 2f; b.x -= s * ox / 2f }
                else { val s = if (dy >= 0f) 1f else -1f; a.y += s * oy / 2f; b.y -= s * oy / 2f }
            }
        }
        for (b in list) {
            b.x = b.x.coerceIn(b.w / 2f, (sw - b.w / 2f).coerceAtLeast(b.w / 2f))
            b.y = b.y.coerceIn(top + b.h / 2f, (sh - b.h / 2f).coerceAtLeast(top + b.h / 2f))
        }
    }
    val out = java.util.IdentityHashMap<PadItem, Pair<Float, Float>>()
    list.forEach { out[it.it] = it.x to it.y }
    return out
}

/** Con la segunda pantalla vertical activa: fraccion de alto que ocupan juego + segunda pantalla (0 = sin ella). */
object DockLayout { val bottom = androidx.compose.runtime.mutableFloatStateOf(0f) }

@Composable
private fun PlacedItem(
    item: PadItem,
    layout: ControlLayout,
    engine: Engine?,
    sw: Float,
    sh: Float,
    editing: Boolean,
    live: Boolean,
    onMenu: () -> Unit,
    onQuick: () -> Unit,
    speedLabel: String,
    onQuickLoad: () -> Unit,
    onSpeedTap: () -> Unit,
    onSpeedHold: (Boolean) -> Unit,
    fixed: Pair<Float, Float>? = null,
) {
    val d = LocalDensity.current
    val k = Settings.padSize.floatValue * item.size
    val wDp = Kind.baseW(item.kind) * k
    val hDp = Kind.baseH(item.kind) * k
    val wPx = with(d) { wDp.dp.toPx() }
    val hPx = with(d) { hDp.dp.toPx() }
    var a = (item.alpha * Settings.padOpacity.floatValue / 0.55f).coerceIn(0.1f, 1f)
    if (item.kind == Kind.MENU) a = maxOf(a, 0.45f)
    if (item.hidden) a = 0.2f // solo se ve asi dentro del editor, para poder volver a mostrarlo
    val selected = editing && layout.selected == item.id
    val source = Engine.SOURCE_WIDGET_BASE + layout.slotOf(item.id) % (Engine.SOURCE_COUNT - Engine.SOURCE_WIDGET_BASE)

    Box(
        Modifier
            .offset {
                if (fixed != null) IntOffset((fixed.first - wPx / 2f).roundToInt(), (fixed.second - hPx / 2f).roundToInt())
                else IntOffset((item.x * sw - wPx / 2f).roundToInt(), (item.y * sh - hPx / 2f).roundToInt())
            }
            .size(wDp.dp, hDp.dp)
            .alpha(a),
    ) {
        when (item.kind) {
            Kind.MOVE ->
                if (layout.moveType == MoveType.STICK) Stick(engine, live, layout.deadzone, source = source)
                else DPad(engine, live, source = source)
            Kind.MENU -> RoundTap(Icons.Filled.Menu, live, onMenu)
            Kind.QUICK -> RoundTap(Icons.Filled.FlashOn, live, onQuick)
            Kind.QLOAD -> RoundTap(Icons.Filled.Restore, live, onQuickLoad)
            Kind.SPEED -> SpeedTap(speedLabel, live, onSpeedTap, onSpeedHold)
            Kind.L, Kind.R -> PadButton(Kind.glyph(item.kind), Kind.mask(item.kind), engine, live, shape = RoundedCornerShape(14.dp), source = source)
            Kind.START, Kind.SELECT ->
                PadButton(Kind.glyph(item.kind), Kind.mask(item.kind), engine, live, shape = RoundedCornerShape(17.dp), fontSize = 11, source = source)
            else ->
                PadButton(Kind.glyph(item.kind), Kind.mask(item.kind), engine, live, fontSize = if (item.kind.length > 1 && item.kind.length < 3) 18 else 17, source = source)
        }
        if (editing) {
            Box(
                Modifier
                    .fillMaxSize()
                    .border(if (selected) 3.dp else 2.dp, if (selected) Color(0xFF00E676) else Color(0xFFFFEB3B), RoundedCornerShape(8.dp))
                    .pointerInput(item.id) { detectTapGestures { layout.selected = item.id } }
                    .pointerInput(item.id) {
                        detectDragGestures(onDragStart = { layout.selected = item.id }) { change, drag ->
                            change.consume()
                            layout.move(item.id, drag.x / sw, drag.y / sh)
                        }
                    },
            )
        }
    }
}

/** Velocidad: tocar = siguiente (0.5x, 1x, 2x, 3x, 4x); mantener pulsado = turbo temporal. */
@Composable
private fun SpeedTap(label: String, enabled: Boolean, onTap: () -> Unit, onHold: (Boolean) -> Unit) {
    val glyph = padGlyph()
    Box(
        Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)).background(Color(0x66000000))
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onPress = { tryAwaitRelease(); onHold(false) },
                    onLongPress = { onHold(true) },
                    onTap = { onTap() },
                )
            },
        contentAlignment = Alignment.Center,
    ) { Text(label, color = glyph, fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 1) }
}

@Composable
private fun RoundTap(glyph: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxSize().clip(CircleShape).background(Color(0x66000000)).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Ic(glyph, size = 22.dp, tint = padGlyph()) }
}

/**
 * Panel del modo "Editar controles": agregar botones, tipo de movimiento, tamano / opacidad /
 * mapeo / borrar del seleccionado, restablecer y guardar (global o por juego).
 * [gameName] es null en Ajustes (solo hay layout global).
 */
@Composable
fun ControlsEditorPanel(
    layout: ControlLayout,
    gameName: String?,
    onSaveGlobal: () -> Unit,
    onSaveGame: (() -> Unit)?,
    onReset: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalPalette.current
    var addOpen by remember { mutableStateOf(false) }
    val sel = layout.find(layout.selected)
    var collapsed by remember { mutableStateOf(false) }
    Column(
        modifier
            .widthIn(max = 560.dp)
            .background(Color(0xE6101418), RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Editar controles — arrastra para mover, toca para seleccionar", color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = { collapsed = !collapsed }) { Ic(if (collapsed) Icons.Filled.ArrowDropDown else Icons.Filled.ArrowDropUp, size = 22.dp, tint = p.accent) }
            if (collapsed) Button(onClick = onDone) { Text("Listo") }
        }
        if (!collapsed) EditorBody(layout, gameName, sel, addOpen, { addOpen = it }, onSaveGlobal, onSaveGame, onReset, onDone)
    }
}

@Composable
private fun EditorBody(
    layout: ControlLayout,
    gameName: String?,
    sel: PadItem?,
    addOpen: Boolean,
    setAddOpen: (Boolean) -> Unit,
    onSaveGlobal: () -> Unit,
    onSaveGame: (() -> Unit)?,
    onReset: () -> Unit,
    onDone: () -> Unit,
) {
    val p = LocalPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FilterChip(selected = layout.moveType == MoveType.CROSS, onClick = { layout.moveType = MoveType.CROSS }, label = { Text("Cruceta") })
            FilterChip(selected = layout.moveType == MoveType.STICK, onClick = { layout.moveType = MoveType.STICK }, label = { Text("Joystick") })
            OutlinedButton(onClick = { setAddOpen(!addOpen) }) { Text(if (addOpen) "Cerrar" else "+ Botón") }
            OutlinedButton(onClick = onReset) { Text("Restablecer") }
        }
        if (layout.moveType == MoveType.STICK) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Zona muerta ${(layout.deadzone * 100).roundToInt()}%", color = Color.White, fontSize = 12.sp, modifier = Modifier.widthIn(min = 110.dp))
                Slider(value = layout.deadzone, onValueChange = { layout.deadzone = it }, valueRange = 0.05f..0.7f, modifier = Modifier.weight(1f))
            }
        }
        if (addOpen) {
            Text("Mapear el nuevo botón a:", color = Color.White, fontSize = 12.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Kind.ASSIGNABLE.forEach { k ->
                    FilterChip(selected = false, onClick = { layout.add(k); setAddOpen(false) }, label = { Text(Kind.label(k)) })
                }
            }
        }
        if (sel != null) {
            Text("Seleccionado: ${Kind.label(sel.kind)}${if (sel.extra) " (extra)" else ""}", color = p.accent, fontSize = 12.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Tamaño", color = Color.White, fontSize = 12.sp, modifier = Modifier.widthIn(min = 70.dp))
                Slider(value = sel.size, onValueChange = { layout.setSize(sel.id, it) }, valueRange = 0.5f..2.5f, modifier = Modifier.weight(1f))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Opacidad", color = Color.White, fontSize = 12.sp, modifier = Modifier.widthIn(min = 70.dp))
                Slider(value = sel.alpha, onValueChange = { layout.setAlpha(sel.id, it) }, valueRange = 0.1f..1f, modifier = Modifier.weight(1f))
            }
            if (sel.extra) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Kind.ASSIGNABLE.forEach { k ->
                        FilterChip(selected = sel.kind == k, onClick = { layout.setKind(sel.id, k) }, label = { Text(Kind.label(k)) })
                    }
                }
            }
            if (sel.kind != Kind.MENU) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedButton(onClick = { layout.setHidden(sel.id, !sel.hidden) }) { Text(if (sel.hidden) "Mostrar este botón" else "Ocultar este botón") }
                    if (sel.kind != Kind.SPEED && sel.kind != Kind.QLOAD && sel.kind != Kind.QUICK) OutlinedButton(onClick = { layout.remove(sel.id) }) { Text("Borrar este botón", color = Color(0xFFFF8A80)) }
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedButton(onClick = onSaveGlobal) { Text("Guardar global") }
            if (onSaveGame != null) OutlinedButton(onClick = onSaveGame) { Text("Guardar para ${gameName ?: "este juego"}".take(34)) }
            Button(onClick = onDone) { Text("Listo") }
        }
    }
}
