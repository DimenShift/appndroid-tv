package com.appndroid.tv

import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.delay
import android.os.Handler
import android.os.Looper

private val Blue = Color(0xFF0A84FF)
private val CardColor = Color(0xFF2C2C2E)
private val Muted = Color(0xFFAEAEB2)
private val Backdrop = Brush.verticalGradient(listOf(Color(0xFF26262B), Color(0xFF0C0C0E)))

private enum class Section(val title: String) {
    Tv("Apps TV"), Mobile("Celular"), GitHubApps("GitHub"), Downloads("Downloads"),
    Installed("Instalados"), Send("Enviar"), Account("Conta"), Bought("Comprados"), Search("Buscar")
}

/** Foco no estilo tvOS: o item cresce, ganha sombra e, se for botão, fica branco. */
@Composable
private fun Focusable(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    lift: Float = 1.04f,
    background: Color = CardColor,
    content: @Composable BoxScope.() -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) lift else 1f, label = "foco")
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged { focused = it.isFocused }
            .shadow(if (focused) 18.dp else 0.dp, shape)
            .clip(shape)
            .background(if (focused) Color.White else if (selected) Color(0xFF55555A) else background)
            .clickable(onClick = onClick)
    ) {
        CompositionLocalProvider(LocalContentColor provides if (focused) Color.Black else Color.White) { content() }
    }
}

@Composable
private fun Button(
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    background: Color = CardColor,
    onClick: () -> Unit,
) {
    Focusable(onClick, modifier, selected, background = background) {
        Text(text, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), fontSize = 14.sp, maxLines = 1)
    }
}

@Composable
private fun Title(text: String) = Text(text, fontSize = 26.sp, fontWeight = FontWeight.Bold)

@Composable
private fun Note(text: String) = Text(text, color = Muted, fontSize = 14.sp)

