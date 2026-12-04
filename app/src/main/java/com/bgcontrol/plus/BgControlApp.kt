package com.bgcontrol.plus

import android.app.Application
import com.bgcontrol.plus.monitor.BlockedAppWatcherService
import com.bgcontrol.plus.monitor.KeepAliveService
import com.bgcontrol.plus.monitor.WatchdogReceiver
import com.bgcontrol.plus.quick.QuickAccessService
import com.bgcontrol.plus.schedule.ScheduleAlarms
import com.bgcontrol.plus.util.DefaultProtectedApps
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class BgControlApp : Application() {

    lateinit var container: AppContainer
        private set

    /** Escopo de vida longa: sobrevive a telas e serviços de curta duração. */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val scope get() = appScope

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Saber se o app está na frente (a confirmação da atualização depende disso).
        registerActivityLifecycleCallbacks(com.bgcontrol.plus.update.AppForeground.callbacks)
        container.shizukuManager.register()

        // Inicia o serviço de persistência imediatamente, antes de qualquer
        // outra coisa. Ele é a âncora que mantém o processo vivo mesmo quando
        // o usuário fecha o aplicativo ou o sistema tenta libertar memória.
        KeepAliveService.start(this)

        // Modo Cão de Guarda: relança os serviços na hora quando a tela liga
        // ou é desbloqueada, sem esperar o alarme de 1 em 1 minuto. A
        // própria checagem interna respeita a preferência do usuário — o
        // registro do receptor continua acontecendo sempre, é só um "ouvinte"
        // até que o momento de agir chegue.
        WatchdogReceiver.registrar(this)

        // Quem encerra aplicativos precisa saber quais estão bloqueados, senão
        // o passo que limpa a tela de recentes libera o pacote logo depois de
        // bloqueá-lo. Este é o único ponto que mantém essa lista em dia, e ele
        // vale para o botão da tela, a bolha, o bloco rápido e o agendamento.
        scope.launch {
            container.repository.blockedApps
                .map { lista ->
                    lista.filter { it.isEnabled }.map { it.packageName }.toSet()
                }
                .collect { container.appMonitor.pacotesBloqueados = it }
        }

        // Correção de instalações antigas: uma versão anterior bloqueava com
        // pm suspend, que impede até a abertura manual do app ("gerenciado
        // pelo app Shell"). Isto desfaz essa suspensão em todo app já
        // bloqueado, uma única vez, sem o usuário precisar desbloquear e
        // bloquear de novo manualmente. Uma única chamada ao shell com todos
        // os pacotes juntos, em vez de uma chamada por app — no aparelho de
        // quem tem uma lista grande de bloqueados isso evitava dezenas de
        // idas ao processo do Shizuku só na abertura do app.
        scope.launch {
            val bloqueados = container.repository.enabledBlockedApps()
            if (bloqueados.isNotEmpty() && container.appMonitor.shizukuReady()) {
                val comando = bloqueados.joinToString("; ") { app ->
                    "pm unsuspend --user 0 ${app.packageName} 2>/dev/null || true"
                }
                container.appMonitor.execPrivileged(comando)
            }
        }

        scope.launch {
            val settings = container.settingsRepository.settings.first()
            // Primeira execução: protege os aplicativos padrão do aparelho para
            // que "Fechar Tudo" nunca derrube tela inicial, discador, teclado etc.
            if (!settings.defaultsSeeded) {
                val padroes = DefaultProtectedApps.detect(this@BgControlApp)
                if (padroes.isNotEmpty()) container.repository.addRestricted(padroes)
                container.settingsRepository.setDefaultsSeeded(true)
            }

            // Os alarmes vivem no sistema, não no app: reancorá-los na abertura
            // cobre o caso de o processo ter sido morto entre uma execução e outra.
            container.scheduleRepository.allGroups().forEach {
                ScheduleAlarms.reschedule(this@BgControlApp, it)
            }

            // Notificação fixa e bolha voltam a subir após reiniciar o processo.
            if (settings.persistentNotification || settings.bubbleEnabled) {
                QuickAccessService.sincronizar(this@BgControlApp, true)
            }

            if (settings.blockerServiceEnabled &&
                container.repository.enabledBlockedApps().isNotEmpty()
            ) {
                BlockedAppWatcherService.start(this@BgControlApp)
            }
        }
    }

    override fun onTerminate() {
        container.shizukuManager.unregister()
        container.shizukuManager.unbind()
        super.onTerminate()
    }
}
