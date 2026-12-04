package com.bgcontrol.plus.ui.screens.cleanup

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * Transforma documentos em uma página HTML simples para ver dentro do app,
 * sem depender de outro aplicativo:
 *  - Word (.docx), OpenDocument (.odt/.ods/.odp): parágrafos, títulos, negrito, tabelas;
 *  - Excel (.xlsx) e CSV/TSV: uma tabela por planilha;
 *  - PowerPoint (.pptx): um cartão por slide com o texto;
 *  - EPUB: os capítulos em sequência;
 *  - RTF, Markdown: texto formatado;
 *  - .doc/.xls/.ppt antigos (binários): o texto que dá para recuperar.
 * Só lê, nunca altera o arquivo. Devolve null quando não reconhece o formato.
 */
internal object DocumentRender {

    /** Teto por arquivo interno do zip, para um documento gigante não estourar a memória. */
    private const val LIMITE_ENTRADA = 24 * 1024 * 1024
    private const val MAX_LINHAS = 1_000
    private const val MAX_COLUNAS = 60
    private const val MAX_TEXTO = 2 * 1024 * 1024

    fun suporta(nome: String): Boolean = extensao(nome) in setOf(
        "docx", "docm", "dotx", "odt", "ods", "odp", "xlsx", "xlsm", "xltx", "pptx", "pptm", "ppsx", "potx",
        "csv", "tsv", "epub", "rtf", "md", "markdown", "doc", "xls", "ppt", "pps", "dot", "xlt", "pot"
    )

    fun paraHtml(nome: String, entrada: InputStream): String? = runCatching {
        when (extensao(nome)) {
            "docx", "docm", "dotx" -> docx(zip(entrada) { it == "word/document.xml" })
            "xlsx", "xlsm", "xltx" -> xlsx(zip(entrada) {
                it == "xl/sharedStrings.xml" || it == "xl/workbook.xml" || it.startsWith("xl/worksheets/sheet")
            })
            "pptx", "pptm", "ppsx", "potx" -> pptx(zip(entrada) { it.startsWith("ppt/slides/slide") && it.endsWith(".xml") })
            "odt", "ods", "odp" -> odf(zip(entrada) { it == "content.xml" })
            "epub" -> epub(zip(entrada) { it.endsWith(".xhtml") || it.endsWith(".html") || it.endsWith(".htm") })
            "csv" -> tabelaTexto(lerTexto(entrada), ',')
            "tsv" -> tabelaTexto(lerTexto(entrada), '\t')
            "rtf" -> pagina(paragrafos(rtfParaTexto(lerTexto(entrada))))
            "md", "markdown" -> pagina(markdown(lerTexto(entrada)))
            "doc", "xls", "ppt", "pps", "dot", "xlt", "pot" -> binarioAntigo(entrada)
            else -> null
        }
    }.getOrNull()

    private fun extensao(nome: String) = nome.substringAfterLast('.', "").lowercase()

    // ---- leitura ----------------------------------------------------------------