@Composable
fun StoreRoot(store: StoreViewModel) {
    MaterialTheme(colorScheme = darkColorScheme(primary = Blue, background = Color.Black, surface = CardColor)) {
        Surface(Modifier.fillMaxSize(), color = Color.Black, contentColor = Color.White) {
            var section by rememberSaveable { mutableStateOf(Section.Tv) }
            var detail by remember { mutableStateOf<StoreApp?>(null) }
            var lastId by remember { mutableStateOf<String?>(null) }
            val holder = rememberSaveableStateHolder()
            val first = remember { FocusRequester() }
            val open: (StoreApp) -> Unit = { lastId = it.id; detail = it }

            LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
            LaunchedEffect(store.remoteSection) {
                store.remoteSection?.let { name ->
                    Section.entries.firstOrNull { it.name == name }?.let { section = it; detail = null }
                    store.remoteSection = null
                }
            }
            LaunchedEffect(store.remoteBack) {
                if (store.remoteBack > 0) { if (detail != null) detail = null else section = Section.Tv }
            }
            LaunchedEffect(store.remoteDetailId) {
                store.remoteDetailId?.let { id ->
                    (store.github + store.apps).firstOrNull { it.id == id }?.let { open(it) }
                    store.remoteDetailId = null
                }
            }
            BackHandler(detail == null && section != Section.Tv) { section = Section.Tv }
            BackHandler(detail != null) { detail = null }

            Column(Modifier.fillMaxSize().background(Backdrop).padding(horizontal = 40.dp, vertical = 22.dp)) {
                Row(
                    Modifier.align(Alignment.CenterHorizontally)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF1C1C1E))
                        .padding(5.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Section.entries.forEach { item ->
                        val focus = if (item == Section.Tv) Modifier.focusRequester(first) else Modifier
                        Button(item.title, focus, selected = item == section, background = Color.Transparent) {
                            section = item
                            detail = null
                            lastId = null
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                store.message?.let { text ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text, Modifier.weight(1f), color = Color(0xFFFFD60A))
                        Button("Fechar") { store.message = null }
                    }
                }
                val current = detail
                if (current != null) Detail(store, current)
                else holder.SaveableStateProvider(section.name) {
                    when (section) {
                        Section.Tv -> Catalog(store, true, lastId, open)
                        Section.Mobile -> Catalog(store, false, lastId, open)
                        Section.Search -> Search(store, lastId, open)
                        Section.GitHubApps -> GitHubScreen(store, lastId, open)
                        Section.Downloads -> Downloads(store)
                        Section.Installed -> InstalledScreen(store, open)
                        Section.Account -> Account(store)
                        Section.Send -> SendScreen(store)
                        Section.Bought -> BoughtScreen(store, lastId, open)
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogStatus(store: StoreViewModel) {
    if (store.loading) {
        Note("Carregando catálogo. Na primeira vez pode demorar alguns minutos.")
        LinearProgressIndicator(Modifier.fillMaxWidth())
    }
    store.error?.let {
        Text(it, color = Color(0xFFFF453A))
        Button("Tentar de novo") { store.reload(true) }
    }
}

@Composable
private fun Restore(active: Boolean, requester: FocusRequester) {
    if (active) LaunchedEffect(Unit) { runCatching { requester.requestFocus() } }
}

@Composable
private fun AppCard(app: StoreApp, restoreId: String?, open: (StoreApp) -> Unit) {
    val requester = remember { FocusRequester() }
    Restore(app.id == restoreId, requester)
    Column(Modifier.width(184.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Focusable(
            { open(app) },
            Modifier.focusRequester(requester).fillMaxWidth().height(108.dp),
            lift = 1.1f,
        ) {
            AsyncImage(app.icon, app.name, Modifier.align(Alignment.Center).size(76.dp).clip(RoundedCornerShape(16.dp)))
        }
        Spacer(Modifier.height(10.dp))
        Text(app.name, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AppGrid(apps: List<StoreApp>, restoreId: String?, open: (StoreApp) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(184.dp),
        contentPadding = PaddingValues(14.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        items(apps, key = { it.id }) { app -> AppCard(app, restoreId, open) }
    }
}

@Composable
private fun Hero(app: StoreApp, restoreId: String?, open: (StoreApp) -> Unit) {
    val requester = remember { FocusRequester() }
    Restore(app.id == restoreId, requester)
    Focusable(
        { open(app) },
        Modifier.focusRequester(requester).fillMaxWidth().height(230.dp),
        lift = 1.02f,
    ) {
        AsyncImage(app.screenshots.firstOrNull(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xF2000000), Color.Transparent))))
        Column(Modifier.align(Alignment.BottomStart).padding(24.dp).width(360.dp)) {
            AsyncImage(app.icon, null, Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)))
            Spacer(Modifier.height(8.dp))
            Text(app.name, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(app.summary, color = Color.White, fontSize = 14.sp, maxLines = 2)
        }
    }
}

@Composable
private fun Catalog(store: StoreViewModel, tv: Boolean, restoreId: String?, open: (StoreApp) -> Unit) {
    val base = remember(store.apps, tv) { store.apps.filter { it.isTv == tv } }
    val featured = remember(base) { base.filter { it.screenshots.isNotEmpty() }.shuffled().take(5) }
    var slide by remember { mutableIntStateOf(0) }
    var heroFocused by remember { mutableStateOf(false) }
    LaunchedEffect(featured, heroFocused) {
        while (!heroFocused && featured.size > 1) { delay(8000); slide++ }
    }
    val hero = featured.getOrNull(if (featured.isEmpty()) 0 else slide % featured.size)
    val updates = store.updates().filter { it.isTv == tv }
    fun match(words: String) = base.filter { Regex(words, RegexOption.IGNORE_CASE).containsMatchIn("${it.name} ${it.summary}") }
    val essentials = setOf("org.videolan.vlc", "org.xbmc.kodi", "org.jellyfin.androidtv", "org.schabi.newpipe")
    val collections = remember(base) {
        listOf(
            "Essenciais" to base.filter { it.packageName in essentials },
            "Players de vídeo" to match("video player|media player|reprodutor"),
            "Emuladores" to match("emulat|emulador"),
            "Para crianças (não verificado)" to match("\\bkids\\b|children|crianças"),
        )
    }
    val favorites = (store.github + base).filter { it.id in store.favorites }
    val shelves = remember(base) {
        base.groupBy { it.categories.firstOrNull() ?: "Outros" }.toSortedMap().toList()
    }
    CatalogStatus(store)
    if (base.isEmpty() && !store.loading) Note("Nenhum app aqui. Confira os repositórios em Conta.")
    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        if (!tv) item { Note("Feitos para celular: podem exigir mouse ou toque.") }
        hero?.let { item(key = "hero") { Box(Modifier.onFocusChanged { f -> heroFocused = f.hasFocus }) { Hero(it, restoreId, open) } } }
        if (updates.isNotEmpty()) item { Button("Atualizar tudo (${updates.size})", background = Blue) { store.updateAll() } }
        items((listOf("Atualizações" to updates, "Favoritos" to favorites) + collections + shelves).filter { it.second.isNotEmpty() }) { (name, apps) ->
            Column {
                Text(name, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                ) {
                    items(apps, key = { it.id }) { AppCard(it, restoreId, open) }
                }
            }
        }
    }
}

@Composable
private fun Field(value: String, label: String, onChange: (String) -> Unit, onSubmit: () -> Unit = {}) {
    val focus = LocalFocusManager.current
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSubmit(); focus.moveFocus(FocusDirection.Down) }),
        modifier = Modifier.fillMaxWidth().onPreviewKeyEvent {
            val direction = when (it.key) {
                Key.DirectionDown -> FocusDirection.Down
                Key.DirectionUp -> FocusDirection.Up
                else -> null
            }
            if (direction != null && it.type == KeyEventType.KeyDown) focus.moveFocus(direction)
            direction != null
        },
    )
}

@Composable
private fun Search(store: StoreViewModel, restoreId: String?, open: (StoreApp) -> Unit) {
    var query by rememberSaveable { mutableStateOf(store.remoteQuery) }
    LaunchedEffect(store.remoteQuery) { if (store.remoteQuery.isNotEmpty()) query = store.remoteQuery }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val results = remember(query, filter, store.apps, store.github.toList()) {
        val q = query.trim()
        if (q.length < 2) emptyList()
        else (store.github + store.apps)
            .filter { filter == 0 || it.isTv == (filter == 1) }
            .filter { it.name.contains(q, true) || it.summary.contains(q, true) || it.packageName?.contains(q, true) == true }
            .sortedByDescending { it.name.startsWith(q, true) }
            .take(120)
    }
    Title("Pesquisar")
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { query = it }
    }
    Field(query, "Nome do app", { query = it })
    Button("Falar", Modifier.padding(8.dp)) {
        val ask = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        runCatching { voice.launch(ask) }.onFailure { store.message = "Esta TV não tem busca por voz." }
    }
    Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Todos", "TV", "Celular").forEachIndexed { i, label ->
            Button(label, selected = filter == i) { filter = i }
        }
    }
    CatalogStatus(store)
    if (results.isEmpty()) Note(if (query.length < 2) "Digite pelo menos 2 letras." else "Nada encontrado para “$query”.")
    AppGrid(results, restoreId, open)
}

