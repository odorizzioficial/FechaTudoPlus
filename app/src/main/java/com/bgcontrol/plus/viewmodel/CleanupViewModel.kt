package com.bgcontrol.plus.viewmodel

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bgcontrol.plus.data.repository.CleanupRepository
import com.bgcontrol.plus.model.CleanupFile
import com.bgcontrol.plus.model.DocCategory
import com.bgcontrol.plus.model.FileSort
import com.bgcontrol.plus.model.SocialApp
import com.bgcontrol.plus.model.SocialCategory
import com.bgcontrol.plus.model.SocialSummary
import com.bgcontrol.plus.model.LARGE_FILE_PRESETS
import com.bgcontrol.plus.model.WaCategory
import com.bgcontrol.plus.model.WaCategorySummary
import com.bgcontrol.plus.model.WaSection
import com.bgcontrol.plus.model.WhatsAppVariant
import com.bgcontrol.plus.model.sortedFor
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Telas dentro da aba Limpeza Geral, empilhadas como numa navegação. */
sealed class CleanupPage {
    object Home : CleanupPage()
    object Apps : CleanupPage()
    data class WhatsApp(val variant: WhatsAppVariant) : CleanupPage()
    data class Category(val variant: WhatsAppVariant, val category: WaCategory) : CleanupPage()
    object Apks : CleanupPage()
    object Screenshots : CleanupPage()
    object Leftovers : CleanupPage()
    object SystemJunk : CleanupPage()
    object Duplicates : CleanupPage()
    data class Social(val app: SocialApp) : CleanupPage()
    data class SocialFiles(val app: SocialApp, val category: SocialCategory) : CleanupPage()
    object LargeFiles : CleanupPage()
    object Documents : CleanupPage()

    /** Páginas com lista simples de arquivos (todas menos início, menus e duplicados). */
    val isFileList: Boolean
        get() = this is Category || this == Apks || this == Screenshots || this == Leftovers || this == SystemJunk ||
            this == LargeFiles || this == Documents || this is SocialFiles

    /** Buscas pesadas: o resultado fica guardado até o usuário pedir de novo. */
    val isScan: Boolean
        get() = this == Apks || this == Leftovers || this == SystemJunk || this == Duplicates ||
            this == LargeFiles || this == Documents || this is SocialFiles
}

sealed class CleanupMessage {
    data class Deleted(val count: Int, val bytes: Long) : CleanupMessage()
    object DeleteFailed : CleanupMessage()
    object AccessDenied : CleanupMessage()
    /** Nos duplicados, sempre fica pelo menos uma cópia de cada arquivo. */
    object KeepOneCopy : CleanupMessage()
}

