package com.appndroid.tv

import android.content.Context
import android.os.Build
import android.util.JsonReader
import android.util.JsonToken
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class Repo(val key: String, val label: String, val base: String)

val REPOS = listOf(
    Repo("fdroid", "F-Droid", "https://f-droid.org/repo"),
    Repo("izzy", "IzzyOnDroid", "https://apt.izzysoft.de/fdroid/repo"),
)

fun openHttp(url: String, cookie: String? = null): HttpURLConnection {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 15_000
    c.readTimeout = 30_000
    c.setRequestProperty("User-Agent", "AppndroidTV/1.0")
    cookie?.let { c.setRequestProperty("Cookie", it) }
    val code = c.responseCode
    if (code !in 200..299) {
        c.disconnect()
        throw IOException(
            when (code) {
                403, 429 -> "Limite de acessos atingido. Tente mais tarde."
                404 -> "Não encontrado no servidor."
                else -> "O servidor respondeu com erro $code."
            }
        )
    }
    return c
}

private class Localized {
    var name = ""; var summary = ""; var description = ""; var icon = ""
    var tv = false
    var news = ""
    var shots = emptyList<String>()
}

private class Meta {
    var pkg = ""; var name = ""; var summary = ""; var description = ""; var icon = ""
    var suggested = 0L
    var categories = emptyList<String>()
    var tv = false
    var news = ""
    var iconPath = ""
    var shots = emptyList<String>()
}

private fun JsonReader.text(): String =
    if (peek() == JsonToken.STRING || peek() == JsonToken.NUMBER) nextString() else { skipValue(); "" }

private inline fun JsonReader.obj(block: (String) -> Unit) {
    beginObject(); while (hasNext()) block(nextName()); endObject()
}

private inline fun JsonReader.array(block: () -> Unit) {
    beginArray(); while (hasNext()) block(); endArray()
}

private fun JsonReader.strings(): List<String> {
    val out = mutableListOf<String>()
    array { out += text() }
    return out
}

object FDroid {
    private const val MAX_AGE = 12 * 60 * 60 * 1000L

    /** Usa o índice salvo por 12 h; sem rede, continua com a última cópia. */
    fun load(context: Context, repo: Repo, force: Boolean): List<StoreApp> {
        val file = File(context.cacheDir, "${repo.key}.json")
        if (force || !file.exists() || System.currentTimeMillis() - file.lastModified() > MAX_AGE) {
            val tmp = File(context.cacheDir, "${repo.key}.tmp")
            try {
                val c = openHttp("${repo.base}/index-v1.json")
                c.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                if (!tmp.renameTo(file)) throw IOException("Não foi possível salvar o catálogo.")
            } catch (e: IOException) {
                tmp.delete()
                if (!file.exists()) throw e
            }
        }
        return try {
            file.reader().use { parse(JsonReader(it), repo) }
        } catch (e: Exception) {
            file.delete()
            throw IOException("Catálogo de ${repo.label} inválido. Atualize novamente.")
        }
    }

    private fun parse(r: JsonReader, repo: Repo): List<StoreApp> {
        val metas = mutableListOf<Meta>()
        val packages = HashMap<String, List<Pair<Apk, Boolean>>>()
        r.obj { key ->
            when (key) {
                "apps" -> r.array { metas += meta(r) }
                "packages" -> r.obj { pkg ->
                    val list = mutableListOf<Pair<Apk, Boolean>>()
                    r.array { apk(r, repo)?.let { list += it } }
                    packages[pkg] = list
                }
                else -> r.skipValue()
            }
        }
        val abis = Build.SUPPORTED_ABIS.toList()
        return metas.mapNotNull { m ->
            val all = packages[m.pkg] ?: return@mapNotNull null
            val best = pickApk(all.map { it.first }, Build.VERSION.SDK_INT, abis, m.suggested)
                ?: return@mapNotNull null
            val icon = when {
                m.iconPath.isNotEmpty() -> "${repo.base}/${m.pkg}/${m.iconPath}"
                m.icon.isNotEmpty() -> "${repo.base}/icons-640/${m.icon}"
                else -> null
            }
            StoreApp(
                id = "${repo.key}:${m.pkg}",
                packageName = m.pkg,
                name = m.name.ifEmpty { m.pkg },
                summary = m.summary,
                description = m.description.replace(Regex("<[^>]+>"), "").take(3000),
                icon = icon,
                screenshots = m.shots.map { "${repo.base}/${m.pkg}/$it" },
                categories = m.categories,
                source = repo.label,
                isTv = m.tv || all.any { it.first == best && it.second },
                apks = listOf(best),
                whatsNew = m.news.take(1000),
            )
        }
    }

