package com.bgcontrol.plus.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.text.format.Formatter
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bgcontrol.plus.R
import com.bgcontrol.plus.ui.components.GlassActionButton
import com.bgcontrol.plus.ui.components.GlassCard
import com.bgcontrol.plus.ui.components.bottomBarContentPadding
import com.bgcontrol.plus.ui.components.rememberTapHaptic
import com.bgcontrol.plus.update.InstallFailure
import com.bgcontrol.plus.update.InstallState
import com.bgcontrol.plus.update.UpdateChecker
import com.bgcontrol.plus.update.UpdateError
import com.bgcontrol.plus.update.UpdateInfo
import com.bgcontrol.plus.update.UpdateInstaller
import com.bgcontrol.plus.update.UpdateManager
import com.bgcontrol.plus.update.UpdatePrefs
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private val VerdeOk = Color(0xFF34E39B)
private val Roxo = Color(0xFFB98CFF)
private val Azul = Color(0xFF3FD6F5)

/**
 * Atualizações: procura versão nova no GitHub, mostra o que mudou e instala
 * dentro do app (o Android pede a confirmação no fim). Mesmo modelo do TecladoIA.
 */
@Composable
fun UpdateScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val vibrar = rememberTapHaptic()
    val escopo = rememberCoroutineScope()
    val state by UpdateManager.state.collectAsStateWithLifecycle()
    val install by UpdateInstaller.state.collectAsStateWithLifecycle()
    val prefs = remember { UpdatePrefs(context) }
    var autoCheck by remember { mutableStateOf(prefs.autoCheck) }
    var avisar by remember { mutableStateOf(prefs.notify) }
    var dicaPermissao by remember { mutableStateOf(false) }
    var trabalho by remember { mutableStateOf<Job?>(null) }
    val instalada = remember { UpdateChecker.installedVersion(context) }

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
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = stringResource(R.string.update_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
        }

        // Cartão principal: ícone com brilho, versão instalada e o botão de procurar.
        item {
            GlassCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    IconeBrilhante(
                        icon = when {
                            state.available != null -> Icons.Rounded.NewReleases
                            state.upToDate -> Icons.Rounded.CheckCircle
                            else -> Icons.Rounded.SystemUpdate
                        },
                        cor = when {
                            state.available != null -> Roxo
                            state.upToDate -> VerdeOk
                            else -> Azul
                        },
                        pulsando = state.checking || state.available != null
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.update_installed),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = instalada.ifBlank { "-" },
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(8.dp))
                    StatusChip(state.checking, state.upToDate, state.available, state.error)
                    Spacer(Modifier.height(16.dp))
                    GlassActionButton(
                        text = stringResource(if (state.checking) R.string.update_checking else R.string.update_check_button),
                        icon = Icons.Rounded.Refresh,
                        tint = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.primary,
                        enabled = !state.checking,
                        onClick = {
                            vibrar()
                            escopo.launch { UpdateManager.check(context, manual = true) }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Versão nova: o que mudou e o botão de instalar.
        state.available?.let { info ->
            item {
                GlassCard {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Roxo.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.CloudDownload, null, tint = Roxo, modifier = Modifier.size(22.dp))
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 12.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.update_available, info.version),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (info.sizeBytes > 0) {
                                    Text(
                                        text = Formatter.formatFileSize(context, info.sizeBytes),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        if (info.notes.isNotBlank()) {
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = stringResource(R.string.update_notes_title),
                                style = MaterialTheme.typography.labelLarge,
                                color = Roxo
                            )
                            Text(
                                // Tira as marcas do Markdown dos releases; o texto fica limpo.
                                text = info.notes.replace(Regex("[#*`>]"), "").trim().take(1200),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        AreaInstalar(
                            info = info,
                            install = install,
                            dicaPermissao = dicaPermissao,
                            onInstalar = {
                                vibrar()
                                when {
                                    // Sem APK anexado, só a página do release pode ser aberta.
                                    !info.canInstallInApp -> abrirLink(context, info.pageUrl)
                                    !UpdateInstaller.canInstall(context) -> {
                                        dicaPermissao = true
                                        abrirPermissaoInstalar(context)
                                    }
                                    else -> {
                                        dicaPermissao = false
                                        if (trabalho?.isActive != true) {
                                            UpdateInstaller.reset()
                                            // No escopo do app: sair da tela não interrompe o download.
                                            trabalho = (context.applicationContext as com.bgcontrol.plus.BgControlApp)
                                                .appScope.launch { UpdateInstaller.install(context, info) }
                                        }
                                    }
                                }
                            },
                            onCancelar = { trabalho?.cancel() },
                            onContinuar = { UpdateInstaller.resumeConfirmation(context) }
                        )
                        if (install !is InstallState.Downloading && install !is InstallState.AwaitingConfirmation) {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                TextButton(onClick = { abrirLink(context, info.downloadUrl) }, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                                    Text(stringResource(R.string.update_install_browser), modifier = Modifier.padding(start = 6.dp))
                                }
                                TextButton(onClick = { abrirLink(context, info.pageUrl) }, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(18.dp))
                                    Text(stringResource(R.string.update_open_page), modifier = Modifier.padding(start = 6.dp))
                                }
                            }
                        }
                        Text(
                            text = stringResource(R.string.update_install_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
            }
        }

        // Opções: procurar sozinho e avisar por notificação.
        item {
            GlassCard {
                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                    LinhaOpcao(
                        icon = Icons.Rounded.Schedule,
                        cor = Azul,
                        titulo = stringResource(R.string.update_auto_title),
                        descricao = stringResource(R.string.update_auto_desc),
                        marcado = autoCheck
                    ) {
                        vibrar()
                        autoCheck = it
                        prefs.autoCheck = it
                    }
                    LinhaOpcao(
                        icon = Icons.Rounded.Notifications,
                        cor = Roxo,
                        titulo = stringResource(R.string.update_notify_title),
                        descricao = stringResource(R.string.update_notify_desc),
                        marcado = avisar
                    ) {
                        vibrar()
                        avisar = it
                        prefs.notify = it
                    }
                }
            }
        }

        item {
            TextButton(
                onClick = { abrirLink(context, UpdateChecker.RELEASES_URL) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.update_all_versions), modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

/** Ícone redondo com brilho na cor do estado; pulsa enquanto procura ou quando há versão nova. */
@Composable
private fun IconeBrilhante(icon: ImageVector, cor: Color, pulsando: Boolean) {
    val escala = if (pulsando) {
        val t = rememberInfiniteTransition(label = "pulso")
        t.animateFloat(
            initialValue = 0.94f,
            targetValue = 1.06f,
            animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "escala"
        ).value
    } else {
        1f
    }
    Box(
        modifier = Modifier
            .size(92.dp)
            .scale(escala)
            .clip(CircleShape)
            .background(Brush.radialGradient(listOf(cor.copy(alpha = 0.40f), cor.copy(alpha = 0.06f))))
            .border(1.5.dp, cor.copy(alpha = 0.6f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, null, tint = cor, modifier = Modifier.size(46.dp))
    }
}

@Composable
private fun StatusChip(checking: Boolean, upToDate: Boolean, available: UpdateInfo?, error: UpdateError?) {
    val (texto, cor, icone) = when {
        checking -> Triple(stringResource(R.string.update_checking), Azul, null)
        available != null -> Triple(stringResource(R.string.update_available, available.version), Roxo, Icons.Rounded.NewReleases)
        upToDate -> Triple(stringResource(R.string.update_up_to_date), VerdeOk, Icons.Rounded.CheckCircle)
        error != null -> Triple(
            stringResource(
                when (error) {
                    UpdateError.NETWORK, UpdateError.INVALID -> R.string.update_error_network
                    UpdateError.RATE_LIMIT -> R.string.update_error_limit
                    UpdateError.NO_RELEASE -> R.string.update_error_no_release
                }
            ),
            MaterialTheme.colorScheme.error,
            Icons.Rounded.ErrorOutline
        )
        else -> return
    }
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(cor.copy(alpha = 0.14f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icone == null) {
            CircularProgressIndicator(strokeWidth = 2.dp, color = cor, modifier = Modifier.size(14.dp))
        } else {
            Icon(icone, null, tint = cor, modifier = Modifier.size(16.dp))
        }
        Text(
            text = texto,
            style = MaterialTheme.typography.labelLarge,
            color = cor,
            modifier = Modifier.padding(start = 6.dp)
        )
    }
}

@Composable
private fun AreaInstalar(
    info: UpdateInfo,
    install: InstallState,
    dicaPermissao: Boolean,
    onInstalar: () -> Unit,
    onCancelar: () -> Unit,
    onContinuar: () -> Unit
) {
    when (install) {
        is InstallState.Downloading -> {
            val total = install.total.takeIf { it > 0 } ?: info.sizeBytes
            val pct = if (total > 0) ((install.downloaded * 100) / total).toInt().coerceIn(0, 100) else 0
            if (total > 0) {
                LinearProgressIndicator(progress = { pct / 100f }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape))
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape))
            }
            Row(modifier = Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.update_install_downloading, pct),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onCancelar) { Text(stringResource(R.string.cancel)) }
            }
        }
        is InstallState.AwaitingConfirmation -> if (install.shown) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                Text(
                    text = stringResource(R.string.update_install_waiting),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 10.dp)
                )
                TextButton(onClick = UpdateInstaller::reset) { Text(stringResource(R.string.update_install_retry)) }
            }
        } else {
            Text(
                text = stringResource(R.string.update_install_awaiting),
                style = MaterialTheme.typography.bodySmall,
                color = Roxo
            )
            Spacer(Modifier.height(10.dp))
            GlassActionButton(
                text = stringResource(R.string.update_install_continue),
                icon = Icons.Rounded.Download,
                tint = Roxo,
                contentColor = Roxo,
                onClick = onContinuar,
                modifier = Modifier.fillMaxWidth()
            )
        }
        else -> {
            GlassActionButton(
                text = stringResource(R.string.update_install_button),
                icon = Icons.Rounded.Download,
                tint = Roxo,
                contentColor = Roxo,
                onClick = onInstalar,
                modifier = Modifier.fillMaxWidth()
            )
            if (install is InstallState.Failed) {
                Text(
                    text = when (install.kind) {
                        InstallFailure.NETWORK -> stringResource(R.string.update_install_error_network)
                        InstallFailure.STORAGE -> stringResource(R.string.update_install_error_storage)
                        InstallFailure.SIGNATURE -> stringResource(R.string.update_install_error_signature)
                        InstallFailure.BLOCKED -> stringResource(R.string.update_install_error_blocked)
                        InstallFailure.NO_APK -> stringResource(R.string.update_error_no_release)
                        InstallFailure.OTHER -> stringResource(R.string.update_install_error_other, install.detail.ifBlank { "-" })
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            if (dicaPermissao) {
                Text(
                    text = stringResource(R.string.update_install_permission_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = Roxo,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun LinhaOpcao(
    icon: ImageVector,
    cor: Color,
    titulo: String,
    descricao: String,
    marcado: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(cor.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = cor, modifier = Modifier.size(20.dp))
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp)
        ) {
            Text(titulo, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(descricao, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = marcado,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = cor
            )
        )
    }
}

/** Só abre endereços do GitHub. */
private fun abrirLink(context: Context, url: String) {
    if (!UpdateChecker.isTrusted(url)) return
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Tela do Android para permitir "instalar apps desconhecidos" para o Fecha Tudo Plus. */
private fun abrirPermissaoInstalar(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
