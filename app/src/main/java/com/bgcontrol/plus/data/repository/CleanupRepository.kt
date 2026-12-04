package com.bgcontrol.plus.data.repository

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.webkit.MimeTypeMap
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.bgcontrol.plus.model.CleanupFile
import com.bgcontrol.plus.model.CleanupTag
import com.bgcontrol.plus.model.DocCategory
import com.bgcontrol.plus.model.FileKind
import com.bgcontrol.plus.model.SocialApp
import com.bgcontrol.plus.model.SocialCategory
import com.bgcontrol.plus.model.WaCategory
import com.bgcontrol.plus.model.WaCategorySummary
import com.bgcontrol.plus.model.WaSection
import com.bgcontrol.plus.model.WhatsAppVariant
import com.bgcontrol.plus.shizuku.ShizukuManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/**
 * Limpeza geral: arquivos do WhatsApp e APKs baixados.
 *
 * Tudo é lido direto do armazenamento, então o app precisa do acesso a
 * "todos os arquivos" (Android 11+) ou de ler/gravar o armazenamento (8–10).
 * Com o Shizuku ativo esse acesso é concedido sozinho; sem ele, o usuário
 * concede na tela do Android. Se apagar pelo app falhar, o Shizuku apaga.
 *
 * Pastas do WhatsApp:
 *  - Android 11+: Android/media/com.whatsapp/WhatsApp/Media
 *  - antigo:      WhatsApp/Media (na raiz do armazenamento)
 * O Business usa o mesmo esquema com "WhatsApp Business".
 */
