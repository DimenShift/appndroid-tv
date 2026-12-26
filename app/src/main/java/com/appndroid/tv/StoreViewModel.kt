package com.appndroid.tv

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.MessageDigest

data class Download(
    val app: StoreApp,
    val apk: Apk,
    val progress: Float = 0f,
    val status: String = "Na fila",
    val running: Boolean = true,
)

data class Installed(val packageName: String, val name: String, val versionCode: Long, val isTv: Boolean)

class StoreViewModel(application: Application) : AndroidViewModel(application) {
    private val context get() = getApplication<Application>()
    private val prefs = application.getSharedPreferences("store", Context.MODE_PRIVATE)

    var apps by mutableStateOf<List<StoreApp>>(emptyList()); private set
    var loading by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var message by mutableStateOf<String?>(null)
    var installed by mutableStateOf<Map<String, Installed>>(emptyMap()); private set
    val github = mutableStateListOf<StoreApp>()
    val downloads = mutableStateMapOf<String, Download>()
    private val jobs = HashMap<String, Job>()
    private val slots = Semaphore(2)
    private var installing: StoreApp? = null
    private val queue = ArrayDeque<String>()
    var account by mutableStateOf(prefs.getString("account", "").orEmpty()); private set
    var favorites by mutableStateOf(saved("fav:$account")); private set
    var allowed by mutableStateOf(saved("kids")); private set
    var kidMode by mutableStateOf(prefs.getBoolean("kidMode", false)); private set
    var lastKey by mutableStateOf("Nenhum")
    var unused by mutableStateOf<Set<String>>(emptySet()); private set
    // Ponte com o app auxiliar do celular.
    var remoteCode by mutableStateOf<String?>(null)
    var remoteSection by mutableStateOf<String?>(null)
    var remoteDetailId by mutableStateOf<String?>(null)
    var remoteQuery by mutableStateOf("")
    var remoteBack by mutableStateOf(0)
    private val remoteSecret: String = prefs.getString("remoteSecret", null) ?: run {
        val bytes = ByteArray(6).also { java.security.SecureRandom().nextBytes(it) }
        bytes.joinToString("") { "%02x".format(it) }.also { prefs.edit().putString("remoteSecret", it).apply() }
    }
    fun appContext(): Context = context
    fun logHistory(action: String, name: String) {
        runCatching {
            val arr = org.json.JSONArray(prefs.getString("history", "[]"))
            val out = org.json.JSONArray()
            out.put(org.json.JSONObject().put("action", action).put("name", name).put("at", System.currentTimeMillis()))
            for (i in 0 until minOf(arr.length(), 99)) out.put(arr.getJSONObject(i))
            prefs.edit().putString("history", out.toString()).apply()
        }
    }
    fun historyJson(): org.json.JSONArray =
        runCatching { org.json.JSONArray(prefs.getString("history", "[]")) }.getOrDefault(org.json.JSONArray())

    private fun saved(key: String) = prefs.getStringSet(key, emptySet()).orEmpty().toSet()

    fun useAccount(name: String) {
        account = name
        prefs.edit().putString("account", name).apply()
        favorites = saved("fav:$name")
    }

    fun toggleAllowed(pkg: String) {
        allowed = if (pkg in allowed) allowed - pkg else allowed + pkg
        prefs.edit().putStringSet("kids", allowed).apply()
    }

    /** O primeiro PIN digitado vira a senha; depois ele é exigido para entrar e sair. */
    fun switchKid(pin: String) {
        val stored = prefs.getString("pin", null)
        if (pin.length < 4 || (stored != null && stored != pin)) { message = "PIN incorreto (mínimo 4 números)."; return }
        kidMode = !kidMode
        message = null
        prefs.edit().putString("pin", pin).putBoolean("kidMode", kidMode).apply()
    }

    fun backup(): String = org.json.JSONObject()
        .put("favorites", org.json.JSONArray(favorites))
        .put("github", org.json.JSONArray(savedRepos()))
        .put("installed", org.json.JSONArray(installed.keys)).toString()

    fun restore(text: String) {
        runCatching {
            val json = org.json.JSONObject(text)
            fun list(key: String) = json.getJSONArray(key).let { a -> List(a.length()) { a.getString(it) } }
            favorites = favorites + list("favorites") + list("installed").flatMap { p -> apps.filter { it.packageName == p }.map { it.id } }
            prefs.edit().putStringSet("fav:$account", favorites).apply()
            list("github").forEach { addGitHub(it) }
            message = "Lista restaurada. Seus apps aparecem em Favoritos."
        }.onFailure { message = "Arquivo de lista inválido." }
    }

