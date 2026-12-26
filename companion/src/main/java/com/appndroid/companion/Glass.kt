package com.appndroid.companion

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

/** Paleta iOS: fundo agrupado, vidro líquido, azul do sistema. */
data class Palette(
    val dark: Boolean,
    val bg: Color, val card: Color, val cardSolid: Color, val text: Color,
    val secondary: Color, val separator: Color, val blue: Color, val green: Color,
    val red: Color, val orange: Color, val purple: Color, val fill: Color,
)

fun palette(dark: Boolean) = if (dark) Palette(
    true, Color(0xFF000000), Color(0xB31C1C1E), Color(0xFF1C1C1E), Color.White,
    Color(0xFF98989F), Color(0xFF38383A), Color(0xFF0A84FF), Color(0xFF30D158),
    Color(0xFFFF453A), Color(0xFFFF9F0A), Color(0xFFBF5AF2), Color(0xFF2C2C2E),
) else Palette(
    false, Color(0xFFF2F2F7), Color(0xB3FFFFFF), Color.White, Color.Black,
    Color(0xFF8E8E93), Color(0xFFD1D1D6), Color(0xFF007AFF), Color(0xFF34C759),
    Color(0xFFFF3B30), Color(0xFFFF9500), Color(0xFFAF52DE), Color(0xFFE9E9EB),
)

enum class Glyph { Home, Search, Tv, Heart, Gear, Chevron, Back, Download, Send, Remote, Github, Clock, Link, File, Refresh, Trash, Play, Plus, Check, X, VolumeUp, VolumeDown, Mute, Share, Key, Star }

