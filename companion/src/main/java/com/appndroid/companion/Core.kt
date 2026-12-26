package com.appndroid.companion

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.net.URLEncoder

data class TvApp(
    val id: String, val pkg: String, val name: String, val summary: String,
    val icon: String, val source: String, val isTv: Boolean, val version: String,
    val size: Long, val installed: Boolean, val update: Boolean, val favorite: Boolean,
)

data class InstalledApp(
    val pkg: String, val name: String, val isTv: Boolean, val id: String,
    val icon: String, val update: Boolean, val favorite: Boolean,
)

data class DownloadItem(val id: String, val name: String, val status: String, val progress: Float, val running: Boolean)
data class HistoryItem(val action: String, val name: String, val at: Long)

fun JSONObject.toTvApp() = TvApp(
    optString("id"), optString("pkg"), optString("name"), optString("summary"),
    optString("icon"), optString("source"), optBoolean("isTv"), optString("version"),
    optLong("size"), optBoolean("installed"), optBoolean("update"), optBoolean("favorite"),
)

fun JSONArray.toApps(): List<TvApp> = List(length()) { getJSONObject(it).toTvApp() }

/** Conversa com a loja da TV na rede de casa. */
class TvClient(val host: String, val port: Int, val secret: String) {
    private fun open(path: String, method: String): HttpURLConnection {
        val conn = URL("http://$host:$port$path").openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = 6000
        conn.readTimeout = 120000
        conn.setRequestProperty("X-Appndroid-Secret", secret)
        return conn
    }