    fun trackStore(input: String) {
        val slug = GitHub.slug(input) ?: run { message = "Use o formato dono/repositório."; return }
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
        prefs.edit().putString("pkg:github:$slug", context.packageName).putString("tag:github:$slug", "v$version").apply()
        addGitHub(slug)
    }

    fun findUnused() {
        val usage = context.getSystemService(android.app.usage.UsageStatsManager::class.java)
        val now = System.currentTimeMillis()
        val stats = usage.queryAndAggregateUsageStats(now - 30L * 24 * 60 * 60 * 1000, now)
        if (stats.isEmpty()) {
            message = "Permita o acesso ao uso para o Appndroid TV e tente de novo."
            runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                .onFailure { message = "Esta TV não oferece essa permissão." }
        } else unused = installed.keys.filter { (stats[it]?.totalTimeInForeground ?: 0L) == 0L && it != context.packageName }.toSet()
    }

    fun toggleFavorite(id: String) {
        favorites = if (id in favorites) favorites - id else favorites + id
        logHistory(if (id in favorites) "Favoritou" else "Desfavoritou", (apps + github).firstOrNull { it.id == id }?.name ?: id)
        prefs.edit().putStringSet("fav:$account", favorites).apply()
    }

    fun updates() = (apps + github).filter(::hasUpdate)
    fun updateAll() = updates().forEach { download(it, it.apks.first()) }
    fun freeSpace() = context.cacheDir.usableSpace
    fun received() = fileFor("recebido")

    fun installReceived() {
        val apk = Apk("", "enviado", 0, received().length())
        val app = StoreApp("recebido", null, "APK enviado", "Enviado pelo celular", "", null, emptyList(), emptyList(), "Celular", false, listOf(apk))
        downloads[app.id] = Download(app, apk, 1f, "Pronto para instalar", false)
        install(app.id)
    }

    fun downloadLink(url: String) {
        if (!url.startsWith("https://")) { message = "Envie um link que comece com https://"; return }
        val apk = Apk(url, "link", 0, 0)
        val name = url.substringBefore('?').substringAfterLast('/').ifEmpty { "APK" }
        download(StoreApp("link", null, name, url, "", null, emptyList(), emptyList(), "Link", false, listOf(apk)), apk)
    }

    fun cleanUp() {
        if (downloads.values.any { it.running } || installing != null) { message = "Aguarde os downloads terminarem."; return }
        File(context.cacheDir, "apk").deleteRecursively()
        downloads.clear()
        message = "APKs baixados apagados."
    }

    init {
        Installer.onResult = { ok, text ->
            val app = installing
            message = app?.let { "${it.name}: $text" } ?: text
            if (app != null) {
                downloads[app.id]?.let { downloads[app.id] = it.copy(status = text) }
                if (ok && app.source == "GitHub") {
                    prefs.edit().putString("tag:${app.id}", app.apks.first().versionName.substringBefore(" · ")).apply()
                }
            }
            refreshInstalled()
            installing = null
            installNext()
        }
        // Instaladores de sessões anteriores não são mais necessários.
        File(context.cacheDir, "apk").deleteRecursively()
        refreshInstalled()
        reload(false)
        savedRepos().forEach { addGitHub(it) }
        RemoteServer(this, remoteSecret).start()
    }

    fun enabled(repo: Repo) = prefs.getBoolean("repo:${repo.key}", true)

    fun toggle(repo: Repo) {
        if (loading) return
        prefs.edit().putBoolean("repo:${repo.key}", !enabled(repo)).apply()
        reload(false)
    }

    fun reload(force: Boolean) {
        if (loading) return
        loading = true
        error = null
        viewModelScope.launch {
            val all = mutableListOf<StoreApp>()
            val failures = mutableListOf<String>()
            for (repo in REPOS.filter { enabled(it) }) {
                try {
                    all += withContext(Dispatchers.IO) { FDroid.load(context, repo, force) }
                } catch (e: Exception) {
                    failures += "${repo.label}: ${e.message ?: "sem conexão"}"
                }
            }
            apps = all.distinctBy { it.packageName }.sortedBy { it.name.lowercase() }
            error = failures.joinToString("\n").ifEmpty { null }
            loading = false
        }
    }