@Composable
fun GlyphIcon(glyph: Glyph, color: Color, modifier: Modifier = Modifier.size(24.dp), filled: Boolean = false) {
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(color, Offset(w * x1, h * y1), Offset(w * x2, h * y2), strokeWidth = w * 0.09f, cap = StrokeCap.Round)
        when (glyph) {
            Glyph.Home -> {
                val p = Path().apply {
                    moveTo(w * 0.14f, h * 0.46f); lineTo(w * 0.5f, h * 0.14f); lineTo(w * 0.86f, h * 0.46f)
                    lineTo(w * 0.86f, h * 0.86f); lineTo(w * 0.14f, h * 0.86f); close()
                }
                if (filled) drawPath(p, color) else drawPath(p, color, style = stroke)
            }
            Glyph.Search -> {
                drawCircle(color, w * 0.3f, Offset(w * 0.44f, h * 0.44f), style = stroke)
                line(0.66f, 0.66f, 0.86f, 0.86f)
            }
            Glyph.Tv -> {
                drawRoundRect(color, Offset(w * 0.08f, h * 0.2f), Size(w * 0.84f, h * 0.56f),
                    CornerRadius(w * 0.1f), style = if (filled) Stroke(w) else stroke)
                line(0.36f, 0.88f, 0.64f, 0.88f)
            }
            Glyph.Heart, Glyph.Star -> {
                val p = Path().apply {
                    moveTo(w * 0.5f, h * 0.86f)
                    cubicTo(w * 0.1f, h * 0.58f, w * 0.12f, h * 0.2f, w * 0.34f, h * 0.2f)
                    cubicTo(w * 0.44f, h * 0.2f, w * 0.5f, h * 0.3f, w * 0.5f, h * 0.34f)
                    cubicTo(w * 0.5f, h * 0.3f, w * 0.56f, h * 0.2f, w * 0.66f, h * 0.2f)
                    cubicTo(w * 0.88f, h * 0.2f, w * 0.9f, h * 0.58f, w * 0.5f, h * 0.86f)
                    close()
                }
                if (filled) drawPath(p, color) else drawPath(p, color, style = stroke)
            }
            Glyph.Gear -> {
                drawCircle(color, w * 0.17f, center, style = stroke)
                for (i in 0 until 8) {
                    val a = i * Math.PI / 4
                    line(0.5f + 0.3f * kotlin.math.cos(a).toFloat(), 0.5f + 0.3f * kotlin.math.sin(a).toFloat(),
                        0.5f + 0.42f * kotlin.math.cos(a).toFloat(), 0.5f + 0.42f * kotlin.math.sin(a).toFloat())
                }
            }
            Glyph.Chevron -> { line(0.38f, 0.24f, 0.64f, 0.5f); line(0.64f, 0.5f, 0.38f, 0.76f) }
            Glyph.Back -> { line(0.62f, 0.24f, 0.36f, 0.5f); line(0.36f, 0.5f, 0.62f, 0.76f) }
            Glyph.Download -> {
                line(0.5f, 0.14f, 0.5f, 0.62f); line(0.3f, 0.44f, 0.5f, 0.64f); line(0.7f, 0.44f, 0.5f, 0.64f)
                line(0.18f, 0.86f, 0.82f, 0.86f)
            }
            Glyph.Send -> {
                val p = Path().apply {
                    moveTo(w * 0.12f, h * 0.5f); lineTo(w * 0.88f, h * 0.12f); lineTo(w * 0.6f, h * 0.88f)
                    lineTo(w * 0.46f, h * 0.6f); close()
                }
                if (filled) drawPath(p, color) else drawPath(p, color, style = stroke)
            }
            Glyph.Remote -> {
                drawRoundRect(color, Offset(w * 0.3f, h * 0.06f), Size(w * 0.4f, h * 0.88f),
                    CornerRadius(w * 0.18f), style = stroke)
                drawCircle(color, w * 0.09f, Offset(w * 0.5f, h * 0.3f))
                drawCircle(color, w * 0.05f, Offset(w * 0.5f, h * 0.58f))
                drawCircle(color, w * 0.05f, Offset(w * 0.5f, h * 0.74f))
            }
            Glyph.Github -> {
                drawCircle(color, w * 0.38f, center, style = stroke)
                line(0.5f, 0.62f, 0.5f, 0.88f); line(0.34f, 0.4f, 0.5f, 0.52f); line(0.66f, 0.4f, 0.5f, 0.52f)
            }
            Glyph.Clock -> {
                drawCircle(color, w * 0.4f, center, style = stroke)
                line(0.5f, 0.5f, 0.5f, 0.28f); line(0.5f, 0.5f, 0.66f, 0.58f)
            }
            Glyph.Link -> {
                drawRoundRect(color, Offset(w * 0.1f, h * 0.36f), Size(w * 0.44f, h * 0.28f),
                    CornerRadius(w * 0.14f), style = stroke)
                drawRoundRect(color, Offset(w * 0.46f, h * 0.36f), Size(w * 0.44f, h * 0.28f),
                    CornerRadius(w * 0.14f), style = stroke)
            }
            Glyph.File -> {
                drawRoundRect(color, Offset(w * 0.22f, h * 0.1f), Size(w * 0.56f, h * 0.8f),
                    CornerRadius(w * 0.08f), style = stroke)
                line(0.36f, 0.4f, 0.64f, 0.4f); line(0.36f, 0.58f, 0.64f, 0.58f)
            }
            Glyph.Refresh -> {
                drawArc(color, -40f, 300f, false, Offset(w * 0.16f, h * 0.16f), Size(w * 0.68f, h * 0.68f), style = stroke)
                line(0.82f, 0.14f, 0.84f, 0.38f); line(0.84f, 0.38f, 0.6f, 0.34f)
            }
            Glyph.Trash -> {
                line(0.18f, 0.26f, 0.82f, 0.26f); line(0.4f, 0.26f, 0.4f, 0.14f); line(0.6f, 0.26f, 0.6f, 0.14f)
                drawRoundRect(color, Offset(w * 0.26f, h * 0.26f), Size(w * 0.48f, h * 0.62f),
                    CornerRadius(w * 0.06f), style = stroke)
            }
            Glyph.Play -> {
                val p = Path().apply {
                    moveTo(w * 0.32f, h * 0.2f); lineTo(w * 0.8f, h * 0.5f); lineTo(w * 0.32f, h * 0.8f); close()
                }
                drawPath(p, color)
            }
            Glyph.Plus -> { line(0.5f, 0.18f, 0.5f, 0.82f); line(0.18f, 0.5f, 0.82f, 0.5f) }
            Glyph.Check -> { line(0.2f, 0.54f, 0.42f, 0.76f); line(0.42f, 0.76f, 0.82f, 0.26f) }
            Glyph.X -> { line(0.26f, 0.26f, 0.74f, 0.74f); line(0.74f, 0.26f, 0.26f, 0.74f) }
            Glyph.VolumeUp, Glyph.VolumeDown, Glyph.Mute -> {
                val p = Path().apply {
                    moveTo(w * 0.14f, h * 0.4f); lineTo(w * 0.34f, h * 0.4f); lineTo(w * 0.56f, h * 0.2f)
                    lineTo(w * 0.56f, h * 0.8f); lineTo(w * 0.34f, h * 0.6f); lineTo(w * 0.14f, h * 0.6f); close()
                }
                drawPath(p, color)
                when (glyph) {
                    Glyph.VolumeUp -> drawArc(color, -55f, 110f, false, Offset(w * 0.52f, h * 0.26f), Size(w * 0.42f, h * 0.48f), style = stroke)
                    Glyph.VolumeDown -> line(0.68f, 0.5f, 0.88f, 0.5f)
                    else -> { line(0.68f, 0.38f, 0.88f, 0.62f); line(0.88f, 0.38f, 0.68f, 0.62f) }
                }
            }
            Glyph.Share -> {
                line(0.5f, 0.14f, 0.5f, 0.58f); line(0.32f, 0.32f, 0.5f, 0.14f); line(0.68f, 0.32f, 0.5f, 0.14f)
                drawRoundRect(color, Offset(w * 0.18f, h * 0.42f), Size(w * 0.64f, h * 0.46f),
                    CornerRadius(w * 0.08f), style = stroke)
            }
            Glyph.Key -> {
                drawCircle(color, w * 0.24f, Offset(w * 0.34f, h * 0.62f), style = stroke)
                line(0.5f, 0.46f, 0.84f, 0.14f); line(0.7f, 0.28f, 0.84f, 0.42f)
            }
        }
    }
}

