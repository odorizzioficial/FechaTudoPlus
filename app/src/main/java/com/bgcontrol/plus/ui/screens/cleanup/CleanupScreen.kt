package com.bgcontrol.plus.ui.screens.cleanup

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.FileCopy
import androidx.compose.material.icons.rounded.FolderDelete
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Gif
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardVoice
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.bgcontrol.plus.model.CleanupFile
import com.bgcontrol.plus.model.CleanupTag
import com.bgcontrol.plus.model.FileKind
import com.bgcontrol.plus.model.FileSort
import com.bgcontrol.plus.model.SocialApp
import com.bgcontrol.plus.model.SocialCategory
import com.bgcontrol.plus.model.WaCategory
import com.bgcontrol.plus.model.WaSection
import com.bgcontrol.plus.model.WhatsAppVariant
import com.bgcontrol.plus.ui.components.AppIconTile
import com.bgcontrol.plus.ui.components.AppTab
import com.bgcontrol.plus.ui.components.GlassActionButton
import com.bgcontrol.plus.ui.components.GlassCard
import com.bgcontrol.plus.ui.components.NeonIconBubble
import com.bgcontrol.plus.ui.components.ScreenHeader
import com.bgcontrol.plus.ui.components.accent
import com.bgcontrol.plus.ui.components.bottomBarContentPadding
import com.bgcontrol.plus.ui.components.rememberTapHaptic
import com.bgcontrol.plus.ui.theme.glassContainerColor
import com.bgcontrol.plus.viewmodel.AppViewModelFactories
import com.bgcontrol.plus.viewmodel.CleanupMessage
import com.bgcontrol.plus.viewmodel.CleanupPage
import com.bgcontrol.plus.viewmodel.CleanupUiState
import com.bgcontrol.plus.viewmodel.CleanupViewModel

/**
 * Aba Limpeza Geral. Navega como pastas: início → Aplicativos → WhatsApp →
 * categoria (Recebidos / Enviados / Privados). Também tem os APKs baixados.
 * Toque abre o arquivo; segurar seleciona; dá para excluir um, vários ou tudo.
 */
