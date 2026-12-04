package com.bgcontrol.plus.data.repository

import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Process
import android.os.storage.StorageManager
import android.util.Log
import com.bgcontrol.plus.MainActivity
import com.bgcontrol.plus.cache.CacheAccessibilityService
import com.bgcontrol.plus.cache.SettingsTexts
import com.bgcontrol.plus.model.AppCacheInfo
import com.bgcontrol.plus.preferences.SettingsRepository
import com.bgcontrol.plus.shizuku.ShellResult
import com.bgcontrol.plus.shizuku.ShizukuManager
import com.bgcontrol.plus.util.PackageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

private const val TAG = "CacheRepository"

/** Como terminou uma limpeza dos apps selecionados. */
sealed class CacheCleanOutcome {
    data class Done(val attempted: Int, val failed: Int) : CacheCleanOutcome()
    object NoShizuku : CacheCleanOutcome()
    /** O serviço de acessibilidade não conectou a tempo. */
    object AccessibilityUnavailable : CacheCleanOutcome()
}

/**
 * Mede e limpa o cache dos aplicativos.
 *
 * Tamanho: StorageStatsManager.queryStatsForPackage — exatamente a mesma
 * consulta que a tela de armazenamento do app nas Configurações faz, por isso
 * os números batem (desde que formatados com Formatter.formatFileSize, como lá).
 *
 * Limpar tudo: `pm trim-caches`, que pede ao sistema para esvaziar o cache de
 * todos os apps. Funciona pelo Shizuku em qualquer versão.
 *
 * Limpar só alguns: o Android não deixa o shell fazer isso. `pm clear
 * --cache-only` é ignorado em silêncio para o UID shell e nunca termina (era o
 * que travava a 1.9.9 de teste). Então abrimos a tela de informações de cada
 * app e o [CacheAccessibilityService] toca em Armazenamento → Limpar cache, do
 * mesmo jeito que o usuário faria. O Shizuku liga o serviço antes e devolve a
 * configuração de acessibilidade como estava no fim.
 *
 * Toda chamada ao Shizuku aqui tem prazo: se o sistema não responder, a tela
 * segue em frente em vez de ficar presa em "Limpando".
 */
