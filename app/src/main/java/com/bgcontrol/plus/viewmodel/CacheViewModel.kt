package com.bgcontrol.plus.viewmodel

import android.app.Application
import android.content.Intent
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bgcontrol.plus.data.repository.CacheCleanOutcome
import com.bgcontrol.plus.data.repository.CacheRepository
import com.bgcontrol.plus.model.AppCacheInfo
import com.bgcontrol.plus.monitor.AppMonitor
import com.bgcontrol.plus.preferences.CancelShortcut
import com.bgcontrol.plus.preferences.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CacheProgress(val done: Int, val total: Int)

data class CacheUiState(
    val apps: List<AppCacheInfo> = emptyList(),
    /** Já filtrada e ordenada: calculada uma vez por mudança, não a cada desenho. */
    val visibleApps: List<AppCacheInfo> = emptyList(),
    val isLoading: Boolean = true,
    val hasUsageAccess: Boolean = true,
    /** Apps do sistema escondidos por padrão — só aparecem se o usuário pedir. */
    val includeSystem: Boolean = false,
    val query: String = "",
    val selected: Set<String> = emptySet(),
    val progress: CacheProgress? = null,
    /** Qual limpeza está rodando: só a dos selecionados pode ser parada. */
    val cleaningSelected: Boolean = false,
    val cancelShortcut: CancelShortcut = CancelShortcut.VOLUME_BOTH,
    /** "Limpar tudo" só funciona pelo Shizuku. */
    val shizukuReady: Boolean = false,
    val message: CacheMessage? = null
) {
    val totalBytes: Long get() = visibleApps.sumOf { it.cacheBytes ?: 0L }

    val selectedBytes: Long
        get() = apps.filter { it.packageName in selected }.sumOf { it.cacheBytes ?: 0L }

    val isCleaning: Boolean get() = progress != null

    /** Todos os visíveis estão marcados? Decide se o botão marca ou desmarca. */
    val allVisibleSelected: Boolean
        get() = visibleApps.isNotEmpty() && visibleApps.all { it.packageName in selected }
}

sealed class CacheMessage {
    /** Quanto o cache medido caiu de fato, comparando antes e depois. */
    data class Freed(val bytes: Long, val apps: Int) : CacheMessage()
    object NothingFreed : CacheMessage()
    object NoShizuku : CacheMessage()
    object AccessibilityFailed : CacheMessage()
    data class SomeFailed(val failed: Int) : CacheMessage()
    object Stopped : CacheMessage()
    /** Tocou no "Limpar tudo" bloqueado por falta do Shizuku. */
    object CleanAllNeedsShizuku : CacheMessage()
    /** Tocou no "Limpar tudo" com apps marcados. */
    object CleanAllUnselectFirst : CacheMessage()
}

