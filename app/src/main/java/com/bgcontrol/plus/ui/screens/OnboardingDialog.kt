package com.bgcontrol.plus.ui.screens

import com.bgcontrol.plus.ui.theme.Palette
import com.bgcontrol.plus.ui.theme.LocalDarkTheme
import androidx.compose.foundation.border
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Adb
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.bgcontrol.plus.R
import com.bgcontrol.plus.shizuku.ShizukuState
import com.bgcontrol.plus.ui.theme.glassContainerColor
import com.bgcontrol.plus.viewmodel.AppViewModelFactories
import com.bgcontrol.plus.viewmodel.SettingsViewModel

/**
 * Primeira abertura: apresenta as quatro autorizações de que o app depende.
 *
 * Assim que o Shizuku fica pronto, as demais (notificações, sobrepor outros
 * apps, acesso de uso e a exceção de bateria) são concedidas sozinhas via
 * shell — o mesmo poder que um cabo USB e `adb shell` dariam. Só a
 * autorização do Shizuku em si continua manual, feita no próprio app dele;
 * não tem como pular essa primeira etapa.
 */
@Composable
fun OnboardingDialog(
    onFinish: () -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = AppViewModelFactories.settings)
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // Ao voltar de cada tela do sistema, os estados são relidos.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshSystemState()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    AlertDialog(
        onDismissRequest = {},
        containerColor = glassContainerColor(),
        title = { Text(stringResource(R.string.onboarding_title)) },
        text = {
            // Rolável: com todos os passos, a lista passava da altura do
            // diálogo em telas menores e os últimos itens ficavam inacessíveis.
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.onboarding_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                // Aviso destacado: ativar o Shizuku primeiro já resolve o
                // resto sozinho, sem precisar tocar em cada linha abaixo.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Adb,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.onboarding_shizuku_auto_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(start = 10.dp)
                    )
                }
                Box(modifier = Modifier.padding(bottom = 4.dp))

                // Shizuku primeiro e em destaque: ativado, ele concede sozinho
                // quase todos os outros passos desta lista.
                StepRow(
                    icon = Icons.Rounded.Adb,
                    label = stringResource(R.string.activate_shizuku),
                    done = state.shizukuState == ShizukuState.READY,
                    onClick = viewModel::activateShizuku,
                    destaque = true
                )

                // Acesso a todos os arquivos, para a aba Limpeza Geral. Com o
                // Shizuku ativo é concedido sozinho; sem ele, abre a tela do Android.
                StepRow(
                    icon = Icons.Rounded.Folder,
                    label = stringResource(R.string.grant_storage_access),
                    done = state.storageAccess,
                    onClick = viewModel::requestStorageAccess
                )
                StepRow(
                    icon = Icons.Rounded.Visibility,
                    label = stringResource(R.string.grant_usage_access),
                    done = state.hasUsageAccess,
                    onClick = viewModel::openUsageAccessSettings
                )
                StepRow(
                    icon = Icons.Rounded.BatteryChargingFull,
                    label = stringResource(R.string.battery_optimization),
                    done = state.batteryOptimized,
                    onClick = viewModel::requestBatteryExemption
                )
                StepRow(
                    icon = Icons.Rounded.Notifications,
                    label = stringResource(R.string.grant_notifications),
                    done = state.notificationsAllowed,
                    onClick = viewModel::openNotificationSettings
                )
                StepRow(
                    icon = Icons.Rounded.Layers,
                    label = stringResource(R.string.grant_overlay),
                    done = state.overlayAllowed,
                    onClick = viewModel::requestOverlayPermission
                )
                // Opcional: só para quem quer limpar o cache dos apps
                // selecionados ligando a acessibilidade na mão. Com o Shizuku
                // ativo, o app liga e desliga sozinho na hora da limpeza.
                StepRow(
                    icon = Icons.Rounded.AccessibilityNew,
                    label = stringResource(R.string.grant_accessibility_optional),
                    // Com o Shizuku ativo o app liga a acessibilidade sozinho na
                    // hora de limpar, então o passo já conta como resolvido.
                    done = state.accessibilityEnabled ||
                        state.shizukuState == ShizukuState.READY,
                    onClick = viewModel::openAccessibilitySettings
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onFinish) {
                Text(stringResource(R.string.onboarding_finish))
            }
        },
        dismissButton = {
            TextButton(onClick = onFinish) {
                Text(
                    text = stringResource(R.string.onboarding_later),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    )
}

@Composable
private fun StepRow(
    icon: ImageVector,
    label: String,
    done: Boolean,
    onClick: () -> Unit,
    destaque: Boolean = false
) {
    val corDestaque = if (LocalDarkTheme.current) Palette.AccentSchedule else Palette.LightAccentSchedule
    val realcar = destaque && !done
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .then(
                if (realcar) {
                    Modifier
                        .background(corDestaque.copy(alpha = 0.16f))
                        .border(1.5.dp, corDestaque.copy(alpha = 0.75f), MaterialTheme.shapes.small)
                } else {
                    Modifier
                }
            )
            .clickable(enabled = !done, onClick = onClick)
            .padding(vertical = 10.dp, horizontal = if (realcar) 10.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(
                    when {
                        done -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.16f)
                        realcar -> corDestaque.copy(alpha = 0.22f)
                        else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = when {
                    done -> MaterialTheme.colorScheme.tertiaryContainer
                    realcar -> corDestaque
                    else -> MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.size(18.dp)
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = if (realcar) androidx.compose.ui.text.font.FontWeight.SemiBold else null
            )
            if (realcar) {
                Text(
                    text = stringResource(R.string.onboarding_shizuku_first),
                    style = MaterialTheme.typography.labelMedium,
                    color = corDestaque
                )
            }
            Text(
                text = stringResource(
                    if (done) R.string.status_active else R.string.pending
                ),
                style = MaterialTheme.typography.labelMedium,
                color = if (done) {
                    MaterialTheme.colorScheme.tertiaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
        Icon(
            imageVector = if (done) Icons.Rounded.CheckCircle else Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = if (done) {
                MaterialTheme.colorScheme.tertiaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}
