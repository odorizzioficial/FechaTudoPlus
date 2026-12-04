package com.bgcontrol.plus.model

/**
 * Um aplicativo instalado com o tamanho do cache dele.
 *
 * [cacheBytes] nulo quer dizer "não foi possível medir" (sem acesso de uso,
 * por exemplo) — nunca é trocado por zero para não parecer que o app está limpo.
 */
data class AppCacheInfo(
    val packageName: String,
    val appName: String,
    val isSystem: Boolean,
    val cacheBytes: Long?
)
