package com.bgcontrol.plus.ui.screens.cleanup

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TextSnippet
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bgcontrol.plus.R
import com.bgcontrol.plus.model.CleanupFile
import com.bgcontrol.plus.model.DocCategory
import com.bgcontrol.plus.model.FileKind
import com.bgcontrol.plus.model.LARGE_FILE_PRESETS
import com.bgcontrol.plus.ui.components.GlassCard
import com.bgcontrol.plus.ui.components.rememberTapHaptic
import com.bgcontrol.plus.ui.theme.glassContainerColor
import com.bgcontrol.plus.viewmodel.CleanupUiState
import com.bgcontrol.plus.viewmodel.CleanupViewModel
import kotlinx.coroutines.launch
import java.io.File
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.rounded.Check
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlin.math.abs

private const val KB = 1024L
private const val MB = 1024L * KB
private const val GB = 1024L * MB

// ---- Arquivos Grandes: tamanho mínimo ------------------------------------------

/** Atalhos 1 GB / 5 GB / 10 GB e "Outro", onde o usuário digita o valor que quiser. */
@Composable
internal fun TamanhoMinimo(atual: Long, abaixo: Boolean, onEscolher: (Long) -> Unit, onModo: (Boolean) -> Unit) {
    val context = LocalContext.current
    val vibrar = rememberTapHaptic()
    var digitar by remember { mutableStateOf(false) }
    val personalizado = atual !in LARGE_FILE_PRESETS

    Column {
        // Dois modos: arquivos acima do tamanho ou abaixo dele.
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 10.dp)
        ) {
            Pilula(
                texto = stringResource(R.string.large_mode_above),
                selecionada = !abaixo,
                icon = Icons.Rounded.ArrowUpward,
                modifier = Modifier.weight(1f)
            ) {
                vibrar()
                onModo(false)
            }
            Pilula(
                texto = stringResource(R.string.large_mode_below),
                selecionada = abaixo,
                icon = Icons.Rounded.ArrowDownward,
                modifier = Modifier.weight(1f)
            ) {
                vibrar()
                onModo(true)
            }
        }
        Text(
            text = stringResource(if (abaixo) R.string.large_below_label else R.string.large_min_label),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LARGE_FILE_PRESETS.forEach { bytes ->
                Pilula(
                    texto = Formatter.formatShortFileSize(context, bytes),
                    selecionada = bytes == atual,
                    modifier = Modifier.weight(1f)
                ) {
                    vibrar()
                    onEscolher(bytes)
                }
            }
            Pilula(
                texto = if (personalizado) Formatter.formatShortFileSize(context, atual) else stringResource(R.string.large_custom),
                selecionada = personalizado,
                icon = Icons.Rounded.Tune,
                modifier = Modifier.weight(1.3f)
            ) {
                vibrar()
                digitar = true
            }
        }
    }

    if (digitar) {
        TamanhoPersonalizado(
            inicial = atual,
            onConfirm = {
                digitar = false
                onEscolher(it)
            },
            onDismiss = { digitar = false }
        )
    }
}