@Composable
private fun GitHubScreen(store: StoreViewModel, restoreId: String?, open: (StoreApp) -> Unit) {
    var input by rememberSaveable { mutableStateOf("") }
    val add = { if (input.isNotBlank()) { store.addGitHub(input); input = "" } }
    Title("GitHub Releases")
    Note("Acompanhe um repositório público. Instale só o que você confia.")
    Field(input, "dono/repositório", { input = it }, add)
    Button("Adicionar", Modifier.padding(8.dp), onClick = add)
    if (store.github.isEmpty()) Note("Nenhum repositório adicionado.")
    AppGrid(store.github, restoreId, open)
}

@Composable
private fun Detail(store: StoreViewModel, app: StoreApp) {
    val context = LocalContext.current
    val primary = remember { FocusRequester() }
    val apk = app.apks.first()
    val pkg = store.packageOf(app)
    val installed = store.installed[pkg]
    val download = store.downloads[app.id]
    LaunchedEffect(app.id) { runCatching { primary.requestFocus() } }

    LazyColumn(contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(app.icon, null, Modifier.size(88.dp).clip(RoundedCornerShape(18.dp)))
                Spacer(Modifier.width(16.dp))
                Column {
                    Title(app.name)
                    Note(app.summary)
                    Note("${app.source}, versão ${apk.versionName}, ${Formatter.formatFileSize(context, apk.size)}")
                    if (app.whatsNew.isNotEmpty()) Note("O que mudou: ${app.whatsNew}")
                    val access = mapOf("RECORD_AUDIO" to "microfone", "CAMERA" to "câmera", "LOCATION" to "localização", "CONTACTS" to "contatos", "STORAGE" to "arquivos", "SMS" to "SMS")
                        .filterKeys { key -> apk.permissions.any { key in it } }.values
                    Note(if (app.source == "GitHub") "Permissões: não informadas antes do download"
                        else if (access.isEmpty()) "Não pede microfone, câmera, localização, contatos, arquivos nem SMS"
                        else "Pode pedir acesso a: ${access.joinToString()}")
                    Note(if (app.isTv) "Feito para TV: deve funcionar com controle" else "Pode precisar de mouse")
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val label = when {
                    download?.running == true -> "Cancelar (${(download.progress * 100).toInt()}%)"
                    store.hasUpdate(app) -> "Atualizar"
                    installed != null -> "Reinstalar"
                    else -> "Baixar e instalar"
                }
                Button(label, Modifier.focusRequester(primary), background = Blue) {
                    if (download?.running == true) store.cancel(app.id) else store.download(app, apk)
                }
                Button(if (app.id in store.favorites) "Remover favorito" else "Favoritar") { store.toggleFavorite(app.id) }
                if (installed != null) Button("Abrir") { store.open(installed.packageName) }
                if (pkg != null && installed != null) Button(if (pkg in store.allowed) "Bloquear p/ crianças" else "Liberar p/ crianças") { store.toggleAllowed(pkg) }
                if (app.source == "GitHub") Button("Deixar de acompanhar") { store.removeGitHub(app) }
            }
            download?.let { Note(it.status) }
        }
        if (app.apks.size > 1) {
            item { Note("Outros arquivos desta versão") }
            items(app.apks.drop(1)) { other -> Button(other.versionName) { store.download(app, other) } }
        }
        if (app.screenshots.isNotEmpty()) item {
            LazyRow(contentPadding = PaddingValues(6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(app.screenshots) { url ->
                    Focusable({}) { AsyncImage(url, null, Modifier.height(200.dp).widthIn(min = 120.dp)) }
                }
            }
        }
        // Blocos focáveis para o controle conseguir rolar textos longos.
        items(app.description.chunked(500)) { part ->
            Focusable({}, Modifier.fillMaxWidth()) { Text(part, Modifier.padding(14.dp)) }
        }
    }
}

