package com.bgcontrol.plus.update

import android.app.Activity
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import com.bgcontrol.plus.MainActivity

/** Recebe do Android o andamento da instalação e repassa ao [UpdateInstaller]. */
class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION) UpdateInstaller.onInstallResult(context, intent)
    }

    companion object {
        const val ACTION = "com.bgcontrol.plus.UPDATE_INSTALL_RESULT"
    }
}

/**
 * Logo depois que a versão nova é instalada por cima (MY_PACKAGE_REPLACED),
 * já rodando na versão nova. Trocar o APK fecha o app e o sistema não o
 * reabre: aqui o app tenta voltar sozinho e, como o Android costuma bloquear
 * abrir telas em segundo plano, mostra "atualizado, toque para abrir".
 */
class AppUpdatedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val app = context.applicationContext
        UpdateNotifier.cancelAvailable(app)
        runCatching {
            app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { Log.w("AppUpdatedReceiver", "Não foi possível reabrir o app agora", it) }
        UpdateNotifier.showUpdated(app, UpdateChecker.installedVersion(app))
    }
}

/**
 * Diz se alguma tela do app está na frente. A janela de confirmação da
 * instalação só abre com o app aberto; em segundo plano o Android a bloqueia
 * sem avisar, e a tela de atualização oferece o botão "Continuar".
 */
object AppForeground {
    @Volatile
    private var started = 0

    fun isForeground(): Boolean = started > 0

    val callbacks = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityStarted(activity: Activity) {
            started++
        }

        override fun onActivityStopped(activity: Activity) {
            if (started > 0) started--
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }
}
