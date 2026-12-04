package com.bgcontrol.plus.ui.screens.cleanup

import android.graphics.Bitmap
import android.content.Context
import android.graphics.SurfaceTexture
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.input.pointer.positionChanged
import com.bgcontrol.plus.BgControlApp
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import android.graphics.Color as AndroidColor
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.pdf.PdfRenderer
import android.media.MediaPlayer
import android.media.AudioManager
import android.net.Uri
import android.webkit.WebView
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeMute
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.text.font.FontFamily
import android.os.Build
import android.os.ParcelFileDescriptor
import android.text.format.DateUtils
import android.text.format.Formatter
import android.widget.ImageView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.vector.ImageVector
import com.bgcontrol.plus.ui.components.rememberTapHaptic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bgcontrol.plus.R
import com.bgcontrol.plus.model.CleanupFile
import com.bgcontrol.plus.model.FileKind
import com.bgcontrol.plus.ui.components.GlassActionButton
import com.bgcontrol.plus.ui.theme.glassContainerColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Visualizador em tela cheia: foto (com zoom de pinça), GIF e figurinha
 * animados, vídeo com controles, áudio/nota de voz com play e barra, PDF
 * página por página. O resto (documentos, APK) abre em outro app. Dá para
 * apagar daqui mesmo.
 */