@Composable
private fun Downloads(store: StoreViewModel) {
    val context = LocalContext.current
    Title("Downloads")
    Note("Espaço livre: ${Formatter.formatFileSize(context, store.freeSpace())}")
    Button("Apagar APKs baixados", Modifier.padding(8.dp)) { store.cleanUp() }
    if (store.downloads.isEmpty()) Note("Nenhum download por enquanto.")
    LazyColumn(contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(store.downloads.values.toList(), key = { it.app.id }) { d ->
            Column(Modifier.fillMaxWidth()) {
                Text("${d.app.name}: ${d.status}")
                LinearProgressIndicator(progress = { d.progress }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (d.running) Button("Cancelar") { store.cancel(d.app.id) }
                    else {
                        if (d.progress >= 1f) Button("Instalar") { store.install(d.app.id) }
                        Button("Baixar de novo") { store.download(d.app, d.apk) }
                    }
                }
            }
        }
    }
}

@Composable
private fun InstalledScreen(store: StoreViewModel, open: (StoreApp) -> Unit) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val catalog = (store.apps + store.github).filter { store.packageOf(it) != null }.associateBy { store.packageOf(it) }
    val list = store.installed.values
        .filter {
            when (tab) {
                0 -> it.isTv
                1 -> !it.isTv
                2 -> catalog[it.packageName]?.let(store::hasUpdate) == true
                else -> it.packageName in store.unused
            }
        }
        .sortedBy { it.name.lowercase() }

    Title("Instalados")
    Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("TV", "Celular", "Atualizações", "Sem uso (30 dias)").forEachIndexed { i, label ->
            Button(label, selected = tab == i) { tab = i; if (i == 3) store.findUnused() }
        }
    }
    if (list.isEmpty()) Note(if (tab == 2) "Tudo atualizado." else "Nenhum app nesta lista.")
    LazyColumn(contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(list, key = { it.packageName }) { app ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(app.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Button("Abrir") { store.open(app.packageName) }
                catalog[app.packageName]?.let { item ->
                    Button(if (store.hasUpdate(item)) "Atualizar" else "Detalhes") { open(item) }
                }
                Button("Desinstalar") {
                    context.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}")))
                }
            }
        }
    }
}