class CacheViewModel(
    application: Application,
    private val repository: CacheRepository,
    private val monitor: AppMonitor,
    settingsRepository: SettingsRepository
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(CacheUiState())
    val uiState: StateFlow<CacheUiState> = _uiState.asStateFlow()

    init {
        // O aviso antes de limpar mostra o atalho que está valendo agora.
        viewModelScope.launch {
            settingsRepository.settings.collect { ajustes ->
                _uiState.update { it.copy(cancelShortcut = ajustes.cancelShortcut) }
            }
        }
    }

    private var medicao: Job? = null
    private var limpeza: Job? = null

    /**
     * Mede tudo de novo. Chamado ao abrir a aba e ao voltar para o app, para os
     * números baterem com as Configurações naquele momento. A lista atual
     * continua na tela enquanto mede — e a seleção não é perdida.
     */
    fun refresh() {
        if (_uiState.value.isCleaning) return
        medicao?.cancel()
        medicao = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            var acesso = repository.hasUsageAccess()
            if (!acesso && repository.shizukuReady()) {
                monitor.concederPermissoesEssenciais(getApplication<Application>().packageName)
                acesso = repository.hasUsageAccess()
            }
            val apps = repository.loadApps()
            _uiState.update { estado ->
                val pacotes = apps.mapTo(HashSet()) { it.packageName }
                estado.copy(
                    apps = apps,
                    isLoading = false,
                    hasUsageAccess = acesso,
                    shizukuReady = repository.shizukuReady(),
                    selected = estado.selected.filterTo(HashSet()) { it in pacotes }
                ).recalcular()
            }
        }
    }

    fun onQueryChange(query: String) {
        _uiState.update { it.copy(query = query).recalcular() }
    }

    fun toggleSystemApps() {
        _uiState.update { estado ->
            val incluir = !estado.includeSystem
            val sistema = estado.apps.filter { it.isSystem }.mapTo(HashSet()) { it.packageName }
            estado.copy(
                includeSystem = incluir,
                // Ao esconder os do sistema, eles saem da seleção também.
                selected = if (incluir) estado.selected else estado.selected - sistema
            ).recalcular()
        }
    }

    fun toggle(packageName: String) {
        _uiState.update { estado ->
            if (estado.isCleaning) return@update estado
            val atual = estado.selected
            estado.copy(
                selected = if (packageName in atual) atual - packageName else atual + packageName
            )
        }
    }

    /** Marca todos os que estão na lista agora; se já estavam, desmarca todos. */
    fun toggleSelectAll() {
        _uiState.update { estado ->
            if (estado.isCleaning) return@update estado
            val visiveis = estado.visibleApps.mapTo(HashSet()) { it.packageName }
            estado.copy(
                selected = if (estado.allVisibleSelected) {
                    estado.selected - visiveis
                } else {
                    estado.selected + visiveis
                }
            )
        }
    }

    /** Explica por que o "Limpar tudo" está bloqueado. */
    fun explainCleanAllBlocked() {
        _uiState.update { estado ->
            estado.copy(
                message = if (estado.selected.isNotEmpty()) {
                    CacheMessage.CleanAllUnselectFirst
                } else {
                    CacheMessage.CleanAllNeedsShizuku
                }
            )
        }
    }

    /** Confere o Shizuku de novo (o usuário pode ter ligado e voltado). */
    fun refreshShizuku() {
        _uiState.update { it.copy(shizukuReady = repository.shizukuReady()) }
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null) }
    }

    /** Limpa os marcados, um por um, pela tela das Configurações. */
    fun cleanSelected() {
        val estado = _uiState.value
        if (estado.isCleaning || estado.selected.isEmpty()) return
        val alvos = estado.apps
            .filter { it.packageName in estado.selected }
            // Do maior para o menor: se o usuário parar no meio, o grosso já saiu.
            .sortedByDescending { it.cacheBytes ?: 0L }
            .map { it.packageName to it.appName }
        if (!repository.canCleanSelected()) {
            _uiState.update { it.copy(message = CacheMessage.AccessibilityFailed) }
            return
        }
        executar(alvos.map { it.first }, selecionados = true) {
            val r = repository.clearSelected(
                apps = alvos,
                onProgress = { feitos, total -> progresso(feitos, total) },
                onStopRequested = { stop() }
            )
            when (r) {
                CacheCleanOutcome.NoShizuku -> CacheMessage.NoShizuku
                CacheCleanOutcome.AccessibilityUnavailable -> CacheMessage.AccessibilityFailed
                is CacheCleanOutcome.Done -> if (r.failed > 0) CacheMessage.SomeFailed(r.failed) else null
            }
        }
    }

    /** Todos os apps instalados, de uma vez, pelo próprio sistema. */
    fun cleanAll() {
        if (_uiState.value.isCleaning) return
        val pacotes = _uiState.value.apps.map { it.packageName }
        executar(pacotes, selecionados = false) {
            progresso(0, 1)
            val ok = repository.trimAll()
            progresso(1, 1)
            if (ok) null else CacheMessage.NoShizuku
        }
    }

    /** Interrompe a limpeza dos selecionados depois do app atual. */
    fun stop() {
        limpeza?.cancel()
    }

    /**
     * Roda uma limpeza e, no fim, mede de novo e mostra quanto saiu de
     * verdade. [acao] devolve uma mensagem de erro, ou null se correu bem.
     * Nada aqui pode deixar a tela presa em "Limpando": o progresso é zerado
     * em qualquer saída, inclusive erro e cancelamento.
     */
    private fun executar(
        pacotes: List<String>,
        selecionados: Boolean,
        acao: suspend () -> CacheMessage?
    ) {
        if (!selecionados && !repository.shizukuReady()) {
            _uiState.update { it.copy(message = CacheMessage.NoShizuku) }
            return
        }
        medicao?.cancel()
        val antes = _uiState.value.apps.associate { it.packageName to (it.cacheBytes ?: 0L) }
        // Já entra em "limpando" agora, para um segundo toque não começar outra.
        progresso(0, pacotes.size.coerceAtLeast(1))
        _uiState.update { it.copy(cleaningSelected = selecionados) }
        limpeza = viewModelScope.launch {
            var erro: CacheMessage? = null
            var parado = false
            try {
                erro = acao()
            } catch (e: CancellationException) {
                parado = true
            } catch (t: Throwable) {
                erro = CacheMessage.NoShizuku
            }

            // A medição final roda mesmo depois do Parar, num job novo.
            viewModelScope.launch {
                val depois = repository.remeasure(pacotes)
                val liberado = pacotes.sumOf { p ->
                    val a = antes[p] ?: 0L
                    (a - (depois[p] ?: a)).coerceAtLeast(0L)
                }
                val appsLimpos = pacotes.count { p ->
                    val a = antes[p] ?: 0L
                    (depois[p] ?: a) < a
                }
                _uiState.update { estado ->
                    estado.copy(
                        apps = estado.apps.map { app ->
                            if (depois.containsKey(app.packageName)) {
                                app.copy(cacheBytes = depois[app.packageName])
                            } else {
                                app
                            }
                        },
                        selected = emptySet(),
                        progress = null,
                        cleaningSelected = false,
                        message = when {
                            erro != null -> erro
                            parado && liberado <= 0 -> CacheMessage.Stopped
                            liberado > 0 -> CacheMessage.Freed(liberado, appsLimpos)
                            else -> CacheMessage.NothingFreed
                        }
                    ).recalcular()
                }
            }
        }
    }

    private fun progresso(feitos: Int, total: Int) {
        _uiState.update { it.copy(progress = CacheProgress(feitos, total)) }
    }

    fun usageAccessIntent(): Intent =
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Filtro + ordem: maior cache primeiro; os que não deu para medir vão para o fim. */
    private fun CacheUiState.recalcular(): CacheUiState = copy(
        visibleApps = apps
            .asSequence()
            .filter { includeSystem || !it.isSystem }
            .filter {
                query.isBlank() ||
                    it.appName.contains(query, ignoreCase = true) ||
                    it.packageName.contains(query, ignoreCase = true)
            }
            .sortedWith(
                compareByDescending<AppCacheInfo> { it.cacheBytes ?: -1L }
                    .thenBy { it.appName.lowercase() }
            )
            .toList()
    )
}
