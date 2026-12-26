package com.appndroid.tv

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import java.io.File

object Installer {
    var onResult: (ok: Boolean, message: String) -> Unit = { _, _ -> }

    fun canInstall(context: Context) = context.packageManager.canRequestPackageInstalls()

    fun askPermission(context: Context) {
        val direct = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
        // Algumas TVs não têm a tela direta; cai para as configurações de segurança.
        for (intent in listOf(direct, Intent(Settings.ACTION_SECURITY_SETTINGS), Intent(Settings.ACTION_SETTINGS))) {
            if (runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
        }
    }

    fun install(context: Context, apks: List<File>) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                apks.forEachIndexed { i, apk ->
                    session.openWrite("$i.apk", 0, apk.length()).use { out ->
                        apk.inputStream().use { it.copyTo(out) }
                        session.fsync(out)
                    }
                }
                val mutable = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                val pending = PendingIntent.getBroadcast(
                    context, id, Intent(context, InstallReceiver::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or mutable,
                )
                session.commit(pending.intentSender)
            }
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) }
            throw e
        }
    }
}

class InstallReceiver : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    override fun onReceive(context: Context, intent: Intent) {
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PackageInstaller.STATUS_SUCCESS -> Installer.onResult(true, "Instalado.")
            else -> Installer.onResult(
                false,
                when (status) {
                    PackageInstaller.STATUS_FAILURE_ABORTED -> "Instalação cancelada."
                    PackageInstaller.STATUS_FAILURE_CONFLICT -> "Conflito de assinatura. Desinstale a versão atual antes."
                    PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "App incompatível com esta TV."
                    PackageInstaller.STATUS_FAILURE_STORAGE -> "Sem espaço suficiente."
                    else -> intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "Falha na instalação."
                },
            )
        }
    }
}
