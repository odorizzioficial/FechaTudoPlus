package com.bgcontrol.plus.ui.screens

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bgcontrol.plus.R
import com.bgcontrol.plus.ui.components.isNeonLayout
import com.bgcontrol.plus.model.AppCacheInfo
import com.bgcontrol.plus.preferences.CancelShortcut
import com.bgcontrol.plus.ui.components.ActionPill
import com.bgcontrol.plus.ui.components.AppIconWithBadge
import com.bgcontrol.plus.ui.components.AppTab
import com.bgcontrol.plus.ui.components.GlassActionButton
import com.bgcontrol.plus.ui.components.GlassCard
import com.bgcontrol.plus.ui.components.ScreenHeader
import com.bgcontrol.plus.ui.components.accent
import com.bgcontrol.plus.ui.components.bottomBarContentPadding
import com.bgcontrol.plus.ui.theme.glassContainerColor
import com.bgcontrol.plus.viewmodel.AppViewModelFactories
import com.bgcontrol.plus.viewmodel.CacheMessage
import com.bgcontrol.plus.viewmodel.CacheViewModel

/**
 * Limpeza de cache: todos os apps instalados com o cache de cada um, do maior
 * para o menor. Tocar num app marca/desmarca; o botão de baixo limpa os
 * marcados ou, sem nenhum marcado, todos de uma vez.
 *
 * Só o cache é apagado — logins, conversas e configurações dos apps ficam.
 */
