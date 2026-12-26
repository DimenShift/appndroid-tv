package com.appndroid.tv

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.aurora.gplayapi.PlayClient
import com.aurora.gplayapi.PlayEndpoints
import com.aurora.gplayapi.android.NativeDeviceProperties
import com.aurora.gplayapi.device.DeviceRegistry
import com.aurora.gplayapi.model.AppField
import com.aurora.gplayapi.model.AppFile
import com.aurora.gplayapi.model.ItemFields
import com.aurora.gplayapi.session.PlaySessions
import com.aurora.gplayapi.session.SessionFactory
import com.aurora.gplayapi.session.TokenType
import java.security.KeyStore
import java.util.Locale
import java.util.Properties
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Acesso NÃO oficial ao Google Play, baseado no Appndroid Store. */
class Play(private val context: Context) {
    private val prefs = context.getSharedPreferences("play", Context.MODE_PRIVATE)
    private val http = OkHttpPlayHttpClient()

    fun accounts(): List<String> = prefs.all.keys.toList().sorted()
    fun remove(email: String) = prefs.edit().remove(email).apply()

    private fun device() = Properties().let { props ->
        val base = DeviceRegistry.byId("px_9a") ?: DeviceRegistry.default
        base.toProperties().forEach { (k, v) -> if (k is String && v is String) props.setProperty(k, v) }
        NativeDeviceProperties.read(context).forEach { (k, v) ->
            if (k is String && v is String && v.isNotBlank()) props.setProperty(k, v)
        }
        DeviceRegistry.parse("tv_${Build.DEVICE}", props)
    }

    /** Troca o oauth_token do login por um token duradouro e guarda cifrado. */
    suspend fun signIn(oauthToken: String): String {
        val props = device().properties
        val response = http.post(
            url = PlayEndpoints.URL_AUTH,
            headers = mapOf("app" to "com.android.vending", "User-Agent" to "GoogleAuth/1.4 (${props["Build.DEVICE"]} ${props["Build.ID"]})"),
            query = mapOf(
                "sdk_version" to "${props["Build.VERSION.SDK_INT"]}",
                "google_play_services_version" to "${props["GSF.version"]}",
                "device_country" to Locale.getDefault().country.lowercase().ifBlank { "us" },
                "lang" to Locale.getDefault().language.ifBlank { "en" },
                "callerSig" to "38918a453d07199354f8b19af05ec6562ced5788",
                "service" to "ac2dm", "add_account" to "1", "get_accountid" to "1", "ACCESS_TOKEN" to "1",
                "callerPkg" to "com.google.android.gms", "Token" to oauthToken, "droidguard_results" to "null",
            ),
        )
        val parsed = OkHttpPlayHttpClient.parseAuthKeyValues(response.body.decodeToString())
        val token = parsed["Token"] ?: error(parsed["Error"] ?: "O Google recusou o login.")
        val email = parsed["Email"] ?: error("O Google não informou o e-mail.")
        prefs.edit().putString(email, encrypt(token)).apply()
        return email
    }

    private suspend fun client(email: String): PlayClient {
        val token = decrypt(prefs.getString(email, null) ?: error("Entre com a conta Google."))
        val session = SessionFactory(engine = http).authenticate(
            email = email, token = token, tokenType = TokenType.AAS, device = device(), locale = Locale.getDefault(),
        ).copy(email = email, aasToken = token)
        return PlayClient(engine = http, sessions = PlaySessions { session })
    }

    private val fields = ItemFields.of(AppField.NAME, AppField.ICON, AppField.VERSION, AppField.PRICE)

    /** Histórico da conta: inclui apps grátis já obtidos. */
    suspend fun library(email: String): List<StoreApp> {
        val client = client(email)
        val found = LinkedHashMap<String, StoreApp>()
        var offset = 0
        for (page in 0 until 10) {
            val items = client.library.purchaseHistory(offset)
            val before = found.size
            items.forEach {
                found[it.packageName] = StoreApp(
                    "play:${it.packageName}", it.packageName, it.displayName.ifBlank { it.packageName },
                    "Na biblioteca de $email", "", it.iconArtwork.url.ifBlank { null }, emptyList(), emptyList(),
                    "Google Play", false, listOf(Apk("", "Play", 0, 0)),
                )
            }
            if (found.size == before) break
            offset += items.size
        }
        return found.values.toList()
    }

    /** Devolve as URLs do APK base e dos splits, mais o cookie exigido no download. */
    suspend fun files(email: String, packageName: String): Pair<List<String>, String> {
        val client = client(email)
        val app = client.apps.details(packageName, fields)
        val delivery = client.delivery.resolveDelivery(
            packageName = packageName, versionCode = app.versionCode, offerType = app.offerType,
        )
        check(delivery.files.isNotEmpty()) { "O Google não liberou este app para este aparelho." }
        check(delivery.files.all { it.type == AppFile.Type.BASE || it.type == AppFile.Type.SPLIT }) {
            "Este jogo usa arquivos extras (OBB), ainda não suportados."
        }
        return delivery.files.map { it.url } to delivery.downloadAuthCookies.joinToString("; ") { "${it.name}=${it.value}" }
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey("play", null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder("play", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build()
        return KeyGenerator.getInstance("AES", "AndroidKeyStore").apply { init(spec) }.generateKey()
    }

    private fun encrypt(text: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        return Base64.encodeToString(c.iv + c.doFinal(text.toByteArray()), Base64.NO_WRAP)
    }

    private fun decrypt(text: String): String {
        val data = Base64.decode(text, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data, 0, 12))
        return String(c.doFinal(data, 12, data.size - 12))
    }
}