data class CleanupUiState(
    val stack: List<CleanupPage> = listOf(CleanupPage.Home),
    val hasAccess: Boolean = false,
    val shizukuReady: Boolean = false,
    val variants: List<WhatsAppVariant> = emptyList(),
    val summaries: List<WaCategorySummary> = emptyList(),
    val summariesLoading: Boolean = false,
    /** Telegram, Instagram, Facebook e TikTok encontrados no aparelho. */
    val socialApps: List<SocialApp> = emptyList(),
    val socialSummaries: List<SocialSummary> = emptyList(),
    val section: WaSection = WaSection.RECEIVED,
    /** Arquivos da página aberta, já na ordem escolhida. */
    val files: List<CleanupFile> = emptyList(),
    val duplicates: List<List<CleanupFile>> = emptyList(),
    val loading: Boolean = false,
    val progress: Int = 0,
    /** A busca de sobras precisa do Shizuku no Android 11+. */
    val needsShizuku: Boolean = false,
    val sort: FileSort = FileSort.NEWEST,
    /** Arquivos Grandes: tamanho mínimo (1 GB por padrão). */
    val largeMinBytes: Long = LARGE_FILE_PRESETS.first(),
    /** Arquivos Grandes: false = acima do tamanho, true = abaixo dele. */
    val largeBelow: Boolean = false,
    /** Documentos: categoria escolhida no carrossel. */
    val docCategory: DocCategory = DocCategory.ALL,
    val selected: Set<String> = emptySet(),
    val deleting: Boolean = false,
    val message: CleanupMessage? = null
) {
    val page: CleanupPage get() = stack.last()

    /** Todos os arquivos que podem ser marcados na página aberta. */
    val visibleFiles: List<CleanupFile>
        get() = when (page) {
            CleanupPage.Duplicates -> duplicates.flatten()
            CleanupPage.Documents -> if (docCategory == DocCategory.ALL) files else files.filter { docCategory.matches(it.name) }
            else -> files
        }

    /** Quantos documentos há em cada categoria (para o carrossel). */
    val docCounts: Map<DocCategory, Int>
        get() = files.groupingBy { DocCategory.of(it.name) ?: DocCategory.OTHER }.eachCount() +
            (DocCategory.ALL to files.size)

    val selectedBytes: Long
        get() = visibleFiles.filter { it.path in selected }.sumOf { it.sizeBytes }

    val visibleBytes: Long get() = visibleFiles.sumOf { it.sizeBytes }

    /** Espaço que sai apagando as cópias e mantendo um original por grupo. */
    val duplicateWasteBytes: Long get() = duplicates.sumOf { g -> g.drop(1).sumOf { it.sizeBytes } }
}

