package com.bgcontrol.plus.ui.screens.cleanup

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Gif
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.bgcontrol.plus.model.CleanupFile
import com.bgcontrol.plus.model.FileKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Ícone e cor de cada tipo de arquivo, para quando não há miniatura. */
fun FileKind.icon(): ImageVector = when (this) {
    FileKind.IMAGE -> Icons.Rounded.Image
    FileKind.GIF -> Icons.Rounded.Gif
    FileKind.VIDEO -> Icons.Rounded.Movie
    FileKind.AUDIO -> Icons.Rounded.AudioFile
    FileKind.PDF -> Icons.Rounded.PictureAsPdf
    FileKind.TEXT -> Icons.Rounded.Code
    FileKind.DOCUMENT -> Icons.Rounded.Description
    FileKind.APK -> Icons.Rounded.Android
    FileKind.FOLDER -> Icons.Rounded.Folder
    FileKind.OTHER -> Icons.Rounded.InsertDriveFile
}

fun FileKind.color(): Color = when (this) {
    FileKind.IMAGE -> Color(0xFF7FB2FF)
    FileKind.GIF -> Color(0xFFFF9BD2)
    FileKind.VIDEO -> Color(0xFFB98CFF)
    FileKind.AUDIO -> Color(0xFF5FE3B5)
    FileKind.PDF -> Color(0xFFFF7A7A)
    FileKind.TEXT -> Color(0xFF3FD6F5)
    FileKind.DOCUMENT -> Color(0xFF6FA8FF)
    FileKind.APK -> Color(0xFF8BE36B)
    FileKind.FOLDER -> Color(0xFFFFC46B)
    FileKind.OTHER -> Color(0xFFB0B6C8)
}

/** Ícone genérico de documento, para listas de documentos sem miniatura. */
val DocumentIcon: ImageVector get() = Icons.Rounded.Description

/**
 * Miniaturas guardadas em memória (até ~24 MB), para a grade não decodificar
 * tudo de novo a cada rolagem.
 */
internal object MiniaturasCache : LruCache<String, Bitmap>(24 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
}

/** Miniatura do arquivo; enquanto carrega (ou se não houver), mostra o ícone do tipo. */
@Composable
fun FileThumbnail(file: CleanupFile, modifier: Modifier = Modifier, iconSize: Int = 28) {
    val context = LocalContext.current
    val imagem by produceState<ImageBitmap?>(initialValue = null, file.path, file.modifiedAt) {
        val chave = "${file.path}:${file.modifiedAt}"
        val pronta = MiniaturasCache.get(chave)
        value = if (pronta != null) {
            pronta.asImageBitmap()
        } else {
            withContext(Dispatchers.IO) {
                runCatching { gerarMiniatura(context, file) }.getOrNull()
            }?.also { MiniaturasCache.put(chave, it) }?.asImageBitmap()
        }
    }
    Box(
        modifier = modifier.background(file.kind.color().copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        val bmp = imagem
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = null,
                contentScale = if (file.kind == FileKind.APK) ContentScale.Fit else ContentScale.Crop,
                modifier = if (file.kind == FileKind.APK) Modifier.size((iconSize + 12).dp) else Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = file.kind.icon(),
                contentDescription = null,
                tint = file.kind.color(),
                modifier = Modifier.size(iconSize.dp)
            )
        }
    }
}

private const val LADO = 256

private suspend fun gerarMiniatura(context: Context, file: CleanupFile): Bitmap? {
    val f = File(file.path)
    // Android/data e obb (Telegram, cache, arquivos grandes): o app não lê,
    // então o arquivo é aberto pelo Shizuku, só para leitura.
    if (!f.canRead()) return miniaturaPeloShizuku(context, file)
    return when (file.kind) {
        FileKind.IMAGE, FileKind.GIF -> decodificarReduzida(f, LADO)
        FileKind.VIDEO -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ThumbnailUtils.createVideoThumbnail(f, Size(LADO, LADO), null)
        } else {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(f.absolutePath)
                r.getFrameAtTime(0)
            } finally {
                r.release()
            }
        }
        FileKind.APK -> {
            val pm = context.packageManager
            val info = pm.getPackageArchiveInfo(f.absolutePath, 0)?.applicationInfo ?: return null
            info.sourceDir = f.absolutePath
            info.publicSourceDir = f.absolutePath
            info.loadIcon(pm).toBitmap(LADO / 2, LADO / 2)
        }
        FileKind.PDF -> primeiraPaginaPdf(f, LADO)
        // Arquivos sem extensão (cache do Instagram, TikTok...) muitas vezes são fotos.
        FileKind.OTHER -> if (f.length() in 1..LIMITE_SONDAGEM) decodificarReduzida(f, LADO) else null
        else -> null
    }
}

