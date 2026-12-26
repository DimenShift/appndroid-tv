package com.appndroid.companion

import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.DataOutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/** Login Google pelo celular, enviado cifrado pra TV. Fluxo original do auxiliar. */
@Composable
fun LoginPage(p: Palette, h: Holder) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf(if (h.sharedText.contains(":")) h.sharedText else "") }
    var confirm by remember { mutableStateOf<Triple<String, Int, String>?>(null) }
    var webTarget by remember { mutableStateOf<Triple<String, Int, String>?>(null) }
    var status by remember { mutableStateOf("") }

    fun start() {
        val parts = code.trim().split(":")
        val port = parts.getOrNull(1)?.toIntOrNull()
        val local = parts.size == 3 && parts[0].matches(Regex("[0-9.]+")) &&
            runCatching { InetAddress.getByName(parts[0]).isSiteLocalAddress }.getOrDefault(false)
        if (!local || port == null || port !in 1..65535) {
            status = "Código inválido. Ele aparece na TV, em Comprados → Entrar pelo celular."
            return
        }
        confirm = Triple(parts[0], port, parts[2])
    }

    val target = webTarget
    if (target != null) {
        Column(Modifier.fillMaxSize()) {
            PageHeader(p, h, "Conta Google", "Entre e o acesso vai pra TV sozinho")
            AndroidView(factory = { ctx ->
                val cookies = CookieManager.getInstance()
                cookies.removeAllCookies(null)
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.userAgentString = settings.userAgentString.replace("; wv", "")
                    webViewClient = WebViewClient()
                    loadUrl("https://accounts.google.com/EmbeddedSetup")
                }
            }, modifier = Modifier.fillMaxSize())
        }
        LaunchedEffect(target) {
            val cookies = CookieManager.getInstance()
            var token: String? = null
            while (token == null) {
                delay(1000)
                token = cookies.getCookie("https://accounts.google.com")?.split(";")
                    ?.map { it.trim() }?.firstOrNull { it.startsWith("oauth_token=") }
                    ?.removePrefix("oauth_token=")
            }
            cookies.removeAllCookies(null)
            webTarget = null
            status = "Enviando pra TV…"
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val key = SecretKeySpec(MessageDigest.getInstance("SHA-256").digest(target.third.toByteArray()), "AES")
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) }
                    val data = cipher.iv + cipher.doFinal(token.toByteArray())
                    Socket().use { socket ->
                        socket.connect(InetSocketAddress(target.first, target.second), 8000)
                        socket.soTimeout = 8000
                        DataOutputStream(socket.getOutputStream()).apply { writeInt(data.size); write(data); flush() }
                        socket.getInputStream().read() == 1
                    }
                }.getOrDefault(false)
            }
            status = if (ok) "Enviado. Veja a TV 💚" else "Não chegou à TV. Gere um código novo lá."
            if (ok) h.say("Login enviado pra TV 💚")
        }
        return
    }

    LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
        item { PageHeader(p, h, "Google Play", "Entrar sem digitar senha com o controle") }
        item {
            GlassCard(p, Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
                Column(Modifier.padding(20.dp)) {
                    Text("Como funciona", color = p.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text("Na TV, abra Comprados → Entrar pelo celular. Digite aqui o código que aparece, entre na conta Google neste celular e o acesso vai cifrado pra TV, pela rede de casa.",
                        color = p.secondary, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
                    Text("Aviso: é acesso não oficial, contraria os termos do Google e pode bloquear a conta. Use uma conta secundária.",
                        color = p.orange, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
                }
            }
        }
        item { Spacer(Modifier.height(18.dp)) }
        item { GlassField(p, code, "Código mostrado na TV") { code = it } }
        item {
            Spacer(Modifier.height(18.dp))
            Row(Modifier.padding(horizontal = 20.dp)) {
                PillButton(p, "Continuar") { start() }
            }
            if (status.isNotEmpty()) Text(status, color = p.secondary, fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp))
        }
    }

    confirm?.let { target2 ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Enviar acesso da conta?") },
            text = { Text("A TV em ${target2.first} vai poder usar sua conta no Google Play. O acesso não é oficial e a conta pode ser bloqueada. Continue só se o código está na SUA TV.") },
            confirmButton = {
                TextButton(onClick = { confirm = null; webTarget = target2 }) { Text("Continuar") }
            },
            dismissButton = {
                TextButton(onClick = { confirm = null }) { Text("Cancelar") }
            },
        )
    }
}