@Composable
private fun Pilula(
    texto: String,
    selecionada: Boolean,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    GlassCard(
        modifier = modifier,
        shape = CircleShape,
        tint = if (selecionada) MaterialTheme.colorScheme.primaryContainer else com.bgcontrol.plus.ui.theme.glassPanelTint(),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selecionada) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(16.dp)
                        .padding(end = 2.dp)
                )
            }
            Text(
                text = texto,
                style = MaterialTheme.typography.labelLarge,
                color = if (selecionada) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** O usuário escolhe o tamanho: número em KB, MB ou GB. */
@Composable
private fun TamanhoPersonalizado(inicial: Long, onConfirm: (Long) -> Unit, onDismiss: () -> Unit) {
    var unidade by remember {
        mutableStateOf(
            when {
                inicial >= GB -> GB
                inicial >= MB -> MB
                else -> KB
            }
        )
    }
    var texto by remember { mutableStateOf((inicial / unidade).coerceAtLeast(1).toString()) }
    val numero = texto.replace(',', '.').toDoubleOrNull()
    val bytes = numero?.let { (it * unidade).toLong() } ?: 0L
    val valido = bytes >= 1L

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = glassContainerColor(),
        title = { Text(stringResource(R.string.large_custom_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = texto,
                    onValueChange = { novo -> texto = novo.filter { it.isDigit() || it == ',' || it == '.' }.take(7) },
                    singleLine = true,
                    label = { Text(stringResource(R.string.large_custom_hint)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pilula("KB", selecionada = unidade == KB, modifier = Modifier.weight(1f)) { unidade = KB }
                    Pilula("MB", selecionada = unidade == MB, modifier = Modifier.weight(1f)) { unidade = MB }
                    Pilula("GB", selecionada = unidade == GB, modifier = Modifier.weight(1f)) { unidade = GB }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(bytes) }, enabled = valido) { Text(stringResource(android.R.string.ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

// ---- Documentos: carrossel de categorias -----------------------------------------

/** Quantas voltas o carrossel tem para cada lado — na prática, infinito. */
private const val VOLTAS_DOC = 1_000

/**
 * Carrossel das categorias, no mesmo estilo do carrossel de layouts: arrasta
 * para girar, os cartões dos lados ficam menores e virados (3D), e a categoria
 * que parar no meio é aplicada na hora, com vibração. Gira sem fim.
 */
@Composable
internal fun CarrosselDocumentos(state: CleanupUiState, onEscolher: (DocCategory) -> Unit) {
    val context = LocalContext.current
    val opcoes = DocCategory.entries
    val total = opcoes.size * VOLTAS_DOC
    val meio = (total / 2) - ((total / 2) % opcoes.size)
    val pager = rememberPagerState(initialPage = meio + opcoes.indexOf(state.docCategory)) { total }
    val aplicar by rememberUpdatedState(onEscolher)
    val vibrar by rememberUpdatedState(rememberTapHaptic())
    val escopo = rememberCoroutineScope()
    val contagem = state.docCounts
    // Tamanho somado de cada categoria.
    val tamanhos = remember(state.files) {
        val mapa = HashMap<DocCategory, Long>()
        state.files.forEach { f ->
            val c = DocCategory.of(f.name) ?: DocCategory.OTHER
            mapa[c] = (mapa[c] ?: 0L) + f.sizeBytes
        }
        mapa[DocCategory.ALL] = state.files.sumOf { it.sizeBytes }
        mapa
    }

    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }
            .distinctUntilChanged()
            .drop(1)
            .collect { pagina ->
                vibrar()
                aplicar(opcoes[pagina % opcoes.size])
            }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        HorizontalPager(
            state = pager,
            contentPadding = PaddingValues(horizontal = 96.dp),
            pageSpacing = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
        ) { pagina ->
            val categoria = opcoes[pagina % opcoes.size]
            val distancia = (pager.currentPage - pagina) + pager.currentPageOffsetFraction
            val perto = 1f - abs(distancia).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val escala = lerp(0.78f, 1f, perto)
                        scaleX = escala
                        scaleY = escala
                        alpha = lerp(0.45f, 1f, perto)
                        rotationY = distancia.coerceIn(-1f, 1f) * 32f
                        cameraDistance = 14f * density
                    },
                contentAlignment = Alignment.Center
            ) {
                CartaoCategoria(
                    categoria = categoria,
                    selecionada = categoria == state.docCategory,
                    quantos = if (state.loading) null else contagem[categoria] ?: 0,
                    tamanho = Formatter.formatShortFileSize(context, tamanhos[categoria] ?: 0L),
                    onClick = { escopo.launch { pager.animateScrollToPage(pagina) } }
                )
            }
        }

        // Pontinhos: qual categoria está no meio.
        Row(
            modifier = Modifier.padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            opcoes.forEachIndexed { i, c ->
                val ativo = pager.currentPage % opcoes.size == i
                Box(
                    modifier = Modifier
                        .size(width = if (ativo) 20.dp else 7.dp, height = 7.dp)
                        .clip(CircleShape)
                        .background(
                            if (ativo) c.color() else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                        )
                )
            }
        }
    }
}

@Composable
private fun CartaoCategoria(
    categoria: DocCategory,
    selecionada: Boolean,
    quantos: Int?,
    tamanho: String,
    onClick: () -> Unit
) {
    val cor = categoria.color()
    val forma = RoundedCornerShape(26.dp)
    Column(
        modifier = Modifier
            .width(178.dp)
            .clip(forma)
            .background(Color(0xFF0E0D1A).copy(alpha = 0.55f))
            .border(
                width = if (selecionada) 2.dp else 1.dp,
                color = if (selecionada) cor else Color.White.copy(alpha = 0.12f),
                shape = forma
            )
            // Sem ondulação: o efeito aqui é o próprio giro do carrossel.
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box {
            // Miniatura: fundo com brilho da cor da categoria e o ícone grande.
            Box(
                modifier = Modifier
                    .size(width = 154.dp, height = 100.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(cor.copy(alpha = 0.38f), Color(0xFF14122A), cor.copy(alpha = 0.16f))
                        )
                    )
                    .border(1.dp, cor.copy(alpha = 0.35f), RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(cor.copy(alpha = 0.22f))
                        .border(1.5.dp, cor.copy(alpha = 0.7f), RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(categoria.icon(), null, tint = cor, modifier = Modifier.size(34.dp))
                }
            }
            if (selecionada) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(cor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Check, null, tint = Color(0xFF0E0D1A), modifier = Modifier.size(15.dp))
                }
            }
        }
        Text(
            text = stringResource(categoria.labelRes()),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp)
        )
        Text(
            text = if (quantos == null) "…" else "$quantos · $tamanho",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

private fun DocCategory.labelRes(): Int = when (this) {
    DocCategory.ALL -> R.string.doc_all
    DocCategory.PDF -> R.string.doc_pdf
    DocCategory.WORD -> R.string.doc_word
    DocCategory.EXCEL -> R.string.doc_excel
    DocCategory.POWERPOINT -> R.string.doc_powerpoint
    DocCategory.MARKDOWN -> R.string.doc_markdown
    DocCategory.TXT -> R.string.doc_txt
    DocCategory.HTML -> R.string.doc_html
    DocCategory.XML -> R.string.doc_xml
    DocCategory.SVG -> R.string.doc_svg
    DocCategory.OTHER -> R.string.doc_other
}

private fun DocCategory.icon(): ImageVector = when (this) {
    DocCategory.ALL -> Icons.Rounded.FolderCopy
    DocCategory.PDF -> Icons.Rounded.PictureAsPdf
    DocCategory.WORD -> Icons.Rounded.Description
    DocCategory.EXCEL -> Icons.Rounded.TableChart
    DocCategory.POWERPOINT -> Icons.Rounded.Slideshow
    DocCategory.MARKDOWN -> Icons.Rounded.EditNote
    DocCategory.TXT -> Icons.Rounded.TextSnippet
    DocCategory.HTML -> Icons.Rounded.Language
    DocCategory.XML -> Icons.Rounded.Code
    DocCategory.SVG -> Icons.Rounded.Palette
    DocCategory.OTHER -> Icons.Rounded.InsertDriveFile
}

private fun DocCategory.color(): Color = when (this) {
    DocCategory.ALL -> Color(0xFFB98CFF)
    DocCategory.PDF -> Color(0xFFFF6B6B)
    DocCategory.WORD -> Color(0xFF4F8BFF)
    DocCategory.EXCEL -> Color(0xFF34C77B)
    DocCategory.POWERPOINT -> Color(0xFFFF8A4C)
    DocCategory.MARKDOWN -> Color(0xFFC77DFF)
    DocCategory.TXT -> Color(0xFFB0B6C8)
    DocCategory.HTML -> Color(0xFFFFB84D)
    DocCategory.XML -> Color(0xFF3FD6F5)
    DocCategory.SVG -> Color(0xFFFF7EB6)
    DocCategory.OTHER -> Color(0xFF9AA7FF)
}

// ---- Olhar dentro de uma pasta -----------------------------------------------------

/**
 * Explorador só para olhar: entra nas subpastas e abre os arquivos no
 * visualizador. Nada é apagado aqui — apagar fica na lista de antes.
 */
@Composable
internal fun FolderBrowser(pasta: CleanupFile, viewModel: CleanupViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val vibrar = rememberTapHaptic()
    val escopo = rememberCoroutineScope()
    var caminhos by remember { mutableStateOf(listOf(pasta.path)) }
    val atual = caminhos.last()
    var itens by remember { mutableStateOf<List<CleanupFile>?>(null) }
    var carregando by remember { mutableStateOf(true) }
    var preparando by remember { mutableStateOf(false) }
    var falhouAbrir by remember { mutableStateOf(false) }
    var vendo by remember { mutableStateOf<Pair<List<CleanupFile>, Int>?>(null) }

    LaunchedEffect(atual) {
        carregando = true
        itens = null
        itens = viewModel.listFolder(atual)?.sortedWith(
            compareByDescending<CleanupFile> { it.kind == FileKind.FOLDER }.thenByDescending { it.modifiedAt }
        )
        carregando = false
    }
    // Ao fechar, some com as cópias temporárias feitas para olhar.
    DisposableEffect(Unit) { onDispose { viewModel.clearPreviews() } }

    val voltar: () -> Unit = {
        vibrar()
        if (caminhos.size > 1) caminhos = caminhos.dropLast(1) else onDismiss()
    }
    val abrirItem: (CleanupFile) -> Unit = abrir@{ item ->
        if (item.kind == FileKind.FOLDER) {
            vibrar()
            caminhos = caminhos + item.path
            return@abrir
        }
        // Abre na hora; o que estiver em Android/data e obb é lido pelo
        // Shizuku dentro do visualizador, sem copiar.
        val arquivos = itens.orEmpty().filter { it.kind != FileKind.FOLDER }
        vendo = arquivos to arquivos.indexOfFirst { it.path == item.path }.coerceAtLeast(0)
    }

    Dialog(
        onDismissRequest = voltar,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        SemAnimacaoDeJanela()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0B0B12))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = voltar) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = atual.substringAfterLast('/'),
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = atual.removePrefix(android.os.Environment.getExternalStorageDirectory().absolutePath),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.6f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Visibility, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
                    Text(
                        text = stringResource(R.string.folder_view_only),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
                Spacer(Modifier.height(8.dp))

                val lista = itens
                when {
                    carregando -> CentroTexto(null)
                    lista == null -> CentroTexto(stringResource(R.string.folder_cannot_open))
                    lista.isEmpty() -> CentroTexto(stringResource(R.string.folder_empty))
                    else -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(lista, key = { it.path }) { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White.copy(alpha = 0.05f))
                                    .clickable { abrirItem(item) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FileThumbnail(
                                    file = item,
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
                                        text = item.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = Formatter.formatFileSize(context, item.sizeBytes) + " · " +
                                            DateUtils.getRelativeTimeSpanString(item.modifiedAt),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White.copy(alpha = 0.6f),
                                        maxLines = 1
                                    )
                                }
                                if (item.kind == FileKind.FOLDER) {
                                    Icon(Icons.Rounded.ChevronRight, null, tint = Color.White.copy(alpha = 0.6f))
                                }
                            }
                        }
                    }
                }
            }
            if (preparando) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.5f)),
                    contentAlignment = Alignment.Center
                ) { CircularProgressIndicator() }
            }
        }
    }

    vendo?.let { (lista, indice) ->
        FileViewer(
            files = lista,
            startIndex = indice,
            onDismiss = { vendo = null },
            onDelete = null,
            onOpenWith = { arquivo ->
                escopo.launch {
                    preparando = true
                    viewModel.openWithAwait(arquivo)?.let { runCatching { context.startActivity(it) } } ?: run { falhouAbrir = true }
                    preparando = false
                }
            }
        )
    }
    if (falhouAbrir) {
        AlertDialog(
            onDismissRequest = { falhouAbrir = false },
            containerColor = glassContainerColor(),
            text = { Text(stringResource(R.string.folder_cannot_open_file)) },
            confirmButton = { TextButton(onClick = { falhouAbrir = false }) { Text(stringResource(android.R.string.ok)) } }
        )
    }
}

@Composable
private fun CentroTexto(texto: String?) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 64.dp),
        contentAlignment = Alignment.Center
    ) {
        if (texto == null) {
            CircularProgressIndicator()
        } else {
            Text(
                text = texto,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp)
            )
        }
    }
}
