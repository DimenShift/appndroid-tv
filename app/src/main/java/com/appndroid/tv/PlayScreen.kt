package com.appndroid.tv

import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay

/** Login na página do próprio Google; a loja não lê a senha digitada. */
@Composable
fun GoogleLogin(onToken: (String) -> Unit) {
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            val token = CookieManager.getInstance().getCookie("https://accounts.google.com")
                ?.split(";")?.map { it.trim() }?.firstOrNull { it.startsWith("oauth_token=") }
                ?.substringAfter('=')
            if (token != null) {
                CookieManager.getInstance().removeAllCookies(null)
                onToken(token)
                break
            }
        }
    }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            CookieManager.getInstance().removeAllCookies(null)
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.userAgentString = settings.userAgentString.replace("; wv", "")
                webViewClient = WebViewClient()
                loadUrl("https://accounts.google.com/EmbeddedSetup")
                requestFocus()
            }
        },
        onRelease = { it.destroy() },
    )
}