class CleanupViewModel(
    application: Application,
    private val repository: CleanupRepository
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(CleanupUiState())
    val uiState: StateFlow<CleanupUiState> = _uiState.asStateFlow()

    private var carga: Job? = null
    private var tentouShizuku = false

    /** Resultados das buscas pesadas, para não repetir ao voltar à mesma tela. */
    private val guardados = HashMap<CleanupPage, List<CleanupFile>>()
    private var duplicadosGuardados: List<List<CleanupFile>>? = null
    /** Busca de cada app (Telegram, Instagram...), dividida nas categorias. */
    private val socialGuardados = HashMap<SocialApp, List<Pair<SocialCategory, CleanupFile>>>()

    init {
        refreshAccess()
    }

    /** Relê o acesso ao armazenamento e o Shizuku (ao abrir e ao voltar ao app). */
    fun refreshAccess() {
        val tinha = _uiState.value.hasAccess
        _uiState.update {
            it.copy(
                hasAccess = repository.hasStorageAccess(),
                shizukuReady = repository.shizukuReady(),
                variants = repository.installedVariants(),
                socialApps = repository.availableSocialApps()
            )
        }
        // Acabou de ganhar o acesso (voltou das Configurações): carrega a tela.
        if (!tinha && _uiState.value.hasAccess) recarregarPagina()
        // Sem acesso mas com o Shizuku ativo: concede sozinho, sem pedir nada.
        if (!_uiState.value.hasAccess && _uiState.value.shizukuReady && !tentouShizuku) {
            tentouShizuku = true
            viewModelScope.launch {
                if (repository.grantStorageAccessWithShizuku()) refreshAccess()
            }
        }
    }

    /** Pede o acesso: pelo Shizuku na hora, ou abrindo a tela do Android. */
    fun requestAccess(abrirTela: (Intent) -> Unit) {
        viewModelScope.launch {
            val ok = repository.shizukuReady() && repository.grantStorageAccessWithShizuku()
            if (ok) refreshAccess() else abrirTela(repository.storageAccessIntent())
        }
    }

    fun open(page: CleanupPage) {
        _uiState.update {
            it.copy(
                stack = it.stack + page,
                selected = emptySet(),
                files = emptyList(),
                needsShizuku = false,
                section = if (page is CleanupPage.Category) page.category.sections.first() else it.section
            )
        }
        recarregarPagina()
    }

    /** Volta uma tela (ou desmarca tudo, se houver seleção). False se já estava no início. */
    fun back(): Boolean {
        val estado = _uiState.value
        if (estado.selected.isNotEmpty()) {
            _uiState.update { it.copy(selected = emptySet()) }
            return true
        }
        if (estado.stack.size <= 1) return false
        _uiState.update { it.copy(stack = it.stack.dropLast(1), selected = emptySet(), files = emptyList()) }
        recarregarPagina()
        return true
    }

    fun selectSection(section: WaSection) {
        _uiState.update { it.copy(section = section, selected = emptySet()) }
        recarregarPagina()
    }

    fun setSort(sort: FileSort) {
        _uiState.update { estado ->
            estado.copy(sort = sort, files = estado.files.sortedFor(sort))
        }
    }

    /** Arquivos Grandes: muda o tamanho mínimo e busca de novo. */
    fun setLargeMin(bytes: Long) {
        if (bytes <= 0L || bytes == _uiState.value.largeMinBytes) return
        _uiState.update { it.copy(largeMinBytes = bytes, selected = emptySet()) }
        guardados.remove(CleanupPage.LargeFiles)
        recarregarPagina()
    }

    /** Arquivos Grandes: acima (padrão) ou abaixo do tamanho escolhido. */
    fun setLargeBelow(abaixo: Boolean) {
        if (abaixo == _uiState.value.largeBelow) return
        _uiState.update { it.copy(largeBelow = abaixo, selected = emptySet()) }
        guardados.remove(CleanupPage.LargeFiles)
        recarregarPagina()
    }

    /** Documentos: troca a categoria (filtra a lista já encontrada, sem buscar de novo). */
    fun setDocCategory(category: DocCategory) {
        _uiState.update { it.copy(docCategory = category, selected = emptySet()) }
    }

    /** Conteúdo de uma pasta, só para olhar. */
    suspend fun listFolder(path: String): List<CleanupFile>? = repository.listFolder(path)

    /** Prepara um arquivo para o visualizador (cópia temporária se o app não lê). */
    suspend fun prepareForViewing(file: CleanupFile): CleanupFile? = repository.prepareForViewing(file)

    /**
     * "Abrir com": outro app não consegue ler Android/data, então nesse caso
     * o arquivo é copiado antes (só quando o usuário pede isso).
     */
    fun openWith(file: CleanupFile, abrir: (android.content.Intent) -> Unit) {
        viewModelScope.launch { openWithAwait(file)?.let(abrir) }
    }

    suspend fun openWithAwait(file: CleanupFile): android.content.Intent? {
        val legivel = withContext(Dispatchers.IO) { java.io.File(file.path).canRead() }
        val alvo = if (legivel) file else repository.prepareForViewing(file) ?: return null
        return repository.openWithIntent(alvo)
    }

    fun clearPreviews() {
        viewModelScope.launch { repository.clearPreviews() }
    }

    fun toggle(path: String) {
        val estado = _uiState.value
        if (path in estado.selected) {
            _uiState.update { it.copy(selected = it.selected - path) }
            return
        }
        // Duplicados: não deixa marcar a última cópia que sobrou de um grupo.
        if (estado.page == CleanupPage.Duplicates) {
            val grupo = estado.duplicates.firstOrNull { g -> g.any { it.path == path } }
            if (grupo != null && grupo.count { it.path !in estado.selected } <= 1) {
                _uiState.update { it.copy(message = CleanupMessage.KeepOneCopy) }
                return
            }
        }
        _uiState.update { it.copy(selected = it.selected + path) }
    }

    fun toggleSelectAll() {
        _uiState.update { estado ->
            // Nos duplicados, "todos" quer dizer todas as cópias, mantendo o original.
            val todos = if (estado.page == CleanupPage.Duplicates) {
                estado.duplicates.flatMap { it.drop(1) }.mapTo(HashSet()) { it.path }
            } else {
                estado.visibleFiles.mapTo(HashSet()) { it.path }
            }
            estado.copy(selected = if (todos.isNotEmpty() && estado.selected.containsAll(todos)) emptySet() else todos)
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selected = emptySet()) }
    }

    fun deleteSelected() = apagar(_uiState.value.selected.toList())

    /** Apaga tudo o que está na lista aberta. Nos duplicados, só as cópias. */
    fun deleteAllVisible() {
        val estado = _uiState.value
        val alvo = if (estado.page == CleanupPage.Duplicates) {
            estado.duplicates.flatMap { it.drop(1) }
        } else {
            estado.visibleFiles
        }
        apagar(alvo.map { it.path })
    }

    fun deleteOne(path: String) = apagar(listOf(path))

    /** Busca de novo (APKs, sobras, sistema, duplicados). */
    fun rescan() {
        val pagina = _uiState.value.page
        guardados.remove(pagina)
        if (pagina == CleanupPage.Duplicates) duplicadosGuardados = null
        if (pagina is CleanupPage.SocialFiles) socialGuardados.remove(pagina.app)
        recarregarPagina()
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null) }
    }

    fun openWithIntent(file: CleanupFile): Intent = repository.openWithIntent(file)

    private fun apagar(caminhos: List<String>) {
        if (caminhos.isEmpty() || _uiState.value.deleting) return
        val bytes = _uiState.value.visibleFiles.filter { it.path in caminhos }.sumOf { it.sizeBytes }
        val pagina0 = _uiState.value.page
        viewModelScope.launch {
            _uiState.update { it.copy(deleting = true) }
            // Apagar começado vai até o fim, mesmo se a tela fechar.
            // O repositório devolve só o que confirmou como apagado (inclusive
            // o que só o Shizuku enxerga, como Android/data).
            val sairam = withContext(NonCancellable) {
                repository.delete(
                    caminhos,
                    // Arquivos escolhidos um por um, inclusive de Android/data (Telegram, cache).
                    permitirArquivosPrivados = pagina0 == CleanupPage.LargeFiles || pagina0 is CleanupPage.SocialFiles
                )
            }
            val apagados = sairam.size
            val pagina = _uiState.value.page
            _uiState.update { estado ->
                val restantes = estado.files.filterNot { it.path in sairam }
                val grupos = estado.duplicates
                    .map { g -> g.filterNot { it.path in sairam } }
                    .filter { it.size >= 2 }
                estado.copy(
                    deleting = false,
                    selected = emptySet(),
                    files = restantes,
                    duplicates = grupos,
                    message = if (apagados > 0) {
                        CleanupMessage.Deleted(apagados, if (apagados == caminhos.size) bytes else 0L)
                    } else {
                        CleanupMessage.DeleteFailed
                    }
                )
            }
            if (pagina.isScan) {
                guardados[pagina] = _uiState.value.files
                if (pagina == CleanupPage.Duplicates) duplicadosGuardados = _uiState.value.duplicates
            }
            if (pagina is CleanupPage.SocialFiles) {
                socialGuardados[pagina.app] = socialGuardados[pagina.app].orEmpty().filterNot { it.second.path in sairam }
            }
            atualizarResumoSeAberto()
        }
    }

    private fun recarregarPagina() {
        val estado = _uiState.value
        if (!estado.hasAccess) return
        when (val pagina = estado.page) {
            is CleanupPage.WhatsApp -> carregarResumo(pagina.variant)
            is CleanupPage.Category -> carregarLista {
                repository.listWhatsApp(pagina.variant, pagina.category, _uiState.value.section)
            }
            CleanupPage.Screenshots -> carregarLista { repository.screenshots() }
            CleanupPage.Apks -> carregarBusca(pagina) { repository.findApks(::progresso) }
            CleanupPage.SystemJunk -> carregarBusca(pagina) { repository.findSystemJunk(::progresso) }
            CleanupPage.Leftovers -> carregarBusca(pagina) {
                repository.findLeftovers().also { achados ->
                    if (achados == null) _uiState.update { it.copy(needsShizuku = true) }
                } ?: emptyList()
            }
            CleanupPage.Duplicates -> carregarDuplicados()
            is CleanupPage.Social -> carregarResumoSocial(pagina.app)
            is CleanupPage.SocialFiles -> carregarLista {
                socialDe(pagina.app).filter { it.first == pagina.category }.map { it.second }
            }
            CleanupPage.LargeFiles -> carregarBusca(pagina) {
                repository.findLargeFiles(_uiState.value.largeMinBytes, _uiState.value.largeBelow, ::progresso)
            }
            CleanupPage.Documents -> carregarBusca(pagina) { repository.findDocuments(::progresso) }
            else -> Unit
        }
    }

    private fun progresso(n: Int) {
        _uiState.update { it.copy(progress = n) }
    }

    private fun carregarLista(busca: suspend () -> List<CleanupFile>) {
        carga?.cancel()
        carga = viewModelScope.launch {
            _uiState.update { it.copy(loading = true, files = emptyList(), progress = 0) }
            val lista = runCatching { busca() }.getOrDefault(emptyList())
            _uiState.update { it.copy(files = lista.sortedFor(it.sort), loading = false) }
        }
    }

    private fun carregarBusca(pagina: CleanupPage, busca: suspend () -> List<CleanupFile>) {
        guardados[pagina]?.let { pronto ->
            _uiState.update { it.copy(files = pronto.sortedFor(it.sort), loading = false) }
            return
        }
        carga?.cancel()
        carga = viewModelScope.launch {
            _uiState.update { it.copy(loading = true, files = emptyList(), progress = 0, needsShizuku = false) }
            val lista = runCatching { busca() }.getOrDefault(emptyList())
            guardados[pagina] = lista
            _uiState.update { it.copy(files = lista.sortedFor(it.sort), loading = false) }
        }
    }

    private fun carregarDuplicados() {
        duplicadosGuardados?.let { prontos ->
            _uiState.update { it.copy(duplicates = prontos, loading = false) }
            return
        }
        carga?.cancel()
        carga = viewModelScope.launch {
            _uiState.update { it.copy(loading = true, duplicates = emptyList(), progress = 0) }
            val grupos = runCatching { repository.findDuplicates(::progresso) }.getOrDefault(emptyList())
            duplicadosGuardados = grupos
            _uiState.update { it.copy(duplicates = grupos, loading = false) }
        }
    }

    private fun atualizarResumoSeAberto() {
        val whats = _uiState.value.stack.filterIsInstance<CleanupPage.WhatsApp>().lastOrNull() ?: return
        viewModelScope.launch {
            val resumo = repository.summarize(whats.variant)
            _uiState.update { it.copy(summaries = resumo) }
        }
    }

    private suspend fun socialDe(app: SocialApp): List<Pair<SocialCategory, CleanupFile>> =
        socialGuardados[app] ?: repository.scanSocial(app).also { socialGuardados[app] = it }

    private fun carregarResumoSocial(app: SocialApp) {
        carga?.cancel()
        carga = viewModelScope.launch {
            _uiState.update { it.copy(summariesLoading = true, socialSummaries = emptyList()) }
            val tudo = runCatching { socialDe(app) }.getOrDefault(emptyList())
            val resumo = SocialCategory.entries.map { c ->
                val daCategoria = tudo.filter { it.first == c }
                SocialSummary(c, daCategoria.size, daCategoria.sumOf { it.second.sizeBytes })
            }
            _uiState.update { it.copy(socialSummaries = resumo, summariesLoading = false) }
        }
    }

    private fun carregarResumo(variant: WhatsAppVariant) {
        carga?.cancel()
        carga = viewModelScope.launch {
            _uiState.update { it.copy(summariesLoading = true) }
            val resumo = repository.summarize(variant)
            _uiState.update { it.copy(summaries = resumo, summariesLoading = false) }
        }
    }
}