@Composable
fun FileViewer(
    files: List<CleanupFile>,
    startIndex: Int,
    onDismiss: () -> Unit,
    /** null = só olhar (pastas de sobras): sem botão de apagar. */
    onDelete: ((CleanupFile) -> Unit)?,
    onOpenWith: (CleanupFile) -> Unit
) {
    if (files.isEmpty()) return
    // Arrastar para o lado troca de arquivo (como numa galeria).
    val pager = rememberPagerState(initialPage = startIndex.coerceIn(0, files.lastIndex)) { files.size }
    val indice = pager.currentPage.coerceIn(0, files.lastIndex)
    val file = files[indice]
    var confirmar by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val vibrar = rememberTapHaptic()
    val escopo = rememberCoroutineScope()
    val irPara: (Int) -> Unit = { alvo ->
        if (alvo in files.indices) {
            vibrar()
            escopo.launch { pager.animateScrollToPage(alvo) }
        }
    }
    val nav = Navegacao(
        temAnterior = indice > 0,
        temProximo = indice < files.lastIndex,
        anterior = { irPara(pager.currentPage - 1) },
        proximo = { irPara(pager.currentPage + 1) }
    )
    // Vibra de leve quando a troca termina pelo arrasto.
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.drop(1).collect { vibrar() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        SemAnimacaoDeJanela()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF07070C))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(top = 64.dp),
                contentAlignment = Alignment.Center
            ) {
                HorizontalPager(
                    state = pager,
                    // Fotos vizinhas já ficam prontas, no tamanho certo, para o
                    // arrasto não mostrar nada pequeno. Vídeo e áudio só tocam
                    // na página da tela.
                    beyondViewportPageCount = 1,
                    key = { files[it].path },
                    modifier = Modifier.fillMaxSize()
                ) { pagina ->
                    val item = files[pagina]
                    val foto = item.kind == FileKind.IMAGE || item.kind == FileKind.GIF
                    if (foto || pagina == pager.settledPage) {
                        key(item.path) {
                            when (item.kind) {
                                FileKind.IMAGE, FileKind.GIF -> ImagemViewer(item)
                                FileKind.VIDEO -> VideoViewer(item, nav)
                                FileKind.AUDIO -> AudioViewer(item, nav)
                                FileKind.PDF -> PdfViewer(item)
                                FileKind.TEXT -> if (DocumentRender.suporta(item.name)) {
                                    DocumentoViewer(item) { onOpenWith(item) }
                                } else {
                                    TextoViewer(item)
                                }
                                // Word, Excel, PowerPoint, EPUB...: dentro do app.
                                FileKind.DOCUMENT -> if (DocumentRender.suporta(item.name)) {
                                    DocumentoViewer(item) { onOpenWith(item) }
                                } else {
                                    OutroViewer(item) { onOpenWith(item) }
                                }
                                FileKind.APK, FileKind.FOLDER, FileKind.OTHER -> OutroViewer(item) { onOpenWith(item) }
                            }
                        }
                    } else {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            FileThumbnail(
                                file = item,
                                iconSize = 56,
                                modifier = Modifier
                                    .fillMaxWidth(0.6f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(24.dp))
                            )
                        }
                    }
                }
            }

            // Barra de cima: voltar, nome, posição, abrir com outro app e apagar.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xCC07070C))
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = file.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(Formatter.formatFileSize(context, file.sizeBytes))
                            append(" · ")
                            append(
                                DateUtils.formatDateTime(
                                    context,
                                    file.modifiedAt,
                                    DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH
                                )
                            )
                            if (files.size > 1) append(" · ${indice + 1}/${files.size}")
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { onOpenWith(file) }) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, stringResource(R.string.cleanup_open_with), tint = Color.White)
                }
                if (onDelete != null) {
                    IconButton(onClick = { confirmar = true }) {
                        Icon(Icons.Rounded.Delete, stringResource(R.string.cleanup_delete), tint = Color(0xFFFF8A8A))
                    }
                }
            }
        }
    }

    if (confirmar && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmar = false },
            containerColor = glassContainerColor(),
            title = { Text(stringResource(R.string.cleanup_delete_one_title)) },
            text = { Text(file.name) },
            confirmButton = {
                TextButton(onClick = {
                    confirmar = false
                    onDelete(file)
                }) { Text(stringResource(R.string.cleanup_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmar = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

/** Anterior/próximo da lista aberta. */
private class Navegacao(
    val temAnterior: Boolean,
    val temProximo: Boolean,
    val anterior: () -> Unit,
    val proximo: () -> Unit
)

@Composable
private fun BotaoNavegar(
    icon: ImageVector,
    descricao: String,
    ativo: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tamanho: Int = 56
) {
    IconButton(
        onClick = onClick,
        enabled = ativo,
        modifier = modifier
            .size(tamanho.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = if (ativo) 0.14f else 0.04f))
    ) {
        Icon(
            imageVector = icon,
            contentDescription = descricao,
            tint = Color.White.copy(alpha = if (ativo) 1f else 0.3f),
            modifier = Modifier.size((tamanho * 0.55f).dp)
        )
    }
}

/**
 * Controles de vídeo e áudio: barra de tempo; anterior, play/pausa e próximo
 * juntos; e embaixo o volume (diminuir, mutar/desmutar, aumentar).
 */
@Composable
private fun ControlesPlayer(
    posicao: Int,
    duracao: Int,
    tocando: Boolean,
    onSeek: (Int) -> Unit,
    onPlayPause: () -> Unit,
    nav: Navegacao
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            // Folga embaixo para nada ficar atrás da barra de navegação do Android.
            .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Slider(
            value = if (duracao > 0) (posicao.toFloat() / duracao).coerceIn(0f, 1f) else 0f,
            onValueChange = { f -> onSeek((f * duracao).toInt()) }
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(tempo(posicao), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelMedium)
            Text(tempo(duracao), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelMedium)
        }
        Spacer(Modifier.height(12.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(28.dp)
        ) {
            BotaoNavegar(
                icon = Icons.Rounded.SkipPrevious,
                descricao = stringResource(R.string.viewer_previous),
                ativo = nav.temAnterior,
                onClick = nav.anterior
            )
            IconButton(
                onClick = onPlayPause,
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            ) {
                Icon(
                    imageVector = if (tocando) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(if (tocando) R.string.viewer_pause else R.string.viewer_play),
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(42.dp)
                )
            }
            BotaoNavegar(
                icon = Icons.Rounded.SkipNext,
                descricao = stringResource(R.string.viewer_next),
                ativo = nav.temProximo,
                onClick = nav.proximo
            )
        }
        Spacer(Modifier.height(20.dp))
        ControleVolume()
    }
}

/** Volume de mídia do aparelho: diminuir, mutar/desmutar e aumentar. */
@Composable
private fun ControleVolume() {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    val maximo = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var nivel by remember { mutableIntStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC)) }
    var mudo by remember { mutableStateOf(audio.isStreamMute(AudioManager.STREAM_MUSIC)) }
    val vibrar = rememberTapHaptic()

    fun ler() {
        nivel = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        mudo = audio.isStreamMute(AudioManager.STREAM_MUSIC)
    }
    fun ajustar(direcao: Int) {
        vibrar()
        runCatching { audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direcao, 0) }
        ler()
    }
    // Acompanha também os botões físicos de volume.
    LaunchedEffect(Unit) {
        while (true) {
            ler()
            delay(400)
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        BotaoVolume(Icons.AutoMirrored.Rounded.VolumeDown, stringResource(R.string.viewer_volume_down)) {
            ajustar(AudioManager.ADJUST_LOWER)
        }
        BotaoVolume(
            icon = if (mudo) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeMute,
            descricao = stringResource(if (mudo) R.string.viewer_unmute else R.string.viewer_mute),
            destaque = mudo
        ) {
            ajustar(if (mudo) AudioManager.ADJUST_UNMUTE else AudioManager.ADJUST_MUTE)
        }
        BotaoVolume(Icons.AutoMirrored.Rounded.VolumeUp, stringResource(R.string.viewer_volume_up)) {
            ajustar(AudioManager.ADJUST_RAISE)
        }
    }
    Spacer(Modifier.height(10.dp))
    LinearProgressIndicator(
        progress = { if (mudo) 0f else nivel.toFloat() / maximo },
        modifier = Modifier
            .fillMaxWidth(0.6f)
            .height(4.dp)
            .clip(CircleShape)
    )
    Text(
        text = if (mudo) {
            stringResource(R.string.viewer_muted)
        } else {
            stringResource(R.string.viewer_volume_level, nivel * 100 / maximo)
        },
        style = MaterialTheme.typography.labelMedium,
        color = Color.White.copy(alpha = 0.7f),
        modifier = Modifier.padding(top = 6.dp)
    )
}

@Composable
private fun BotaoVolume(icon: ImageVector, descricao: String, destaque: Boolean = false, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(
                if (destaque) MaterialTheme.colorScheme.error.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.10f)
            )
    ) {
        Icon(
            imageVector = icon,
            contentDescription = descricao,
            tint = if (destaque) MaterialTheme.colorScheme.error else Color.White,
            modifier = Modifier.size(26.dp)
        )
    }
}