    private fun meta(r: JsonReader): Meta {
        val m = Meta()
        val locales = HashMap<String, Localized>()
        r.obj { key ->
            when (key) {
                "packageName" -> m.pkg = r.text()
                "name" -> m.name = r.text()
                "summary" -> m.summary = r.text()
                "description" -> m.description = r.text()
                "icon" -> m.icon = r.text()
                "suggestedVersionCode" -> m.suggested = r.text().toLongOrNull() ?: 0
                "categories" -> m.categories = r.strings()
                "localized" -> r.obj { locale -> locales[locale] = localized(r, locale) }
                else -> r.skipValue()
            }
        }
        val order = listOfNotNull(
            locales["pt-BR"], locales["pt_BR"], locales["en-US"], locales["en"],
        ) + locales.values
        fun first(get: (Localized) -> String) = order.map(get).firstOrNull { it.isNotEmpty() }.orEmpty()
        first { it.name }.let { if (it.isNotEmpty()) m.name = it }
        first { it.summary }.let { if (it.isNotEmpty()) m.summary = it }
        first { it.description }.let { if (it.isNotEmpty()) m.description = it }
        m.iconPath = first { it.icon }
        m.news = first { it.news }
        m.tv = locales.values.any { it.tv }
        m.shots = order.map { it.shots }.firstOrNull { it.isNotEmpty() }.orEmpty()
        return m
    }

    private fun localized(r: JsonReader, locale: String): Localized {
        val l = Localized()
        var phone = emptyList<String>()
        var tv = emptyList<String>()
        r.obj { key ->
            when (key) {
                "name" -> l.name = r.text()
                "summary" -> l.summary = r.text()
                "whatsNew" -> l.news = r.text()
                "description" -> l.description = r.text()
                "icon" -> r.text().let { if (it.isNotEmpty()) l.icon = "$locale/$it" }
                "tvBanner" -> { r.skipValue(); l.tv = true }
                "tvScreenshots" -> tv = r.strings().take(4).map { "$locale/tvScreenshots/$it" }
                "phoneScreenshots" -> phone = r.strings().take(4).map { "$locale/phoneScreenshots/$it" }
                else -> r.skipValue()
            }
        }
        if (tv.isNotEmpty()) l.tv = true
        l.shots = tv.ifEmpty { phone }
        return l
    }

    private fun apk(r: JsonReader, repo: Repo): Pair<Apk, Boolean>? {
        var name = ""; var version = ""; var code = 0L; var size = 0L
        var hash = ""; var hashType = ""; var minSdk = 1; var tv = false
        var abis = emptyList<String>()
        val perms = mutableListOf<String>()
        r.obj { key ->
            when (key) {
                "apkName" -> name = r.text()
                "versionName" -> version = r.text()
                "versionCode" -> code = r.text().toLongOrNull() ?: 0
                "size" -> size = r.text().toLongOrNull() ?: 0
                "hash" -> hash = r.text()
                "hashType" -> hashType = r.text()
                "minSdkVersion" -> minSdk = r.text().toIntOrNull() ?: 1
                "nativecode" -> abis = r.strings()
                "uses-permission" -> r.array { var first = true; r.array { val v = r.text(); if (first) perms += v; first = false } }
                "features" -> tv = "android.software.leanback" in r.strings()
                else -> r.skipValue()
            }
        }
        if (!name.endsWith(".apk")) return null
        val sha = hash.takeIf { hashType.equals("sha256", ignoreCase = true) }
        return Apk("${repo.base}/$name", version, code, size, sha, minSdk, abis, perms) to tv
    }
}

object GitHub {
    private val SLUG = Regex("[A-Za-z0-9._-]+/[A-Za-z0-9._-]+")

    fun slug(input: String): String? = input.trim().removePrefix("https://github.com/")
        .removeSuffix("/").removeSuffix(".git").takeIf { SLUG.matches(it) }

    fun latest(slug: String): StoreApp {
        val body = openHttp("https://api.github.com/repos/$slug/releases/latest")
            .inputStream.bufferedReader().use { it.readText() }
        val json = JSONObject(body)
        val tag = json.getString("tag_name")
        val assets = json.getJSONArray("assets")
        val apks = (0 until assets.length()).map { assets.getJSONObject(it) }
            .filter { it.getString("name").endsWith(".apk", ignoreCase = true) }
            .map {
                Apk(
                    url = it.getString("browser_download_url"),
                    versionName = "$tag · ${it.getString("name")}",
                    versionCode = 0,
                    size = it.getLong("size"),
                    sha256 = it.optString("digest").takeIf { d -> d.startsWith("sha256:") }?.removePrefix("sha256:"),
                )
            }
        if (apks.isEmpty()) throw IOException("A última versão de $slug não tem APK.")
        val preferred = Build.SUPPORTED_ABIS.first()
        val sorted = apks.sortedByDescending {
            it.url.contains(preferred, true) || it.url.contains("universal", true)
        }
        return StoreApp(
            id = "github:$slug",
            packageName = null,
            name = slug.substringAfter('/'),
            summary = slug,
            description = json.optString("body").take(3000),
            icon = "https://github.com/${slug.substringBefore('/')}.png",
            screenshots = emptyList(),
            categories = emptyList(),
            source = "GitHub",
            isTv = apks.any { Regex("(?i)(^|[-_. ])(android)?tv([-_. ]|$)").containsMatchIn(it.url.substringAfterLast('/')) },
            apks = sorted,
        )
    }
}
