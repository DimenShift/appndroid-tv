package com.appndroid.companion

import android.content.Intent
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PageHeader(p: Palette, h: Holder, title: String, subtitle: String? = null) {
    Column {
        Spacer(Modifier.height(14.dp))
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(p.fill)
                .then(pressScale { h.page = null; h.detail = null }.first), Alignment.Center) {
                GlyphIcon(Glyph.Back, p.blue, Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Text(title, color = p.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
        LargeTitle(p, title, subtitle)
    }
}

@Composable
fun GlassField(p: Palette, value: String, hint: String, onChange: (String) -> Unit) {
    Box(Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
        .background(p.fill).padding(horizontal = 16.dp, vertical = 14.dp)) {
        if (value.isEmpty()) Text(hint, color = p.secondary, fontSize = 16.sp)
        BasicTextField(value, onChange, singleLine = true,
            textStyle = TextStyle(color = p.text, fontSize = 16.sp),
            cursorBrush = SolidColor(p.blue), modifier = Modifier.fillMaxWidth())
    }
}

@Composable
fun DetailPage(p: Palette, h: Holder) {
    val app = h.detail
    LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
        item { PageHeader(p, h, "Detalhes") }
        if (app == null) {
            item { EmptyNote(p, Glyph.Search, "App não selecionado", "Volte e toque num app.") }
        } else {
            item {
                GlassCard(p, Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
                    Column(Modifier.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        AppIcon(p, app.icon, app.name, 104)
                        Spacer(Modifier.height(16.dp))
                        Text(app.name, color = p.text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        Text(app.summary.ifEmpty { app.source }, color = p.secondary, fontSize = 15.sp)
                        Spacer(Modifier.height(18.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PillButton(p, when {
                                app.update -> "Atualizar na TV"
                                app.installed -> "Reinstalar na TV"
                                else -> "Instalar na TV"
                            }) { h.install(app) }
                            if (app.installed && app.pkg.isNotEmpty())
                                PillButton(p, "Abrir na TV", primary = false) { h.openOnTv(app.pkg) }
                            Box(Modifier.size(40.dp).clip(CircleShape)
                                .background(if (app.favorite) p.red.copy(alpha = 0.14f) else p.fill)
                                .then(pressScale { h.toggleFavorite(app) }.first), Alignment.Center) {
                                GlyphIcon(Glyph.Heart, if (app.favorite) p.red else p.secondary,
                                    Modifier.size(20.dp), filled = app.favorite)
                            }
                        }
                    }
                }
            }
            item { SectionLabel(p, "Informações") }
            item {
                val context = LocalContext.current
                GlassCard(p, Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
                    RowItem(p, Glyph.Download, p.blue, "Fonte", value = app.source, chevron = false) {}
                    Divider(p)
                    RowItem(p, Glyph.Tv, p.purple, "Feito para", value = if (app.isTv) "TV (controle)" else "Celular (toque)", chevron = false) {}
                    Divider(p)
                    RowItem(p, Glyph.Star, p.orange, "Versão", value = app.version.ifEmpty { "—" }, chevron = false) {}
                    if (app.size > 0) {
                        Divider(p)
                        RowItem(p, Glyph.File, p.green, "Tamanho",
                            value = Formatter.formatFileSize(context, app.size), chevron = false) {}
                    }
                    if (app.pkg.isNotEmpty()) {
                        Divider(p)
                        RowItem(p, Glyph.Key, p.secondary, "Pacote", value = app.pkg, chevron = false) {}
                    }
                }
            }
            item { SectionLabel(p, "Na TV") }
            item {
                GlassCard(p, Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
                    RowItem(p, Glyph.Tv, p.blue, "Mostrar na tela da TV", "Abre este app na loja da TCL") {
                        h.remote("detail", app.id)
                    }
                    if (app.source == "GitHub") {
                        Divider(p)
                        RowItem(p, Glyph.Trash, p.red, "Deixar de acompanhar", "Remove o repositório da loja") {
                            h.removeGithub(app.id); h.page = null
                        }
                    }
                    if (app.installed && app.pkg.isNotEmpty()) {
                        Divider(p)
                        RowItem(p, Glyph.Trash, p.red, "Desinstalar da TV", "A TV pede confirmação") {
                            h.uninstall(app.pkg)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ConnectPage(p: Palette, h: Holder) {
    var code by remember { mutableStateOf("") }
    LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
        item { PageHeader(p, h, "Conectar TV", "Uma vez só: depois ele lembra") }
        item {
            GlassCard(p, Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
                Column(Modifier.padding(20.dp)) {
                    listOf(
                        "1. Abra a loja Appndroid TV na TCL",
                        "2. Entre na aba Enviar",
                        "3. Digite aqui o código que aparece lá",
                    ).forEach {
                        Text(it, color = p.text, fontSize = 16.sp, modifier = Modifier.padding(vertical = 4.dp))
                    }
                    Text("Celular e TV precisam estar no mesmo Wi-Fi, e a loja aberta na TV.",
                        color = p.secondary, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
                }
            }
        }
        item { Spacer(Modifier.height(18.dp)) }
        item { GlassField(p, code, "192.168.0.10:8765:abc123…") { code = it } }
        item {
            Spacer(Modifier.height(18.dp))
            Row(Modifier.padding(horizontal = 20.dp)) {
                PillButton(p, if (h.busy) "Conectando…" else "Conectar") {
                    if (!h.busy) h.connect(code) { h.page = null }
                }
            }
            if (h.busy) {
                Spacer(Modifier.height(16.dp))
                LinearProgressIndicator(Modifier.padding(horizontal = 20.dp).fillMaxWidth(), color = p.blue)
            }
        }
        if (h.paired) {
            item { SectionLabel(p, "TV atual") }
            item {
                GlassCard(p, Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
                    RowItem(p, Glyph.Tv, p.green, h.host, if (h.connected) "Conectada" else "Não respondeu agora") { h.loadAll() }
                    Divider(p)
                    RowItem(p, Glyph.X, p.red, "Desconectar esta TV") { h.disconnect(); h.page = null }
                }
            }
        }
    }
}

@Composable
fun RemotePage(p: Palette, h: Holder) {
    var search by remember { mutableStateOf("") }
    LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
        item { PageHeader(p, h, "Controle", "Manda na loja aberta na TV") }
        if (!h.paired) item { NotPaired(p, h, "O controle fala com a loja da TV.") }
        else {
            item { SectionLabel(p, "Buscar na TV") }
            item {
                Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { GlassField(p, search, "Nome do app") { search = it } }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.padding(horizontal = 20.dp)) {
                    PillButton(p, "Buscar na TV") { if (search.isNotBlank()) h.remote("search", search) }
                }
            }
            item { SectionLabel(p, "Abas da loja") }
            item {
                val sections = listOf(
                    "Apps TV" to "Tv", "Celular" to "Mobile", "GitHub" to "GitHubApps",
                    "Downloads" to "Downloads", "Instalados" to "Installed", "Enviar" to "Send",
                    "Conta" to "Account", "Comprados" to "Bought", "Buscar" to "Search",
                )
                Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    sections.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { (label, name) ->
                                GlassCard(p, Modifier.weight(1f), radius = 18,
                                    onClick = { h.remote("section", name) }) {
                                    Text(label, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(vertical = 15.dp).align(Alignment.CenterHorizontally))
                                }
                            }
                        }
                    }
                }
            }
            item { SectionLabel(p, "Volume da TV") }
            item {
                Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf(Glyph.VolumeDown to "volumeDown", Glyph.Mute to "mute", Glyph.VolumeUp to "volumeUp")
                        .forEach { (glyph, action) ->
                            GlassCard(p, Modifier.weight(1f), radius = 22, onClick = { h.remote(action) }) {
                                Box(Modifier.padding(vertical = 18.dp).fillMaxWidth(), Alignment.Center) {
                                    GlyphIcon(glyph, p.blue, Modifier.size(30.dp))
                                }
                            }
                        }
                }
            }
            item { Spacer(Modifier.height(18.dp)) }
            item {
                Row(Modifier.padding(horizontal = 20.dp)) {
                    PillButton(p, "Voltar na TV", primary = false) { h.remote("back") }
                }
            }
        }
    }
}

@Composable
fun SendPage(p: Palette, h: Holder) {
    val context = LocalContext.current
    var link by remember { mutableStateOf(if (h.sharedText.startsWith("http")) h.sharedText else "") }
    var slug by remember { mutableStateOf("") }
    val pickApk = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "app.apk"
            val length = runCatching {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
            }.getOrDefault(-1L)
            val input = context.contentResolver.openInputStream(uri)
            if (input != null) h.sendApk(input, length, name) else h.say("Não consegui ler esse arquivo.")
        }
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
        item { PageHeader(p, h, "Enviar pra TV", "APK, link e repositório GitHub") }
        if (!h.paired) item { NotPaired(p, h, "O envio vai direto pra TCL pela rede de casa.") }
        else {
            item { SectionLabel(p, "Arquivo APK do celular") }
            item {
                GlassCard(p, Modifier.padding(horizontal = 20.dp).fillMaxWidth(),
                    onClick = { pickApk.launch(arrayOf("application/vnd.android.package-archive", "*/*")) }) {
                    Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(46.dp).clip(RoundedCornerShape(13.dp)).background(p.blue.copy(alpha = 0.14f)),
                            Alignment.Center) { GlyphIcon(Glyph.File, p.blue, Modifier.size(24.dp)) }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Escolher APK", color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text("Vai pra TV e pede confirmação lá", color = p.secondary, fontSize = 13.sp)
                        }
                        GlyphIcon(Glyph.Chevron, p.secondary, Modifier.size(16.dp))
                    }
                }
            }
            item { SectionLabel(p, "Link de APK") }
            item { GlassField(p, link, "https://…/app.apk") { link = it } }
            item {
                Spacer(Modifier.height(12.dp))
                Row(Modifier.padding(horizontal = 20.dp)) {
                    PillButton(p, "Enviar link") {
                        if (link.trim().startsWith("https://")) h.sendLink(link)
                        else h.say("O link precisa começar com https://")
                    }
                }
                Text("Dica: em qualquer app, use Compartilhar → Appndroid pra mandar o link pra cá.",
                    color = p.secondary, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp))
            }
            item { SectionLabel(p, "Repositório do GitHub") }
            item { GlassField(p, slug, "dono/repositório") { slug = it } }
            item {
                Spacer(Modifier.height(12.dp))
                Row(Modifier.padding(horizontal = 20.dp)) {
                    PillButton(p, "Acompanhar na TV") {
                        if (slug.contains("/")) { h.addGithub(slug); slug = "" }
                        else h.say("Use o formato dono/repositório.")
                    }
                }
            }
        }
    }
}

