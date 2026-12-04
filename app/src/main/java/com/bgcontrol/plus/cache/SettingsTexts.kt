package com.bgcontrol.plus.cache

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

/**
 * Os textos que o serviço de acessibilidade procura na tela das Configurações.
 *
 * Primeiro lê do próprio app Configurações do aparelho — assim sai no idioma
 * do sistema e com a palavra exata que a fabricante usa (a Samsung escreve
 * diferente do Pixel, por exemplo). Os textos fixos são só reserva, para o
 * caso de a fabricante ter renomeado os recursos.
 */
data class SettingsTexts(
    val settingsPackage: String,
    val storage: List<String>,
    val clearCache: List<String>
) {
    companion object {

        private val NOMES_ARMAZENAMENTO = listOf(
            "storage_settings_for_app", "storage_settings", "storage_label",
            "storage_use", "app_storage_title", "storage_title"
        )
        private val NOMES_LIMPAR_CACHE = listOf(
            "clear_cache_btn_text", "clear_cache", "clear_cache_button"
        )

        private val RESERVA_ARMAZENAMENTO = listOf(
            "Storage", "Storage & cache", "Storage and cache",
            "Armazenamento", "Armazenamento e cache", "Almacenamiento",
            "Almacenamiento y caché", "Stockage", "Stockage et cache",
            "Stocare", "Stocare și memorie cache", "存储", "存储空间", "存储和缓存",
            "ストレージ", "ストレージとキャッシュ", "저장공간", "저장용량", "저장공간 및 캐시",
            "स्टोरेज", "स्टोरेज और कैश", "Speicher", "Speicher und Cache", "Memoria", "Archiviazione"
        )
        private val RESERVA_LIMPAR_CACHE = listOf(
            "Clear cache", "Limpar cache", "Limpar a cache", "Borrar caché", "Vaciar caché",
            "Borrar memoria caché", "Vider le cache", "Effacer le cache",
            "Șterge memoria cache", "Goliți memoria cache", "清除缓存", "キャッシュを削除",
            "キャッシュを消去", "캐시 삭제", "캐시 지우기", "कैश साफ़ करें", "कैश हटाएं",
            "Cache leeren", "Svuota cache", "Cancella cache"
        )

        /** Pacote que abre a tela de informações de app (quase sempre com.android.settings). */
        fun settingsPackage(context: Context): String {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.fromParts("package", context.packageName, null))
            return runCatching {
                context.packageManager.resolveActivity(intent, 0)?.activityInfo?.packageName
            }.getOrNull() ?: "com.android.settings"
        }

        @SuppressLint("DiscouragedApi")
        fun load(context: Context): SettingsTexts {
            val pacote = settingsPackage(context)
            val recursos = runCatching {
                context.packageManager.getResourcesForApplication(pacote)
            }.getOrNull()

            fun ler(nomes: List<String>): List<String> {
                val r = recursos ?: return emptyList()
                return nomes.mapNotNull { nome ->
                    val id = r.getIdentifier(nome, "string", pacote)
                    if (id == 0) null else runCatching { r.getString(id) }.getOrNull()
                }.filter { it.isNotBlank() && !it.contains('%') }
            }

            return SettingsTexts(
                settingsPackage = pacote,
                storage = (ler(NOMES_ARMAZENAMENTO) + RESERVA_ARMAZENAMENTO).distinct(),
                clearCache = (ler(NOMES_LIMPAR_CACHE) + RESERVA_LIMPAR_CACHE).distinct()
            )
        }
    }
}