// ---- Imagem / GIF / figurinha --------------------------------------------

@Composable
private fun ImagemViewer(file: CleanupFile) {
    val context = LocalContext.current
    val desenho by produceState<Drawable?>(initialValue = null, file.path) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                if (!File(file.path).canRead()) {
                    // Android/data e obb: lido pelo Shizuku, sem copiar o arquivo.
                    imagemProtegida(context, file)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    // ImageDecoder anima GIF e figurinhas .webp animadas sozinho.
                    ImageDecoder.decodeDrawable(ImageDecoder.createSource(File(file.path))) { decoder, info, _ ->
                        val maior = maxOf(info.size.width, info.size.height)
                        if (maior > 2048) {
                            val escala = 2048f / maior
                            decoder.setTargetSize(
                                (info.size.width * escala).toInt().coerceAtLeast(1),
                                (info.size.height * escala).toInt().coerceAtLeast(1)
                            )
                        }
                    }
                } else {
                    decodificarReduzida(File(file.path), 2048)?.let { BitmapDrawable(context.resources, it) }
                }
            }.getOrNull()
        }
    }
    var escala by remember { mutableFloatStateOf(1f) }
    var deslocamento by remember { mutableStateOf(Offset.Zero) }

    val d = desenho
    if (d == null) {
        // Enquanto decodifica: a miniatura já pronta, ocupando a tela inteira
        // no tamanho final — a foto só fica nítida, sem crescer.
        val previa = remember(file.path) { MiniaturasCache.get("${file.path}:${file.modifiedAt}")?.asImageBitmap() }
        if (previa != null) {
            Image(
                bitmap = previa,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }
        return
    }
    AndroidView(
        factory = { ctx ->
            ImageView(ctx).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                adjustViewBounds = true
            }
        },
        update = { view ->
            if (view.drawable !== d) {
                view.setImageDrawable(d)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && d is AnimatedImageDrawable) d.start()
            }
        },
        modifier = Modifier
            .fillMaxSize()
            // Pinça com dois dedos para dar zoom; com zoom, um dedo arrasta a foto.
            // Sem zoom, um dedo fica livre para arrastar para a próxima foto.
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val evento = awaitPointerEvent()
                        val dedos = evento.changes.count { it.pressed }
                        if (dedos > 1 || escala > 1f) {
                            escala = (escala * evento.calculateZoom()).coerceIn(1f, 5f)
                            deslocamento = if (escala <= 1f) Offset.Zero else deslocamento + evento.calculatePan()
                            evento.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (evento.changes.any { it.pressed })
                }
            }
            // Dois toques: volta ao tamanho normal.
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = {
                    escala = if (escala > 1f) 1f else 2.5f
                    deslocamento = Offset.Zero
                })
            }
            .graphicsLayer {
                scaleX = escala
                scaleY = escala
                translationX = deslocamento.x
                translationY = deslocamento.y
            }
    )
}

