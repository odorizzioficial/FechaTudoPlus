package com.bgcontrol.plus.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.bgcontrol.plus.R
import com.bgcontrol.plus.preferences.CancelShortcut
import com.bgcontrol.plus.ui.components.AppTab
import com.bgcontrol.plus.ui.components.GlassCard
import com.bgcontrol.plus.ui.components.accent
import com.bgcontrol.plus.ui.components.bottomBarContentPadding

/** Rótulo de cada atalho, usado aqui e no aviso antes de limpar. */
fun CancelShortcut.labelRes(): Int = when (this) {
    CancelShortcut.VOLUME_BOTH -> R.string.shortcut_volume_both
    CancelShortcut.HOLD_VOLUME_DOWN -> R.string.shortcut_hold_volume_down
    CancelShortcut.HOLD_VOLUME_UP -> R.string.shortcut_hold_volume_up
    CancelShortcut.OFF -> R.string.shortcut_off
}

/**
 * Atalhos: por enquanto só o de emergência para parar a limpeza de cache dos
 * apps selecionados. Fica numa tela própria para caberem outros no futuro.
 */
@Composable
fun ShortcutsScreen(
    cancelShortcut: CancelShortcut,
    onCancelShortcutChange: (CancelShortcut) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cor = AppTab.CACHE.accent()

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = bottomBarContentPadding().calculateBottomPadding()
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = stringResource(R.string.shortcuts_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
        }

        item {
            GlassCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.CleaningServices,
                            contentDescription = null,
                            tint = cor,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.shortcut_cancel_cache_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.shortcut_cancel_cache_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
                    )
                    CancelShortcut.entries.forEach { opcao ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onCancelShortcutChange(opcao) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = opcao == cancelShortcut,
                                onClick = { onCancelShortcutChange(opcao) }
                            )
                            Text(
                                text = stringResource(opcao.labelRes()),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