/** Até onde vale tentar ler um arquivo sem extensão como foto. */
private const val LIMITE_SONDAGEM = 30L * 1024 * 1024

private suspend fun miniaturaPeloShizuku(context: Context, file: CleanupFile): Bitmap? {
    val shizuku = (context.applicationContext as com.bgcontrol.plus.BgControlApp).container.shizukuManager
    if (!shizuku.isReady) return null
    return when (file.kind) {
        FileKind.IMAGE, FileKind.GIF -> imagemPorDescritor(LADO) { shizuku.openFile(file.path) }
        FileKind.OTHER -> if (file.sizeBytes in 1..LIMITE_SONDAGEM) {
            imagemPorDescritor(LADO) { shizuku.openFile(file.path) }
        } else {
            null
        }
        FileKind.VIDEO -> shizuku.openFile(file.path)?.use { pfd ->
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(pfd.fileDescriptor)
                val quadro = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    r.getScaledFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, LADO, LADO)
                } else {
                    r.getFrameAtTime(1_000_000L)
                }
                quadro ?: r.getFrameAtTime(0)
            } finally {
                r.release()
            }
        }
        // O PdfRenderer fecha o descritor quando é fechado.
        FileKind.PDF -> shizuku.openFile(file.path)?.let { primeiraPaginaPdf(it, LADO) }
        else -> null
    }
}

/** Mesma ideia do decodificarReduzida, lendo por descritor (aberto duas vezes). */
internal suspend fun imagemPorDescritor(lado: Int, abrir: suspend () -> ParcelFileDescriptor?): Bitmap? {
    val limites = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    val primeiro = abrir() ?: return null
    primeiro.use { BitmapFactory.decodeFileDescriptor(it.fileDescriptor, null, limites) }
    if (limites.outWidth <= 0 || limites.outHeight <= 0) return null
    var amostra = 1
    while (limites.outWidth / (amostra * 2) >= lado && limites.outHeight / (amostra * 2) >= lado) {
        amostra *= 2
    }
    return abrir()?.use {
        BitmapFactory.decodeFileDescriptor(it.fileDescriptor, null, BitmapFactory.Options().apply { inSampleSize = amostra })
    }
}

/** Decodifica a imagem já reduzida, sem carregar o tamanho original na memória. */
fun decodificarReduzida(f: File, lado: Int): Bitmap? {
    val limites = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(f.absolutePath, limites)
    if (limites.outWidth <= 0 || limites.outHeight <= 0) return null
    var amostra = 1
    while (limites.outWidth / (amostra * 2) >= lado && limites.outHeight / (amostra * 2) >= lado) {
        amostra *= 2
    }
    return BitmapFactory.decodeFile(
        f.absolutePath,
        BitmapFactory.Options().apply { inSampleSize = amostra }
    )
}

private fun primeiraPaginaPdf(f: File, lado: Int): Bitmap? =
    primeiraPaginaPdf(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY), lado)

private fun primeiraPaginaPdf(descritor: ParcelFileDescriptor, lado: Int): Bitmap? {
    descritor.use { pfd -> synchronized(PdfTrava) {
        PdfRenderer(pfd).use { renderer ->
            if (renderer.pageCount == 0) return null
            renderer.openPage(0).use { pagina ->
                val escala = lado.toFloat() / maxOf(pagina.width, pagina.height)
                val bmp = Bitmap.createBitmap(
                    (pagina.width * escala).toInt().coerceAtLeast(1),
                    (pagina.height * escala).toInt().coerceAtLeast(1),
                    Bitmap.Config.ARGB_8888
                )
                bmp.eraseColor(AndroidColor.WHITE)
                pagina.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                return bmp
            }
        }
    } }
}