// ---- Vídeo e áudio: um só tocador ------------------------------------------

/** Estado do tocador da tela (vídeo ou áudio). */
private class EstadoTocador {
    var player by mutableStateOf<MediaPlayer?>(null)
    var tocando by mutableStateOf(false)
    var posicao by mutableIntStateOf(0)
    var duracao by mutableIntStateOf(0)
    var erro by mutableStateOf(false)
    var largura by mutableIntStateOf(0)
    var altura by mutableIntStateOf(0)
    var superficie: Surface? = null

    fun playPause() {
        val p = player ?: return
        if (tocando) p.pause() else p.start()
        tocando = !tocando
    }

    fun irPara(ms: Int) {
        posicao = ms
        player?.seekTo(ms)
    }
}

/**
 * Abre o arquivo (direto, ou pelo Shizuku em Android/data e obb, sem copiar),
 * prepara fora da tela principal e começa a tocar. Ao sair, libera tudo.
 */
@Composable
private fun rememberTocador(file: CleanupFile, onFim: () -> Unit): EstadoTocador {
    val context = LocalContext.current
    val fim by rememberUpdatedState(onFim)
    val estado = remember(file.path) { EstadoTocador() }
    LaunchedEffect(file.path) {
        val mp = MediaPlayer()
        try {
            val pronto = try {
                val pfd = abrirDescritor(context, file.path)
                if (pfd == null) {
                    false
                } else {
                    pfd.use { mp.setDataSource(it.fileDescriptor) }
                    mp.setOnVideoSizeChangedListener { _, w, h ->
                        estado.largura = w
                        estado.altura = h
                    }
                    mp.setOnCompletionListener {
                        estado.tocando = false
                        estado.posicao = estado.duracao
                        fim()
                    }
                    mp.setOnErrorListener { _, _, _ ->
                        estado.erro = true
                        estado.tocando = false
                        true
                    }
                    estado.superficie?.let { mp.setSurface(it) }
                    withContext(Dispatchers.IO) { mp.prepare() }
                    true
                }
            } catch (c: kotlinx.coroutines.CancellationException) {
                throw c
            } catch (t: Throwable) {
                false
            }
            if (!pronto) {
                estado.erro = true
                awaitCancellation()
            }
            estado.duracao = mp.duration
            estado.player = mp
            mp.start()
            estado.tocando = true
            while (true) {
                if (estado.tocando) estado.posicao = runCatching { mp.currentPosition }.getOrDefault(estado.posicao)
                delay(250)
            }
        } finally {
            estado.player = null
            estado.tocando = false
            runCatching { mp.release() }
        }
    }
    return estado
}

@Composable
private fun VideoViewer(file: CleanupFile, nav: Navegacao) {
    val estado = rememberTocador(file, onFim = nav.proximo)
    Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            val proporcao = if (estado.largura > 0 && estado.altura > 0) {
                estado.largura.toFloat() / estado.altura
            } else {
                16f / 9f
            }
            AndroidView(
                factory = { ctx ->
                    TextureView(ctx).apply {
                        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                                val sup = Surface(st)
                                estado.superficie = sup
                                estado.player?.setSurface(sup)
                            }
                            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) = Unit
                            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                                runCatching { estado.player?.setSurface(null) }
                                estado.superficie?.release()
                                estado.superficie = null
                                return true
                            }
                            override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(proporcao)
                    .pointerInput(Unit) { detectTapGestures(onTap = { estado.playPause() }) }
            )
            when {
                estado.erro -> Text(stringResource(R.string.cleanup_cannot_play), color = Color.White.copy(alpha = 0.8f))
                estado.player == null -> CircularProgressIndicator()
            }
        }
        ControlesPlayer(
            posicao = estado.posicao,
            duracao = estado.duracao,
            tocando = estado.tocando,
            onSeek = estado::irPara,
            onPlayPause = estado::playPause,
            nav = nav
        )
    }
}

// ---- Áudio / nota de voz -------------------------------------------------

@Composable
private fun AudioViewer(file: CleanupFile, nav: Navegacao) {
    // Terminou: passa para o próximo, como as notas de voz no WhatsApp.
    val estado = rememberTocador(file, onFim = nav.proximo)
    Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(140.dp)
                        .clip(CircleShape)
                        .background(FileKind.AUDIO.color().copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(FileKind.AUDIO.icon(), null, tint = FileKind.AUDIO.color(), modifier = Modifier.size(64.dp))
                }
                if (estado.erro) {
                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.cleanup_cannot_play), color = Color.White.copy(alpha = 0.8f))
                }
            }
        }
        ControlesPlayer(
            posicao = estado.posicao,
            duracao = estado.duracao,
            tocando = estado.tocando,
            onSeek = estado::irPara,
            onPlayPause = estado::playPause,
            nav = nav
        )
    }
}

