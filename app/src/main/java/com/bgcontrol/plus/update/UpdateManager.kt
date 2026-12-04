package com.bgcontrol.plus.update

import android.content.Context
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Preferências da atualização (fora do DataStore principal: são só quatro valores). */
class UpdatePrefs(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("updates", Context.MODE_PRIVATE)

    /** Procurar sozinho ao abrir o app (no máximo a cada 12 horas). */
    var autoCheck: Boolean
        get() = prefs.getBoolean("auto_check", true)
        set(v) = prefs.edit().putBoolean("auto_check", v).apply()

    /** Avisar por notificação quando sair versão nova. */
    var notify: Boolean
        get() = prefs.getBoolean("notify", true)
        set(v) = prefs.edit().putBoolean("notify", v).apply()

    var lastCheck: Long
        get() = prefs.getLong("last_check", 0L)
        set(v) = prefs.edit().putLong("last_check", v).apply()

    var notifiedVersion: String
        get() = prefs.getString("notified_version", "").orEmpty()
        set(v) = prefs.edit().putString("notified_version", v).apply()
}

data class UpdateUiState(
    val checking: Boolean = false,
    val available: UpdateInfo? = null,
    val upToDate: Boolean = false,
    val error: UpdateError? = null
)

/** Pedido para abrir a tela de atualização (toque na notificação). */
object UpdateNav {
    const val EXTRA_ABRIR_ATUALIZACAO = "com.bgcontrol.plus.ABRIR_ATUALIZACAO"
    val abrir = MutableStateFlow(false)
}

/** Estado da atualização, compartilhado entre a tela e a verificação automática. */
object UpdateManager {

    private const val INTERVALO_MS = 12L * 60 * 60 * 1000
    private const val ESPERA_AO_ABRIR_MS = 4_000L

    private val _state = MutableStateFlow(UpdateUiState())
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    /** Ao abrir o app: procura em silêncio, no máximo a cada 12 horas. */
    suspend fun autoCheck(context: Context) {
        val prefs = UpdatePrefs(context)
        if (!prefs.autoCheck) return
        if (System.currentTimeMillis() - prefs.lastCheck < INTERVALO_MS) return
        delay(ESPERA_AO_ABRIR_MS)
        check(context, manual = false)
    }

    /**
     * Na verificação manual qualquer resultado aparece na tela; na automática
     * só aparece versão nova (falta de internet não incomoda).
     */
    suspend fun check(context: Context, manual: Boolean) {
        if (_state.value.checking) return
        _state.update { it.copy(checking = true, error = null, upToDate = false) }
        val result = UpdateChecker.check(context)
        val offline = result is UpdateResult.Failure && result.error == UpdateError.NETWORK
        if (!offline) UpdatePrefs(context).lastCheck = System.currentTimeMillis()
        if (!manual && result is UpdateResult.Available) UpdateNotifier.notifyOnce(context, result.info)
        _state.update { s ->
            when (result) {
                is UpdateResult.Available -> s.copy(checking = false, available = result.info, upToDate = false)
                UpdateResult.UpToDate -> s.copy(checking = false, available = null, upToDate = manual)
                is UpdateResult.Failure -> s.copy(checking = false, error = if (manual) result.error else null)
            }
        }
    }
}