@Composable
private fun Account(store: StoreViewModel) {
    val context = LocalContext.current
    LazyColumn(contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Title("Perfil infantil"); PinEntry(store, "Ativar") }
        item {
            var repo by rememberSaveable { mutableStateOf("") }
            Title("Atualizar a loja")
            Field(repo, "Seu repositório público (dono/repo)", { repo = it })
            Button("Acompanhar") { store.trackStore(repo) }
        }
        item { Title("Testar controle"); Note("Último botão: ${store.lastKey}") }
        item { Title("Repositórios") }
        items(REPOS) { repo ->
            Button("${repo.label}: ${if (store.enabled(repo)) "ativado" else "desativado"}") { store.toggle(repo) }
        }
        item { Button("Atualizar catálogo") { store.reload(true) } }
        item { Button("Permissão de instalação") { Installer.askPermission(context) } }
        item { Title("Sobre") }
        item { Note("Modificação não oficial do Appndroid Store para Android TV, sob GPL-3.0.") }
        item { Title("Créditos") }
        item { Text("Made by IQ200Y (YunsFarqed)") }
        item { Note("Projeto original: github.com/IQ200Y/Appndroid-Store") }
    }
}

@Composable
private fun SendScreen(store: StoreViewModel) {
    var server by remember { mutableStateOf<PhoneServer?>(null) }
    DisposableEffect(Unit) {
        val main = Handler(Looper.getMainLooper())
        server = runCatching {
            PhoneServer(store.received(), { url -> main.post { store.downloadLink(url) } }, { main.post { store.installReceived() } },
                { store.backup() }, { data -> main.post { store.restore(data) } })
        }.getOrNull()
        onDispose { server?.close() }
    }
    Title("Enviar pelo celular")
    Note("App auxiliar (Appndroid no celular): abra o app, toque em Conectar e digite este código. Com ele você busca, instala, atualiza e controla a loja pelo celular, na mesma rede Wi-Fi.")
    val remote = store.remoteCode
    if (remote != null) {
        val qrRemote = remember(remote) {
            val bits = QRCodeWriter().encode("appndroidtv://remote?c=$remote", BarcodeFormat.QR_CODE, 400, 400)
            val pixels = IntArray(160000) { if (bits[it % 400, it / 400]) -0x1000000 else -1 }
            android.graphics.Bitmap.createBitmap(pixels, 400, 400, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(qrRemote, "Código do app auxiliar", Modifier.padding(12.dp).size(180.dp))
            Text(remote, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
    } else Note("Ponte do celular iniciando... conecte a TV à rede local.")
    Note("Ou pelo navegador do celular, sem instalar nada:")
    val url = server?.url
    if (url == null) {
        Note("Conecte a TV a uma rede local e abra esta aba de novo.")
        return
    }
    Note("Na mesma rede Wi-Fi, leia o código ou digite o endereço. Use só em rede de confiança.")
    val qr = remember(url) {
        val bits = QRCodeWriter().encode(url, BarcodeFormat.QR_CODE, 400, 400)
        val pixels = IntArray(160000) { if (bits[it % 400, it / 400]) -0x1000000 else -1 }
        android.graphics.Bitmap.createBitmap(pixels, 400, 400, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    Image(qr, "Código QR", Modifier.padding(12.dp).size(220.dp))
    Text(url)
}

@Composable
private fun PinEntry(store: StoreViewModel, action: String) {
    var pin by rememberSaveable { mutableStateOf("") }
    Field(pin, "PIN (o primeiro usado fica salvo)", { pin = it.filter(Char::isDigit).take(8) })
    Button(action) { store.switchKid(pin); pin = "" }
}

@Composable
fun KidRoot(store: StoreViewModel) {
    MaterialTheme(colorScheme = darkColorScheme(primary = Blue)) {
        Surface(Modifier.fillMaxSize(), color = Color.Black, contentColor = Color.White) {
            LazyColumn(contentPadding = PaddingValues(48.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item { Title("Perfil infantil") }
                store.message?.let { item { Note(it) } }
                val list = store.installed.values.filter { it.packageName in store.allowed }
                if (list.isEmpty()) item { Note("Nenhum app liberado.") }
                items(list) { app -> Button(app.name, Modifier.fillMaxWidth()) { store.open(app.packageName) } }
                item { PinEntry(store, "Sair do perfil infantil") }
            }
        }
    }
}

@Composable
private fun BoughtScreen(store: StoreViewModel, restoreId: String?, open: (StoreApp) -> Unit) {
    var login by remember { mutableStateOf(false) }
    if (login) {
        BackHandler { login = false }
        GoogleLogin { token -> login = false; store.signIn(token) }
        return
    }
    var phone by remember { mutableStateOf(false) }
    if (phone) {
        BackHandler { phone = false }
        PhoneLogin { token -> phone = false; store.signIn(token) }
        return
    }
    Title("Comprados na Google Play")
    Button("Entrar pelo celular (app auxiliar)", Modifier.padding(8.dp)) { phone = true }
    Note("Acesso não oficial: contraria os termos do Google e pode bloquear a conta. Use uma conta secundária.")
    Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        store.playAccounts.forEach { email ->
            Button(email, selected = email == store.account) { store.loadLibrary(email) }
        }
        Button("Entendi, adicionar conta") { login = true }
        if (store.account in store.playAccounts) Button("Sair desta conta") { store.signOut(store.account) }
    }
    if (store.playBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
    AppGrid(store.library, restoreId, open)
}

@Composable
private fun PhoneLogin(onToken: (String) -> Unit) {
    var pairing by remember { mutableStateOf<Pairing?>(null) }
    DisposableEffect(Unit) {
        val main = Handler(Looper.getMainLooper())
        pairing = runCatching { Pairing { token -> main.post { onToken(token) } } }.getOrNull()
        onDispose { pairing?.close() }
    }
    Title("Entrar pelo celular")
    Note("Acesso não oficial: a conta pode ser bloqueada. Abra o Appndroid Login no celular, na mesma rede.")
    val code = pairing?.code
    if (code == null) {
        Note("Conecte a TV à rede local e tente de novo.")
        return
    }
    val qr = remember(code) {
        val bits = QRCodeWriter().encode("appndroidtv://pair?c=$code", BarcodeFormat.QR_CODE, 400, 400)
        val pixels = IntArray(160000) { if (bits[it % 400, it / 400]) -0x1000000 else -1 }
        android.graphics.Bitmap.createBitmap(pixels, 400, 400, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    Image(qr, "Código QR", Modifier.padding(12.dp).size(220.dp))
    Text("Ou digite no celular: $code", fontSize = 20.sp)
}