@Composable
fun CacheScreen(
    modifier: Modifier = Modifier,
    onMessage: (String) -> Unit = {},
    viewModel: CacheViewModel = viewModel(factory = AppViewModelFactories.cache)
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val cor = AppTab.CACHE.accent()
    var confirmarTudo by remember { mutableStateOf(false) }

    val msgSemShizuku = stringResource(R.string.cache_shizuku_required)
    val msgNada = stringResource(R.string.cache_nothing_freed)
    val msgAcessibilidade = stringResource(R.string.cache_accessibility_failed)
    val msgParado = stringResource(R.string.cache_stopped)
    var confirmarSelecionados by remember { mutableStateOf(false) }

    // Mede ao abrir e toda vez que o app volta para a frente (por exemplo,
    // depois de olhar as Configurações), para os números baterem na hora.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshShizuku()
        viewModel.refresh()
    }

    LaunchedEffect(state.message) {
        val msg = state.message ?: return@LaunchedEffect
        onMessage(
            when (msg) {
                is CacheMessage.Freed -> context.getString(
                    R.string.cache_freed,
                    Formatter.formatFileSize(context, msg.bytes),
                    msg.apps
                )
                CacheMessage.NothingFreed -> msgNada
                CacheMessage.NoShizuku -> msgSemShizuku
                CacheMessage.AccessibilityFailed -> msgAcessibilidade
                CacheMessage.Stopped -> msgParado
                CacheMessage.CleanAllNeedsShizuku -> context.getString(R.string.cache_all_needs_shizuku)
                CacheMessage.CleanAllUnselectFirst -> context.getString(R.string.cache_all_unselect_first)
                is CacheMessage.SomeFailed -> context.getString(R.string.cache_some_failed, msg.failed)
            }
        )
        viewModel.clearMessage()
    }

    val visiveis = state.visibleApps

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ScreenHeader(
                    title = stringResource(R.string.tab_cache),
                    subtitle = null,
                    contentPadding = PaddingValues(bottom = 0.dp)
                )

                ResumoCache(
                    state = state,
                    cor = cor,
                    onRefresh = viewModel::refresh
                )

                if (!state.isLoading && !state.hasUsageAccess) {
                    LimitationCard(
                        text = stringResource(R.string.cache_usage_access_needed),
                        actionLabel = stringResource(R.string.grant_usage_access),
                        onAction = {
                            runCatching { context.startActivity(viewModel.usageAccessIntent()) }
                        }
                    )
                }

                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::onQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.search_apps)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    shape = MaterialTheme.shapes.small
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ActionPill(
                        text = stringResource(R.string.system_apps_button),
                        icon = Icons.Rounded.Android,
                        color = if (state.includeSystem) cor else MaterialTheme.colorScheme.onSurfaceVariant,
                        contentDescription = stringResource(
                            if (state.includeSystem) R.string.hide_system_apps else R.string.show_system_apps
                        ),
                        onClick = viewModel::toggleSystemApps
                    )
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        onClick = viewModel::toggleSelectAll,
                        enabled = !state.isCleaning && visiveis.isNotEmpty()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DoneAll,
                            contentDescription = null,
                            tint = cor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(
                                if (state.allVisibleSelected) R.string.cache_unselect_all
                                else R.string.cache_select_all
                            ),
                            color = cor,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when {
                    state.isLoading && state.apps.isEmpty() -> Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = bottomBarContentPadding().calculateBottomPadding()),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = cor)
                        Text(
                            text = stringResource(R.string.cache_measuring),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 12.dp)
                        )
                    }

                    visiveis.isEmpty() -> Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = bottomBarContentPadding().calculateBottomPadding()),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(R.string.cache_empty),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                    }

                    else -> LazyColumn(
                        contentPadding = PaddingValues(
                            start = 16.dp, end = 16.dp, top = 4.dp,
                            // Espaço para o botão de limpar e a barra flutuante.
                            bottom = bottomBarContentPadding().calculateBottomPadding() + 140.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(visiveis, key = { it.packageName }) { app ->
                            CacheRow(
                                app = app,
                                checked = app.packageName in state.selected,
                                onToggle = { viewModel.toggle(app.packageName) }
                            )
                        }
                    }
                }
            }
        }

        // Dois botões separados: "Limpar tudo" é na hora, pelo Shizuku; o dos
        // selecionados só aparece com algo marcado e usa a acessibilidade.
        // Durante a limpeza dos selecionados, vira um único "Parar".
        // Neon: botões centralizados e o "Limpar Tudo" mostrando o total.
        val neon = isNeonLayout()
        Column(
            modifier = Modifier
                .align(if (neon) Alignment.BottomCenter else Alignment.BottomEnd)
                .padding(
                    end = if (neon) 0.dp else 20.dp,
                    bottom = bottomBarContentPadding().calculateBottomPadding()
                ),
            horizontalAlignment = if (neon) Alignment.CenterHorizontally else Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when {
                state.isCleaning && state.cleaningSelected -> GlassActionButton(
                    text = stringResource(R.string.cache_stop),
                    icon = Icons.Rounded.Stop,
                    tint = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.error,
                    onClick = viewModel::stop
                )

                else -> {
                    if (state.selected.isNotEmpty()) {
                        GlassActionButton(
                            text = stringResource(
                                R.string.cache_clean_selected,
                                state.selected.size,
                                Formatter.formatFileSize(context, state.selectedBytes)
                            ),
                            icon = Icons.Rounded.Checklist,
                            tint = cor,
                            contentColor = cor,
                            enabled = !state.isCleaning,
                            onClick = { confirmarSelecionados = true }
                        )
                    }
                    GlassActionButton(
                        text = if (neon && state.totalBytes > 0L) {
                            stringResource(
                                R.string.cache_clean_all_size,
                                Formatter.formatFileSize(context, state.apps.sumOf { it.cacheBytes ?: 0L })
                            )
                        } else {
                            stringResource(R.string.cache_clean_all)
                        },
                        icon = Icons.Rounded.CleaningServices,
                        tint = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.primary,
                        // Bloqueado com apps marcados (aí vale o "Limpar
                        // selecionados") e sem o Shizuku, que é quem limpa tudo.
                        enabled = !state.isCleaning && state.apps.isNotEmpty() &&
                            state.selected.isEmpty() && state.shizukuReady,
                        onDisabledClick = {
                            if (!state.isCleaning) viewModel.explainCleanAllBlocked()
                        },
                        onClick = { confirmarTudo = true }
                    )
                }
            }
        }
    }

    if (confirmarSelecionados) {
        AlertDialog(
            onDismissRequest = { confirmarSelecionados = false },
            containerColor = glassContainerColor(),
            title = { Text(stringResource(R.string.cache_clean_selected_title, state.selected.size)) },
            text = {
                val atalho = state.cancelShortcut
                Text(
                    stringResource(R.string.cache_clean_selected_body) + "\n\n" +
                        if (atalho == CancelShortcut.OFF) {
                            stringResource(R.string.cache_stop_hint_button)
                        } else {
                            stringResource(R.string.cache_stop_hint, stringResource(atalho.labelRes()))
                        }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmarSelecionados = false
                    viewModel.cleanSelected()
                }) { Text(stringResource(R.string.cache_start)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmarSelecionados = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (confirmarTudo) {
        AlertDialog(
            onDismissRequest = { confirmarTudo = false },
            containerColor = glassContainerColor(),
            title = { Text(stringResource(R.string.cache_clean_all_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.cache_clean_all_body,
                        Formatter.formatFileSize(
                            context,
                            state.apps.sumOf { it.cacheBytes ?: 0L }
                        )
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmarTudo = false
                    viewModel.cleanAll()
                }) { Text(stringResource(R.string.cache_clean_all)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmarTudo = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

/** Total de cache, quantos apps e o progresso enquanto limpa. */
@Composable
private fun ResumoCache(
    state: com.bgcontrol.plus.viewmodel.CacheUiState,
    cor: Color,
    onRefresh: () -> Unit
) {
    val context = LocalContext.current
    GlassCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.CleaningServices,
                    contentDescription = null,
                    tint = cor,
                    modifier = Modifier.size(20.dp)
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 10.dp)
                ) {
                    Text(
                        text = if (state.isLoading && state.apps.isEmpty()) {
                            stringResource(R.string.not_available)
                        } else {
                            Formatter.formatFileSize(context, state.totalBytes)
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.cache_summary, state.visibleApps.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (state.isLoading && state.apps.isNotEmpty()) {
                    CircularProgressIndicator(
                        color = cor,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    IconButton(onClick = onRefresh, enabled = !state.isCleaning) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.cache_refresh),
                            tint = cor
                        )
                    }
                }
            }

            state.progress?.let { progresso ->
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = {
                        if (progresso.total == 0) 1f
                        else progresso.done.toFloat() / progresso.total
                    },
                    color = cor,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = stringResource(R.string.cache_cleaning, progresso.done, progresso.total),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
            } ?: run {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.cache_how_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CacheRow(
    app: AppCacheInfo,
    checked: Boolean,
    onToggle: () -> Unit
) {
    val context = LocalContext.current
    // O toque vai no cartão inteiro (como nas outras listas do app). A caixa
    // de seleção só mostra o estado: ter dois alvos de toque na mesma linha
    // fazia o toque ora marcar, ora não.
    GlassCard(
        tint = if (checked) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            com.bgcontrol.plus.ui.theme.glassPanelTint()
        },
        onClick = onToggle
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AppIconWithBadge(packageName = app.packageName, size = 40.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.appName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = app.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = app.cacheBytes?.let { Formatter.formatFileSize(context, it) }
                    ?: stringResource(R.string.not_available),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Checkbox(checked = checked, onCheckedChange = null)
        }
    }
}
