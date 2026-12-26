package com.appndroid.tv

import android.media.AudioManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.URLDecoder
import kotlin.concurrent.thread

/**
 * Ponte com o app auxiliar do celular, na rede de casa.
 * Fica ativa enquanto a loja está aberta. Toda chamada exige o segredo
 * mostrado na aba Enviar da TV (código ip:porta:segredo).
 */
class RemoteServer(private val store: StoreViewModel, private val secret: String) {
    private val main = Handler(Looper.getMainLooper())
    private var socket: ServerSocket? = null
    @Volatile private var failures = 0

    val code: String?
        get() {
            val port = socket?.localPort ?: return null
            val ip = NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }.flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress ?: return null
            return "$ip:$port:$secret"
        }

    fun start() {
        thread {
            val server = runCatching { ServerSocket(8765) }.getOrElse { runCatching { ServerSocket(0) }.getOrNull() } ?: return@thread
            socket = server
            main.post { store.remoteCode = code }
            while (!server.isClosed) {
                runCatching {
                    val client = server.accept()
                    thread { runCatching { handle(client) }; runCatching { client.close() } }
                }
            }
        }
    }

    private fun line(input: InputStream): String {
        val out = StringBuilder()
        while (out.length < 8000) {
            val c = input.read()
            if (c < 0 || c == '\n'.code) break
            if (c != '\r'.code) out.append(c.toChar())
        }
        return out.toString()
    }

    private fun appJson(app: StoreApp): JSONObject {
        val pkg = store.packageOf(app)
        return JSONObject()
            .put("id", app.id).put("pkg", pkg ?: "").put("name", app.name)
            .put("summary", app.summary).put("icon", app.icon ?: "")
            .put("source", app.source).put("isTv", app.isTv)
            .put("version", app.apks.firstOrNull()?.versionName ?: "")
            .put("size", app.apks.firstOrNull()?.size ?: 0L)
            .put("installed", pkg != null && store.installed.containsKey(pkg))
            .put("update", store.hasUpdate(app))
            .put("favorite", app.id in store.favorites)
    }

    private fun appsJson(list: List<StoreApp>) = JSONArray().also { arr -> list.forEach { arr.put(appJson(it)) } }

    private fun handle(client: java.net.Socket) {
        client.soTimeout = 120_000
        val local = runCatching { client.inetAddress.isSiteLocalAddress || client.inetAddress.isLoopbackAddress }.getOrDefault(false)
        val input = client.getInputStream().buffered()
        val request = line(input).split(" ")
        if (request.size < 2) return
        val method = request[0]
        val rawPath = request[1]
        val path = rawPath.substringBefore('?')
        val query = rawPath.substringAfter('?', "").split('&').filter { it.contains('=') }
            .associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
        var length = 0L
        var headerSecret = ""
        while (true) {
            val h = line(input)
            if (h.isEmpty()) break
            if (h.startsWith("Content-Length:", true)) length = h.substringAfter(':').trim().toLongOrNull() ?: 0L
            if (h.startsWith("X-Appndroid-Secret:", true)) headerSecret = h.substringAfter(':').trim()
        }
        val given = headerSecret.ifEmpty { query["c"] ?: "" }
        fun reply(status: Int, body: String) {
            val bytes = body.toByteArray()
            client.getOutputStream().write(
                "HTTP/1.1 $status OK\r\nContent-Type: application/json; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray() + bytes
            )
            client.getOutputStream().flush()
        }
        if (!local || given != secret) {
            if (++failures >= 20) { reply(403, """{"error":"bloqueado"}"""); return }
            reply(403, """{"error":"código inválido"}""")
            return
        }
        failures = 0

        // APK enviado pelo celular: grava direto, sem carregar na memória.
        if (method == "POST" && path == "/apk") {
            val target = store.received()
            if (length !in 1..1_000_000_000L || length * 2 >= target.parentFile!!.apply { mkdirs() }.usableSpace) {
                reply(400, """{"error":"APK recusado (tamanho ou espaço)"}"""); return
            }
            target.outputStream().use { out ->
                val buffer = ByteArray(65536)
                var left = length
                while (left > 0) {
                    val n = input.read(buffer, 0, minOf(left, 65536L).toInt())
                    check(n > 0) { "envio interrompido" }
                    out.write(buffer, 0, n); left -= n
                }
            }
            main.post { store.logHistory("APK enviado pelo celular", target.name); store.installReceived() }
            reply(200, """{"ok":true,"message":"APK recebido. Confirme a instalação na TV."}""")
            return
        }

        val bodyText = if (length in 1..500_000) {
            val data = ByteArray(length.toInt())
            java.io.DataInputStream(input).readFully(data)
            String(data)
        } else ""
        val body = runCatching { JSONObject(bodyText) }.getOrDefault(JSONObject())

        fun onMain(block: () -> Unit) = main.post(block)
        fun ok(message: String) = reply(200, JSONObject().put("ok", true).put("message", message).toString())

        when (path) {
            "/ping" -> reply(200, JSONObject()
                .put("ok", true).put("name", "Appndroid TV")
                .put("installed", store.installed.size)
                .put("updates", store.updates().size)
                .put("favorites", store.favorites.size)
                .put("free", store.freeSpace())
                .put("account", store.account)
                .put("loading", store.loading)
                .toString())
            "/catalog" -> {
                val q = (query["q"] ?: "").trim()
                val tvOnly = query["tv"] == "1"
                val all = (store.github + store.apps)
                val list = all.filter { !tvOnly || it.isTv }
                    .filter {
                        q.length < 2 || it.name.contains(q, true) || it.summary.contains(q, true) ||
                            it.packageName?.contains(q, true) == true
                    }
                    .sortedWith(compareByDescending<StoreApp> { it.name.startsWith(q, true) }.thenBy { it.name.lowercase() })
                    .take(100)
                reply(200, JSONObject().put("apps", appsJson(list)).put("loading", store.loading).toString())
            }
            "/featured" -> {
                val tv = store.apps.filter { it.isTv }
                val essentials = setOf("org.videolan.vlc", "org.xbmc.kodi", "org.jellyfin.androidtv", "org.schabi.newpipe")
                val list = (tv.filter { it.packageName in essentials } + tv.filter { it.screenshots.isNotEmpty() }.take(30))
                    .distinctBy { it.id }.take(40)
                reply(200, JSONObject().put("apps", appsJson(list)).toString())
            }
            "/installed" -> {
                val catalog = (store.apps + store.github).filter { store.packageOf(it) != null }
                    .associateBy { store.packageOf(it) }
                val arr = JSONArray()
                store.installed.values.sortedBy { it.name.lowercase() }.forEach { inst ->
                    val app = catalog[inst.packageName]
                    arr.put(JSONObject()
                        .put("pkg", inst.packageName).put("name", inst.name).put("isTv", inst.isTv)
                        .put("versionCode", inst.versionCode)
                        .put("id", app?.id ?: "").put("icon", app?.icon ?: "")
                        .put("update", app?.let { store.hasUpdate(it) } ?: false)
                        .put("favorite", app?.id in store.favorites))
                }
                reply(200, JSONObject().put("apps", arr).toString())
            }
            "/updates" -> reply(200, JSONObject().put("apps", appsJson(store.updates())).toString())
            "/favorites" -> {
                val list = (store.github + store.apps).filter { it.id in store.favorites }
                reply(200, JSONObject().put("apps", appsJson(list)).toString())
            }
            "/downloads" -> {
                val arr = JSONArray()
                store.downloads.values.forEach { d ->
                    arr.put(JSONObject().put("id", d.app.id).put("name", d.app.name)
                        .put("status", d.status).put("progress", d.progress.toDouble()).put("running", d.running))
                }
                reply(200, JSONObject().put("downloads", arr).toString())
            }
            "/history" -> reply(200, JSONObject().put("items", store.historyJson()).toString())
            "/backup" -> reply(200, store.backup())
            "/install" -> {
                val id = body.optString("id")
                val app = (store.github + store.apps).firstOrNull { it.id == id }
                if (app == null) reply(404, """{"error":"app não achado na TV"}""")
                else { onMain { store.download(app, app.apks.first()) }; ok("Baixando ${app.name} na TV. Confirme a instalação lá.") }
            }
            "/updateAll" -> { val n = store.updates().size; onMain { store.updateAll() }; ok("Atualizando $n app(s) na TV.") }
            "/favorite" -> {
                val id = body.optString("id")
                onMain { store.toggleFavorite(id) }
                ok("Favoritos atualizados na TV.")
            }
            "/open" -> {
                val pkg = body.optString("pkg")
                onMain { store.open(pkg) }
                ok("Abrindo na TV.")
            }
            "/uninstall" -> {
                val pkg = body.optString("pkg")
                onMain {
                    runCatching {
                        store.appContext().startActivity(
                            Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
                ok("Confirme a desinstalação na TV.")
            }
            "/link" -> { val url = body.optString("url"); onMain { store.downloadLink(url) }; ok("Link enviado. Veja a TV.") }
            "/github" -> { val slug = body.optString("slug"); onMain { store.addGitHub(slug) }; ok("Repositório adicionado na TV.") }
            "/githubRemove" -> {
                val id = body.optString("id")
                val app = store.github.firstOrNull { it.id == id }
                if (app != null) onMain { store.removeGitHub(app) }
                ok("Repositório removido da TV.")
            }
            "/cancel" -> { val id = body.optString("id"); onMain { store.cancel(id) }; ok("Download cancelado.") }
            "/installDownload" -> { val id = body.optString("id"); onMain { store.install(id) }; ok("Instalando na TV.") }
            "/restore" -> { onMain { store.restore(bodyText) }; ok("Lista enviada. Veja a TV.") }
            "/reload" -> { onMain { store.reload(true) }; ok("Catálogo atualizando na TV.") }
            "/clean" -> { onMain { store.cleanUp() }; ok("APKs baixados apagados na TV.") }
            "/remote" -> {
                // Controle básico da loja: troca de aba, voltar, buscar, abrir detalhe.
                val action = body.optString("action")
                val value = body.optString("value")
                onMain {
                    when (action) {
                        "section" -> store.remoteSection = value
                        "back" -> store.remoteBack++
                        "search" -> { store.remoteQuery = value; store.remoteSection = "Search" }
                        "detail" -> store.remoteDetailId = value
                        "volumeUp", "volumeDown", "mute" -> {
                            val audio = store.appContext().getSystemService(Context.AUDIO_SERVICE) as AudioManager
                            when (action) {
                                "volumeUp" -> audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                                "volumeDown" -> audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                                else -> audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI)
                            }
                        }
                    }
                }
                ok("Feito na TV.")
            }
            else -> reply(404, """{"error":"rota desconhecida"}""")
        }
    }
}
