@file:OptIn(ExperimentalLayoutApi::class)

package app.gbalibrary.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gbalibrary.data.DataDir
import app.gbalibrary.data.Game
import app.gbalibrary.data.Profile
import app.gbalibrary.data.ProfileShare
import app.gbalibrary.data.Settings
import app.gbalibrary.data.Shots
import java.io.File
import java.text.DateFormat
import java.util.Date

/** Perfil estilo Steam: cabecera con QR, nivel, insignias, escaparate, juegos, notas y edicion completa. */
@Composable
fun ProfileScreen(
    vm: LibraryViewModel,
    onPickAvatar: () -> Unit,
    onBack: () -> Unit,
    onOpenGame: (Game) -> Unit,
    onGallery: () -> Unit,
) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val all by vm.games.collectAsState()
    val savesDir = remember { DataDir.saves(ctx) }
    val shotCount = remember(all) { Shots.list(ctx).size }
    val saveCount = remember(all) { all.count { g -> File(savesDir, "${g.id}.sav").let { it.exists() && it.length() > 0 } } }
    val games = remember(all) { all.sortedWith(compareByDescending<Game> { it.playSeconds }.thenBy { it.title.lowercase() }) }
    val st = remember(all, shotCount, saveCount) { ProfileStats.of(all, shotCount, saveCount) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showQr by remember { mutableStateOf(false) }
    var pasted by remember { mutableStateOf("") }
    var pasteError by remember { mutableStateOf(false) }

    val fc = FrameColors[Profile.frame.intValue.coerceIn(0, FrameColors.lastIndex)].second
    val ring = if (fc == Color.Unspecified) p.accent else fc
    val banner = Banners[Profile.banner.intValue.coerceIn(0, Banners.lastIndex)].second
    val status = Statuses[Profile.status.intValue.coerceIn(0, Statuses.lastIndex)]

    var headerBottom by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(banner[0].copy(alpha = 0.6f), Color.Transparent)))) {
        ScreenHeader("Mi Perfil", onBack)
        Row(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f).fillMaxHeight(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // ---- Cabecera (estilo Steam) ----
            item {
                Box(Modifier.fillMaxWidth().onGloballyPositioned { headerBottom = it.positionInRoot().y + it.size.height }) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Avatar(116, ring, RoundedCornerShape(4.dp))
                        Column(Modifier.weight(1f).padding(end = 44.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            val pName = Settings.profileName.value.ifBlank { "Jugador" }
                            // con vitrina, el nombre va dentro del banner (arriba a la izquierda); sin vitrina, arriba como siempre
                            if (app.gbalibrary.data.Pawb.banner.value.isNotEmpty() || app.gbalibrary.data.Pawb.vFrame.value.isNotEmpty() || app.gbalibrary.data.Pawb.vTitle.value.isNotEmpty() || app.gbalibrary.data.Pawb.vImg.value.isNotEmpty()) Vitrina(overlayName = pName)
                            else Text(pName, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (Profile.location.value.isNotBlank()) Text(Profile.location.value, color = p.dim, fontSize = 12.sp)
                            if (Profile.headline.value.isNotBlank()) Text(Profile.headline.value, color = p.text, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                            if (Profile.bio.value.isNotBlank()) Text(Profile.bio.value, color = p.dim, fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    // Icono QR monocromo, arriba a la derecha del perfil.
                    Ic(
                        Icons.Filled.QrCode2, size = 28.dp, tint = p.text,
                        modifier = Modifier.align(Alignment.TopEnd).clip(RoundedCornerShape(8.dp)).clickable { Sfx.click(); showQr = !showQr }.padding(6.dp),
                    )
                }
            }
            // ---- Pestañas ----
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("General", "Juegos", "Notas (${Profile.notes.size})", "Editar").forEachIndexed { i, t ->
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                                .background(if (tab == i) p.accent else p.card)
                                .clickable { Sfx.click(); tab = i }.padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(t, color = if (tab == i) p.onAccent else p.text, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
            when (tab) {
                0 -> {
                    if (Profile.bio.value.isNotBlank()) item { Panel { Text(Profile.bio.value, color = p.text, fontSize = 14.sp) } }
                    item {
                        Panel {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Nivel ${st.level}", color = p.accent, fontWeight = FontWeight.Black, fontSize = 18.sp)
                                Text("${st.xp} XP  ·  faltan ${st.xpToNext} para el siguiente", color = p.dim, fontSize = 12.sp)
                            }
                            LinearProgressIndicator(progress = { st.levelFrac }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape), color = p.accent)
                        }
                    }
                    if (Profile.favPoke.intValue > 0) item { FavPokeCard() }
                    item { Panel { RankCard(st, all) } }
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatBox(Icons.Filled.SportsEsports, "${st.games}", "Juegos", Modifier.weight(1f))
                            StatBox(Icons.Filled.Schedule, if (st.seconds <= 0) "0 h" else formatPlayTime(st.seconds), "Jugado", Modifier.weight(1f))
                            StatBox(Icons.Filled.PhotoCamera, "${st.shots}", "Capturas", Modifier.weight(1f))
                            StatBox(Icons.Filled.FavoriteBorder, "${st.favorites}", "Favoritos", Modifier.weight(1f))
                        }
                    }
                    item {
                        Panel {
                            Text("ESCAPARATE", color = p.dim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            val ids = Profile.showcaseIds()
                            val picked = ids.mapNotNull { id -> all.firstOrNull { it.id == id } }
                            if (!Profile.showGames.value) Text("Los juegos están ocultos para otras personas.", color = p.dim, fontSize = 12.sp)
                            if (picked.isEmpty()) Text("Elige hasta 3 juegos en Editar > Escaparate.", color = p.dim, fontSize = 12.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                picked.forEach { g ->
                                    Box(Modifier.width(84.dp).height(112.dp).clip(RoundedCornerShape(8.dp)).clickable { onOpenGame(g) }) { CoverImage(g, Modifier.fillMaxSize()) }
                                }
                            }
                        }
                    }
                    item {
                        val plats = Profile.platIds().mapNotNull { id -> all.firstOrNull { it.id == id && Profile.completeGames.containsKey(id) } }
                        Panel {
                            Text("PLATINOS", color = p.dim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            if (plats.isEmpty()) Text("Completa todos los logros de un juego y elige hasta 5 platinos en Editar.", color = p.dim, fontSize = 12.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                plats.forEach { g ->
                                    Box(Modifier.width(66.dp).height(90.dp).clip(RoundedCornerShape(8.dp)).clickable { onOpenGame(g) }) { PlatinumCover(g, Modifier.fillMaxSize()) }
                                }
                            }
                        }
                    }
                    item { AppButton("Galería de capturas ($shotCount)", onGallery, Modifier.fillMaxWidth(), icon = Icons.Filled.PhotoLibrary) }
                    item { AppButton("Tienda de Pawb (${app.gbalibrary.data.Pawb.balance.intValue})", { ShopNav.show.value = true }, Modifier.fillMaxWidth()) }
                }
                1 -> {
                    // ---- Actividad reciente (como la comunidad de Steam) ----
                    item {
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Color(0xFF0F1114)).padding(horizontal = 16.dp, vertical = 14.dp)) {
                            Text("Actividad reciente", color = Color(0xFFDCDEDF), fontSize = 20.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                    if (games.isEmpty()) item { Text("Aún no tienes juegos en la biblioteca.", color = p.dim) }
                    items(games, key = { it.id }) { g ->
                        val hasSave = remember(g.id) { File(savesDir, "${g.id}.sav").let { it.exists() && it.length() > 0 } }
                        val h = g.playSeconds / 3600.0
                        val marks = listOf(
                            Triple(Icons.Filled.PlayArrow, "Jugado", g.playSeconds > 0),
                            Triple(Icons.Filled.Schedule, "1 hora", h >= 1),
                            Triple(Icons.Filled.Star, "5 horas", h >= 5),
                            Triple(Icons.Filled.CheckCircle, "10 horas", h >= 10),
                            Triple(Icons.Filled.Save, "Partida guardada", hasSave),
                            Triple(Icons.Filled.Favorite, "Favorito", g.favorite),
                        )
                        val got = marks.count { it.third }
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Color(0xFF111316)).clickable { onOpenGame(g) }.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.width(88.dp).height(52.dp).clip(RoundedCornerShape(3.dp)).background(Color.Black)) {
                                    CoverImage(g, Modifier.fillMaxSize())
                                }
                                Text(g.title, color = Color(0xFFE6E8EA), fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(if (g.playSeconds <= 0) "sin jugar" else "${formatPlayTime(g.playSeconds)} registradas", color = Color(0xFF8B929A), fontSize = 12.sp)
                                    if (g.lastPlayed > 0) Text("última vez ${formatAgo(g.lastPlayed)}", color = Color(0xFF8B929A), fontSize = 12.sp)
                                }
                            }
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Color(0xFF1A1C20)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Ic(Icons.Filled.EmojiEvents, size = 26.dp, tint = Color(0xFF59616A))
                                    Text("$got / ${marks.size} hitos", color = Color(0xFFDCDEDF), fontSize = 14.sp, modifier = Modifier.weight(1f))
                                    if (got == marks.size) Text("Completado", color = Color(0xFFE8B84A), fontSize = 13.sp)
                                }
                                Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF0B0C0E))) {
                                    Box(Modifier.fillMaxWidth(got / marks.size.toFloat()).height(8.dp).background(Brush.horizontalGradient(listOf(Color(0xFF1A5E94), Color(0xFF3B8ED0)))))
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    marks.forEach { (ic, _, on) ->
                                        Box(
                                            Modifier.size(38.dp).clip(RoundedCornerShape(3.dp)).background(if (on) Color(0xFF2B1F4D) else Color(0xFF15171A)),
                                            contentAlignment = Alignment.Center,
                                        ) { Ic(ic, size = 22.dp, tint = if (on) Color(0xFFB69CFF) else Color(0xFF3A3F45)) }
                                    }
                                }
                                val missing = marks.filter { !it.third }.joinToString(" · ") { it.second }
                                if (missing.isNotEmpty()) Text("Pendientes: $missing", color = Color(0xFF6F767E), fontSize = 11.sp)
                            }
                        }
                    }
                }
                2 -> {
                    item {
                        Panel {
                            Text("Muestra tu QR a otra persona: verá tu perfil y podrá dejarte una nota. Cuando te entregue la nota (QR o enlace) se guarda aquí.", color = p.dim, fontSize = 12.sp)
                            AppButton("Mostrar mi QR", { showQr = true }, Modifier.fillMaxWidth(), icon = Icons.Filled.QrCode2)
                            OutlinedTextField(
                                pasted, { pasted = it; pasteError = false }, label = { Text("Pegar enlace mboy:// de perfil o nota") },
                                singleLine = true, isError = pasteError, modifier = Modifier.fillMaxWidth(),
                            )
                            AppButton("Abrir enlace", {
                                val r = ProfileShare.parse(pasted)
                                if (r == null) pasteError = true else { Incoming.uri.value = android.net.Uri.parse(pasted.trim()); pasted = "" }
                            }, Modifier.fillMaxWidth(), enabled = pasted.isNotBlank())
                        }
                    }
                    if (Profile.notes.isEmpty()) item { Text("Aún no tienes notas.", color = p.dim) }
                    items(Profile.notes.toList(), key = { it.id }) { n ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).opacityPanel(p.card, RoundedCornerShape(10.dp)).padding(12.dp),
                            verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(n.from, color = p.accent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text(n.text, color = p.text, fontSize = 14.sp)
                                Text(DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(n.ts)), color = p.dim, fontSize = 11.sp)
                            }
                            Ic(Icons.Filled.Delete, tint = p.dim, modifier = Modifier.clip(CircleShape).clickable { Sfx.click(); Profile.removeNote(n.id) }.padding(6.dp))
                        }
                    }
                }
                else -> {
                    item { FavPokePicker() }
                    item {
                        Panel {
                            Text("BANNER · tamaño y posición", color = p.dim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            VitrinaSizeControls()
                        }
                    }
                    item {
                        Panel {
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.clickable { onPickAvatar() }) { Avatar(64, ring) }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedTextField(
                                        Settings.profileName.value, { Settings.setProfileName(it.take(24)) },
                                        label = { Text("Nombre de perfil") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                                    )
                                    AppButton("Elegir foto", onPickAvatar)
                                }
                            }
                            OutlinedTextField(Profile.headline.value, { Profile.setHeadline(it.take(40)) }, label = { Text("Lema") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(Profile.location.value, { Profile.setLocation(it.take(30)) }, label = { Text("Ubicación") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(Profile.bio.value, { Profile.setBio(it.take(200)) }, label = { Text("Resumen (${Profile.bio.value.length}/200)") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                        }
                    }
                    item {
                        Panel {
                            Text("ESTADO", color = p.dim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Statuses.forEachIndexed { i, s -> Pill(s.name, Profile.status.intValue == i) { Sfx.click(); Profile.setStatus(i) } }
                            }
                            Text("MARCO DEL AVATAR", color = p.dim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                FrameColors.forEachIndexed { i, f ->
                                    val c = if (f.second == Color.Unspecified) p.accent else f.second
                                    Box(
                                        Modifier.size(34.dp).clip(CircleShape).background(p.card)
                                            .border(if (Profile.frame.intValue == i) 4.dp else 2.dp, c, CircleShape)
                                            .clickable { Sfx.click(); Profile.setFrame(i) },
                                    )
                                }
                            }
                            Text("FONDO DEL PERFIL", color = p.dim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Banners.forEachIndexed { i, b ->
                                    Box(
                                        Modifier.width(54.dp).height(34.dp).clip(RoundedCornerShape(8.dp)).background(Brush.horizontalGradient(b.second))
                                            .border(if (Profile.banner.intValue == i) 3.dp else 0.dp, p.text, RoundedCornerShape(8.dp))
                                            .clickable { Sfx.click(); Profile.setBanner(i) },
                                    )
                                }
                            }
                        }
                    }
                    item {
                        Panel {
                            Text("PLATINOS (hasta 5)", color = p.dim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            val pg = all.filter { Profile.completeGames.containsKey(it.id) }
                            if (pg.isEmpty()) Text("Aún no tienes platinos.", color = p.dim, fontSize = 12.sp)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                pg.forEach { g -> Pill(g.title.take(22), g.id in Profile.platIds()) { Sfx.click(); Profile.togglePlat(g.id) } }
                            }
                        }
                    }
                    item {
                        Panel {
                            Text("ESCAPARATE (hasta 3 juegos)", color = p.dim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            if (all.isEmpty()) Text("Añade juegos a la biblioteca para elegirlos.", color = p.dim, fontSize = 12.sp)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                all.forEach { g -> Pill(g.title.take(22), g.id in Profile.showcaseIds()) { Sfx.click(); Profile.toggleShowcase(g.id) } }
                            }
                        }
                    }
                    item {
                        Panel {
                            Text("PRIVACIDAD (lo que ve quien escanee tu QR)", color = p.dim, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            SwitchRow("Mostrar mis juegos", Profile.showGames.value) { Profile.setShowGames(it) }
                            SwitchRow("Mostrar horas jugadas", Profile.showTime.value) { Profile.setShowTime(it) }
                            SwitchRow("Permitir notas", Profile.acceptNotes.value) { Profile.setAcceptNotes(it) }
                        }
                    }
                }
            }
        }
        ProfileSidebar(st, status, ring, shotCount, onTab = { tab = it }, onGallery = onGallery, modifier = Modifier.width(250.dp).fillMaxHeight())
        }
    }
    }
    // QR: solo la imagen, en una tarjeta de cristal arriba a la derecha; tocarla (o el icono) la esconde
    Box(Modifier.fillMaxSize()) {
        // argollas con los llaveros equipados (arrastra manteniendo presionado)
        KeychainRings(headerBottom)
        androidx.compose.animation.AnimatedVisibility(
            visible = showQr,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 58.dp, end = 14.dp),
            enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.scaleIn(initialScale = 0.85f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0f)),
            exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.scaleOut(targetScale = 0.85f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0f)),
        ) {
            val link = remember(all, st, Profile.status.intValue, Profile.headline.value, Profile.bio.value, Profile.location.value, Profile.frame.intValue, Profile.banner.intValue, Profile.showcase.value, Profile.showGames.value, Profile.showTime.value, Profile.acceptNotes.value, Settings.profileName.value) {
                ProfileShare.profileLink(profileSnapshot(all, st))
            }
            val shape = RoundedCornerShape(18.dp)
            Box(
                Modifier
                    .clip(shape)
                    .background(Brush.verticalGradient(listOf(p.accent.copy(alpha = 0.30f), p.panel.copy(alpha = 0.92f))))
                    .border(1.5.dp, p.accent.copy(alpha = 0.7f), shape)
                    .clickable { Sfx.click(); showQr = false }
                    .padding(10.dp),
            ) { QrImage(link, 150.dp, Modifier.clip(RoundedCornerShape(10.dp))) }
        }
    }
}

