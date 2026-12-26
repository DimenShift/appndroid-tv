package com.appndroid.tv

import java.io.DataInputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.concurrent.thread

/** Recebe o token do app auxiliar, cifrado com o segredo mostrado na tela. Uso único. */
class Pairing(private val onToken: (String) -> Unit) {
    private val secret = ByteArray(8).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
    private val server = ServerSocket(0)

    val code: String? = NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && !it.isLoopback }.flatMap { it.inetAddresses.toList() }
        .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
        ?.let { "${it.hostAddress}:${server.localPort}:$secret" }

    init {
        thread {
            while (!server.isClosed) runCatching {
                server.accept().use { client ->
                    client.soTimeout = 10_000
                    val input = DataInputStream(client.getInputStream())
                    val size = input.readInt()
                    require(size in 29..8192)
                    val data = ByteArray(size).also { input.readFully(it) }
                    val key = SecretKeySpec(MessageDigest.getInstance("SHA-256").digest(secret.toByteArray()), "AES")
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, data, 0, 12))
                    // Falha aqui se o celular não souber o segredo.
                    val token = String(cipher.doFinal(data, 12, size - 12))
                    client.getOutputStream().write(1)
                    server.close()
                    onToken(token)
                }
            }
        }
    }

    fun close() = server.close()
}
