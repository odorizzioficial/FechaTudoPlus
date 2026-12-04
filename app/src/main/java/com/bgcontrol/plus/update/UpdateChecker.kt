package com.bgcontrol.plus.update

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Uma versão nova encontrada no GitHub. */
data class UpdateInfo(
    val version: String,
    val notes: String,
    /** Endereço do APK anexado ao release, ou a página do release se não houver APK. */
    val downloadUrl: String,
    val pageUrl: String,
    val sizeBytes: Long
) {
    /** Há um APK anexado ao release? Sem ele, só a página do release pode ser aberta. */
    val canInstallInApp: Boolean get() = downloadUrl.endsWith(".apk", ignoreCase = true)
}

enum class UpdateError { NETWORK, RATE_LIMIT, NO_RELEASE, INVALID }

sealed interface UpdateResult {
    data object UpToDate : UpdateResult
    data class Available(val info: UpdateInfo) : UpdateResult
    data class Failure(val error: UpdateError) : UpdateResult
}

/**
 * Procura uma versão nova no GitHub, sem servidor próprio e sem custo: a API
 * pública de releases do repositório responde a quem pergunta (até 60
 * consultas por hora por rede, muito mais do que o app faz). Só lê o release
 * mais recente marcado como "Latest". O Android só aceita o APK novo se vier
 * assinado com a mesma chave do app instalado.
 */
object UpdateChecker {

    private const val OWNER = "odorizzioficial"
    private const val REPO = "FechaTudoPlus"
    private const val LATEST_URL = "https://api.github.com/repos/$OWNER/$REPO/releases/latest"
    const val REPO_URL = "https://github.com/$OWNER/$REPO"
    const val RELEASES_URL = "$REPO_URL/releases"

    /** Versão instalada, como o Android a conhece (versionName do build). */
    fun installedVersion(context: Context): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull().orEmpty()

    suspend fun check(context: Context): UpdateResult = withContext(Dispatchers.IO) {
        var conexao: HttpURLConnection? = null
        try {
            conexao = (URL(LATEST_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "FechaTudoPlus/${installedVersion(context)}")
            }
            when (val codigo = conexao.responseCode) {
                404 -> UpdateResult.Failure(UpdateError.NO_RELEASE)
                403, 429 -> UpdateResult.Failure(UpdateError.RATE_LIMIT)
                in 200..299 -> parse(context, conexao.inputStream.bufferedReader().use { it.readText() })
                else -> {
                    if (codigo <= 0) UpdateResult.Failure(UpdateError.NETWORK)
                    else UpdateResult.Failure(UpdateError.NETWORK)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            UpdateResult.Failure(UpdateError.NETWORK)
        } catch (e: Exception) {
            UpdateResult.Failure(UpdateError.INVALID)
        } finally {
            conexao?.disconnect()
        }
    }

    private fun parse(context: Context, body: String): UpdateResult {
        val release = runCatching { JSONObject(body) }.getOrNull()
            ?: return UpdateResult.Failure(UpdateError.INVALID)
        val tag = release.optString("tag_name")
        if (release.optBoolean("draft") || release.optBoolean("prerelease") || tag.isBlank()) {
            return UpdateResult.Failure(UpdateError.NO_RELEASE)
        }
        if (!isNewer(tag, installedVersion(context))) return UpdateResult.UpToDate

        // Prefere o APK de release; qualquer .apk serve se não houver esse.
        val assets = release.optJSONArray("assets")
        val apks = (0 until (assets?.length() ?: 0)).mapNotNull { assets?.optJSONObject(it) }
            .filter { it.optString("name").endsWith(".apk", ignoreCase = true) }
        val apk = apks.firstOrNull { it.optString("name").contains("release", ignoreCase = true) } ?: apks.firstOrNull()
        val page = release.optString("html_url").takeIf { isTrusted(it) } ?: RELEASES_URL
        val download = apk?.optString("browser_download_url")?.takeIf { isTrusted(it) } ?: page

        return UpdateResult.Available(
            UpdateInfo(
                version = tag.removePrefix("v").removePrefix("V"),
                notes = release.optString("body").takeUnless { it == "null" }.orEmpty().trim(),
                downloadUrl = download,
                pageUrl = page,
                sizeBytes = apk?.optLong("size") ?: 0L
            )
        )
    }

    /** Só abre endereços https do próprio GitHub, mesmo que a resposta traga outra coisa. */
    fun isTrusted(url: String): Boolean {
        if (!url.startsWith("https://")) return false
        val host = url.removePrefix("https://").substringBefore('/').lowercase()
        return host == "github.com" || host.endsWith(".github.com") || host.endsWith(".githubusercontent.com")
    }

    /** "v1.9.10" é mais novo que "1.9.9"? Compara número a número, ignorando sufixos. */
    fun isNewer(latest: String, installed: String): Boolean {
        val a = numbers(latest)
        val b = numbers(installed)
        if (a.isEmpty()) return false
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    private fun numbers(version: String): List<Int> =
        Regex("\\d+").findAll(version.substringBefore('-')).mapNotNull { it.value.toIntOrNull() }.toList()
}