@Composable
private fun Panel(content: @Composable () -> Unit) {
    val p = LocalPalette.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).opacityPanel(p.panel, RoundedCornerShape(12.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

@Composable
private fun StatBox(icon: ImageVector, value: String, label: String, modifier: Modifier) {
    val p = LocalPalette.current
    Column(
        modifier.clip(RoundedCornerShape(10.dp)).opacityPanel(p.card, RoundedCornerShape(10.dp)).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Ic(icon, size = 20.dp, tint = p.accent)
        Text(value, color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
        Text(label, color = p.dim, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
private fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        Modifier.clip(RoundedCornerShape(20.dp)).background(if (selected) p.accent else p.card).clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) { Text(text, color = if (selected) p.onAccent else p.text, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
}


/** Columna derecha estilo Steam: nivel, estado, insignias y contadores. */
@Composable
private fun ProfileSidebar(st: ProfileStats, status: StatusDef, ring: Color, shots: Int, onTab: (Int) -> Unit, onGallery: () -> Unit, modifier: Modifier) {
    val p = LocalPalette.current
    Column(
        modifier.background(p.panel.copy(alpha = 0.55f)).verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Nivel", color = Color.White, fontSize = 22.sp)
            Box(Modifier.clip(RoundedCornerShape(14.dp)).border(2.dp, ring, RoundedCornerShape(14.dp)).padding(horizontal = 9.dp, vertical = 2.dp)) {
                Text("${st.level}", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
        LinearProgressIndicator(progress = { st.levelFrac }, modifier = Modifier.fillMaxWidth().height(4.dp), color = ring)
        // Insignia destacada (la ultima conseguida), como "Years of Service" en Steam.
        val feat = st.badges.lastOrNull()
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Color(0x66000000)).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(6.dp)).background(p.card), contentAlignment = Alignment.Center) {
                Ic(feat?.icon ?: Icons.Filled.EmojiEvents, size = 28.dp, tint = if (Profile.platinumDone) Color(0xFFFFD54F) else p.accent)
            }
            Column {
                Text(if (Profile.platinumDone) "Platino" else feat?.name ?: "Sin insignias", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text("${st.xp} XP", color = p.dim, fontSize = 12.sp)
            }
        }
        Text("Editar perfil", color = p.text, fontSize = 13.sp, modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(p.card).clickable { Sfx.click(); onTab(3) }.padding(horizontal = 10.dp, vertical = 6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(status.color))
            Text(if (status.name == "En línea") "Conectado ahora" else status.name, color = status.color, fontSize = 20.sp)
        }
        SideCount("Logros", "${Profile.unlocked.size}/${AllBadges.size}") { onTab(0) }
        SideCount("Trofeos de juegos", "${Profile.pokeUnlocked.size}") { }
        SideCount("Platinos", "${Profile.completeGames.size}") { }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val got = st.badges
            got.take(8).forEach { b -> Box(Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).background(p.card), contentAlignment = Alignment.Center) { Ic(b.icon, size = 26.dp, tint = p.accent) } }
            if (Profile.platinumDone) Box(Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x33FFD54F)), contentAlignment = Alignment.Center) { Ic(Icons.Filled.EmojiEvents, size = 26.dp, tint = Color(0xFFFFD54F)) }
        }
        SideCount("Juegos", "${st.games}") { onTab(1) }
        SideCount("Capturas de pantalla", "$shots") { onGallery() }
        SideCount("Notas", "${Profile.notes.size}") { onTab(2) }
        SideCount("Favoritos", "${st.favorites}") { }
        SideCount("Fuentes de noticias", "${app.gbalibrary.data.Feeds.sources.size}") { }
        SideCount("Juegos completados", "${st.completed}") { }
    }
}

@Composable
fun Ic(icon: androidx.compose.ui.graphics.vector.ImageVector, size: androidx.compose.ui.unit.Dp = 24.dp, tint: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified, modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier, contentDescription: String? = null) {
    Icon(imageVector = icon, contentDescription = contentDescription, modifier = modifier.size(size), tint = tint)
}

@Composable
private fun SideCount(label: String, value: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, color = p.text, fontSize = 13.sp, modifier = Modifier.weight(1f, fill = false))
        Text(value, color = p.dim, fontSize = 20.sp)
    }
}
