package com.bgcontrol.plus.model

/** Tipo de arquivo, para escolher miniatura e visualizador. */
enum class FileKind { IMAGE, GIF, VIDEO, AUDIO, PDF, TEXT, DOCUMENT, APK, FOLDER, OTHER }

/** Categorias do menu Documentos (o carrossel de cima). ALL = todas juntas. */
enum class DocCategory(val extensions: Set<String>) {
    ALL(emptySet()),
    PDF(setOf("pdf")),
    WORD(setOf("doc", "docx", "docm", "dot", "dotx", "odt", "rtf")),
    EXCEL(setOf("xls", "xlsx", "xlsm", "xlt", "xltx", "ods", "csv", "tsv")),
    POWERPOINT(setOf("ppt", "pptx", "pptm", "pps", "ppsx", "pot", "potx", "odp")),
    MARKDOWN(setOf("md", "markdown")),
    TXT(setOf("txt")),
    HTML(setOf("html", "htm", "xhtml", "mht", "mhtml")),
    XML(setOf("xml")),
    SVG(setOf("svg")),
    OTHER(setOf("epub", "mobi", "azw", "azw3", "djvu", "chm", "json", "yaml", "yml", "tex", "pages", "numbers", "key", "odg", "xps", "oxps"));

    fun matches(nome: String): Boolean = this == ALL || nome.substringAfterLast('.', "").lowercase() in extensions

    companion object {
        /** Categoria do arquivo, ou null se não for documento. */
        fun of(nome: String): DocCategory? {
            val ext = nome.substringAfterLast('.', "").lowercase()
            return entries.firstOrNull { it != ALL && ext in it.extensions }
        }
    }
}

/** Atalhos do menu Arquivos Grandes. */
val LARGE_FILE_PRESETS: List<Long> = listOf(1L, 5L, 10L).map { it * 1024L * 1024L * 1024L }

/**
 * Por que o item entrou na lista — aparece como etiqueta colorida nos modos
 * de Sobras e Limpador de Sistema, para o usuário ver o que vai apagar.
 */
enum class CleanupTag { LEFTOVER_DATA, LEFTOVER_OBB, THUMBNAILS, TEMP, LOG, EMPTY_FOLDER }

/** Um arquivo (ou pasta) encontrado na limpeza. */
data class CleanupFile(
    val path: String,
    val name: String,
    val sizeBytes: Long,
    val modifiedAt: Long,
    val kind: FileKind,
    val tag: CleanupTag? = null
)

/** Ordem das listas. O padrão é sempre os mais recentes primeiro. */
enum class FileSort { NEWEST, OLDEST, LARGEST }

fun List<CleanupFile>.sortedFor(sort: FileSort): List<CleanupFile> = when (sort) {
    FileSort.NEWEST -> sortedByDescending { it.modifiedAt }
    FileSort.OLDEST -> sortedBy { it.modifiedAt }
    FileSort.LARGEST -> sortedByDescending { it.sizeBytes }
}

/** Qual WhatsApp: o normal ou o Business. Cada um tem a sua pasta. */
enum class WhatsAppVariant(val packageName: String, val folderPrefix: String) {
    WHATSAPP("com.whatsapp", "WhatsApp"),
    BUSINESS("com.whatsapp.w4b", "WhatsApp Business")
}

/** Abas dentro de cada categoria. */
enum class WaSection { RECEIVED, SENT, PRIVATE, ALL }

/**
 * Categorias de mídia do WhatsApp e a pasta de cada uma dentro de "Media".
 * [folder] usa {p} no lugar de "WhatsApp" / "WhatsApp Business".
 * [split] diz se a pasta tem as subpastas Sent e Private (recebidos ficam na raiz).
 * [recursive] é para pastas organizadas por semana (notas de voz e de vídeo).
 */
enum class WaCategory(
    val folder: String,
    val split: Boolean,
    val recursive: Boolean = false,
    val grid: Boolean
) {
    IMAGES("{p} Images", split = true, grid = true),
    VIDEOS("{p} Video", split = true, grid = true),
    DOCUMENTS("{p} Documents", split = true, grid = false),
    AUDIO("{p} Audio", split = true, grid = false),
    VOICE_NOTES("{p} Voice Notes", split = false, recursive = true, grid = false),
    VIDEO_NOTES("{p} Video Notes", split = false, recursive = true, grid = true),
    GIFS("{p} Animated Gifs", split = true, grid = true),
    STICKERS("{p} Stickers", split = false, grid = true),
    STATUS(".Statuses", split = false, grid = true),
    WALLPAPERS("WallPaper", split = false, grid = true),
    PROFILE_PHOTOS("{p} Profile Photos", split = false, grid = true);

    fun folderFor(variant: WhatsAppVariant): String = folder.replace("{p}", variant.folderPrefix)

    val sections: List<WaSection>
        get() = if (split) listOf(WaSection.RECEIVED, WaSection.SENT, WaSection.PRIVATE) else listOf(WaSection.ALL)
}

/** Resumo de uma categoria: quantos arquivos e quanto espaço, somando as abas. */
data class WaCategorySummary(
    val category: WaCategory,
    val count: Int,
    val sizeBytes: Long
)

/**
 * Outros apps da aba Aplicativos (além do WhatsApp). [packages] cobre as
 * versões oficiais, Lite e Web; [folders] são as pastas onde cada app salva
 * fotos e vídeos, relativas ao armazenamento ({pkg} = cada pacote).
 */
enum class SocialApp(val label: String, val packages: List<String>, val folders: List<String>) {
    TELEGRAM(
        "Telegram",
        listOf("org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram", "org.telegram.plus"),
        listOf(
            "Telegram",
            "Android/media/{pkg}/Telegram",
            "Android/data/{pkg}/files/Telegram",
            "Pictures/Telegram",
            "Movies/Telegram",
            "Music/Telegram",
            "Download/Telegram",
            "Documents/Telegram"
        )
    ),
    INSTAGRAM(
        "Instagram",
        listOf("com.instagram.android", "com.instagram.lite"),
        listOf("Pictures/Instagram", "Movies/Instagram", "DCIM/Instagram", "Android/media/{pkg}")
    ),
    FACEBOOK(
        "Facebook",
        listOf("com.facebook.katana", "com.facebook.lite", "com.facebook.orca", "com.facebook.mlite"),
        listOf(
            "Pictures/Facebook", "Movies/Facebook", "DCIM/Facebook",
            "Pictures/Messenger", "Movies/Messenger", "DCIM/Messenger",
            "Android/media/{pkg}"
        )
    ),
    TIKTOK(
        "TikTok",
        listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.zhiliaoapp.musically.go"),
        listOf(
            "Movies/TikTok", "Pictures/TikTok", "DCIM/TikTok", "Movies/TikTok Lite", "Pictures/TikTok Lite",
            "Android/media/{pkg}"
        )
    )
}

/** Categorias dentro de cada um desses apps. CACHE = Android/data/<pacote>/cache. */
enum class SocialCategory(val grid: Boolean) { IMAGES(true), VIDEOS(true), AUDIO(false), DOCUMENTS(false), CACHE(false) }

/** Resumo de uma categoria: quantos arquivos e quanto espaço. */
data class SocialSummary(val category: SocialCategory, val count: Int, val sizeBytes: Long)