/**
 * Abre o arquivo só para leitura: direto quando o app enxerga, e pelo Shizuku
 * em Android/data e obb — sem copiar nada, por maior que o arquivo seja.
 */
internal suspend fun abrirDescritor(context: Context, path: String): ParcelFileDescriptor? =
    withContext(Dispatchers.IO) {
        val f = File(path)
        if (f.canRead()) {
            runCatching { ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY) }.getOrNull()
        } else {
            val shizuku = (context.applicationContext as BgControlApp).container.shizukuManager
            if (shizuku.isReady) shizuku.openFile(path) else null
        }
    }

/** Foto de pasta protegida: animada (GIF/WebP) se couber na memória, senão reduzida. */
private suspend fun imagemProtegida(context: Context, file: CleanupFile): Drawable? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && file.sizeBytes in 1..LIMITE_IMAGEM_MEMORIA) {
        val bytes = abrirDescritor(context, file.path)?.let { pfd ->
            ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes() }
        } ?: return null
        return ImageDecoder.decodeDrawable(ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes))) { decoder, info, _ ->
            val maior = maxOf(info.size.width, info.size.height)
            if (maior > 2048) {
                val escala = 2048f / maior
                decoder.setTargetSize(
                    (info.size.width * escala).toInt().coerceAtLeast(1),
                    (info.size.height * escala).toInt().coerceAtLeast(1)
                )
            }
        }
    }
    return imagemPorDescritor(2048) { abrirDescritor(context, file.path) }
        ?.let { BitmapDrawable(context.resources, it) }
}

private const val LIMITE_IMAGEM_MEMORIA = 40L * 1024 * 1024

/** Uma só trava para todo uso do PdfRenderer no app (visualizador e miniaturas). */
internal object PdfTrava

/** Tira a animação de abrir da janela do visualizador: abre direto em tela cheia. */
@Composable
internal fun SemAnimacaoDeJanela() {
    val view = LocalView.current
    LaunchedEffect(view) {
        (view.parent as? DialogWindowProvider)?.window?.setWindowAnimations(0)
    }
}

// ---- Word, Excel, PowerPoint, EPUB, CSV, Markdown, RTF ----------------------------

/** Documento convertido em página e mostrado aqui mesmo, sem outro app. */
@Composable
private fun DocumentoViewer(file: CleanupFile, onOpenWith: () -> Unit) {
    val context = LocalContext.current
    var pronto by remember(file.path) { mutableStateOf(false) }
    val html by produceState<String?>(null, file.path) {
        value = withContext(Dispatchers.IO) {
            abrirDescritor(context, file.path)?.let { pfd ->
                ParcelFileDescriptor.AutoCloseInputStream(pfd).use { DocumentRender.paraHtml(file.name, it) }
            }
        }
        pronto = true
    }
    val pagina = html
    when {
        pagina != null -> AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    // Só mostra: sem JavaScript, sem rede, sem acesso a arquivos.
                    settings.javaScriptEnabled = false
                    settings.allowFileAccess = false
                    settings.blockNetworkLoads = true
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    setBackgroundColor(AndroidColor.WHITE)
                }
            },
            update = { web ->
                if (web.tag != pagina) {
                    web.tag = pagina
                    web.loadDataWithBaseURL(null, pagina, "text/html", "utf-8", null)
                }
            },
            onRelease = { it.destroy() },
            modifier = Modifier.fillMaxSize()
        )
        !pronto -> CircularProgressIndicator()
        else -> OutroViewer(file, onOpenWith)
    }
}

private fun tempo(ms: Int): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

// ---- PDF --------------------------------------------------------------------