@Composable
fun CleanupScreen(
    modifier: Modifier = Modifier,
    onMessage: (String) -> Unit = {},
    viewModel: CleanupViewModel = viewModel(factory = AppViewModelFactories.cleanup)
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val vibrar = rememberTapHaptic()
    // Arquivo aberto no visualizador, com a lista de onde veio (para anterior/próximo).
    var aberto by remember { mutableStateOf<Pair<List<CleanupFile>, Int>?>(null) }
    // Pasta aberta só para olhar (sobras, miniaturas, pastas vazias).
    var pastaAberta by remember { mutableStateOf<CleanupFile?>(null) }
    // Cópia temporária aberta só para olhar: sem botão de apagar.
    var somenteOlhar by remember { mutableStateOf(false) }
    val escopo = rememberCoroutineScope()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshAccess() }
    // Ao entrar na aba (o acesso pode ter sido dado no começo ou pelo Shizuku).
    LaunchedEffect(Unit) { viewModel.refreshAccess() }

    // Voltar (botão ou gesto) sobe um nível em vez de sair do app.
    BackHandler(enabled = state.stack.size > 1 || state.selected.isNotEmpty()) {
        vibrar()
        if (state.selected.isNotEmpty()) viewModel.clearSelection() else viewModel.back()
    }

    LaunchedEffect(state.message) {
        val msg = state.message ?: return@LaunchedEffect
        onMessage(
            when (msg) {
                is CleanupMessage.Deleted -> if (msg.bytes > 0L) {
                    context.getString(
                        R.string.cleanup_deleted,
                        msg.count,
                        Formatter.formatFileSize(context, msg.bytes)
                    )
                } else {
                    context.getString(R.string.cleanup_deleted_count, msg.count)
                }
                CleanupMessage.DeleteFailed -> context.getString(R.string.cleanup_delete_failed)
                CleanupMessage.AccessDenied -> context.getString(R.string.cleanup_access_body)
                CleanupMessage.KeepOneCopy -> context.getString(R.string.dup_keep_one)
            }
        )
        viewModel.clearMessage()
    }

    val abrir: (List<CleanupFile>, CleanupFile) -> Unit = { lista, arquivo ->
        // Pastas (sobras, miniaturas) abrem para o usuário olhar o que tem dentro.
        if (arquivo.kind == FileKind.FOLDER) {
            pastaAberta = arquivo
        } else {
            // Abre na hora: arquivos de Android/data e obb são lidos pelo
            // Shizuku dentro do visualizador, sem copiar (antes copiava o
            // arquivo inteiro — com 1 GB, travava).
            val abriveis = lista.filter { it.kind != FileKind.FOLDER }
            somenteOlhar = false
            aberto = abriveis to abriveis.indexOfFirst { it.path == arquivo.path }.coerceAtLeast(0)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        when (val pagina = state.page) {
            CleanupPage.Home -> HomePage(state, viewModel)
            CleanupPage.Apps -> AppsPage(state, viewModel)
            is CleanupPage.WhatsApp -> WhatsAppPage(state, pagina.variant, viewModel)
            is CleanupPage.Category -> FilesPage(
                state = state,
                titulo = stringResource(pagina.category.labelRes()),
                grade = pagina.category.grid,
                sections = pagina.category.sections,
                viewModel = viewModel,
                onOpen = abrir
            )
            CleanupPage.Screenshots -> FilesPage(
                state = state,
                titulo = stringResource(R.string.cleanup_menu_screenshots),
                grade = true,
                sections = emptyList(),
                viewModel = viewModel,
                onOpen = abrir
            )
            CleanupPage.Apks -> FilesPage(
                state = state,
                titulo = stringResource(R.string.cleanup_menu_apks),
                grade = false,
                sections = emptyList(),
                viewModel = viewModel,
                onOpen = abrir
            )
            CleanupPage.Leftovers -> FilesPage(
                state = state,
                titulo = stringResource(R.string.cleanup_menu_leftovers),
                grade = false,
                sections = emptyList(),
                viewModel = viewModel,
                onOpen = abrir,
                descricao = stringResource(R.string.cleanup_menu_leftovers_desc)
            )
            CleanupPage.SystemJunk -> FilesPage(
                state = state,
                titulo = stringResource(R.string.cleanup_menu_system),
                grade = false,
                sections = emptyList(),
                viewModel = viewModel,
                onOpen = abrir,
                descricao = stringResource(R.string.cleanup_menu_system_desc)
            )
            CleanupPage.Duplicates -> DuplicatesPage(state, viewModel, abrir)
            is CleanupPage.Social -> SocialPage(state, pagina.app, viewModel)
            is CleanupPage.SocialFiles -> FilesPage(
                state = state,
                titulo = pagina.app.label + " · " + stringResource(pagina.category.labelRes()),
                grade = pagina.category.grid,
                sections = emptyList(),
                viewModel = viewModel,
                onOpen = abrir,
                descricao = if (pagina.category == SocialCategory.CACHE) stringResource(R.string.social_cache_desc) else null
            )
            CleanupPage.LargeFiles -> FilesPage(
                state = state,
                titulo = stringResource(R.string.cleanup_menu_large),
                grade = false,
                sections = emptyList(),
                viewModel = viewModel,
                onOpen = abrir,
                topo = {
                    TamanhoMinimo(
                        atual = state.largeMinBytes,
                        abaixo = state.largeBelow,
                        onEscolher = viewModel::setLargeMin,
                        onModo = viewModel::setLargeBelow
                    )
                }
            )
            CleanupPage.Documents -> FilesPage(
                state = state,
                titulo = stringResource(R.string.cleanup_menu_documents),
                grade = false,
                sections = emptyList(),
                viewModel = viewModel,
                onOpen = abrir,
                topo = { CarrosselDocumentos(state, viewModel::setDocCategory) }
            )
        }
    }

    pastaAberta?.let { pasta ->
        FolderBrowser(pasta, viewModel, onDismiss = { pastaAberta = null })
    }

    aberto?.let { (lista, indice) ->
        FileViewer(
            files = lista,
            startIndex = indice,
            onDismiss = {
                if (somenteOlhar) viewModel.clearPreviews()
                aberto = null
            },
            onDelete = if (somenteOlhar) null else ({ arquivo: CleanupFile ->
                viewModel.deleteOne(arquivo.path)
                // Continua no próximo da lista, ou fecha se era o último.
                val resto = lista.filterNot { it.path == arquivo.path }
                aberto = if (resto.isEmpty()) {
                    null
                } else {
                    resto to lista.indexOfFirst { it.path == arquivo.path }.coerceIn(0, resto.lastIndex)
                }
            }),
            onOpenWith = { arquivo -> viewModel.openWith(arquivo) { runCatching { context.startActivity(it) } } }
        )
    }
}

// ---- Início -----------------------------------------------------------------

@Composable
private fun HomePage(state: CleanupUiState, viewModel: CleanupViewModel) {
    val context = LocalContext.current
    val cor = AppTab.CLEANUP.accent()
    PaginaLista {
        item(span = { GridItemSpan(maxLineSpan) }) {
            ScreenHeader(
                title = stringResource(R.string.tab_cleanup),
                subtitle = stringResource(R.string.cleanup_subtitle),
                contentPadding = PaddingValues(bottom = 4.dp)
            )
        }
        if (!state.hasAccess) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                AcessoCard { viewModel.requestAccess { context.startActivity(it) } }
            }
        }
        val menus = listOf(
            Menu(Icons.Rounded.Apps, cor, R.string.cleanup_menu_apps, R.string.cleanup_menu_apps_desc, CleanupPage.Apps),
            Menu(Icons.Rounded.Screenshot, Color(0xFF7FB2FF), R.string.cleanup_menu_screenshots, R.string.cleanup_menu_screenshots_desc, CleanupPage.Screenshots),
            Menu(Icons.Rounded.Android, Color(0xFF8BE36B), R.string.cleanup_menu_apks, R.string.cleanup_menu_apks_desc, CleanupPage.Apks),
            Menu(Icons.Rounded.Description, Color(0xFF6FA8FF), R.string.cleanup_menu_documents, R.string.cleanup_menu_documents_desc, CleanupPage.Documents),
            Menu(Icons.Rounded.SdStorage, Color(0xFFFFC46B), R.string.cleanup_menu_large, R.string.cleanup_menu_large_desc, CleanupPage.LargeFiles),
            Menu(Icons.Rounded.FolderDelete, Color(0xFFFF9B7A), R.string.cleanup_menu_leftovers, R.string.cleanup_menu_leftovers_desc, CleanupPage.Leftovers),
            Menu(Icons.Rounded.CleaningServices, Color(0xFF3FD6F5), R.string.cleanup_menu_system, R.string.cleanup_menu_system_desc, CleanupPage.SystemJunk),
            Menu(Icons.Rounded.FileCopy, Color(0xFFC77DFF), R.string.cleanup_menu_duplicates, R.string.cleanup_menu_duplicates_desc, CleanupPage.Duplicates)
        )
        menus.forEach { m ->
            item(span = { GridItemSpan(maxLineSpan) }) {
                MenuCard(
                    icon = m.icon,
                    tint = m.tint,
                    titulo = stringResource(m.titulo),
                    descricao = stringResource(m.descricao),
                    enabled = state.hasAccess,
                    onClick = { viewModel.open(m.pagina) }
                )
            }
        }
    }
}

