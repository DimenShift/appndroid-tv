package com.appndroid.tv

import java.io.File
import java.io.InputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.URLDecoder
import kotlin.concurrent.thread

/** Servidor local mínimo, ativo só enquanto a tela Enviar está aberta. */
class PhoneServer(private val target: File, private val onLink: (String) -> Unit, private val onFile: () -> Unit,
    private val export: () -> String, private val onRestore: (String) -> Unit) {
    val code = (100000..999999).random().toString()
    private val socket = ServerSocket(0)
    private var failures = 0

    val url: String? = NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && !it.isLoopback }.flatMap { it.inetAddresses.toList() }
        .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
        ?.let { "http://${it.hostAddress}:${socket.localPort}/?c=$code" }

    init {
        thread {
            while (!socket.isClosed) runCatching {
                socket.accept().use { client ->
                    client.soTimeout = 15_000
                    val input = client.getInputStream().buffered()
                    val request = line(input).split(" ")
                    var length = 0L
                    while (true) {
                        val h = line(input)
                        if (h.isEmpty()) break
                        if (h.startsWith("Content-Length:", true)) length = h.substringAfter(':').trim().toLong()
                    }
                    val path = request.getOrElse(1) { "" }
                    val body = if (!path.endsWith("c=$code")) {
                        if (++failures >= 5) socket.close()
                        "Código inválido."
                    } else if (path.startsWith("/backup")) export()
                    else if (request[0] == "GET") PAGE
                    else if (path.startsWith("/restore") && length in 1..200_000) {
                        val data = ByteArray(length.toInt())
                        java.io.DataInputStream(input).readFully(data)
                        onRestore(String(data))
                        "Lista enviada. Veja a TV."
                    }
                    else if (path.startsWith("/link") && length in 1..4000) {
                        val text = String(ByteArray(length.toInt()) { input.read().toByte() })
                        onLink(URLDecoder.decode(text, "UTF-8").trim())
                        "Link enviado. Veja a TV."
                    } else if (path.startsWith("/apk") && length in 1..1_000_000_000L && length * 2 < target.parentFile!!.apply { mkdirs() }.usableSpace) {
                        target.outputStream().use { out ->
                            val buffer = ByteArray(65536)
                            var left = length
                            while (left > 0) {
                                val n = input.read(buffer, 0, minOf(left, 65536L).toInt())
                                check(n > 0)
                                out.write(buffer, 0, n)
                                left -= n
                            }
                        }
                        onFile()
                        "APK recebido. Confirme na TV."
                    } else "Envio recusado."
                    val bytes = body.toByteArray()
                    client.getOutputStream().write(
                        "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\n${if (path.startsWith("/backup")) "Content-Disposition: attachment; filename=lista.json\r\n" else ""}Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray() + bytes
                    )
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

    fun close() = socket.close()

    private companion object {
        const val PAGE = """<meta name="viewport" content="width=device-width"><h2>Appndroid TV</h2>
<input id="l" placeholder="https://.../app.apk"><button onclick="s('link',encodeURIComponent(l.value))">Enviar link</button>
<p><input id="f" type="file" accept=".apk"><button onclick="s('apk',f.files[0])">Enviar APK</button><p><a href="#" onclick="location.href='/backup'+location.search">Baixar minha lista</a>
<p><input id="b" type="file" accept=".json,.txt"><button onclick="s('restore',b.files[0])">Restaurar lista</button><p id="r"></p>
<script>function s(p,b){r.textContent='Enviando...';fetch('/'+p+location.search,{method:'POST',body:b}).then(x=>x.text()).then(t=>r.textContent=t).catch(()=>r.textContent='Falhou.')}</script>"""
    }
}
