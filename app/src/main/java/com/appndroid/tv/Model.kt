package com.appndroid.tv

data class Apk(
    val url: String,
    val versionName: String,
    val versionCode: Long,
    val size: Long,
    val sha256: String? = null,
    val minSdk: Int = 1,
    val abis: List<String> = emptyList(),
    val permissions: List<String> = emptyList(),
)

data class StoreApp(
    val id: String,
    val packageName: String?,
    val name: String,
    val summary: String,
    val description: String,
    val icon: String?,
    val screenshots: List<String>,
    val categories: List<String>,
    val source: String,
    val isTv: Boolean,
    val apks: List<Apk>,
    val whatsNew: String = "",
)

/** Escolhe o APK compatível mais novo, sem passar da versão sugerida pelo repositório. */
fun pickApk(apks: List<Apk>, sdk: Int, abis: List<String>, suggested: Long = 0): Apk? {
    val ok = apks.filter { a -> a.minSdk <= sdk && (a.abis.isEmpty() || a.abis.any { it in abis }) }
    val stable = if (suggested > 0) ok.filter { it.versionCode <= suggested } else ok
    return stable.ifEmpty { ok }.maxByOrNull { it.versionCode }
}