@Composable
private fun PdfViewer(file: CleanupFile) {
    // O PdfRenderer só deixa uma página aberta por vez, e o motor de PDF do
    // Android não aguenta dois usos ao mesmo tempo (era o que fechava o app):
    // tudo passa pela mesma trava, inclusive as miniaturas.
    val context = LocalContext.current
    var carregando by remember(file.path) { mutableStateOf(true) }
    val documento by produceState<Pair<ParcelFileDescriptor, PdfRenderer>?>(null, file.path) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val pfd = abrirDescritor(context, file.path) ?: return@runCatching null
                synchronized(PdfTrava) { pfd to PdfRenderer(pfd) }
            }.getOrNull()
        }
        carregando = false
    }
    // Guarda o valor de agora: antes o onDispose lia o "documento" já trocado
    // e fechava o PDF recém-aberto — a página seguinte desenhava num PDF
    // fechado e o app caía.
    val doc = documento
    DisposableEffect(doc) {
        onDispose {
            doc?.let { (pfd, renderer) ->
                // Fecha fora da tela principal e só depois da página que estiver desenhando.
                Thread {
                    synchronized(PdfTrava) {
                        runCatching { renderer.close() }
                        runCatching { pfd.close() }
                    }
                }.start()
            }
        }
    }
    if (doc == null) {
        if (carregando) {
            CircularProgressIndicator()
        } else {
            Text(stringResource(R.string.cleanup_cannot_open), color = Color.White.copy(alpha = 0.8f))
        }
        return
    }
    val renderer = doc.second
    val largura = (LocalConfiguration.current.screenWidthDp * 2).coerceAtMost(1600)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(renderer.pageCount) { indice ->
            val pagina by produceState<ImageBitmap?>(initialValue = null, indice) {
                value = withContext(Dispatchers.IO) {
                    synchronized(PdfTrava) {
                        runCatching {
                            renderer.openPage(indice).use { p ->
                                val escala = largura.toFloat() / p.width
                                val bmp = Bitmap.createBitmap(
                                    largura,
                                    (p.height * escala).toInt().coerceAtLeast(1),
                                    Bitmap.Config.ARGB_8888
                                )
                                bmp.eraseColor(AndroidColor.WHITE)
                                p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                bmp.asImageBitmap()
                            }
                        }.getOrNull()
                    }
                }
            }
            val bmp = pagina
            if (bmp == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.707f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center
                ) { CircularProgressIndicator() }
            } else {
                Image(
                    bitmap = bmp,
                    contentDescription = null,
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                )
            }
        }
    }
}

// ---- Outros (documentos, APK) ----------------------------------------------

// ---- Texto, Markdown, HTML, XML, SVG ------------------------------------------

/**
 * HTML e SVG aparecem desenhados (sem JavaScript); os outros textos aparecem
 * como texto, até ~256 KB.
 */
@Composable
private fun TextoViewer(file: CleanupFile) {
    val ext = file.name.substringAfterLast('.', "").lowercase()
    val context = LocalContext.current
    val legivel = remember(file.path) { File(file.path).canRead() }
    if (legivel && ext in setOf("html", "htm", "xhtml", "svg")) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = false
                    settings.allowFileAccess = true
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    setBackgroundColor(AndroidColor.WHITE)
                    loadUrl(Uri.fromFile(File(file.path)).toString())
                }
            },
            onRelease = { it.destroy() },
            modifier = Modifier.fillMaxSize()
        )
        return
    }
    val linhas by produceState<List<String>?>(null, file.path) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val pfd = abrirDescritor(context, file.path) ?: return@runCatching emptyList<String>()
                ParcelFileDescriptor.AutoCloseInputStream(pfd).use { entrada ->
                    val bytes = ByteArray(LIMITE_TEXTO)
                    val lidos = entrada.read(bytes).coerceAtLeast(0)
                    String(bytes, 0, lidos, Charsets.UTF_8).lines()
                }
            }.getOrDefault(emptyList())
        }
    }
    val lista = linhas
    if (lista == null) {
        CircularProgressIndicator()
        return
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        contentPadding = PaddingValues(vertical = 12.dp)
    ) {
        items(lista.size) { i ->
            Text(
                text = lista[i],
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = Color.White.copy(alpha = 0.9f)
            )
        }
    }
}

private const val LIMITE_TEXTO = 256 * 1024

@Composable
private fun OutroViewer(file: CleanupFile, onOpenWith: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        FileThumbnail(
            file = file,
            iconSize = 56,
            modifier = Modifier
                .size(140.dp)
                .clip(RoundedCornerShape(32.dp))
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = file.name,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(24.dp))
        GlassActionButton(
            text = stringResource(
                if (file.kind == FileKind.APK) R.string.cleanup_install else R.string.cleanup_open_with
            ),
            icon = Icons.AutoMirrored.Rounded.OpenInNew,
            tint = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.primary,
            onClick = onOpenWith
        )
    }
}