@Composable
fun HistoryPage(p: Palette, h: Holder) {
    LaunchedEffect(Unit) { h.loadAll() }
    val format = remember { SimpleDateFormat("dd/MM HH:mm", Locale("pt", "BR")) }
    LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
        item { PageHeader(p, h, "Histórico", "O que aconteceu na loja da TV") }
        if (!h.paired) item { NotPaired(p, h, "O histórico fica guardado na TV.") }
        else if (h.history.isEmpty()) item {
            EmptyNote(p, Glyph.Clock, "Nada por aqui ainda", "Instalações, favoritos e aberturas aparecem aqui.")
        } else {
            item {
                GlassCard(p, Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
                    h.history.forEachIndexed { i, item ->
                        if (i > 0) Divider(p)
                        RowItem(p, when (item.action) {
                            "Baixou" -> Glyph.Download; "Favoritou" -> Glyph.Heart
                            "Abriu" -> Glyph.Play; else -> Glyph.Clock
                        }, p.blue, "${item.action}: ${item.name}",
                            value = format.format(Date(item.at)), chevron = false) {}
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsTab(p: Palette, h: Holder) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pickRestore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText().orEmpty()
            }.getOrDefault("")
            if (text.isNotEmpty()) h.restore(text) else h.say("Não consegui ler esse arquivo.")
        }
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 118.dp)) {
        item { LargeTitle(p, "Ajustes") }
        item { SectionLabel(p, "TV") }
        item {
            GlassCard(p, Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
                if (h.paired) {
                    RowItem(p, Glyph.Tv, p.green, h.host, if (h.connected) "Conectada" else "Não respondeu agora") { h.page = "connect" }
                    Divider(p)
                    RowItem(p, Glyph.Refresh, p.blue, "Atualizar catálogo da TV") { h.act("/reload") }
                    Divider(p)
                    RowItem(p, Glyph.Trash, p.orange, "Apagar APKs baixados na TV") { h.act("/clean") }
                } else {
                    RowItem(p, Glyph.Tv, p.blue, "Conectar TV", "Código fica na aba Enviar da loja") { h.page = "connect" }
                }
            }
        }
        item { SectionLabel(p, "Aparência") }
        item { Segmented(p, listOf("Sistema", "Claro", "Escuro"), h.themeMode) { h.setTheme(it) } }
        item { SectionLabel(p, "Google Play") }
        item {
            GlassCard(p, Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
                RowItem(p, Glyph.Key, p.purple, "Entrar pelo celular",
                    "Login da conta Google pra loja da TV") { h.page = "login" }
            }
        }
        if (h.paired) {
            item { SectionLabel(p, "Minha lista") }
            item {
                GlassCard(p, Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
                    RowItem(p, Glyph.Share, p.blue, "Exportar lista da TV",
                        "Favoritos, GitHub e instalados") {
                        scope.launch {
                            runCatching {
                                val text = h.backupText()
                                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                                    .putExtra(Intent.EXTRA_TEXT, text)
                                context.startActivity(Intent.createChooser(send, "Minha lista Appndroid"))
                            }.onFailure { h.say("Não achei a TV pra exportar.") }
                        }
                    }
                    Divider(p)
                    RowItem(p, Glyph.Download, p.green, "Restaurar lista na TV",
                        "Arquivo exportado antes") {
                        pickRestore.launch(arrayOf("application/json", "text/plain", "*/*"))
                    }
                    Divider(p)
                    RowItem(p, Glyph.Clock, p.orange, "Histórico da loja") { h.page = "history" }
                }
            }
        }
        item { SectionLabel(p, "Sobre") }
        item {
            GlassCard(p, Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
                Column(Modifier.padding(18.dp)) {
                    Text("Appndroid 1.1.0", color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text("Companheiro da loja Appndroid TV. Modificação não oficial do Appndroid Store, sob GPL-3.0.",
                        color = p.secondary, fontSize = 14.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("Made by IQ200Y (YunsFarqed)", color = p.text, fontSize = 14.sp)
                    Text("Projeto original: github.com/IQ200Y/Appndroid-Store", color = p.secondary, fontSize = 13.sp)
                }
            }
        }
    }
}
