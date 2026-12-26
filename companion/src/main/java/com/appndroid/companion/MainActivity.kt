package com.appndroid.companion

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val holder = Holder(this)
        val data = intent?.data
        val code = data?.getQueryParameter("c").orEmpty()
        when (data?.host) {
            "remote" -> if (code.isNotEmpty()) holder.connect(code)
            "pair" -> { holder.page = "login"; holder.sharedText = code }
        }
        if (intent?.action == Intent.ACTION_SEND) {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            if (text.isNotEmpty()) { holder.sharedText = text; holder.page = "send" }
        }
        setContent { App(holder) }
    }
}

@Composable
fun App(h: Holder) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (h.themeMode) { 1 -> false; 2 -> true; else -> systemDark }
    val p = palette(dark)
    LaunchedEffect(Unit) { if (h.paired) h.loadAll() }
    BackHandler(h.page != null) { h.page = null; h.detail = null }

    Box(Modifier.fillMaxSize()) {
        Backdrop(p)
        AnimatedContent(h.page ?: "tab${h.tab}", transitionSpec = {
            (fadeIn() + slideInHorizontally { it / 6 }) togetherWith fadeOut()
        }, label = "tela") { screen ->
            when {
                screen == "connect" -> ConnectPage(p, h)
                screen == "login" -> LoginPage(p, h)
                screen == "remote" -> RemotePage(p, h)
                screen == "send" -> SendPage(p, h)
                screen == "history" -> HistoryPage(p, h)
                screen == "detail" -> DetailPage(p, h)
                h.tab == 0 -> HomeTab(p, h)
                h.tab == 1 -> SearchTab(p, h)
                h.tab == 2 -> TvTab(p, h)
                h.tab == 3 -> FavoritesTab(p, h)
                else -> SettingsTab(p, h)
            }
        }
        if (h.page == null) TabBar(p, h, Modifier.align(Alignment.BottomCenter))
        h.message?.let { msg ->
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = if (h.page == null) 104.dp else 34.dp)
                .padding(horizontal = 24.dp).shadow(16.dp, RoundedCornerShape(50))
                .clip(RoundedCornerShape(50)).background(p.cardSolid.copy(alpha = 0.94f))
                .border(0.7.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
                .padding(horizontal = 18.dp, vertical = 11.dp)) {
                Text(msg, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
        h.sendProgress?.let { progress ->
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 150.dp).padding(horizontal = 24.dp)
                .clip(RoundedCornerShape(20.dp)).background(p.cardSolid.copy(alpha = 0.95f)).padding(16.dp)) {
                Column(Modifier.fillMaxWidth()) {
                    Text("Enviando APK pra TV… ${(progress * 100).toInt()}%", color = p.text, fontSize = 14.sp)
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = p.blue)
                }
            }
        }
    }
}

@Composable
fun TabBar(p: Palette, h: Holder, modifier: Modifier) {
    val tabs = listOf(
        Glyph.Home to "Início", Glyph.Search to "Buscar", Glyph.Tv to "TV",
        Glyph.Heart to "Favoritos", Glyph.Gear to "Ajustes",
    )
    Row(modifier.padding(horizontal = 18.dp, vertical = 18.dp).shadow(22.dp, RoundedCornerShape(34.dp))
        .clip(RoundedCornerShape(34.dp)).background(p.card)
        .border(0.7.dp, Color.White.copy(alpha = if (p.dark) 0.16f else 0.7f), RoundedCornerShape(34.dp))
        .padding(6.dp)) {
        tabs.forEachIndexed { i, (glyph, label) ->
            val active = h.tab == i
            Column(Modifier.weight(1f).clip(RoundedCornerShape(28.dp))
                .background(if (active) p.blue.copy(alpha = if (p.dark) 0.28f else 0.14f) else Color.Transparent)
                .then(pressScale { h.tab = i; if (i == 2 || i == 3) h.loadAll() }.first)
                .padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box {
                    GlyphIcon(glyph, if (active) p.blue else p.secondary, Modifier.size(24.dp), filled = active)
                    if (i == 2 && h.updates.isNotEmpty()) {
                        Box(Modifier.align(Alignment.TopEnd).offset(x = 7.dp, y = (-3).dp)
                            .clip(CircleShape).background(p.red).padding(horizontal = 4.dp)) {
                            Text("${h.updates.size}", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Text(label, color = if (active) p.blue else p.secondary, fontSize = 10.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

@Composable
fun NotPaired(p: Palette, h: Holder, what: String) {
    GlassCard(p, Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            GlyphIcon(Glyph.Tv, p.blue, Modifier.size(44.dp))
            Spacer(Modifier.height(10.dp))
            Text("Conecte sua TV", color = p.text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Text("$what Abra a loja Appndroid TV na TCL, entre na aba Enviar e digite aqui o código que aparece lá. Celular e TV no mesmo Wi-Fi.",
                color = p.secondary, fontSize = 14.sp)
            Spacer(Modifier.height(14.dp))
            PillButton(p, "Conectar TV") { h.page = "connect" }
        }
    }
}