/** Fundo com manchas de cor atrás do vidro, como no iOS novo. */
@Composable
fun Backdrop(p: Palette) {
    Box(Modifier.fillMaxSize().background(p.bg)) {
        Box(Modifier.size(340.dp).offset(x = (-90).dp, y = (-70).dp)
            .background(Brush.radialGradient(listOf(p.blue.copy(alpha = if (p.dark) 0.34f else 0.26f), Color.Transparent)), CircleShape))
        Box(Modifier.align(Alignment.TopEnd).size(300.dp).offset(x = 110.dp, y = 60.dp)
            .background(Brush.radialGradient(listOf(p.purple.copy(alpha = if (p.dark) 0.3f else 0.22f), Color.Transparent)), CircleShape))
        Box(Modifier.align(Alignment.BottomStart).size(320.dp).offset(x = (-120).dp, y = 90.dp)
            .background(Brush.radialGradient(listOf(p.green.copy(alpha = if (p.dark) 0.22f else 0.18f), Color.Transparent)), CircleShape))
    }
}

@Composable
fun pressScale(onClick: () -> Unit): Pair<Modifier, () -> Unit> {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.965f else 1f,
        spring(stiffness = Spring.StiffnessMediumLow), label = "press")
    val modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = interaction, indication = null, onClick = onClick)
    return modifier to onClick
}

@Composable
fun GlassCard(p: Palette, modifier: Modifier = Modifier, radius: Int = 26, onClick: (() -> Unit)? = null,
              content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(radius.dp)
    val base = modifier.shadow(if (p.dark) 0.dp else 10.dp, shape, clip = false)
        .clip(shape)
        .background(p.card)
        .border(0.7.dp, Color.White.copy(alpha = if (p.dark) 0.14f else 0.65f), shape)
    val clickable = if (onClick != null) base.then(pressScale(onClick).first) else base
    Column(clickable, content = content)
}

@Composable
fun LargeTitle(p: Palette, title: String, subtitle: String? = null) {
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 10.dp)) {
        Text(title, color = p.text, fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp)
        if (subtitle != null) Text(subtitle, color = p.secondary, fontSize = 15.sp)
    }
}

@Composable
fun SectionLabel(p: Palette, text: String) {
    Text(text.uppercase(), color = p.secondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.6.sp, modifier = Modifier.padding(start = 24.dp, end = 20.dp, top = 22.dp, bottom = 8.dp))
}