private data class Menu(
    val icon: ImageVector,
    val tint: Color,
    val titulo: Int,
    val descricao: Int,
    val pagina: CleanupPage
)

@Composable
private fun AcessoCard(onGrant: () -> Unit) {
    GlassCard(tint = MaterialTheme.colorScheme.errorContainer, alpha = 0.30f) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.cleanup_access_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.cleanup_access_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onGrant) {
                    Text(stringResource(R.string.cleanup_access_button), color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

// ---- Aplicativos ------------------------------------------------------------

@Composable
private fun AppsPage(state: CleanupUiState, viewModel: CleanupViewModel) {
    PaginaLista {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Cabecalho(stringResource(R.string.cleanup_menu_apps), viewModel::back)
        }
        WhatsAppVariant.entries.forEach { variante ->
            item(span = { GridItemSpan(maxLineSpan) }) {
                val existe = variante in state.variants
                GlassCard(onClick = if (existe) ({ viewModel.open(CleanupPage.WhatsApp(variante)) }) else null) {
                    Row(
                        modifier = Modifier
                            .padding(16.dp)
                            .then(if (existe) Modifier else Modifier.background(Color.Transparent)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppIconTile(packageName = variante.packageName, size = 48.dp)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 14.dp)
                        ) {
                            Text(
                                text = stringResource(variante.labelRes()),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (existe) {
                                    stringResource(R.string.cleanup_whatsapp_desc)
                                } else {
                                    stringResource(R.string.cleanup_not_found)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (existe) {
                            Icon(
                                Icons.Rounded.ChevronRight,
                                null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
        SocialApp.entries.forEach { app ->
            item(span = { GridItemSpan(maxLineSpan) }) {
                val existe = app in state.socialApps
                GlassCard(onClick = if (existe) ({ viewModel.open(CleanupPage.Social(app)) }) else null) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        AppIconTile(packageName = app.packages.first(), size = 48.dp)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 14.dp)
                        ) {
                            Text(
                                text = app.label,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (existe) {
                                    stringResource(R.string.cleanup_social_desc)
                                } else {
                                    stringResource(R.string.cleanup_not_found)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (existe) {
                            Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

// ---- Telegram, Instagram, Facebook, TikTok: grade de categorias ----------------

@Composable
private fun SocialPage(state: CleanupUiState, app: SocialApp, viewModel: CleanupViewModel) {
    val context = LocalContext.current
    // O ícone de verdade: o pacote instalado (Lite, Web...) ou o principal.
    val pacote = remember(app) {
        app.packages.firstOrNull { p -> runCatching { context.packageManager.getPackageInfo(p, 0) }.isSuccess }
            ?: app.packages.first()
    }
    PaginaLista(colunas = 2) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Cabecalho(app.label, viewModel::back)
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            val total = state.socialSummaries.sumOf { it.sizeBytes }
            val quantos = state.socialSummaries.sumOf { it.count }
            GlassCard {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    AppIconTile(packageName = pacote, size = 44.dp)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 14.dp)
                    ) {
                        Text(
                            text = if (state.summariesLoading) {
                                stringResource(R.string.cleanup_loading)
                            } else {
                                Formatter.formatFileSize(context, total)
                            },
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.cleanup_total_files, quantos),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (state.summariesLoading) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
        // Sem o Shizuku no Android 11+, o cache e as mídias em Android/data ficam de fora.
        if (!state.shizukuReady && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                DescricaoCard(stringResource(R.string.social_need_shizuku), alerta = true)
            }
        }
        val porCategoria = state.socialSummaries.associateBy { it.category }
        items(SocialCategory.entries.toList(), key = { it.name }) { categoria ->
            val resumo = porCategoria[categoria]
            GlassCard(onClick = { viewModel.open(CleanupPage.SocialFiles(app, categoria)) }) {
                Column(modifier = Modifier.padding(14.dp)) {
                    NeonIconBubble(icon = categoria.icon(), tint = categoria.color(), size = 42.dp)
                    Text(
                        text = stringResource(categoria.labelRes()),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 10.dp)
                    )
                    Text(
                        text = if (resumo == null) {
                            "—"
                        } else {
                            stringResource(
                                R.string.cleanup_files_size,
                                resumo.count,
                                Formatter.formatFileSize(context, resumo.sizeBytes)
                            )
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

// ---- WhatsApp: grade de categorias -----------------------------------------

@Composable
private fun WhatsAppPage(state: CleanupUiState, variant: WhatsAppVariant, viewModel: CleanupViewModel) {
    val context = LocalContext.current
    PaginaLista(colunas = 2) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Cabecalho(stringResource(variant.labelRes()), viewModel::back)
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            val total = state.summaries.sumOf { it.sizeBytes }
            val quantos = state.summaries.sumOf { it.count }
            GlassCard {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    AppIconTile(packageName = variant.packageName, size = 44.dp)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 14.dp)
                    ) {
                        Text(
                            text = if (state.summariesLoading && state.summaries.isEmpty()) {
                                stringResource(R.string.cleanup_loading)
                            } else {
                                Formatter.formatFileSize(context, total)
                            },
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.cleanup_total_files, quantos),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (state.summariesLoading) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
        val porCategoria = state.summaries.associateBy { it.category }
        items(WaCategory.entries.toList(), key = { it.name }) { categoria ->
            val resumo = porCategoria[categoria]
            GlassCard(onClick = { viewModel.open(CleanupPage.Category(variant, categoria)) }) {
                Column(modifier = Modifier.padding(14.dp)) {
                    NeonIconBubble(icon = categoria.icon(), tint = categoria.color(), size = 42.dp)
                    Text(
                        text = stringResource(categoria.labelRes()),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 10.dp)
                    )
                    Text(
                        text = if (resumo == null) {
                            "—"
                        } else {
                            stringResource(
                                R.string.cleanup_files_size,
                                resumo.count,
                                Formatter.formatFileSize(context, resumo.sizeBytes)
                            )
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

// ---- Lista de arquivos (categoria do WhatsApp ou APKs) ---------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FilesPage(
    state: CleanupUiState,
    titulo: String,
    grade: Boolean,
    sections: List<WaSection>,
    viewModel: CleanupViewModel,
    onOpen: (List<CleanupFile>, CleanupFile) -> Unit,
    descricao: String? = null,
    /** Algo fixo no topo da lista (tamanho mínimo, carrossel de categorias). */
    topo: (@Composable () -> Unit)? = null
) {
    val context = LocalContext.current
    val vibrar = rememberTapHaptic()
    var confirmarTudo by remember { mutableStateOf(false) }
    var confirmarSelecao by remember { mutableStateOf(false) }
    val busca = state.page.isScan
    val arquivos = state.visibleFiles
    val selecionando = state.selected.isNotEmpty()
    val carregando = state.loading

    Box(modifier = Modifier.fillMaxSize()) {
        PaginaLista(colunas = if (grade) 3 else 1, extraBottom = 150.dp, espaco = if (grade) 6.dp else 8.dp) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Cabecalho(titulo, viewModel::back) {
                    OrdenarMenu(state.sort, viewModel::setSort)
                    if (busca) {
                        IconButton(onClick = viewModel::rescan, enabled = !carregando) {
                            Icon(Icons.Rounded.Refresh, stringResource(R.string.cleanup_scan_again))
                        }
                    }
                }
            }
            if (descricao != null) {
                item(span = { GridItemSpan(maxLineSpan) }) { DescricaoCard(descricao) }
            }
            if (topo != null) {
                item(span = { GridItemSpan(maxLineSpan) }) { topo() }
            }
            if (state.needsShizuku) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    DescricaoCard(stringResource(R.string.leftovers_need_shizuku), alerta = true)
                }
            }
            if (sections.size > 1) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        sections.forEach { aba ->
                            SectionChip(
                                texto = stringResource(aba.labelRes()),
                                selecionado = aba == state.section,
                                onClick = { viewModel.selectSection(aba) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                ResumoSelecao(state, arquivos.size, state.visibleBytes, viewModel::toggleSelectAll)
            }
            when {
                carregando -> item(span = { GridItemSpan(maxLineSpan) }) {
                    ProgressoCard(state.page, state.progress)
                }
                arquivos.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) { VazioTexto() }
                else -> item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        text = stringResource(R.string.cleanup_hint),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    )
                }
            }

            if (!carregando) {
                items(arquivos, key = { it.path }) { arquivo ->
                    val marcado = arquivo.path in state.selected
                    val toque = Modifier.combinedClickable(
                        onClick = {
                            if (selecionando) viewModel.toggle(arquivo.path) else onOpen(arquivos, arquivo)
                        },
                        onLongClick = {
                            vibrar()
                            viewModel.toggle(arquivo.path)
                        }
                    )
                    if (grade) {
                        GradeItem(arquivo, marcado, selecionando, toque)
                    } else {
                        ListaItem(
                            arquivo = arquivo,
                            marcado = marcado,
                            selecionando = selecionando,
                            apk = state.page == CleanupPage.Apks || state.page == CleanupPage.LargeFiles,
                            toque = toque,
                            onMarcar = {
                                vibrar()
                                viewModel.toggle(arquivo.path)
                            }
                        )
                    }
                }
            }
        }

        BotoesExcluir(
            state = state,
            mostrar = arquivos.isNotEmpty() && !carregando,
            totalBytes = state.visibleBytes,
            onSelecionados = { confirmarSelecao = true },
            onTudo = { confirmarTudo = true }
        )
    }

    if (confirmarTudo) {
        ConfirmarExclusao(
            titulo = stringResource(R.string.cleanup_delete_all_title),
            texto = stringResource(
                R.string.cleanup_delete_body,
                arquivos.size,
                Formatter.formatFileSize(context, state.visibleBytes)
            ),
            onConfirm = {
                confirmarTudo = false
                viewModel.deleteAllVisible()
            },
            onDismiss = { confirmarTudo = false }
        )
    }
    if (confirmarSelecao) {
        ConfirmarExclusao(
            titulo = stringResource(R.string.cleanup_delete_selected_title, state.selected.size),
            texto = stringResource(
                R.string.cleanup_delete_body,
                state.selected.size,
                Formatter.formatFileSize(context, state.selectedBytes)
            ),
            onConfirm = {
                confirmarSelecao = false
                viewModel.deleteSelected()
            },
            onDismiss = { confirmarSelecao = false }
        )
    }
}

// ---- Duplicados -------------------------------------------------------------

/**
 * Grupos de arquivos iguais. O primeiro de cada grupo (o mais antigo) é o
 * original e aparece marcado como mantido; "Excluir tudo" apaga só as cópias,
 * e nunca dá para marcar todas as cópias de um grupo.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DuplicatesPage(
    state: CleanupUiState,
    viewModel: CleanupViewModel,
    onOpen: (List<CleanupFile>, CleanupFile) -> Unit
) {
    val context = LocalContext.current
    val vibrar = rememberTapHaptic()
    var confirmarTudo by remember { mutableStateOf(false) }
    var confirmarSelecao by remember { mutableStateOf(false) }
    val selecionando = state.selected.isNotEmpty()
    val copias = state.duplicates.sumOf { it.size - 1 }
    // Ordem dos grupos segue a ordem escolhida, olhando o arquivo mais novo de cada um.
    val grupos = when (state.sort) {
        FileSort.NEWEST -> state.duplicates.sortedByDescending { g -> g.maxOf { it.modifiedAt } }
        FileSort.OLDEST -> state.duplicates.sortedBy { g -> g.minOf { it.modifiedAt } }
        FileSort.LARGEST -> state.duplicates.sortedByDescending { g -> g.first().sizeBytes }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        PaginaLista(extraBottom = 150.dp, espaco = 10.dp) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Cabecalho(stringResource(R.string.cleanup_menu_duplicates), viewModel::back) {
                    OrdenarMenu(state.sort, viewModel::setSort)
                    IconButton(onClick = viewModel::rescan, enabled = !state.loading) {
                        Icon(Icons.Rounded.Refresh, stringResource(R.string.cleanup_scan_again))
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                DescricaoCard(stringResource(R.string.cleanup_menu_duplicates_desc))
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                ResumoSelecao(state, copias, state.duplicateWasteBytes, viewModel::toggleSelectAll)
            }
            when {
                state.loading -> item(span = { GridItemSpan(maxLineSpan) }) {
                    ProgressoCard(state.page, state.progress)
                }
                grupos.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) { VazioTexto() }
                else -> Unit
            }
            if (!state.loading) {
                grupos.forEach { grupo ->
                    item(span = { GridItemSpan(maxLineSpan) }, key = "grupo:" + grupo.first().path) {
                        GlassCard {
                            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                                Text(
                                    text = stringResource(
                                        R.string.dup_group_title,
                                        grupo.size,
                                        Formatter.formatFileSize(context, grupo.first().sizeBytes)
                                    ),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                                )
                                grupo.forEachIndexed { i, arquivo ->
                                    val marcado = arquivo.path in state.selected
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .combinedClickable(
                                                onClick = {
                                                    if (selecionando) viewModel.toggle(arquivo.path) else onOpen(grupo, arquivo)
                                                },
                                                onLongClick = {
                                                    vibrar()
                                                    viewModel.toggle(arquivo.path)
                                                }
                                            )
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        FileThumbnail(
                                            file = arquivo,
                                            iconSize = 22,
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                        )
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(start = 12.dp)
                                        ) {
                                            Text(
                                                text = arquivo.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = caminhoCurto(arquivo.path),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (i == 0) {
                                                Etiqueta(stringResource(R.string.dup_original), Color(0xFF34E39B))
                                            }
                                        }
                                        if (selecionando) MarcaSelecao(marcado, Modifier.padding(start = 10.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        BotoesExcluir(
            state = state,
            mostrar = grupos.isNotEmpty() && !state.loading,
            totalBytes = state.duplicateWasteBytes,
            textoTudo = R.string.dup_delete_copies,
            onSelecionados = { confirmarSelecao = true },
            onTudo = { confirmarTudo = true }
        )
    }

    if (confirmarTudo) {
        ConfirmarExclusao(
            titulo = stringResource(R.string.cleanup_delete_all_title),
            texto = stringResource(
                R.string.dup_delete_copies_body,
                copias,
                Formatter.formatFileSize(context, state.duplicateWasteBytes)
            ),
            onConfirm = {
                confirmarTudo = false
                viewModel.deleteAllVisible()
            },
            onDismiss = { confirmarTudo = false }
        )
    }
    if (confirmarSelecao) {
        ConfirmarExclusao(
            titulo = stringResource(R.string.cleanup_delete_selected_title, state.selected.size),
            texto = stringResource(
                R.string.cleanup_delete_body,
                state.selected.size,
                Formatter.formatFileSize(context, state.selectedBytes)
            ),
            onConfirm = {
                confirmarSelecao = false
                viewModel.deleteSelected()
            },
            onDismiss = { confirmarSelecao = false }
        )
    }
}

// ---- Peças das listas ---------------------------------------------------------

/** Ordenar: mais recentes (padrão), mais antigos ou maiores. */
@Composable
private fun OrdenarMenu(atual: FileSort, onSort: (FileSort) -> Unit) {
    var aberto by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { aberto = true }) {
            Icon(Icons.AutoMirrored.Rounded.Sort, stringResource(R.string.sort_title))
        }
        DropdownMenu(expanded = aberto, onDismissRequest = { aberto = false }) {
            FileSort.entries.forEach { opcao ->
                DropdownMenuItem(
                    text = { Text(stringResource(opcao.labelRes())) },
                    leadingIcon = {
                        Icon(
                            imageVector = if (opcao == atual) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (opcao == atual) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    onClick = {
                        aberto = false
                        onSort(opcao)
                    }
                )
            }
        }
    }
}

@Composable
private fun ResumoSelecao(state: CleanupUiState, quantos: Int, bytes: Long, onToggleAll: () -> Unit) {
    val context = LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (state.selected.isNotEmpty()) {
                    stringResource(
                        R.string.cleanup_selected_count,
                        state.selected.size,
                        Formatter.formatFileSize(context, state.selectedBytes)
                    )
                } else {
                    stringResource(R.string.cleanup_files_size, quantos, Formatter.formatFileSize(context, bytes))
                },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.sort_current, stringResource(state.sort.labelRes())),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
        }
        if (quantos > 0 && !state.loading) {
            TextButton(onClick = onToggleAll) {
                Icon(Icons.Rounded.DoneAll, null, modifier = Modifier.size(18.dp))
                Text(
                    text = stringResource(
                        if (state.selected.isNotEmpty()) R.string.cache_unselect_all else R.string.cache_select_all
                    ),
                    modifier = Modifier.padding(start = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun ProgressoCard(pagina: CleanupPage, quantos: Int) {
    GlassCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = when (pagina) {
                    CleanupPage.Apks -> stringResource(R.string.cleanup_scanning, quantos)
                    CleanupPage.SystemJunk -> stringResource(R.string.system_scanning, quantos)
                    CleanupPage.Duplicates -> stringResource(R.string.dup_scanning, quantos)
                    CleanupPage.Leftovers -> stringResource(R.string.leftovers_scanning)
                    CleanupPage.LargeFiles, CleanupPage.Documents -> stringResource(R.string.files_scanning, quantos)
                    else -> stringResource(R.string.cleanup_loading)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
            )
        }
    }
}

@Composable
private fun VazioTexto() {
    Text(
        text = stringResource(R.string.cleanup_empty),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp)
    )
}

/** Mini descrição do modo, bem visível no topo — e avisos (alerta = true). */
@Composable
private fun DescricaoCard(texto: String, alerta: Boolean = false) {
    GlassCard(
        tint = if (alerta) MaterialTheme.colorScheme.errorContainer else com.bgcontrol.plus.ui.theme.glassPanelTint(),
        alpha = if (alerta) 0.30f else com.bgcontrol.plus.ui.theme.Glass.PANEL_ALPHA
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = if (alerta) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = texto,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 10.dp)
            )
        }
    }
}

@Composable
private fun BotoesExcluir(
    state: CleanupUiState,
    mostrar: Boolean,
    totalBytes: Long,
    textoTudo: Int = R.string.cleanup_delete_all,
    onSelecionados: () -> Unit,
    onTudo: () -> Unit
) {
    if (!mostrar) return
    val context = LocalContext.current
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = bottomBarContentPadding().calculateBottomPadding())
        ) {
            if (state.selected.isNotEmpty()) {
                GlassActionButton(
                    text = stringResource(
                        R.string.cleanup_delete_selected,
                        state.selected.size,
                        Formatter.formatFileSize(context, state.selectedBytes)
                    ),
                    icon = Icons.Rounded.Delete,
                    tint = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.error,
                    enabled = !state.deleting,
                    onClick = onSelecionados
                )
            } else {
                GlassActionButton(
                    text = stringResource(textoTudo, Formatter.formatFileSize(context, totalBytes)),
                    icon = Icons.Rounded.DeleteSweep,
                    tint = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.error,
                    enabled = !state.deleting,
                    onClick = onTudo
                )
            }
        }
    }
}

@Composable
private fun Etiqueta(texto: String, cor: Color) {
    Text(
        text = texto,
        style = MaterialTheme.typography.labelSmall,
        color = cor,
        modifier = Modifier
            .padding(top = 4.dp)
            .clip(CircleShape)
            .background(cor.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 2.dp)
    )
}

private fun caminhoCurto(caminho: String): String =
    caminho.substringBeforeLast('/')
        .removePrefix(android.os.Environment.getExternalStorageDirectory().absolutePath)
        .ifEmpty { "/" }

@Composable
private fun GradeItem(arquivo: CleanupFile, marcado: Boolean, selecionando: Boolean, toque: Modifier) {
    val forma = RoundedCornerShape(14.dp)
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(forma)
            .then(toque)
            .then(
                if (marcado) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, forma) else Modifier
            )
    ) {
        FileThumbnail(file = arquivo, modifier = Modifier.fillMaxSize())
        if (arquivo.kind == com.bgcontrol.plus.model.FileKind.VIDEO) {
            Icon(
                Icons.Rounded.Videocam,
                null,
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .size(18.dp)
            )
        }
        if (selecionando) {
            MarcaSelecao(marcado, Modifier.align(Alignment.TopEnd).padding(6.dp))
        }
    }
}

@Composable
private fun ListaItem(
    arquivo: CleanupFile,
    marcado: Boolean,
    selecionando: Boolean,
    apk: Boolean,
    toque: Modifier,
    onMarcar: () -> Unit = {}
) {
    val context = LocalContext.current
    GlassCard(
        tint = if (marcado) MaterialTheme.colorScheme.secondaryContainer else com.bgcontrol.plus.ui.theme.glassPanelTint(),
        modifier = Modifier.clip(MaterialTheme.shapes.medium).then(toque)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FileThumbnail(
                file = arquivo,
                iconSize = 24,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp)
            ) {
                Text(
                    text = arquivo.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                // Sobras e lixo do sistema: o caminho inteiro, para o usuário
                // ver exatamente o que vai sair.
                val tag = arquivo.tag
                Text(
                    text = when {
                        tag != null -> arquivo.path.removePrefix(
                            android.os.Environment.getExternalStorageDirectory().absolutePath
                        )
                        apk -> caminhoCurto(arquivo.path)
                        else -> android.text.format.DateUtils.getRelativeTimeSpanString(arquivo.modifiedAt).toString()
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (tag != null) 2 else 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (tag != null) Etiqueta(stringResource(tag.labelRes()), tag.color())
            }
            Text(
                text = Formatter.formatFileSize(context, arquivo.sizeBytes),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 8.dp)
            )
            // Nos modos com etiqueta a caixinha fica sempre à vista: tocar nela
            // marca; tocar no resto abre a pasta para olhar.
            if (arquivo.tag != null) {
                IconButton(onClick = onMarcar, modifier = Modifier.padding(start = 4.dp)) {
                    MarcaSelecao(marcado)
                }
            } else if (selecionando) {
                MarcaSelecao(marcado, Modifier.padding(start = 10.dp))
            }
        }
    }
}

@Composable
private fun MarcaSelecao(marcado: Boolean, modifier: Modifier = Modifier) {
    Icon(
        imageVector = if (marcado) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
        contentDescription = null,
        tint = if (marcado) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.85f),
        modifier = modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.35f))
    )
}

@Composable
private fun SectionChip(texto: String, selecionado: Boolean, onClick: () -> Unit, modifier: Modifier) {
    GlassCard(
        modifier = modifier,
        shape = CircleShape,
        tint = if (selecionado) MaterialTheme.colorScheme.primaryContainer else com.bgcontrol.plus.ui.theme.glassPanelTint(),
        onClick = onClick
    ) {
        Text(
            text = texto,
            style = MaterialTheme.typography.labelLarge,
            color = if (selecionado) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp)
        )
    }
}

@Composable
private fun ConfirmarExclusao(titulo: String, texto: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = glassContainerColor(),
        title = { Text(titulo) },
        text = { Text(texto) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.cleanup_delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

// ---- Peças comuns -----------------------------------------------------------

/** Grade rolável com o espaço certo para a barra de abas e os botões de baixo. */
@Composable
private fun PaginaLista(
    colunas: Int = 1,
    extraBottom: androidx.compose.ui.unit.Dp = 16.dp,
    espaco: androidx.compose.ui.unit.Dp = 12.dp,
    content: androidx.compose.foundation.lazy.grid.LazyGridScope.() -> Unit
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(colunas),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = bottomBarContentPadding().calculateBottomPadding() + extraBottom
        ),
        verticalArrangement = Arrangement.spacedBy(espaco),
        horizontalArrangement = Arrangement.spacedBy(espaco),
        content = content
    )
}

/** Título com seta de voltar, para as telas internas. */
@Composable
private fun Cabecalho(
    titulo: String,
    onBack: () -> Boolean,
    acoes: @Composable () -> Unit = {}
) {
    val vibrar = rememberTapHaptic()
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { vibrar(); onBack() }) {
            Icon(
                Icons.AutoMirrored.Rounded.ArrowBack,
                stringResource(R.string.back),
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            text = titulo,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp)
        )
        acoes()
    }
}

@Composable
private fun MenuCard(
    icon: ImageVector,
    tint: Color,
    titulo: String,
    descricao: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    GlassCard(onClick = if (enabled) onClick else null) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .then(if (enabled) Modifier else Modifier.background(Color.Transparent)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NeonIconBubble(icon = icon, tint = if (enabled) tint else tint.copy(alpha = 0.4f), size = 48.dp)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 14.dp)
            ) {
                Text(
                    text = titulo,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.5f)
                )
                Text(
                    text = descricao,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---- Rótulos, ícones e cores -------------------------------------------------

private fun FileSort.labelRes(): Int = when (this) {
    FileSort.NEWEST -> R.string.sort_newest
    FileSort.OLDEST -> R.string.sort_oldest
    FileSort.LARGEST -> R.string.sort_largest
}

private fun CleanupTag.labelRes(): Int = when (this) {
    CleanupTag.LEFTOVER_DATA -> R.string.tag_leftover_data
    CleanupTag.LEFTOVER_OBB -> R.string.tag_leftover_obb
    CleanupTag.THUMBNAILS -> R.string.tag_thumbnails
    CleanupTag.TEMP -> R.string.tag_temp
    CleanupTag.LOG -> R.string.tag_log
    CleanupTag.EMPTY_FOLDER -> R.string.tag_empty_folder
}

private fun CleanupTag.color(): Color = when (this) {
    CleanupTag.LEFTOVER_DATA -> Color(0xFFFF9B7A)
    CleanupTag.LEFTOVER_OBB -> Color(0xFFFFC46B)
    CleanupTag.THUMBNAILS -> Color(0xFF7FB2FF)
    CleanupTag.TEMP -> Color(0xFF3FD6F5)
    CleanupTag.LOG -> Color(0xFFB0B6C8)
    CleanupTag.EMPTY_FOLDER -> Color(0xFF9AA7FF)
}

private fun WhatsAppVariant.labelRes(): Int = when (this) {
    WhatsAppVariant.WHATSAPP -> R.string.cleanup_whatsapp
    WhatsAppVariant.BUSINESS -> R.string.cleanup_whatsapp_business
}

private fun WaSection.labelRes(): Int = when (this) {
    WaSection.RECEIVED -> R.string.section_received
    WaSection.SENT -> R.string.section_sent
    WaSection.PRIVATE -> R.string.section_private
    WaSection.ALL -> R.string.section_all
}

private fun SocialCategory.labelRes(): Int = when (this) {
    SocialCategory.IMAGES -> R.string.cat_images
    SocialCategory.VIDEOS -> R.string.cat_videos
    SocialCategory.AUDIO -> R.string.cat_audio
    SocialCategory.DOCUMENTS -> R.string.cat_documents
    SocialCategory.CACHE -> R.string.cat_cache
}

private fun SocialCategory.icon(): ImageVector = when (this) {
    SocialCategory.IMAGES -> Icons.Rounded.Image
    SocialCategory.VIDEOS -> Icons.Rounded.Movie
    SocialCategory.AUDIO -> Icons.Rounded.AudioFile
    SocialCategory.DOCUMENTS -> Icons.Rounded.Description
    SocialCategory.CACHE -> Icons.Rounded.CleaningServices
}

private fun SocialCategory.color(): Color = when (this) {
    SocialCategory.IMAGES -> Color(0xFF7FB2FF)
    SocialCategory.VIDEOS -> Color(0xFFB98CFF)
    SocialCategory.AUDIO -> Color(0xFF5FE3B5)
    SocialCategory.DOCUMENTS -> Color(0xFFFF7A7A)
    SocialCategory.CACHE -> Color(0xFFFFC46B)
}

private fun WaCategory.labelRes(): Int = when (this) {
    WaCategory.IMAGES -> R.string.cat_images
    WaCategory.VIDEOS -> R.string.cat_videos
    WaCategory.DOCUMENTS -> R.string.cat_documents
    WaCategory.AUDIO -> R.string.cat_audio
    WaCategory.VOICE_NOTES -> R.string.cat_voice_notes
    WaCategory.VIDEO_NOTES -> R.string.cat_video_notes
    WaCategory.GIFS -> R.string.cat_gifs
    WaCategory.STICKERS -> R.string.cat_stickers
    WaCategory.STATUS -> R.string.cat_status
    WaCategory.WALLPAPERS -> R.string.cat_wallpapers
    WaCategory.PROFILE_PHOTOS -> R.string.cat_profile_photos
}

private fun WaCategory.icon(): ImageVector = when (this) {
    WaCategory.IMAGES -> Icons.Rounded.Image
    WaCategory.VIDEOS -> Icons.Rounded.Movie
    WaCategory.DOCUMENTS -> Icons.Rounded.Description
    WaCategory.AUDIO -> Icons.Rounded.AudioFile
    WaCategory.VOICE_NOTES -> Icons.Rounded.KeyboardVoice
    WaCategory.VIDEO_NOTES -> Icons.Rounded.Videocam
    WaCategory.GIFS -> Icons.Rounded.Gif
    WaCategory.STICKERS -> Icons.Rounded.EmojiEmotions
    WaCategory.STATUS -> Icons.Rounded.AutoStories
    WaCategory.WALLPAPERS -> Icons.Rounded.Wallpaper
    WaCategory.PROFILE_PHOTOS -> Icons.Rounded.AccountCircle
}

private fun WaCategory.color(): Color = when (this) {
    WaCategory.IMAGES -> Color(0xFF7FB2FF)
    WaCategory.VIDEOS -> Color(0xFFB98CFF)
    WaCategory.DOCUMENTS -> Color(0xFFFF7A7A)
    WaCategory.AUDIO -> Color(0xFF5FE3B5)
    WaCategory.VOICE_NOTES -> Color(0xFF3FD6F5)
    WaCategory.VIDEO_NOTES -> Color(0xFFC77DFF)
    WaCategory.GIFS -> Color(0xFFFF9BD2)
    WaCategory.STICKERS -> Color(0xFFFFD34D)
    WaCategory.STATUS -> Color(0xFF34E39B)
    WaCategory.WALLPAPERS -> Color(0xFFFFA45C)
    WaCategory.PROFILE_PHOTOS -> Color(0xFF9AA7FF)
}

@Suppress("unused")
private val PastaIcone: ImageVector get() = Icons.Rounded.Folder