class CacheRepository(
    private val context: Context,
    private val shizuku: ShizukuManager,
    private val settingsRepository: SettingsRepository
) {

    private val storageStats: StorageStatsManager? =
        context.getSystemService(StorageStatsManager::class.java)

    fun hasUsageAccess(): Boolean = PackageUtils.hasUsageStatsPermission(context)

    fun shizukuReady(): Boolean = shizuku.isReady

    /** Dá para limpar os selecionados: pelo Shizuku ou com o serviço ligado na mão. */
    fun canCleanSelected(): Boolean =
        shizuku.isReady || CacheAccessibilityService.instance != null

    /** Todos os aplicativos instalados, com o cache medido (em paralelo, é bem mais rápido). */
    suspend fun loadApps(): List<AppCacheInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val instalados = pm.getInstalledApplications(0)
        coroutineScope {
            instalados.chunked(MEDIR_POR_TAREFA).map { grupo ->
                async {
                    grupo.map { info ->
                        AppCacheInfo(
                            packageName = info.packageName,
                            appName = runCatching { pm.getApplicationLabel(info).toString() }
                                .getOrDefault(info.packageName),
                            isSystem = info.flags and ApplicationInfo.FLAG_SYSTEM != 0,
                            cacheBytes = measure(info.packageName, info.storageUuid)
                        )
                    }
                }
            }.awaitAll().flatten()
        }
    }

    /** Mede de novo só os pacotes indicados. */
    suspend fun remeasure(packages: Collection<String>): Map<String, Long?> =
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            packages.associateWith { pacote ->
                val uuid = runCatching { pm.getApplicationInfo(pacote, 0).storageUuid }.getOrNull()
                measure(pacote, uuid)
            }
        }

    private fun measure(packageName: String, uuid: UUID?): Long? {
        val stats = storageStats ?: return null
        return try {
            stats.queryStatsForPackage(
                uuid ?: StorageManager.UUID_DEFAULT,
                packageName,
                Process.myUserHandle()
            ).cacheBytes
        } catch (t: Throwable) {
            // Sem acesso de uso, ou o app foi removido nesse meio-tempo.
            null
        }
    }

    /** Pede ao sistema para apagar o cache de todos os apps de uma vez. */
    suspend fun trimAll(): Boolean {
        if (!shizuku.isReady) return false
        val r = sh("pm trim-caches 999999999999999", PRAZO_TRIM_MS) ?: return false
        return r.isSuccess
    }

    /**
     * Limpa o cache dos apps indicados (pacote → nome), um por um, pela tela das
     * Configurações. Para assim que a coroutine é cancelada — pelo botão
     * flutuante Parar, pelo atalho dos botões de volume ou pelo Parar do app,
     * todos chegam em [onStopRequested]. A acessibilidade é sempre devolvida
     * como estava.
     */
    suspend fun clearSelected(
        apps: List<Pair<String, String>>,
        onProgress: (done: Int, total: Int) -> Unit,
        onStopRequested: () -> Unit
    ): CacheCleanOutcome = withContext(Dispatchers.Main) {
        // Dois jeitos de rodar: com o Shizuku, que liga a acessibilidade só
        // durante a limpeza; ou sem ele, se o usuário já ligou o serviço na
        // mão (passo opcional do onboarding).
        val comShizuku = shizuku.isReady
        if (!comShizuku && CacheAccessibilityService.instance == null) {
            return@withContext CacheCleanOutcome.AccessibilityUnavailable
        }
        val validos = apps.filter { VALID_PACKAGE.matches(it.first) }
        if (validos.isEmpty()) return@withContext CacheCleanOutcome.Done(0, 0)

        val textos = withContext(Dispatchers.IO) { SettingsTexts.load(context) }
        val anterior = if (comShizuku) {
            ligarAcessibilidade() ?: return@withContext CacheCleanOutcome.NoShizuku
        } else {
            null
        }

        var servicoAtivo: CacheAccessibilityService? = null
        try {
            val servico = esperarServico()
                ?: return@withContext CacheCleanOutcome.AccessibilityUnavailable
            servicoAtivo = servico
            servico.shortcut = settingsRepository.settings.first().cancelShortcut
            servico.onStopRequested = onStopRequested
            servico.showStopOverlay()
            servico.updateStopOverlay(0, validos.size)

            var falhas = 0
            var falhasSeguidas = 0
            var feitos = 0
            onProgress(0, validos.size)
            for ((pacote, nome) in validos) {
                ensureActive()
                val abriu = if (comShizuku) {
                    sh(
                        "am start -W -a android.settings.APPLICATION_DETAILS_SETTINGS " +
                            "-d package:$pacote -f 0x10008000",
                        PRAZO_ABRIR_MS
                    ) != null
                } else {
                    servico.openAppDetails(pacote)
                }
                val ok = abriu && (
                    withTimeoutOrNull(PRAZO_POR_APP_MS) {
                        servico.clearOpenAppInfo(textos, nome)
                    } ?: false
                )
                if (ok) falhasSeguidas = 0 else { falhas++; falhasSeguidas++ }
                feitos++
                onProgress(feitos, validos.size)
                servico.updateStopOverlay(feitos, validos.size)
                // Três seguidas sem achar a tela: o usuário saiu das
                // Configurações ou a fabricante mudou os textos. Parar é melhor
                // do que seguir abrindo telas à toa.
                if (falhasSeguidas >= 3) {
                    falhas += validos.size - feitos
                    break
                }
            }
            CacheCleanOutcome.Done(validos.size, falhas)
        } finally {
            withContext(NonCancellable) {
                servicoAtivo?.onStopRequested = null
                servicoAtivo?.hideStopOverlay()
                if (anterior != null) restaurarAcessibilidade(anterior)
                if (comShizuku) voltarParaOApp() else servicoAtivo?.openOwnApp()
            }
        }
    }

    // ---- Acessibilidade -------------------------------------------------

    /** Como a acessibilidade estava antes, para devolver igualzinho. */
    private data class EstadoAcessibilidade(
        val servicos: String?,
        val ativada: String?,
        val adicionamos: Boolean
    )

    private val componente: String
        get() = "${context.packageName}/${CacheAccessibilityService::class.java.name}"

    private suspend fun ligarAcessibilidade(): EstadoAcessibilidade? {
        val servicos = lerSecure("enabled_accessibility_services")
        val ativada = lerSecure("accessibility_enabled")
        val lista = servicos.orEmpty().split(':').filter { it.isNotBlank() }
        val jaEsta = lista.any { it.equals(componente, ignoreCase = true) }
        if (!jaEsta) {
            val nova = (lista + componente).joinToString(":")
            sh("settings put secure enabled_accessibility_services '$nova'", PRAZO_CURTO_MS)
                ?: return null
        }
        sh("settings put secure accessibility_enabled 1", PRAZO_CURTO_MS) ?: return null
        return EstadoAcessibilidade(servicos, ativada, adicionamos = !jaEsta)
    }

    private suspend fun restaurarAcessibilidade(estado: EstadoAcessibilidade) {
        if (estado.adicionamos) {
            val cmd = if (estado.servicos.isNullOrBlank()) {
                "settings delete secure enabled_accessibility_services"
            } else {
                "settings put secure enabled_accessibility_services '${estado.servicos}'"
            }
            sh(cmd, PRAZO_CURTO_MS)
        }
        val cmdAtivada = if (estado.ativada.isNullOrBlank()) {
            "settings delete secure accessibility_enabled"
        } else {
            "settings put secure accessibility_enabled ${estado.ativada}"
        }
        sh(cmdAtivada, PRAZO_CURTO_MS)
    }

    private suspend fun esperarServico(): CacheAccessibilityService? =
        withTimeoutOrNull(PRAZO_SERVICO_MS) {
            while (CacheAccessibilityService.instance == null) delay(100)
            CacheAccessibilityService.instance
        }

    private suspend fun lerSecure(chave: String): String? {
        val r = sh("settings get secure $chave", PRAZO_CURTO_MS) ?: return null
        val valor = r.output.trim()
        return if (valor.isEmpty() || valor == "null") null else valor
    }

    private suspend fun voltarParaOApp() {
        // NEW_TASK | SINGLE_TOP: traz a tela que já estava aberta de volta.
        sh(
            "am start -n ${context.packageName}/${MainActivity::class.java.name} -f 0x30000000",
            PRAZO_CURTO_MS
        )
    }

    /** Executa pelo Shizuku com prazo; null se falhou ou demorou demais. */
    private suspend fun sh(cmd: String, prazoMs: Long): ShellResult? =
        withTimeoutOrNull(prazoMs) { shizuku.exec(cmd) }.also {
            if (it == null) Log.w(TAG, "Sem resposta: $cmd")
        }

    private companion object {
        val VALID_PACKAGE = Regex("^[A-Za-z0-9._]+$")
        const val MEDIR_POR_TAREFA = 40
        const val PRAZO_CURTO_MS = 5_000L
        const val PRAZO_ABRIR_MS = 8_000L
        const val PRAZO_POR_APP_MS = 15_000L
        const val PRAZO_SERVICO_MS = 6_000L
        const val PRAZO_TRIM_MS = 60_000L
    }
}