@Composable
fun RowItem(p: Palette, glyph: Glyph, tint: Color, title: String, subtitle: String? = null,
            value: String? = null, chevron: Boolean = true, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().then(pressScale(onClick).first).padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(tint), Alignment.Center) {
            GlyphIcon(glyph, Color.White, Modifier.size(19.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = p.text, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, color = p.secondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (value != null) Text(value, color = p.secondary, fontSize = 15.sp)
        if (chevron) GlyphIcon(Glyph.Chevron, p.secondary.copy(alpha = 0.6f), Modifier.size(16.dp))
    }
}

@Composable
fun Divider(p: Palette) {
    Box(Modifier.padding(start = 60.dp).fillMaxWidth().height(0.6.dp).background(p.separator.copy(alpha = 0.55f)))
}

@Composable
fun PillButton(p: Palette, text: String, primary: Boolean = true, onClick: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(50))
        .background(if (primary) p.blue else p.fill)
        .then(pressScale(onClick).first)
        .padding(horizontal = 18.dp, vertical = 9.dp)) {
        Text(text, color = if (primary) Color.White else p.blue, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun GetButton(p: Palette, app: TvApp, onInstall: () -> Unit, onOpen: () -> Unit) {
    val (label, action) = when {
        app.update -> "ATUALIZAR" to onInstall
        app.installed -> "ABRIR" to onOpen
        else -> "INSTALAR" to onInstall
    }
    Box(Modifier.clip(RoundedCornerShape(50)).background(p.fill)
        .then(pressScale(action).first).padding(horizontal = 14.dp, vertical = 6.dp)) {
        Text(label, color = p.blue, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.3.sp)
    }
}

@Composable
fun AppIcon(p: Palette, url: String, name: String, size: Int = 56) {
    Box(Modifier.size(size.dp).clip(RoundedCornerShape((size * 0.24f).dp))
        .background(Brush.linearGradient(listOf(p.blue, p.purple))), Alignment.Center) {
        if (url.isNotEmpty()) AsyncImage(url, name, Modifier.fillMaxSize())
        else Text(name.take(1).uppercase(), color = Color.White, fontSize = (size * 0.42f).sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun AppRow(p: Palette, app: TvApp, onOpenDetail: () -> Unit, onInstall: () -> Unit,
           onOpen: () -> Unit, onFavorite: () -> Unit) {
    Row(Modifier.fillMaxWidth().then(pressScale(onOpenDetail).first).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        AppIcon(p, app.icon, app.name)
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(app.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(app.summary.ifEmpty { app.source }, color = p.secondary, fontSize = 13.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOf(app.source, if (app.isTv) "TV" else "Celular", app.version).filter { it.isNotEmpty() }.joinToString(" · "),
                color = p.secondary.copy(alpha = 0.8f), fontSize = 11.sp, maxLines = 1)
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            GetButton(p, app, onInstall, onOpen)
            Spacer(Modifier.height(4.dp))
            Box(Modifier.size(30.dp).clip(CircleShape).then(pressScale(onFavorite).first), Alignment.Center) {
                GlyphIcon(Glyph.Heart, if (app.favorite) p.red else p.secondary.copy(alpha = 0.55f),
                    Modifier.size(18.dp), filled = app.favorite)
            }
        }
    }
}

@Composable
fun Segmented(p: Palette, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp))
        .background(p.fill).padding(3.dp)) {
        options.forEachIndexed { i, label ->
            val active = i == selected
            Box(Modifier.weight(1f).clip(RoundedCornerShape(9.dp))
                .background(if (active) p.cardSolid else Color.Transparent)
                .then(pressScale { onSelect(i) }.first).padding(vertical = 7.dp), Alignment.Center) {
                Text(label, color = p.text, fontSize = 13.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
            }
        }
    }
}

@Composable
fun EmptyNote(p: Palette, glyph: Glyph, title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        GlyphIcon(glyph, p.secondary.copy(alpha = 0.6f), Modifier.size(46.dp))
        Spacer(Modifier.height(12.dp))
        Text(title, color = p.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text(subtitle, color = p.secondary, fontSize = 14.sp)
    }
}