class CleanupRepository(
    private val context: Context,
    private val shizuku: ShizukuManager
) {

    private val raiz: File get() = Environment.getExternalStorageDirectory()

    // ---- Acesso ao armazenamento ------------------------------------------

    fun hasStorageAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        }

    fun shizukuReady(): Boolean = shizuku.isReady

    /** Concede o acesso pelo Shizuku. Devolve se ficou concedido. */
    suspend fun grantStorageAccessWithShizuku(): Boolean {
        if (!shizuku.isReady) return false
        val pacote = context.packageName
        val cmd = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            "appops set $pacote MANAGE_EXTERNAL_STORAGE allow"
        } else {
            "pm grant $pacote android.permission.READ_EXTERNAL_STORAGE 2>/dev/null; " +
                "pm grant $pacote android.permission.WRITE_EXTERNAL_STORAGE 2>/dev/null"
        }
        withTimeoutOrNull(PRAZO_MS) { shizuku.exec(cmd) }
        return hasStorageAccess()
    }

    /** Tela do Android onde o usuário concede o acesso na mão. */
    fun storageAccessIntent(): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                .setData(Uri.fromParts("package", context.packageName, null))
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.fromParts("package", context.packageName, null))
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    // ---- WhatsApp -----------------------------------------------------------

    /** Pasta "Media" do WhatsApp indicado, se existir neste aparelho. */
    fun mediaDir(variant: WhatsAppVariant): File? {
        val pasta = variant.folderPrefix
        return listOf(
            File(raiz, "Android/media/${variant.packageName}/$pasta/Media"),
            File(raiz, "$pasta/Media")
        ).firstOrNull { it.isDirectory }
    }

    /** Variantes do WhatsApp com pasta de mídia neste aparelho. */
    fun installedVariants(): List<WhatsAppVariant> =
        WhatsAppVariant.entries.filter { mediaDir(it) != null }

    /** Arquivos de uma categoria/aba, do mais recente para o mais antigo. */
    suspend fun listWhatsApp(
        variant: WhatsAppVariant,
        category: WaCategory,
        section: WaSection
    ): List<CleanupFile> = withContext(Dispatchers.IO) {
        val media = mediaDir(variant) ?: return@withContext emptyList()
        val base = File(media, category.folderFor(variant))
        val pasta = when (section) {
            WaSection.SENT -> File(base, "Sent")
            WaSection.PRIVATE -> File(base, "Private")
            WaSection.RECEIVED, WaSection.ALL -> base
        }
        if (!pasta.isDirectory) return@withContext emptyList()
        val arquivos = if (category.recursive) {
            pasta.walkTopDown().filter { it.isFile }.toList()
        } else {
            // Recebidos: só os arquivos da raiz — Sent e Private são outras abas.
            pasta.listFiles()?.filter { it.isFile }.orEmpty()
        }
        arquivos
            .filter { !it.name.startsWith(".nomedia") }
            .map { it.toCleanupFile() }
            .sortedByDescending { it.modifiedAt }
    }

    /** Quantidade e tamanho de cada categoria, somando todas as abas. */
    suspend fun summarize(variant: WhatsAppVariant): List<WaCategorySummary> =
        withContext(Dispatchers.IO) {
            WaCategory.entries.map { categoria ->
                var quantos = 0
                var bytes = 0L
                categoria.sections.forEach { aba ->
                    listWhatsApp(variant, categoria, aba).forEach {
                        quantos++
                        bytes += it.sizeBytes
                    }
                }
                WaCategorySummary(categoria, quantos, bytes)
            }
        }

    // ---- APKs ---------------------------------------------------------------

    /**
     * Procura arquivos .apk (e variantes .apks/.xapk) em todo o armazenamento.
     * Pula Android/data e Android/obb, que nenhum app comum consegue ler.
     * [onProgress] recebe quantas pastas já foram olhadas.
     */
    suspend fun findApks(onProgress: (Int) -> Unit): List<CleanupFile> = withContext(Dispatchers.IO) {
        val achados = mutableListOf<CleanupFile>()
        var pastas = 0
        val pular = setOf(
            File(raiz, "Android/data").absolutePath,
            File(raiz, "Android/obb").absolutePath
        )
        val fila = ArrayDeque<File>()
        fila.add(raiz)
        while (fila.isNotEmpty()) {
            ensureActive()
            val pasta = fila.removeFirst()
            val itens = pasta.listFiles() ?: continue
            pastas++
            if (pastas % 50 == 0) onProgress(pastas)
            for (item in itens) {
                if (item.isDirectory) {
                    if (item.absolutePath !in pular) fila.add(item)
                } else if (EXT_APK.any { item.name.endsWith(it, ignoreCase = true) }) {
                    achados += item.toCleanupFile()
                }
            }
        }
        onProgress(pastas)
        achados.sortedByDescending { it.sizeBytes }
    }

    // ---- Apagar e abrir -----------------------------------------------------

    /**
     * Apaga os arquivos. Tenta pelo próprio app; o que não sair, tenta pelo
     * Shizuku. Devolve os caminhos que foram apagados de fato.
     */
    suspend fun delete(
        paths: Collection<String>,
        /** Arquivos Grandes: o usuário escolheu arquivos de Android/data e obb, um por um. */
        permitirArquivosPrivados: Boolean = false
    ): Set<String> = withContext(Dispatchers.IO) {
        val sobraram = mutableListOf<String>()
        val apagados = HashSet<String>()
        val privadas = listOf("${raiz.absolutePath}/Android/data/", "${raiz.absolutePath}/Android/obb/")
        for (caminho in paths) {
            val f = File(caminho)
            // Android/data e obb o app não enxerga no Android 11+: vão direto
            // para o Shizuku, e só se forem sobras de verdade.
            if (privadas.any { caminho.startsWith(it) }) {
                if (podeApagarPasta(caminho) || (permitirArquivosPrivados && !File(caminho).isDirectory)) {
                    sobraram += caminho
                }
                continue
            }
            // Pastas só saem se forem das permitidas (sobras, miniaturas,
            // pastas vazias). Nunca uma pasta qualquer do usuário.
            if (f.isDirectory && !podeApagarPasta(caminho)) continue
            val ok = !f.exists() || if (f.isDirectory) f.deleteRecursively() else f.delete()
            if (ok) apagados += caminho else sobraram += caminho
        }
        if (sobraram.isNotEmpty() && shizuku.isReady) {
            sobraram.chunked(40).forEach { lote ->
                val cmd = lote.joinToString(" ") { caminho ->
                    if (podeApagarPasta(caminho) && !File(caminho).isFile) {
                        "rm -rf ${aspas(caminho)};"
                    } else {
                        "rm -f ${aspas(caminho)};"
                    }
                }
                withTimeoutOrNull(PRAZO_MS) { shizuku.exec(cmd) }
            }
            sobraram.forEach { caminho -> if (!existeNoShell(caminho)) apagados += caminho }
        }
        apagados
    }

    /**
     * Pastas que podem ser apagadas inteiras:
     *  - sobra: Android/data/<pacote> ou Android/obb/<pacote>, sem app instalado;
     *  - miniaturas: qualquer pasta ".thumbnails";
     *  - pasta vazia, que não seja uma das pastas padrão do Android.
     */
    private fun podeApagarPasta(caminho: String): Boolean {
        val base = raiz.absolutePath
        if (!caminho.startsWith("$base/")) return false
        val relativo = caminho.removePrefix("$base/").trimEnd('/')
        val partes = relativo.split('/')
        if (partes.size == 3 && partes[0] == "Android" && partes[1] in setOf("data", "obb") &&
            PACOTE.matches(partes[2])
        ) {
            return !pacoteInstalado(partes[2])
        }
        if (partes.last() == ".thumbnails") return true
        val f = File(caminho)
        return f.isDirectory && f.list().isNullOrEmpty() &&
            !(partes.size == 1 && partes[0] in PASTAS_PADRAO) && partes[0] != "Android"
    }

    private suspend fun existeNoShell(caminho: String): Boolean {
        if (File(caminho).exists()) return true
        val r = withTimeoutOrNull(PRAZO_MS) { shizuku.exec("[ -e ${aspas(caminho)} ] && echo s") }
        return r?.output?.trim() == "s"
    }

    // ---- Prints -------------------------------------------------------------

    /** Capturas de tela das pastas que os fabricantes usam. */
    suspend fun screenshots(): List<CleanupFile> = withContext(Dispatchers.IO) {
        listOf("DCIM/Screenshots", "Pictures/Screenshots", "Pictures/Screenshot", "DCIM/Screenshot")
            .map { File(raiz, it) }
            .filter { it.isDirectory }
            .flatMap { pasta -> pasta.walkTopDown().filter { it.isFile }.toList() }
            .map { it.toCleanupFile() }
            .filter { it.kind == FileKind.IMAGE || it.kind == FileKind.GIF }
            .distinctBy { it.path }
    }

    // ---- Localizador de Sobras ------------------------------------------------

    /**
     * Pastas em Android/data e Android/obb de apps que não estão mais
     * instalados. Android/media fica de fora: lá pode haver fotos e backups do
     * usuário (o WhatsApp guarda as mídias ali). No Android 11+ só o Shizuku
     * enxerga essas pastas; devolve null se não houver como olhar.
     */
    suspend fun findLeftovers(): List<CleanupFile>? = withContext(Dispatchers.IO) {
        val instalados = pacotesConhecidos()
        val achados = mutableListOf<CleanupFile>()
        val base = raiz.absolutePath
        if (shizuku.isReady) {
            val cmd = "for r in data obb; do d=$base/Android/\$r; " +
                "for p in \$(ls \$d 2>/dev/null); do " +
                "echo \"\$r|\$p|\$(du -sk \$d/\$p 2>/dev/null | cut -f1)|\$(stat -c %Y \$d/\$p 2>/dev/null)\"; " +
                "done; done"
            val saida = withTimeoutOrNull(PRAZO_LONGO_MS) { shizuku.exec(cmd) } ?: return@withContext null
            saida.output.lineSequence().forEach { linha ->
                val c = linha.trim().split('|')
                if (c.size < 4) return@forEach
                val (raizNome, pacote, kb, quando) = c
                if (!PACOTE.matches(pacote) || pacote in instalados) return@forEach
                achados += CleanupFile(
                    path = "$base/Android/$raizNome/$pacote",
                    name = pacote,
                    sizeBytes = (kb.toLongOrNull() ?: 0L) * 1024L,
                    modifiedAt = (quando.toLongOrNull() ?: 0L) * 1000L,
                    kind = FileKind.FOLDER,
                    tag = if (raizNome == "obb") CleanupTag.LEFTOVER_OBB else CleanupTag.LEFTOVER_DATA
                )
            }
            return@withContext achados
        }
        // Sem Shizuku: só funciona onde o app ainda enxerga essas pastas (até o Android 10).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) return@withContext null
        listOf("data" to CleanupTag.LEFTOVER_DATA, "obb" to CleanupTag.LEFTOVER_OBB).forEach { (nome, tag) ->
            File(raiz, "Android/$nome").listFiles()?.forEach { pasta ->
                if (pasta.isDirectory && PACOTE.matches(pasta.name) && pasta.name !in instalados) {
                    achados += CleanupFile(
                        path = pasta.absolutePath,
                        name = pasta.name,
                        sizeBytes = pasta.walkTopDown().filter { it.isFile }.sumOf { it.length() },
                        modifiedAt = pasta.lastModified(),
                        kind = FileKind.FOLDER,
                        tag = tag
                    )
                }
            }
        }
        achados
    }

    /** Pacotes instalados, inclusive desinstalados que mantiveram os dados. */
    private fun pacotesConhecidos(): Set<String> {
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        return pm.getInstalledPackages(PackageManager.MATCH_UNINSTALLED_PACKAGES)
            .mapTo(HashSet()) { it.packageName }
    }

    private fun pacoteInstalado(pacote: String): Boolean = pacote in pacotesConhecidos()

    // ---- Limpador de Sistema --------------------------------------------------

    /**
     * Lixo que o sistema ou os apps recriam sozinhos: pastas de miniaturas,
     * arquivos temporários, logs fora das pastas do usuário e pastas vazias.
     * Não entra nada de Android/ nem arquivos das pastas do usuário (DCIM,
     * Pictures, Documents, Download, Music, Movies) — só as miniaturas delas.
     */
    suspend fun findSystemJunk(onProgress: (Int) -> Unit): List<CleanupFile> = withContext(Dispatchers.IO) {
        val achados = mutableListOf<CleanupFile>()
        var pastas = 0
        val fila = ArrayDeque<File>()
        raiz.listFiles()?.filter { it.isDirectory && it.name != "Android" }?.forEach { fila.add(it) }
        raiz.listFiles()?.filter { it.isFile }?.forEach { arquivo -> classificarLixo(arquivo, true)?.let { achados += it } }
        while (fila.isNotEmpty()) {
            ensureActive()
            val pasta = fila.removeFirst()
            pastas++
            if (pastas % 50 == 0) onProgress(pastas)
            if (pasta.name == ".thumbnails") {
                val tamanho = pasta.walkTopDown().filter { it.isFile }.sumOf { it.length() }
                if (tamanho > 0) {
                    achados += pasta.toCleanupFile().copy(
                        sizeBytes = tamanho,
                        kind = FileKind.FOLDER,
                        tag = CleanupTag.THUMBNAILS
                    )
                }
                continue
            }
            val itens = pasta.listFiles() ?: continue
            if (itens.isEmpty()) {
                val relativo = pasta.absolutePath.removePrefix(raiz.absolutePath + "/")
                if (relativo !in PASTAS_PADRAO) {
                    achados += pasta.toCleanupFile().copy(kind = FileKind.FOLDER, tag = CleanupTag.EMPTY_FOLDER)
                }
                continue
            }
            val doUsuario = pasta.absolutePath.removePrefix(raiz.absolutePath + "/")
                .substringBefore('/') in PASTAS_PADRAO
            for (item in itens) {
                if (item.isDirectory) {
                    fila.add(item)
                } else {
                    classificarLixo(item, !doUsuario)?.let { achados += it }
                }
            }
        }
        onProgress(pastas)
        achados
    }

    private fun classificarLixo(f: File, logsPermitidos: Boolean): CleanupFile? {
        val ext = f.name.substringAfterLast('.', "").lowercase()
        val tag = when {
            ext == "tmp" || ext == "temp" -> CleanupTag.TEMP
            ext == "log" && logsPermitidos -> CleanupTag.LOG
            else -> return null
        }
        return f.toCleanupFile().copy(tag = tag)
    }

    // ---- Arquivos Duplicados --------------------------------------------------

    /**
     * Arquivos com conteúdo idêntico. Primeiro agrupa por tamanho, depois
     * compara o começo e o fim do arquivo e, nos que continuam iguais, o
     * arquivo inteiro (até 200 MB; acima disso, o começo e o fim bastam).
     * Cada grupo vem do mais antigo para o mais novo: o primeiro é o original.
     */
    suspend fun findDuplicates(onProgress: (Int) -> Unit): List<List<CleanupFile>> = withContext(Dispatchers.IO) {
        val porTamanho = HashMap<Long, MutableList<File>>()
        var vistos = 0
        val fila = ArrayDeque<File>()
        fila.add(raiz)
        val pular = setOf(File(raiz, "Android/data").absolutePath, File(raiz, "Android/obb").absolutePath)
        while (fila.isNotEmpty()) {
            ensureActive()
            val pasta = fila.removeFirst()
            val itens = pasta.listFiles() ?: continue
            for (item in itens) {
                // Miniaturas o sistema refaz sozinho: não são arquivos do usuário.
                if (item.isDirectory && item.name == ".thumbnails") continue
                if (item.isDirectory) {
                    if (item.absolutePath !in pular) fila.add(item)
                } else {
                    val tamanho = item.length()
                    if (tamanho >= TAMANHO_MINIMO_DUPLICADO) {
                        porTamanho.getOrPut(tamanho) { mutableListOf() }.add(item)
                    }
                    vistos++
                    if (vistos % 200 == 0) onProgress(vistos)
                }
            }
        }
        val grupos = mutableListOf<List<CleanupFile>>()
        for ((_, mesmos) in porTamanho) {
            if (mesmos.size < 2) continue
            ensureActive()
            val porInicioFim = mesmos.groupBy { runCatching { resumoRapido(it) }.getOrNull() }
            for ((chave, candidatos) in porInicioFim) {
                if (chave == null || candidatos.size < 2) continue
                val iguais = if (candidatos.first().length() <= LIMITE_HASH_COMPLETO) {
                    candidatos.groupBy { runCatching { hashCompleto(it) }.getOrNull() }
                        .filterKeys { it != null }.values
                } else {
                    listOf(candidatos)
                }
                iguais.filter { it.size >= 2 }.forEach { grupo ->
                    grupos += grupo.map { it.toCleanupFile() }.sortedBy { it.modifiedAt }
                }
            }
        }
        onProgress(vistos)
        grupos.sortedByDescending { g -> g.drop(1).sumOf { it.sizeBytes } }
    }

    private fun resumoRapido(f: File): String {
        val md = java.security.MessageDigest.getInstance("MD5")
        java.io.RandomAccessFile(f, "r").use { raf ->
            val bloco = ByteArray(64 * 1024)
            val lidos = raf.read(bloco)
            if (lidos > 0) md.update(bloco, 0, lidos)
            if (raf.length() > bloco.size * 2) {
                raf.seek(raf.length() - bloco.size)
                val fim = raf.read(bloco)
                if (fim > 0) md.update(bloco, 0, fim)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun hashCompleto(f: File): String {
        val md = java.security.MessageDigest.getInstance("MD5")
        f.inputStream().buffered().use { entrada ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
                val n = entrada.read(buffer)
                if (n <= 0) break
                md.update(buffer, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** Intent para abrir o arquivo em outro app (PDF, documentos, APK...). */
    // ---- Arquivos grandes -----------------------------------------------------

    /**
     * Arquivos a partir do tamanho escolhido, em todo o armazenamento do
     * usuário. Android/data e Android/obb ficam de fora: são dados dos apps.
     */
    suspend fun findLargeFiles(minBytes: Long, abaixo: Boolean, onProgress: (Int) -> Unit): List<CleanupFile> =
        withContext(Dispatchers.IO) {
            // Com o Shizuku, o find enxerga tudo: pastas ocultas, Android/data e obb
            // (jogos e apps costumam guardar os arquivos maiores ali).
            if (shizuku.isReady) {
                // Acima: tamanho >= escolhido. Abaixo: menor que ele (arquivos vazios ficam de fora).
                val filtro = if (abaixo) "-size +0c -size -${minBytes}c" else "-size +${(minBytes - 1).coerceAtLeast(0)}c"
                val cmd = "find ${aspas(raiz.absolutePath)} -type f $filtro " +
                    "-exec stat -c '%s|%Y|%n' {} + 2>/dev/null"
                val saida = withTimeoutOrNull(PRAZO_LONGO_MS) { shizuku.exec(cmd) }
                if (saida != null && saida.output.isNotBlank()) {
                    return@withContext saida.output.lineSequence().mapNotNull { linha ->
                        val c = linha.split('|', limit = 3)
                        if (c.size < 3 || c[2].isBlank()) return@mapNotNull null
                        val tamanho = c[0].trim().toLongOrNull() ?: return@mapNotNull null
                        if (if (abaixo) tamanho >= minBytes || tamanho <= 0L else tamanho < minBytes) return@mapNotNull null
                        CleanupFile(
                            path = c[2],
                            name = c[2].substringAfterLast('/'),
                            sizeBytes = tamanho,
                            modifiedAt = (c[1].trim().toLongOrNull() ?: 0L) * 1000L,
                            kind = kindOf(c[2])
                        )
                    }.take(LIMITE_LISTA).toList()
                }
            }
            // Sem Shizuku: tudo o que o app enxerga, inclusive pastas ocultas.
            var vistos = 0
            val achados = mutableListOf<CleanupFile>()
            raiz.walkTopDown()
                .filter { it.isFile }
                .forEach { f ->
                    if (++vistos % 200 == 0) onProgress(vistos)
                    val tamanho = f.length()
                    val entra = if (abaixo) tamanho in 1 until minBytes else tamanho >= minBytes
                    if (entra && achados.size < LIMITE_LISTA) achados += f.toCleanupFile()
                }
            achados
        }

    // ---- Documentos -------------------------------------------------------------

    /** Todos os documentos (PDF, Word, Excel, PowerPoint, textos...) do armazenamento. */
    suspend fun findDocuments(onProgress: (Int) -> Unit): List<CleanupFile> = withContext(Dispatchers.IO) {
        var vistos = 0
        varrer(raiz) { f ->
            if (++vistos % 200 == 0) onProgress(vistos)
            DocCategory.of(f.name) != null
        }
    }

    /** Percorre o armazenamento pulando Android/data, Android/obb e pastas ocultas. */
    private fun varrer(inicio: File, aceita: (File) -> Boolean): List<CleanupFile> {
        val achados = mutableListOf<CleanupFile>()
        val dados = File(raiz, "Android/data").absolutePath
        val obb = File(raiz, "Android/obb").absolutePath
        inicio.walkTopDown()
            .onEnter { d ->
                d == inicio || (!d.name.startsWith(".") && d.absolutePath != dados && d.absolutePath != obb)
            }
            .filter { it.isFile && !it.name.startsWith(".") }
            .forEach { f -> if (aceita(f)) achados += f.toCleanupFile() }
        return achados
    }

    // ---- Olhar dentro de uma pasta ----------------------------------------------

    /**
     * Conteúdo de uma pasta, só para olhar (sobras, miniaturas...). Onde o app
     * não enxerga (Android/data e obb no Android 11+), lista pelo Shizuku.
     * Devolve null se não houver como abrir.
     */
    suspend fun listFolder(caminho: String): List<CleanupFile>? = withContext(Dispatchers.IO) {
        val pasta = File(caminho)
        val itens = pasta.listFiles()
        if (itens != null && (itens.isNotEmpty() || !precisaShell(caminho))) {
            return@withContext itens.map { f ->
                if (f.isDirectory) {
                    CleanupFile(
                        path = f.absolutePath,
                        name = f.name,
                        sizeBytes = f.walkTopDown().filter { it.isFile }.sumOf { it.length() },
                        modifiedAt = f.lastModified(),
                        kind = FileKind.FOLDER
                    )
                } else {
                    f.toCleanupFile()
                }
            }
        }
        if (!shizuku.isReady) return@withContext if (itens != null) emptyList() else null
        val cmd = "cd ${aspas(caminho)} 2>/dev/null || exit 1; for f in * .*; do " +
            "{ [ \"\$f\" = . ] || [ \"\$f\" = .. ]; } && continue; [ -e \"\$f\" ] || continue; " +
            "if [ -d \"\$f\" ]; then echo \"D|\$(du -sk \"\$f\" 2>/dev/null | cut -f1)|\$(stat -c %Y \"\$f\")|\$f\"; " +
            "else echo \"F|\$(stat -c '%s|%Y' \"\$f\")|\$f\"; fi; done"
        val saida = withTimeoutOrNull(PRAZO_LONGO_MS) { shizuku.exec(cmd) } ?: return@withContext null
        if (!saida.isSuccess && saida.output.isBlank()) return@withContext null
        saida.output.lineSequence().mapNotNull { linha ->
            val c = linha.split('|', limit = 4)
            if (c.size < 4 || c[3].isEmpty()) return@mapNotNull null
            val pasta2 = c[0] == "D"
            val tamanho = c[1].trim().toLongOrNull() ?: 0L
            CleanupFile(
                path = caminho.trimEnd('/') + "/" + c[3],
                name = c[3],
                sizeBytes = if (pasta2) tamanho * 1024L else tamanho,
                modifiedAt = (c[2].trim().toLongOrNull() ?: 0L) * 1000L,
                kind = if (pasta2) FileKind.FOLDER else kindOf(c[3])
            )
        }.toList()
    }

    private fun precisaShell(caminho: String): Boolean {
        val rel = caminho.removePrefix(raiz.absolutePath).trimStart('/')
        return rel.startsWith("Android/data") || rel.startsWith("Android/obb")
    }

    /**
     * Deixa o arquivo pronto para o visualizador. Se o app não consegue ler
     * (Android/data/obb), o Shizuku faz uma cópia temporária só para olhar,
     * na pasta do próprio app — o original não é tocado.
     */
    suspend fun prepareForViewing(file: CleanupFile): CleanupFile? = withContext(Dispatchers.IO) {
        if (File(file.path).canRead()) return@withContext file
        if (!shizuku.isReady) return@withContext null
        val destino = File(raiz, "Android/media/${context.packageName}/preview")
        val copia = File(destino, file.name)
        val cmd = "rm -rf ${aspas(destino.absolutePath)}; mkdir -p ${aspas(destino.absolutePath)} && " +
            "cp ${aspas(file.path)} ${aspas(copia.absolutePath)} && chmod 666 ${aspas(copia.absolutePath)}"
        withTimeoutOrNull(PRAZO_LONGO_MS) { shizuku.exec(cmd) }
        if (copia.canRead()) file.copy(path = copia.absolutePath) else null
    }

    /** Apaga as cópias temporárias feitas para olhar. */
    suspend fun clearPreviews() = withContext(Dispatchers.IO) {
        val destino = File(raiz, "Android/media/${context.packageName}/preview")
        if (!destino.exists()) return@withContext
        if (!destino.deleteRecursively() && shizuku.isReady) {
            withTimeoutOrNull(PRAZO_MS) { shizuku.exec("rm -rf ${aspas(destino.absolutePath)}") }
        }
    }

    // ---- Telegram, Instagram, Facebook, TikTok ---------------------------------

    /** Pacotes do app instalados neste aparelho. */
    fun installedPackages(app: SocialApp): List<String> = app.packages.filter { pacote ->
        runCatching { context.packageManager.getPackageInfo(pacote, 0) }.isSuccess
    }

    /** Apps que estão instalados ou que deixaram pasta de mídia no aparelho. */
    fun availableSocialApps(): List<SocialApp> = SocialApp.entries.filter { app ->
        installedPackages(app).isNotEmpty() || pastasDoApp(app).any { File(it).isDirectory }
    }

    private fun pastasDoApp(app: SocialApp): List<String> = app.folders.flatMap { modelo ->
        if ("{pkg}" in modelo) {
            app.packages.map { File(raiz, modelo.replace("{pkg}", it)).absolutePath }
        } else {
            listOf(File(raiz, modelo).absolutePath)
        }
    }.distinct()

    /**
     * Tudo o que o app guardou: fotos, vídeos, áudios e documentos das pastas
     * dele, e o cache em Android/data/<pacote>/cache (só com o Shizuku no
     * Android 11+). Cada arquivo vem com a categoria em que entra.
     */
    suspend fun scanSocial(app: SocialApp): List<Pair<SocialCategory, CleanupFile>> = withContext(Dispatchers.IO) {
        val achados = LinkedHashMap<String, Pair<SocialCategory, CleanupFile>>()
        pastasDoApp(app).forEach { pasta ->
            arvore(pasta).forEach { f ->
                val categoria = when (f.kind) {
                    FileKind.IMAGE, FileKind.GIF -> SocialCategory.IMAGES
                    FileKind.VIDEO -> SocialCategory.VIDEOS
                    FileKind.AUDIO -> SocialCategory.AUDIO
                    else -> SocialCategory.DOCUMENTS
                }
                achados[f.path] = categoria to f
            }
        }
        app.packages.forEach { pacote ->
            arvore(File(raiz, "Android/data/$pacote/cache").absolutePath).forEach { f ->
                achados[f.path] = SocialCategory.CACHE to f
            }
        }
        achados.values.toList()
    }

    /** Todos os arquivos de uma pasta e subpastas; pelo Shizuku onde o app não enxerga. */
    private suspend fun arvore(caminho: String): List<CleanupFile> {
        val pasta = File(caminho)
        if (!precisaShell(caminho) || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            if (!pasta.isDirectory) return emptyList()
            return pasta.walkTopDown()
                .filter { it.isFile && it.name != ".nomedia" }
                .map { it.toCleanupFile() }
                .toList()
        }
        if (!shizuku.isReady) return emptyList()
        val cmd = "[ -d ${aspas(caminho)} ] && find ${aspas(caminho)} -type f ! -name .nomedia " +
            "-exec stat -c '%s|%Y|%n' {} + 2>/dev/null"
        val saida = withTimeoutOrNull(PRAZO_LONGO_MS) { shizuku.exec(cmd) } ?: return emptyList()
        return saida.output.lineSequence().mapNotNull { linha ->
            val c = linha.split('|', limit = 3)
            if (c.size < 3 || c[2].isBlank()) return@mapNotNull null
            CleanupFile(
                path = c[2],
                name = c[2].substringAfterLast('/'),
                sizeBytes = c[0].trim().toLongOrNull() ?: 0L,
                modifiedAt = (c[1].trim().toLongOrNull() ?: 0L) * 1000L,
                kind = kindOf(c[2])
            )
        }.toList()
    }

    fun openWithIntent(file: CleanupFile): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", File(file.path))
        val mime = if (file.kind == FileKind.APK) {
            "application/vnd.android.package-archive"
        } else {
            mimeOf(file.name) ?: "*/*"
        }
        val abrir = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        return Intent.createChooser(abrir, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun File.toCleanupFile() = CleanupFile(
        path = absolutePath,
        name = name,
        sizeBytes = length(),
        modifiedAt = lastModified(),
        kind = kindOf(name)
    )

    private fun aspas(s: String) = "'" + s.replace("'", "'\\''") + "'"

    companion object {
        private const val PRAZO_MS = 20_000L
        private const val PRAZO_LONGO_MS = 120_000L
        /** Teto da lista de Arquivos Grandes (no modo "abaixo de" pode vir o celular inteiro). */
        private const val LIMITE_LISTA = 50_000
        private const val TAMANHO_MINIMO_DUPLICADO = 1L
        private const val LIMITE_HASH_COMPLETO = 200L * 1024 * 1024
        private val PACOTE = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")

        /** Pastas do usuário: nunca são apagadas, nem vazias. */
        private val PASTAS_PADRAO = setOf(
            "DCIM", "Pictures", "Documents", "Download", "Music", "Movies", "Alarms",
            "Notifications", "Ringtones", "Podcasts", "Recordings", "Audiobooks", "Android"
        )
        private val EXT_APK = listOf(".apk", ".apks", ".xapk", ".apkm")

        fun mimeOf(nome: String): String? {
            val ext = nome.substringAfterLast('.', "").lowercase()
            return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        }

        fun kindOf(nome: String): FileKind {
            val ext = nome.substringAfterLast('.', "").lowercase()
            return when (ext) {
                "jpg", "jpeg", "png", "webp", "heic", "heif", "bmp" -> FileKind.IMAGE
                "gif" -> FileKind.GIF
                "mp4", "3gp", "mkv", "webm", "mov", "m4v" -> FileKind.VIDEO
                "opus", "ogg", "mp3", "m4a", "aac", "wav", "amr", "flac" -> FileKind.AUDIO
                "pdf" -> FileKind.PDF
                "txt", "md", "markdown", "html", "htm", "xhtml", "xml", "svg", "csv", "tsv",
                "json", "yaml", "yml", "log", "ini", "conf", "cfg", "prop", "properties", "tex" -> FileKind.TEXT
                "doc", "docx", "docm", "dot", "dotx", "odt", "rtf", "xls", "xlsx", "xlsm", "xlt", "xltx",
                "ods", "ppt", "pptx", "pptm", "pps", "ppsx", "pot", "potx", "odp", "odg", "epub", "mobi",
                "azw", "azw3", "djvu", "chm", "pages", "numbers", "key", "xps", "oxps", "mht", "mhtml" -> FileKind.DOCUMENT
                "apk", "apks", "xapk", "apkm" -> FileKind.APK
                else -> FileKind.OTHER
            }
        }
    }
}
