package com.appndroid.companion

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun HomeTab(p: Palette, h: Holder) {
    LazyColumn(contentPadding = PaddingValues(bottom = 118.dp)) {
        item { LargeTitle(p, "Appndroid", "Sua loja da TV, pelo celular") }
        if (!h.paired) {
            item { NotPaired(p, h, "Busque, instale e atualize apps da TV sem pegar o controle.") }
        } else {
            item {
                GlassCard(p, Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
                    Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(52.dp).clip(RoundedCornerShape(15.dp)).background(p.green.copy(alpha = 0.16f)),
                            Alignment.Center) { GlyphIcon(Glyph.Tv, p.green, Modifier.size(28.dp), filled = true) }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(if (h.connected) "TV conectada" else "TV não respondeu",
                                color = p.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            val info = h.ping
                            Text(if (info == null) h.host else
                                "${info.optInt("installed")} apps instalados · ${info.optInt("updates")} atualização(ões)",
                                color = p.secondary, fontSize = 13.sp)
                        }
                        Box(Modifier.size(10.dp).clip(CircleShape).background(if (h.connected) p.green else p.orange))
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.size(36.dp).clip(CircleShape).background(p.fill)
                            .then(pressScale { h.loadAll() }.first), Alignment.Center) {
                            GlyphIcon(Glyph.Refresh, p.blue, Modifier.size(19.dp))
                        }
                    }
                }
            }
            if (h.updates.isNotEmpty()) item {
                Spacer(Modifier.height(14.dp))
                GlassCard(p, Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
                    Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${h.updates.size} atualização(ões) esperando", color = p.text,
                                fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text(h.updates.take(3).joinToString(", ") { it.name }, color = p.secondary,
                                fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        PillButton(p, "Atualizar tudo") { h.updateAll() }
                    }
                }
            }
        }
        item { SectionLabel(p, "Atalhos") }
        item {
            val actions = listOf(
                Triple(Glyph.Remote, "Controle", p.purple), Triple(Glyph.Send, "Enviar", p.blue),
                Triple(Glyph.Github, "GitHub", p.text), Triple(Glyph.Clock, "Histórico", p.orange),
            )
            Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                actions.forEach { (glyph, label, tint) ->
                    GlassCard(p, Modifier.weight(1f), radius = 22, onClick = {
                        h.page = when (label) {
                            "Controle" -> "remote"; "Histórico" -> "history"; else -> "send"
                        }
                    }) {
                        Column(Modifier.padding(vertical = 16.dp).fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            GlyphIcon(glyph, tint, Modifier.size(27.dp))
                            Spacer(Modifier.height(7.dp))
                            Text(label, color = p.text, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                        }
                    }
                }
            }
        }
        if (h.featured.isNotEmpty()) {
            item { SectionLabel(p, "Destaques da TV") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(h.featured.take(12), key = { it.id }) { app ->
                        GlassCard(p, Modifier.width(150.dp), radius = 24, onClick = { h.detail = app; h.page = "detail" }) {
                            Column(Modifier.padding(16.dp)) {
                                AppIcon(p, app.icon, app.name, 58)
                                Spacer(Modifier.height(12.dp))
                                Text(app.name, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(app.summary.ifEmpty { app.source }, color = p.secondary, fontSize = 12.sp,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(10.dp))
                                GetButton(p, app, { h.install(app) }, { h.openOnTv(app.pkg) })
                            }
                        }
                    }
                }
            }
            if (h.featured.size > 12) {
                item { SectionLabel(p, "Pra instalar na TV") }
                item {
                    GlassCard(p, Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
                        h.featured.drop(12).take(15).forEachIndexed { i, app ->
                            if (i > 0) Divider(p)
                            AppRow(p, app, { h.detail = app; h.page = "detail" }, { h.install(app) },
                                { h.openOnTv(app.pkg) }, { h.toggleFavorite(app) })
                        }
                    }
                }
            }
        } else if (h.paired) {
            item { EmptyNote(p, Glyph.Refresh, "Carregando a loja…", "Se demorar, abra a loja na TV e toque em atualizar aqui.") }
        }
    }
}

@Composable
fun SearchField(p: Palette, value: String, hint: String, onChange: (String) -> Unit) {
    Row(Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(RoundedCornerShape(13.dp))
        .background(p.fill).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        GlyphIcon(Glyph.Search, p.secondary, Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(hint, color = p.secondary, fontSize = 16.sp)
            BasicTextField(value, onChange, singleLine = true,
                textStyle = TextStyle(color = p.text, fontSize = 16.sp),
                cursorBrush = SolidColor(p.blue), modifier = Modifier.fillMaxWidth())
        }
        if (value.isNotEmpty()) {
            Box(Modifier.size(20.dp).clip(CircleShape).background(p.secondary.copy(alpha = 0.5f))
                .then(pressScale { onChange("") }.first), Alignment.Center) {
                GlyphIcon(Glyph.X, Color.White, Modifier.size(11.dp))
            }
        }
    }
}