    private fun savedRepos(): Set<String> = prefs.getStringSet("github", emptySet()).orEmpty()

    fun addGitHub(input: String) {
        val slug = GitHub.slug(input)
        if (slug == null) {
            message = "Use o formato dono/repositório."
            return
        }
        prefs.edit().putStringSet("github", savedRepos() + slug).apply()
        viewModelScope.launch {
            try {
                val app = withContext(Dispatchers.IO) { GitHub.latest(slug) }
                github.removeAll { it.id == app.id }
                github.add(app)
            } catch (e: Exception) {
                message = "$slug: ${e.message ?: "sem conexão"}"
            }
        }
    }

    fun removeGitHub(app: StoreApp) {
        prefs.edit().putStringSet("github", savedRepos() - app.id.removePrefix("github:")).apply()
        github.removeAll { it.id == app.id }
    }

    fun packageOf(app: StoreApp): String? = app.packageName ?: prefs.getString("pkg:${app.id}", null)

    fun hasUpdate(app: StoreApp): Boolean {
        val current = installed[packageOf(app)] ?: return false
        if (app.source != "GitHub") return app.apks.first().versionCode > current.versionCode
        val tag = if (packageOf(app) == context.packageName) "v" + context.packageManager.getPackageInfo(context.packageName, 0).versionName
            else prefs.getString("tag:${app.id}", null) ?: return false
        return tag != app.apks.first().versionName.substringBefore(" · ")
    }

    @Suppress("DEPRECATION")
    fun refreshInstalled() {
        viewModelScope.launch {
            installed = withContext(Dispatchers.IO) {
                val pm = context.packageManager
                pm.getInstalledPackages(0).mapNotNull { info ->
                    val tv = pm.getLeanbackLaunchIntentForPackage(info.packageName) != null
                    if (!tv && pm.getLaunchIntentForPackage(info.packageName) == null) return@mapNotNull null
                    val label = info.applicationInfo?.loadLabel(pm)?.toString() ?: info.packageName
                    info.packageName to Installed(info.packageName, label, info.longVersionCode, tv)
                }.toMap()
            }
        }
    }