    private fun zip(entrada: InputStream, quer: (String) -> Boolean): Map<String, ByteArray> {
        val achados = LinkedHashMap<String, ByteArray>()
        ZipInputStream(entrada.buffered()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                if (!e.isDirectory && quer(e.name)) achados[e.name] = lerAte(z, LIMITE_ENTRADA)
            }
        }
        return achados
    }

    private fun lerAte(entrada: InputStream, limite: Int): ByteArray {
        val saida = java.io.ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        while (saida.size() < limite) {
            val n = entrada.read(buf)
            if (n < 0) break
            saida.write(buf, 0, minOf(n, limite - saida.size()))
        }
        return saida.toByteArray()
    }

    private fun lerTexto(entrada: InputStream): String = String(lerAte(entrada, MAX_TEXTO), Charsets.UTF_8)

    private fun parser(bytes: ByteArray): XmlPullParser = Xml.newPullParser().apply {
        setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        setInput(ByteArrayInputStream(bytes), null)
    }

    // ---- Word -------------------------------------------------------------------

    private fun docx(arquivos: Map<String, ByteArray>): String? {
        val xml = arquivos["word/document.xml"] ?: return null
        val p = parser(xml)
        val html = StringBuilder()
        val paragrafo = StringBuilder()
        var estilo = ""
        var negrito = false
        var italico = false
        var dentroTexto = false
        var celulas = 0
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            when (p.eventType) {
                XmlPullParser.START_TAG -> when (p.name) {
                    "w:p" -> { paragrafo.clear(); estilo = "" }
                    "w:pStyle" -> estilo = p.getAttributeValue(null, "w:val").orEmpty()
                    "w:r" -> { negrito = false; italico = false }
                    "w:b" -> negrito = p.getAttributeValue(null, "w:val") != "0"
                    "w:i" -> italico = p.getAttributeValue(null, "w:val") != "0"
                    "w:t" -> dentroTexto = true
                    "w:tab" -> paragrafo.append("&emsp;")
                    "w:br", "w:cr" -> paragrafo.append("<br>")
                    "w:tbl" -> html.append("<table>")
                    "w:tr" -> { html.append("<tr>"); celulas = 0 }
                    "w:tc" -> { html.append("<td>"); celulas++ }
                }
                XmlPullParser.TEXT -> if (dentroTexto) {
                    var t = esc(p.text)
                    if (negrito) t = "<b>$t</b>"
                    if (italico) t = "<i>$t</i>"
                    paragrafo.append(t)
                }
                XmlPullParser.END_TAG -> when (p.name) {
                    "w:t" -> dentroTexto = false
                    "w:p" -> {
                        val tag = when {
                            estilo.contains("Title", true) || estilo.endsWith("1") && estilo.contains("eading", true) -> "h1"
                            estilo.endsWith("2") && estilo.contains("eading", true) -> "h2"
                            estilo.contains("eading", true) || estilo.contains("Subtitle", true) -> "h3"
                            estilo.contains("List", true) -> "li"
                            else -> "p"
                        }
                        html.append("<$tag>").append(paragrafo.ifEmpty { "&nbsp;" }).append("</$tag>")
                    }
                    "w:tc" -> html.append("</td>")
                    "w:tr" -> html.append("</tr>")
                    "w:tbl" -> html.append("</table>")
                }
            }
        }
        return pagina(html.toString())
    }

    // ---- Excel ------------------------------------------------------------------

    private fun xlsx(arquivos: Map<String, ByteArray>): String? {
        val compartilhados = arquivos["xl/sharedStrings.xml"]?.let { textosCompartilhados(it) } ?: emptyList()
        val nomes = arquivos["xl/workbook.xml"]?.let { nomesPlanilhas(it) } ?: emptyList()
        val planilhas = arquivos.keys.filter { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }
            .sortedBy { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        if (planilhas.isEmpty()) return null
        val html = StringBuilder()
        planilhas.forEachIndexed { i, nome ->
            html.append("<h2>").append(esc(nomes.getOrNull(i) ?: "Planilha ${i + 1}")).append("</h2>")
            html.append(tabelaPlanilha(arquivos.getValue(nome), compartilhados))
        }
        return pagina(html.toString())
    }

    private fun textosCompartilhados(xml: ByteArray): List<String> {
        val lista = mutableListOf<String>()
        val p = parser(xml)
        val atual = StringBuilder()
        var dentro = false
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            when (p.eventType) {
                XmlPullParser.START_TAG -> when (p.name) {
                    "si" -> atual.clear()
                    "t" -> dentro = true
                }
                XmlPullParser.TEXT -> if (dentro) atual.append(p.text)
                XmlPullParser.END_TAG -> when (p.name) {
                    "t" -> dentro = false
                    "si" -> lista += atual.toString()
                }
            }
        }
        return lista
    }

    private fun nomesPlanilhas(xml: ByteArray): List<String> {
        val nomes = mutableListOf<String>()
        val p = parser(xml)
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            if (p.eventType == XmlPullParser.START_TAG && p.name == "sheet") {
                nomes += p.getAttributeValue(null, "name").orEmpty()
            }
        }
        return nomes
    }

    private fun tabelaPlanilha(xml: ByteArray, compartilhados: List<String>): String {
        val linhas = sortedMapOf<Int, MutableMap<Int, String>>()
        val p = parser(xml)
        var ref = ""
        var tipo = ""
        var valor = StringBuilder()
        var dentroValor = false
        var maxColuna = 0
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            when (p.eventType) {
                XmlPullParser.START_TAG -> when (p.name) {
                    "c" -> {
                        ref = p.getAttributeValue(null, "r").orEmpty()
                        tipo = p.getAttributeValue(null, "t").orEmpty()
                        valor = StringBuilder()
                    }
                    "v", "t" -> dentroValor = true
                }
                XmlPullParser.TEXT -> if (dentroValor) valor.append(p.text)
                XmlPullParser.END_TAG -> when (p.name) {
                    "v", "t" -> dentroValor = false
                    "c" -> {
                        val linha = ref.filter(Char::isDigit).toIntOrNull() ?: continue
                        val coluna = indiceColuna(ref.filter(Char::isLetter))
                        if (linha > MAX_LINHAS || coluna >= MAX_COLUNAS) continue
                        val texto = when (tipo) {
                            "s" -> compartilhados.getOrNull(valor.toString().trim().toIntOrNull() ?: -1).orEmpty()
                            "b" -> if (valor.toString().trim() == "1") "VERDADEIRO" else "FALSO"
                            else -> valor.toString()
                        }
                        if (texto.isNotEmpty()) {
                            linhas.getOrPut(linha) { sortedMapOf() }[coluna] = texto
                            maxColuna = maxOf(maxColuna, coluna)
                        }
                    }
                }
            }
        }
        if (linhas.isEmpty()) return "<p class=\"vazio\">—</p>"
        val sb = StringBuilder("<div class=\"rolar\"><table><tr><th></th>")
        for (c in 0..maxColuna) sb.append("<th>").append(letraColuna(c)).append("</th>")
        sb.append("</tr>")
        linhas.forEach { (n, celulas) ->
            sb.append("<tr><th>").append(n).append("</th>")
            for (c in 0..maxColuna) sb.append("<td>").append(esc(celulas[c].orEmpty())).append("</td>")
            sb.append("</tr>")
        }
        return sb.append("</table></div>").toString()
    }

    private fun indiceColuna(letras: String): Int =
        letras.uppercase().fold(0) { acc, ch -> acc * 26 + (ch - 'A' + 1) } - 1

    private fun letraColuna(indice: Int): String {
        var n = indice + 1
        val sb = StringBuilder()
        while (n > 0) {
            val r = (n - 1) % 26
            sb.insert(0, 'A' + r)
            n = (n - 1) / 26
        }
        return sb.toString()
    }

    // ---- PowerPoint -------------------------------------------------------------

    private fun pptx(arquivos: Map<String, ByteArray>): String? {
        val slides = arquivos.keys.sortedBy { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        if (slides.isEmpty()) return null
        val html = StringBuilder()
        slides.forEachIndexed { i, nome ->
            val p = parser(arquivos.getValue(nome))
            val paragrafos = mutableListOf<String>()
            val atual = StringBuilder()
            var dentro = false
            while (p.next() != XmlPullParser.END_DOCUMENT) {
                when (p.eventType) {
                    XmlPullParser.START_TAG -> when (p.name) {
                        "a:p" -> atual.clear()
                        "a:t" -> dentro = true
                        "a:br" -> atual.append("<br>")
                    }
                    XmlPullParser.TEXT -> if (dentro) atual.append(esc(p.text))
                    XmlPullParser.END_TAG -> when (p.name) {
                        "a:t" -> dentro = false
                        "a:p" -> if (atual.isNotBlank()) paragrafos += atual.toString()
                    }
                }
            }
            html.append("<div class=\"slide\"><div class=\"num\">").append(i + 1).append("</div>")
            paragrafos.forEachIndexed { j, t ->
                html.append(if (j == 0) "<h2>$t</h2>" else "<p>$t</p>")
            }
            html.append("</div>")
        }
        return pagina(html.toString())
    }

    // ---- OpenDocument -------------------------------------------------------------

    private fun odf(arquivos: Map<String, ByteArray>): String? {
        val xml = arquivos["content.xml"] ?: return null
        val p = parser(xml)
        val html = StringBuilder()
        var profundidade = 0
        val texto = StringBuilder()
        var tag = "p"
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            when (p.eventType) {
                XmlPullParser.START_TAG -> when (p.name) {
                    "text:p", "text:h" -> {
                        if (profundidade == 0) texto.clear()
                        profundidade++
                        tag = if (p.name == "text:h") "h2" else "p"
                    }
                    "text:tab" -> texto.append("&emsp;")
                    "text:line-break" -> texto.append("<br>")
                    "text:s" -> texto.append(' ')
                    "table:table" -> html.append("<div class=\"rolar\"><table>")
                    "table:table-row" -> html.append("<tr>")
                    "table:table-cell" -> html.append("<td>")
                    "draw:page" -> html.append("<div class=\"slide\">")
                }
                XmlPullParser.TEXT -> if (profundidade > 0) texto.append(esc(p.text))
                XmlPullParser.END_TAG -> when (p.name) {
                    "text:p", "text:h" -> {
                        profundidade--
                        if (profundidade == 0) html.append("<$tag>").append(texto.ifEmpty { "&nbsp;" }).append("</$tag>")
                    }
                    "table:table-cell" -> html.append("</td>")
                    "table:table-row" -> html.append("</tr>")
                    "table:table" -> html.append("</table></div>")
                    "draw:page" -> html.append("</div>")
                }
            }
        }
        return pagina(html.toString())
    }

    // ---- EPUB ---------------------------------------------------------------------

    private fun epub(arquivos: Map<String, ByteArray>): String? {
        if (arquivos.isEmpty()) return null
        val html = StringBuilder()
        arquivos.values.forEach { bytes ->
            val texto = String(bytes, Charsets.UTF_8)
            val corpo = Regex("<body[^>]*>(.*)</body>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
                .find(texto)?.groupValues?.get(1) ?: texto
            // Sem scripts nem imagens (que apontariam para dentro do zip).
            html.append(
                corpo.replace(Regex("<script.*?</script>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)), "")
                    .replace(Regex("<img[^>]*>", RegexOption.IGNORE_CASE), "")
            ).append("<hr>")
        }
        return pagina(html.toString())
    }

    // ---- CSV, RTF, Markdown ---------------------------------------------------------

    private fun tabelaTexto(texto: String, separador: Char): String {
        val sb = StringBuilder("<div class=\"rolar\"><table>")
        texto.lineSequence().take(MAX_LINHAS).forEachIndexed { i, linha ->
            if (linha.isEmpty()) return@forEachIndexed
            val celulas = dividirCsv(linha, separador).take(MAX_COLUNAS)
            val tag = if (i == 0) "th" else "td"
            sb.append("<tr>")
            celulas.forEach { sb.append("<$tag>").append(esc(it)).append("</$tag>") }
            sb.append("</tr>")
        }
        return pagina(sb.append("</table></div>").toString())
    }

    private fun dividirCsv(linha: String, sep: Char): List<String> {
        val campos = mutableListOf<String>()
        val atual = StringBuilder()
        var aspas = false
        var i = 0
        while (i < linha.length) {
            val c = linha[i]
            when {
                c == '"' && aspas && i + 1 < linha.length && linha[i + 1] == '"' -> { atual.append('"'); i++ }
                c == '"' -> aspas = !aspas
                c == sep && !aspas -> { campos += atual.toString(); atual.clear() }
                else -> atual.append(c)
            }
            i++
        }
        campos += atual.toString()
        return campos
    }

    private fun rtfParaTexto(rtf: String): String {
        var t = rtf.replace(Regex("\\{\\\\\\*[^{}]*\\}"), "")
        t = t.replace(Regex("\\\\'([0-9a-fA-F]{2})")) { m -> m.groupValues[1].toInt(16).toChar().toString() }
        t = t.replace(Regex("\\\\(par|line)\\b ?"), "\n")
        t = t.replace(Regex("\\\\tab\\b ?"), "\t")
        t = t.replace(Regex("\\\\[a-zA-Z]+-?\\d* ?"), "")
        return t.replace("{", "").replace("}", "").trim()
    }

    private fun paragrafos(texto: String): String =
        texto.split('\n').joinToString("") { "<p>${esc(it).ifEmpty { "&nbsp;" }}</p>" }

    private fun markdown(md: String): String {
        val sb = StringBuilder()
        var codigo = false
        md.lineSequence().forEach { bruta ->
            if (bruta.trimStart().startsWith("```")) {
                sb.append(if (codigo) "</pre>" else "<pre>")
                codigo = !codigo
                return@forEach
            }
            if (codigo) {
                sb.append(esc(bruta)).append('\n')
                return@forEach
            }
            val linha = bruta.trimEnd()
            val nivel = linha.takeWhile { it == '#' }.length
            when {
                nivel in 1..6 && linha.getOrNull(nivel) == ' ' ->
                    sb.append("<h$nivel>").append(enfeitar(linha.drop(nivel + 1))).append("</h$nivel>")
                linha.trimStart().let { it.startsWith("- ") || it.startsWith("* ") || it.startsWith("+ ") } ->
                    sb.append("<li>").append(enfeitar(linha.trimStart().drop(2))).append("</li>")
                linha.startsWith("> ") -> sb.append("<blockquote>").append(enfeitar(linha.drop(2))).append("</blockquote>")
                linha.matches(Regex("^(-{3,}|\\*{3,}|_{3,})$")) -> sb.append("<hr>")
                linha.isBlank() -> sb.append("<br>")
                else -> sb.append("<p>").append(enfeitar(linha)).append("</p>")
            }
        }
        if (codigo) sb.append("</pre>")
        return sb.toString()
    }

    /** Negrito, itálico e código dentro da linha. */
    private fun enfeitar(texto: String): String = esc(texto)
        .replace(Regex("\\*\\*(.+?)\\*\\*"), "<b>$1</b>")
        .replace(Regex("__(.+?)__"), "<b>$1</b>")
        .replace(Regex("(?<![*\\w])\\*(?!\\s)(.+?)(?<!\\s)\\*(?![*\\w])"), "<i>$1</i>")
        .replace(Regex("`([^`]+)`"), "<code>$1</code>")

    // ---- formatos binários antigos ----------------------------------------------------

    /**
     * .doc, .xls e .ppt antigos não são zip nem XML. Sem uma biblioteca
     * grande, o que dá para fazer é recuperar os trechos de texto legíveis
     * (em UTF-16 e em ASCII) — mostra o conteúdo, sem a formatação.
     */
    private fun binarioAntigo(entrada: InputStream): String {
        val bytes = lerAte(entrada, MAX_TEXTO * 4)
        val trechos = LinkedHashSet<String>()
        val atual = StringBuilder()
        fun fechar() {
            val t = atual.toString().trim()
            if (t.length >= 4 && t.count { it.isLetter() } >= t.length / 2) trechos += t
            atual.clear()
        }
        // UTF-16LE: letra seguida de byte zero.
        var i = 0
        while (i + 1 < bytes.size) {
            val c = (bytes[i].toInt() and 0xFF) or ((bytes[i + 1].toInt() and 0xFF) shl 8)
            val ch = c.toChar()
            if (c in 0x20..0xFFFD && (ch.isLetterOrDigit() || ch.isWhitespace() || ch in ".,;:!?()-–—'\"/%€$@&")) {
                atual.append(ch)
            } else if (c == 0x0D || c == 0x0B) {
                fechar()
            } else {
                fechar()
            }
            i += 2
        }
        fechar()
        if (trechos.sumOf { it.length } < 40) {
            // Não parecia UTF-16: tenta texto de 8 bits (Windows-1252).
            val tabela = String(ByteArray(256) { it.toByte() }, charset("windows-1252"))
            bytes.forEach { b ->
                val v = b.toInt() and 0xFF
                val ch = tabela.getOrElse(v) { ' ' }
                if (v >= 0x20 && (ch.isLetterOrDigit() || ch.isWhitespace() || ch in ".,;:!?()-'\"/%$@&")) atual.append(ch) else fechar()
            }
            fechar()
        }
        val corpo = trechos.take(4_000).joinToString("") { "<p>${esc(it)}</p>" }
        return pagina("<p class=\"aviso\">Formato antigo: mostrando só o texto do documento.</p>$corpo")
    }

    // ---- página -------------------------------------------------------------------

    private fun esc(t: String): String = t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun pagina(corpo: String): String = """
        <!DOCTYPE html><html><head><meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <style>
          body{font-family:sans-serif;margin:16px;color:#1d1d24;background:#fff;line-height:1.5;word-wrap:break-word}
          h1{font-size:1.5em}h2{font-size:1.25em}h3{font-size:1.1em}
          table{border-collapse:collapse;margin:8px 0}
          td,th{border:1px solid #d5d5de;padding:4px 8px;vertical-align:top;font-size:.92em}
          th{background:#f1f0f7;color:#555}
          .rolar{overflow-x:auto}
          .slide{border:1px solid #ddd;border-radius:14px;padding:14px 16px;margin:14px 0;box-shadow:0 2px 8px #0001;position:relative}
          .slide .num{position:absolute;top:8px;right:12px;color:#999;font-size:.8em}
          pre{background:#f4f4f8;padding:10px;border-radius:8px;overflow-x:auto}
          code{background:#f1f0f7;padding:1px 4px;border-radius:4px}
          blockquote{border-left:4px solid #b98cff;margin:6px 0;padding:2px 10px;color:#555}
          .aviso{color:#8a6d00;background:#fff6d6;padding:8px 12px;border-radius:8px}
          li{margin-left:1.2em}
        </style></head><body>$corpo</body></html>
    """.trimIndent()
}
