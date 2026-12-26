package com.appndroid.companion

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import java.io.DataOutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        home("", intent?.data?.getQueryParameter("c").orEmpty())
    }

    private fun home(status: String, code: String) {
        main.removeCallbacksAndMessages(null)
        val field = EditText(this).apply { hint = "Código mostrado na TV"; setText(code); setSingleLine() }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 48)
            addView(TextView(context).apply { text = "Appndroid TV: login pelo celular\n$status"; textSize = 20f })
            addView(field)
            addView(Button(context).apply { text = "Continuar"; setOnClickListener { confirm(field.text.toString().trim()) } })
        })
    }

    private fun confirm(code: String) {
        val parts = code.split(":")
        val port = parts.getOrNull(1)?.toIntOrNull()
        // Só aceita endereços numéricos da rede local.
        val local = parts.size == 3 && parts[0].matches(Regex("[0-9.]+")) &&
            runCatching { InetAddress.getByName(parts[0]).isSiteLocalAddress }.getOrDefault(false)
        if (!local || port == null || port !in 1..65535) return home("Código inválido.", code)
        AlertDialog.Builder(this)
            .setTitle("Enviar acesso da conta?")
            .setMessage("A TV em ${parts[0]} vai poder usar sua conta no Google Play. O acesso não é oficial e a conta pode ser bloqueada. Continue só se o código está na SUA TV.")
            .setPositiveButton("Continuar") { _, _ -> login(parts[0], port, parts[2]) }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun login(host: String, port: Int, secret: String) {
        val cookies = CookieManager.getInstance()
        cookies.removeAllCookies(null)
        val web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.userAgentString = settings.userAgentString.replace("; wv", "")
            webViewClient = WebViewClient()
            loadUrl("https://accounts.google.com/EmbeddedSetup")
        }
        setContentView(web)
        main.post(object : Runnable {
            override fun run() {
                val token = cookies.getCookie("https://accounts.google.com")?.split(";")
                    ?.map { it.trim() }?.firstOrNull { it.startsWith("oauth_token=") }?.substringAfter('=')
                if (token == null) {
                    main.postDelayed(this, 1000)
                    return
                }
                cookies.removeAllCookies(null)
                web.destroy()
                home("Enviando...", "")
                send(host, port, secret, token)
            }
        })
    }

    private fun send(host: String, port: Int, secret: String, token: String) = thread {
        val ok = runCatching {
            val key = SecretKeySpec(MessageDigest.getInstance("SHA-256").digest(secret.toByteArray()), "AES")
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) }
            val data = cipher.iv + cipher.doFinal(token.toByteArray())
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), 8000)
                socket.soTimeout = 8000
                DataOutputStream(socket.getOutputStream()).apply { writeInt(data.size); write(data); flush() }
                socket.getInputStream().read() == 1
            }
        }.getOrDefault(false)
        main.post { home(if (ok) "Enviado. Veja a TV." else "Não chegou à TV. Gere um código novo.", "") }
    }
}