    fun open(packageName: String) {
        val pm = context.packageManager
        val intent = pm.getLeanbackLaunchIntentForPackage(packageName) ?: pm.getLaunchIntentForPackage(packageName)
        if (intent == null) message = "Este app não tem tela para abrir."
        else { logHistory("Abriu", installed[packageName]?.name ?: packageName); context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun download(app: StoreApp, apk: Apk) {
        if (downloads[app.id]?.running == true) return
        logHistory("Baixou", app.name)
        if (app.source == "Google Play") { downloadPlay(app); return }
        val chosen = app.copy(apks = listOf(apk))
        if (apk.size * 2 > freeSpace()) { message = "Sem espaço para ${app.name}."; return }
        downloads[app.id] = Download(chosen, apk)
        jobs[app.id] = viewModelScope.launch {
            try {
                slots.withPermit {
                    update(app.id) { it.copy(status = "Baixando") }
                    val file = withContext(Dispatchers.IO) { fetch(app.id, apk) }
                    if (app.source == "GitHub") remember(app, file)
                    update(app.id) { it.copy(progress = 1f, status = "Pronto para instalar", running = false) }
                    install(app.id)
                }
            } catch (e: CancellationException) {
                update(app.id) { it.copy(status = "Cancelado", running = false) }
                throw e
            } catch (e: Exception) {
                update(app.id) { it.copy(status = "Erro: ${e.message ?: "sem conexão"}", running = false) }
            }
        }
    }

    private val play = Play(application)
    var playAccounts by mutableStateOf(play.accounts()); private set
    var library by mutableStateOf<List<StoreApp>>(emptyList()); private set
    var playBusy by mutableStateOf(false); private set

    private fun playTask(block: suspend () -> Unit) {
        if (playBusy) return
        playBusy = true
        viewModelScope.launch {
            try { withContext(Dispatchers.IO) { block() } }
            catch (e: Exception) { message = "Google Play: ${e.message ?: "falha"}" }
            playBusy = false
        }
    }

    fun signIn(token: String) = playTask {
        val email = play.signIn(token)
        val books = play.library(email)
        withContext(Dispatchers.Main) { playAccounts = play.accounts(); useAccount(email); library = books }
    }

    fun loadLibrary(email: String) = playTask {
        val books = play.library(email)
        withContext(Dispatchers.Main) { useAccount(email); library = books }
    }

    fun signOut(email: String) {
        play.remove(email)
        playAccounts = play.accounts()
        library = emptyList()
        useAccount("")
    }

    private fun downloadPlay(app: StoreApp) {
        val apk = app.apks.first()
        downloads[app.id] = Download(app, apk, status = "Pedindo ao Google Play")
        jobs[app.id] = viewModelScope.launch {
            try {
                slots.withPermit {
                    withContext(Dispatchers.IO) {
                        val (urls, cookie) = play.files(account, app.packageName!!)
                        val dir = fileFor(app.id).apply { deleteRecursively(); mkdirs() }
                        urls.forEachIndexed { i, url ->
                            withContext(Dispatchers.Main) { update(app.id) { it.copy(status = "Baixando parte ${i + 1} de ${urls.size}", progress = i.toFloat() / urls.size) } }
                            val connection = openHttp(url, cookie)
                            try {
                                connection.inputStream.use { input ->
                                    File(dir, "$i.apk").outputStream().use { out ->
                                        val buffer = ByteArray(65536)
                                        while (true) {
                                            ensureActive()
                                            val n = input.read(buffer)
                                            if (n < 0) break
                                            out.write(buffer, 0, n)
                                        }
                                    }
                                }
                            } finally { connection.disconnect() }
                        }
                    }
                    update(app.id) { it.copy(progress = 1f, status = "Pronto para instalar", running = false) }
                    install(app.id)
                }
            } catch (e: CancellationException) {
                update(app.id) { it.copy(status = "Cancelado", running = false) }
                throw e
            } catch (e: Exception) {
                update(app.id) { it.copy(status = "Erro: ${e.message ?: "falha"}", running = false) }
            }
        }
    }

    private fun update(id: String, change: (Download) -> Download) {
        downloads[id]?.let { downloads[id] = change(it) }
    }

    private fun fileFor(id: String) =
        File(context.cacheDir, "apk/${id.replace(Regex("[^A-Za-z0-9._-]"), "_")}.apk")

    private suspend fun fetch(id: String, apk: Apk): File = withContext(Dispatchers.IO) {
        val file = fileFor(id)
        file.parentFile?.mkdirs()
        val digest = MessageDigest.getInstance("SHA-256")
        val connection = openHttp(apk.url)
        val total = connection.contentLengthLong.takeIf { it > 0 } ?: apk.size
        var done = 0L
        var shown = 0
        try {
            connection.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        digest.update(buffer, 0, n)
                        done += n
                        val percent = if (total > 0) (done * 100 / total).toInt() else 0
                        if (percent != shown) {
                            shown = percent
                            withContext(Dispatchers.Main) { update(id) { it.copy(progress = percent / 100f) } }
                        }
                    }
                }
            }
            val hash = digest.digest().joinToString("") { "%02x".format(it) }
            if (apk.sha256 != null && !hash.equals(apk.sha256, ignoreCase = true)) {
                throw IOException("O arquivo baixado não confere com o original.")
            }
        } catch (e: Exception) {
            file.delete()
            throw e
        } finally {
            connection.disconnect()
        }
        file
    }

    @Suppress("DEPRECATION")
    private fun remember(app: StoreApp, file: File) {
        val pkg = context.packageManager.getPackageArchiveInfo(file.path, 0)?.packageName ?: return
        prefs.edit().putString("pkg:${app.id}", pkg).apply()
    }

    fun install(id: String) {
        val item = downloads[id] ?: return
        if (!Installer.canInstall(context)) {
            message = "Permita a instalação de apps para o Appndroid TV e depois escolha Instalar."
            Installer.askPermission(context)
            return
        }
        if (id !in queue && installing?.id != id) queue.add(id)
        installNext()
    }

    private fun installNext() {
        if (installing != null) return
        val id = queue.removeFirstOrNull() ?: return
        installing = downloads[id]?.app ?: return installNext()
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { val target = fileFor(id)
                    Installer.install(context, if (target.isDirectory) target.listFiles().orEmpty().toList() else listOf(target)) }
            } catch (e: Exception) {
                message = "Não foi possível instalar: ${e.message}"
                installing = null
                installNext()
            }
        }
    }

    fun cancel(id: String) {
        jobs[id]?.cancel()
    }
}