@Composable
fun SearchTab(p: Palette, h: Holder) {
    var filter by remember { mutableIntStateOf(0) }
    val list = h.results.filter { filter == 0 || it.isTv == (filter == 1) }
    LazyColumn(contentPadding = PaddingValues(bottom = 118.dp)) {
        item { LargeTitle(p, "Buscar", "No catálogo da loja da TV") }
        if (!h.paired) {
            item { NotPaired(p, h, "A busca usa o catálogo que já está na TV.") }
        } else {
            item { SearchField(p, h.query, "Nome do app") { h.search(it) } }
            item {
                Spacer(Modifier.height(12.dp))
                Segmented(p, listOf("Todos", "TV", "Celular"), filter) { filter = it }
            }
            if (h.searching) item {
                Spacer(Modifier.height(16.dp))
                LinearProgressIndicator(Modifier.padding(horizontal = 20.dp).fillMaxWidth(), color = p.blue)
            }
            if (list.isNotEmpty()) {
                item { SectionLabel(p, "${list.size} resultado(s)") }
                item {
                    GlassCard(p, Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
                        list.forEachIndexed { i, app ->
                            if (i > 0) Divider(p)
                            AppRow(p, app, { h.detail = app; h.page = "detail" }, { h.install(app) },
                                { h.openOnTv(app.pkg) }, { h.toggleFavorite(app) })
                        }
                    }
                }
            } else if (!h.searching) {
                item {
                    EmptyNote(p, Glyph.Search,
                        if (h.query.length < 2) "Digite o nome do app" else "Nada encontrado",
                        if (h.query.length < 2) "Exemplo: VLC, Kodi, Jellyfin…" else "Tente outro nome ou confira o catálogo na TV.")
                }
            }
        }
    }
}

@Composable
fun TvTab(p: Palette, h: Holder) {
    var segment by remember { mutableIntStateOf(0) }
    LazyColumn(contentPadding = PaddingValues(bottom = 118.dp)) {
        item { LargeTitle(p, "Sua TV", "Instalados, atualizações e downloads") }
        if (!h.paired) {
            item { NotPaired(p, h, "Veja e mexa nos apps da TCL pelo celular.") }
        } else {
            item { Segmented(p, listOf("Instalados", "Atualizações", "Downloads"), segment) { segment = it; h.loadAll() } }
            when (segment) {
                0 -> {
                    val tvApps = h.installed.filter { it.isTv }
                    val phoneApps = h.installed.filter { !it.isTv }
                    if (h.installed.isEmpty()) item { EmptyNote(p, Glyph.Tv, "Nenhum app listado", "Abra a loja na TV e toque de novo aqui.") }
                    if (tvApps.isNotEmpty()) {
                        item { SectionLabel(p, "Apps de TV (${tvApps.size})") }
                        item { InstalledCard(p, h, tvApps) }
                    }
                    if (phoneApps.isNotEmpty()) {
                        item { SectionLabel(p, "Apps de celular (${phoneApps.size})") }
                        item { InstalledCard(p, h, phoneApps) }
                    }
                }
                1 -> {
                    if (h.updates.isEmpty()) item { EmptyNote(p, Glyph.Check, "Tudo atualizado", "Nenhuma atualização esperando na TV.") }
                    else {
                        item {
                            Spacer(Modifier.height(16.dp))
                            Row(Modifier.padding(horizontal = 20.dp)) {
                                PillButton(p, "Atualizar tudo (${h.updates.size})") { h.updateAll() }
                            }
                        }
                        item { SectionLabel(p, "Esperando") }
                        item {
                            GlassCard(p, Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
                                h.updates.forEachIndexed { i, app ->
                                    if (i > 0) Divider(p)
                                    AppRow(p, app, { h.detail = app; h.page = "detail" }, { h.install(app) },
                                        { h.openOnTv(app.pkg) }, { h.toggleFavorite(app) })
                                }
                            }
                        }
                    }
                }
                else -> {
                    if (h.downloads.isEmpty()) item { EmptyNote(p, Glyph.Download, "Nenhum download", "Downloads da loja aparecem aqui.") }
                    else {
                        item { SectionLabel(p, "Downloads da loja") }
                        item {
                            GlassCard(p, Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
                                h.downloads.forEachIndexed { i, d ->
                                    if (i > 0) Divider(p)
                                    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                Text(d.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                                Text(d.status, color = p.secondary, fontSize = 13.sp)
                                            }
                                            if (d.running) PillButton(p, "Cancelar", primary = false) { h.cancelDownload(d.id) }
                                            else if (d.progress >= 1f) PillButton(p, "Instalar") { h.installDownload(d.id) }
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        LinearProgressIndicator(progress = { d.progress },
                                            modifier = Modifier.fillMaxWidth(), color = p.blue)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun InstalledCard(p: Palette, h: Holder, list: List<InstalledApp>) {
    GlassCard(p, Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
        list.forEachIndexed { i, app ->
            if (i > 0) Divider(p)
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                AppIcon(p, app.icon, app.name, 48)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(app.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(app.pkg, color = p.secondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (app.update) Text("Atualização disponível", color = p.orange, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                PillButton(p, "Abrir", primary = false) { h.openOnTv(app.pkg) }
                Spacer(Modifier.width(6.dp))
                Box(Modifier.size(34.dp).clip(CircleShape).background(p.red.copy(alpha = 0.12f))
                    .then(pressScale { h.uninstall(app.pkg) }.first), Alignment.Center) {
                    GlyphIcon(Glyph.Trash, p.red, Modifier.size(17.dp))
                }
            }
        }
    }
}

@Composable
fun FavoritesTab(p: Palette, h: Holder) {
    LazyColumn(contentPadding = PaddingValues(bottom = 118.dp)) {
        item { LargeTitle(p, "Favoritos", "Sincronizados com a loja da TV") }
        if (!h.paired) item { NotPaired(p, h, "Favoritos moram na TV e aparecem aqui.") }
        else if (h.favorites.isEmpty()) item {
            EmptyNote(p, Glyph.Heart, "Nenhum favorito ainda", "Toque no coração de um app pra ele aparecer aqui e na TV.")
        } else {
            item {
                GlassCard(p, Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
                    h.favorites.forEachIndexed { i, app ->
                        if (i > 0) Divider(p)
                        AppRow(p, app, { h.detail = app; h.page = "detail" }, { h.install(app) },
                            { h.openOnTv(app.pkg) }, { h.toggleFavorite(app) })
                    }
                }
            }
        }
    }
}