    suspend fun get(path: String): JSONObject = withContext(Dispatchers.IO) {
        val conn = open(path, "GET")
        try {
            val text = (if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.readText().orEmpty()
            if (conn.responseCode !in 200..299) throw Exception(JSONObject(text).optString("error", "A TV recusou."))
            JSONObject(text)
        } finally { conn.disconnect() }
    }

    suspend fun post(path: String, body: JSONObject = JSONObject()): JSONObject = withContext(Dispatchers.IO) {
        val conn = open(path, "POST")
        try {
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            val bytes = body.toString().toByteArray()
            conn.setFixedLengthStreamingMode(bytes.size)
            conn.outputStream.use { it.write(bytes) }
            val text = (if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.readText().orEmpty()
            if (conn.responseCode !in 200..299) throw Exception(JSONObject(text).optString("error", "A TV recusou."))
            JSONObject(text)
        } finally { conn.disconnect() }
    }

    suspend fun postApk(input: InputStream, length: Long, onProgress: (Float) -> Unit): JSONObject =
        withContext(Dispatchers.IO) {
            val conn = open("/apk", "POST")
            try {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/vnd.android.package-archive")
                if (length > 0) conn.setFixedLengthStreamingMode(length) else conn.setChunkedStreamingMode(65536)
                conn.outputStream.use { out ->
                    val buffer = ByteArray(65536)
                    var sent = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        sent += n
                        if (length > 0) withContext(Dispatchers.Main) { onProgress(sent.toFloat() / length) }
                    }
                }
                val text = (if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.readText().orEmpty()
                if (conn.responseCode !in 200..299) throw Exception(JSONObject(text).optString("error", "A TV recusou o APK."))
                JSONObject(text)
            } finally { conn.disconnect() }
        }
}

class Holder(context: Context) {
    val prefs = context.getSharedPreferences("companion", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(Dispatchers.Main)
    private var messageJob: Job? = null
    private var searchJob: Job? = null

    var tab by mutableStateOf(0)
    var page by mutableStateOf<String?>(null) // connect, login, remote, send, history, detail
    var detail by mutableStateOf<TvApp?>(null)
    var message by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
    var themeMode by mutableStateOf(prefs.getInt("theme", 0)) // 0 sistema, 1 claro, 2 escuro

    var host by mutableStateOf(prefs.getString("host", "").orEmpty())
    var port by mutableStateOf(prefs.getInt("port", 8765))
    var secret by mutableStateOf(prefs.getString("secret", "").orEmpty())
    var connected by mutableStateOf(false)
    var ping by mutableStateOf<JSONObject?>(null)

    var featured by mutableStateOf<List<TvApp>>(emptyList())
    var updates by mutableStateOf<List<TvApp>>(emptyList())
    var favorites by mutableStateOf<List<TvApp>>(emptyList())
    var installed by mutableStateOf<List<InstalledApp>>(emptyList())
    var downloads by mutableStateOf<List<DownloadItem>>(emptyList())
    var history by mutableStateOf<List<HistoryItem>>(emptyList())
    var query by mutableStateOf("")
    var results by mutableStateOf<List<TvApp>>(emptyList())
    var searching by mutableStateOf(false)
    var sendProgress by mutableStateOf<Float?>(null)
    var sharedText by mutableStateOf("")

    val paired get() = host.isNotEmpty() && secret.isNotEmpty()
    fun client() = TvClient(host, port, secret)

    fun say(text: String) {
        message = text
        messageJob?.cancel()
        messageJob = scope.launch { delay(4200); message = null }
    }

    fun setTheme(mode: Int) {
        themeMode = mode
        prefs.edit().putInt("theme", mode).apply()
    }

    private fun fail(e: Exception) {
        connected = false
        say(when {
            e.message?.contains("código", true) == true -> "Código recusado pela TV. Confira o código na aba Enviar da loja."
            else -> "Não achei a TV. Abra a loja na TCL e confira se o celular está no mesmo Wi-Fi."
        })
    }

    fun connect(code: String, done: () -> Unit = {}) {
        val parts = code.trim().split(":")
        val p = parts.getOrNull(1)?.toIntOrNull()
        val local = parts.size == 3 && parts[0].matches(Regex("[0-9.]+")) &&
            runCatching { InetAddress.getByName(parts[0]).isSiteLocalAddress }.getOrDefault(false)
        if (!local || p == null || p !in 1..65535 || parts[2].length < 6) {
            say("Código inválido. Ele fica na aba Enviar da loja na TV, no formato número:porta:código.")
            return
        }
        busy = true
        scope.launch {
            try {
                val info = TvClient(parts[0], p, parts[2]).get("/ping")
                host = parts[0]; port = p; secret = parts[2]; ping = info; connected = true
                prefs.edit().putString("host", host).putInt("port", port).putString("secret", secret).apply()
                say("Conectado na TV 💚")
                loadAll()
                done()
            } catch (e: Exception) { fail(e) }
            busy = false
        }
    }

    fun disconnect() {
        host = ""; secret = ""; connected = false; ping = null
        featured = emptyList(); updates = emptyList(); favorites = emptyList()
        installed = emptyList(); downloads = emptyList(); history = emptyList(); results = emptyList()
        prefs.edit().remove("host").remove("secret").apply()
        say("TV desconectada.")
    }

    fun loadAll() {
        if (!paired) return
        scope.launch {
            try {
                val c = client()
                ping = c.get("/ping"); connected = true
                featured = c.get("/featured").optJSONArray("apps")?.toApps().orEmpty()
                updates = c.get("/updates").optJSONArray("apps")?.toApps().orEmpty()
                favorites = c.get("/favorites").optJSONArray("apps")?.toApps().orEmpty()
                installed = c.get("/installed").optJSONArray("apps")?.let { arr ->
                    List(arr.length()) {
                        val o = arr.getJSONObject(it)
                        InstalledApp(o.optString("pkg"), o.optString("name"), o.optBoolean("isTv"),
                            o.optString("id"), o.optString("icon"), o.optBoolean("update"), o.optBoolean("favorite"))
                    }
                }.orEmpty()
                downloads = c.get("/downloads").optJSONArray("downloads")?.let { arr ->
                    List(arr.length()) {
                        val o = arr.getJSONObject(it)
                        DownloadItem(o.optString("id"), o.optString("name"), o.optString("status"),
                            o.optDouble("progress").toFloat(), o.optBoolean("running"))
                    }
                }.orEmpty()
                history = c.get("/history").optJSONArray("items")?.let { arr ->
                    List(arr.length()) {
                        val o = arr.getJSONObject(it)
                        HistoryItem(o.optString("action"), o.optString("name"), o.optLong("at"))
                    }
                }.orEmpty()
            } catch (e: Exception) { connected = false }
        }
    }

    fun search(text: String) {
        query = text
        searchJob?.cancel()
        if (text.trim().length < 2) { results = emptyList(); searching = false; return }
        searching = true
        searchJob = scope.launch {
            delay(350)
            try {
                val q = URLEncoder.encode(text.trim(), "UTF-8")
                results = client().get("/catalog?q=$q").optJSONArray("apps")?.toApps().orEmpty()
                connected = true
            } catch (e: Exception) { fail(e) }
            searching = false
        }
    }

    fun act(path: String, body: JSONObject = JSONObject(), after: () -> Unit = {}) {
        if (!paired) { page = "connect"; return }
        scope.launch {
            try {
                val r = client().post(path, body)
                connected = true
                r.optString("message").takeIf { it.isNotEmpty() }?.let { say(it) }
                delay(600)
                loadAll()
                after()
            } catch (e: Exception) { fail(e) }
        }
    }

    fun install(app: TvApp) = act("/install", JSONObject().put("id", app.id))
    fun toggleFavorite(app: TvApp) {
        // Atualiza a tela na hora, a TV confirma em seguida.
        fun flip(list: List<TvApp>) = list.map { if (it.id == app.id) it.copy(favorite = !it.favorite) else it }
        featured = flip(featured); updates = flip(updates); results = flip(results)
        favorites = if (app.favorite) favorites.filter { it.id != app.id } else favorites + app.copy(favorite = true)
        detail = detail?.let { if (it.id == app.id) it.copy(favorite = !it.favorite) else it }
        act("/favorite", JSONObject().put("id", app.id))
    }
    fun openOnTv(pkg: String) = act("/open", JSONObject().put("pkg", pkg))
    fun uninstall(pkg: String) = act("/uninstall", JSONObject().put("pkg", pkg))
    fun updateAll() = act("/updateAll")
    fun remote(action: String, value: String = "") =
        act("/remote", JSONObject().put("action", action).put("value", value))
    fun sendLink(url: String) = act("/link", JSONObject().put("url", url.trim()))
    fun addGithub(slug: String) = act("/github", JSONObject().put("slug", slug.trim()))
    fun removeGithub(id: String) = act("/githubRemove", JSONObject().put("id", id))
    fun cancelDownload(id: String) = act("/cancel", JSONObject().put("id", id))
    fun installDownload(id: String) = act("/installDownload", JSONObject().put("id", id))

    fun sendApk(input: InputStream, length: Long, name: String) {
        if (!paired) { page = "connect"; return }
        sendProgress = 0f
        scope.launch {
            try {
                val r = client().postApk(input, length) { sendProgress = it }
                say(r.optString("message", "$name enviado pra TV."))
                connected = true
            } catch (e: Exception) { fail(e) }
            sendProgress = null
        }
    }

    suspend fun backupText(): String = client().get("/backup").toString()
    fun restore(text: String) {
        scope.launch {
            try {
                val r = client().post("/restore", JSONObject(text))
                say(r.optString("message", "Lista enviada pra TV."))
                loadAll()
            } catch (e: Exception) { say("Arquivo de lista inválido ou TV fora do alcance.") }
        }
    }
}
