package com.bgcontrol.plus.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ThemeMode { DARK, LIGHT }

/**
 * Layout visual do app, escolhido em Aparência. Os dois mantêm as mesmas
 * fontes e a mesma posição dos textos; muda a roupa das superfícies.
 *  - GLASS: o vidro de sempre.
 *  - MODERN: fundo escuro com brilho roxo pulsando, cartões escuros com
 *    borda fina e destaque roxo suave. Sempre escuro.
 *  - NEON (padrão): azul-marinho com faixas de luz roxa e azul em movimento, cartões
 *    de vidro escuro com borda lilás e botões roxos com brilho. Sempre escuro.
 * Valores antigos gravados (como os layouts noturnos de teste) caem no padrão.
 */
enum class AppLayout { GLASS, MODERN, NEON }

/**
 * Atalho de emergência para parar a limpeza de cache dos apps selecionados
 * (a que abre a tela de cada app). Funciona por cima das Configurações,
 * pelos botões físicos, enquanto a limpeza estiver rodando.
 */
enum class CancelShortcut {
    /** Segurar Volume + e Volume − juntos. */
    VOLUME_BOTH,
    /** Segurar só o Volume −. */
    HOLD_VOLUME_DOWN,
    /** Segurar só o Volume +. */
    HOLD_VOLUME_UP,
    /** Sem atalho: só o botão flutuante Parar. */
    OFF
}

/** Idiomas suportados. A tag vazia significa "seguir o sistema". */
enum class AppLanguage(val tag: String, val displayName: String, val flag: String) {
    PT_BR("pt-BR", "Português (Brasil)", "\uD83C\uDDE7\uD83C\uDDF7"),
    PT_PT("pt-PT", "Português (Portugal)", "\uD83C\uDDF5\uD83C\uDDF9"),
    EN("en", "English", "\uD83C\uDDFA\uD83C\uDDF8"),
    ES("es", "Español", "\uD83C\uDDEA\uD83C\uDDF8"),
    RO("ro", "Română", "\uD83C\uDDF7\uD83C\uDDF4"),
    FR("fr", "Français", "\uD83C\uDDEB\uD83C\uDDF7"),
    ZH("zh-CN", "中文", "\uD83C\uDDE8\uD83C\uDDF3"),
    JA("ja", "日本語", "\uD83C\uDDEF\uD83C\uDDF5"),
    KO("ko", "한국어", "\uD83C\uDDF0\uD83C\uDDF7"),
    HI("hi", "हिन्दी", "\uD83C\uDDEE\uD83C\uDDF3");

    companion object {
        fun fromTag(tag: String?): AppLanguage =
            entries.firstOrNull { it.tag == tag } ?: fromSystem()

        /**
         * Idioma inicial a partir da configuração do aparelho: primeiro tenta
         * casar país e idioma (pt-BR, pt-PT, zh-CN), depois só o idioma.
         * Sem correspondência, cai em inglês.
         */
        fun fromSystem(): AppLanguage {
            val locale = java.util.Locale.getDefault()
            val completo = "${locale.language}-${locale.country}"
            entries.firstOrNull { it.tag.equals(completo, ignoreCase = true) }
                ?.let { return it }
            entries.firstOrNull {
                it.tag.substringBefore('-').equals(locale.language, ignoreCase = true)
            }?.let { return it }
            return EN
        }

        fun proximo(atual: AppLanguage): AppLanguage =
            entries[(entries.indexOf(atual) + 1) % entries.size]

        fun anterior(atual: AppLanguage): AppLanguage =
            entries[(entries.indexOf(atual) - 1 + entries.size) % entries.size]
    }
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val language: AppLanguage = AppLanguage.PT_BR,
    val blockerServiceEnabled: Boolean = true,
    val glassEnabled: Boolean = true,
    /** Intensidade do vidro, de 0 (sólido) a 100 (translucidez máxima). */
    val glassIntensity: Int = 65,
    val onboardingDone: Boolean = false,
    /**
     * Modo Cão de Guarda: relança os serviços na hora quando a tela liga ou
     * é desbloqueada, em vez de esperar o próximo alarme periódico. Ligado
     * por padrão — desligar volta a depender só do alarme de 10 em 10
     * minutos.
     */
    val watchdogEnabled: Boolean = true,
    val defaultsSeeded: Boolean = false,
    /** Último versionCode que já mostrou a aba Novidades. */
    val lastSeenVersionCode: Int = 0,
    val batteryDialogShown: Boolean = false,
    val quickTileAdded: Boolean = false,
    val persistentNotification: Boolean = false,
    val bubbleEnabled: Boolean = false,
    /** Pacotes em que a bolha não aparece. */
    val bubbleExcluded: Set<String> = emptySet(),
    /** Opacidade da bolha, de 20 (quase invisível) a 100 (sólida). */
    val bubbleOpacity: Int = 90,
    /** Diâmetro da bolha em dp. */
    val bubbleSize: Int = 56,
    /** Última posição em que o usuário largou a bolha, em pixels. */
    val bubbleX: Int = 0,
    val bubbleY: Int = 300,
    /** True depois que o convite de sobreposição já foi mostrado uma vez. */
    val overlayPromptShown: Boolean = false,
    val cancelShortcut: CancelShortcut = CancelShortcut.VOLUME_BOTH,
    /** Neon é o padrão desde a 1.9.9; quem escolheu outro continua com ele. */
    val appLayout: AppLayout = AppLayout.NEON,
    /** Vibração curta ao tocar em botões e cartões. */
    val hapticsEnabled: Boolean = true,
    /** Fundos animados e entrada das páginas; desligar alivia celulares fracos. */
    val layoutAnimations: Boolean = true
)

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/**
 * Configurações simples em DataStore. Persistem entre execuções e reinícios
 * do aparelho, sem tocar em rede.
 */
class SettingsRepository(private val context: Context) {

    private object Keys {
        val THEME = stringPreferencesKey("theme_mode")
        val LANGUAGE = stringPreferencesKey("language_tag")
        val BLOCKER_ENABLED = booleanPreferencesKey("blocker_service_enabled")
        val GLASS_ENABLED = booleanPreferencesKey("glass_enabled")
        val GLASS_INTENSITY = intPreferencesKey("glass_intensity")
        val ONBOARDING = booleanPreferencesKey("onboarding_done")
        val WATCHDOG_ENABLED = booleanPreferencesKey("watchdog_enabled")
        val DEFAULTS_SEEDED = booleanPreferencesKey("defaults_seeded")
        val LAST_SEEN_VERSION = intPreferencesKey("last_seen_version_code")
        val BATTERY_DIALOG = booleanPreferencesKey("battery_dialog_shown")
        val QUICK_TILE_ADDED = booleanPreferencesKey("quick_tile_added")
        val PERSISTENT_NOTIFICATION = booleanPreferencesKey("persistent_notification")
        val BUBBLE_ENABLED = booleanPreferencesKey("bubble_enabled")
        val BUBBLE_EXCLUDED = stringSetPreferencesKey("bubble_excluded")
        val BUBBLE_OPACITY = intPreferencesKey("bubble_opacity")
        val BUBBLE_SIZE = intPreferencesKey("bubble_size")
        val BUBBLE_X = intPreferencesKey("bubble_x")
        val BUBBLE_Y = intPreferencesKey("bubble_y")
        val OVERLAY_PROMPT = booleanPreferencesKey("overlay_prompt_shown")
        val CANCEL_SHORTCUT = stringPreferencesKey("cache_cancel_shortcut")
        val APP_LAYOUT = stringPreferencesKey("app_layout")
        val HAPTICS = booleanPreferencesKey("haptics_enabled")
        val LAYOUT_ANIMATIONS = booleanPreferencesKey("layout_animations")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            themeMode = runCatching { ThemeMode.valueOf(prefs[Keys.THEME] ?: "DARK") }
                .getOrDefault(ThemeMode.DARK),
            language = AppLanguage.fromTag(prefs[Keys.LANGUAGE]),
            blockerServiceEnabled = prefs[Keys.BLOCKER_ENABLED] ?: true,
            glassEnabled = prefs[Keys.GLASS_ENABLED] ?: true,
            glassIntensity = (prefs[Keys.GLASS_INTENSITY] ?: 65).coerceIn(0, 100),
            onboardingDone = prefs[Keys.ONBOARDING] ?: false,
            watchdogEnabled = prefs[Keys.WATCHDOG_ENABLED] ?: true,
            defaultsSeeded = prefs[Keys.DEFAULTS_SEEDED] ?: false,
            lastSeenVersionCode = prefs[Keys.LAST_SEEN_VERSION] ?: 0,
            batteryDialogShown = prefs[Keys.BATTERY_DIALOG] ?: false,
            quickTileAdded = prefs[Keys.QUICK_TILE_ADDED] ?: false,
            persistentNotification = prefs[Keys.PERSISTENT_NOTIFICATION] ?: false,
            bubbleEnabled = prefs[Keys.BUBBLE_ENABLED] ?: false,
            bubbleExcluded = prefs[Keys.BUBBLE_EXCLUDED] ?: emptySet(),
            bubbleOpacity = (prefs[Keys.BUBBLE_OPACITY] ?: 90).coerceIn(0, 100),
            bubbleSize = (prefs[Keys.BUBBLE_SIZE] ?: 56).coerceIn(36, 96),
            bubbleX = prefs[Keys.BUBBLE_X] ?: 0,
            bubbleY = prefs[Keys.BUBBLE_Y] ?: 300,
            overlayPromptShown = prefs[Keys.OVERLAY_PROMPT] ?: false,
            cancelShortcut = runCatching {
                CancelShortcut.valueOf(prefs[Keys.CANCEL_SHORTCUT] ?: CancelShortcut.VOLUME_BOTH.name)
            }.getOrDefault(CancelShortcut.VOLUME_BOTH),
            appLayout = runCatching {
                AppLayout.valueOf(prefs[Keys.APP_LAYOUT] ?: AppLayout.NEON.name)
            }.getOrDefault(AppLayout.NEON),
            hapticsEnabled = prefs[Keys.HAPTICS] ?: true,
            layoutAnimations = prefs[Keys.LAYOUT_ANIMATIONS] ?: true
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) =
        context.dataStore.edit { it[Keys.THEME] = mode.name }.let { }

    suspend fun setLanguage(language: AppLanguage) =
        context.dataStore.edit { it[Keys.LANGUAGE] = language.tag }.let { }

    suspend fun setGlassIntensity(percent: Int) =
        context.dataStore.edit { it[Keys.GLASS_INTENSITY] = percent.coerceIn(0, 100) }.let { }

    suspend fun setGlassEnabled(enabled: Boolean) =
        context.dataStore.edit { it[Keys.GLASS_ENABLED] = enabled }.let { }

    suspend fun setBlockerEnabled(enabled: Boolean) =
        context.dataStore.edit { it[Keys.BLOCKER_ENABLED] = enabled }.let { }

    suspend fun setOnboardingDone(done: Boolean) =
        context.dataStore.edit { it[Keys.ONBOARDING] = done }.let { }

    suspend fun setWatchdogEnabled(enabled: Boolean) =
        context.dataStore.edit { it[Keys.WATCHDOG_ENABLED] = enabled }.let { }

    suspend fun setDefaultsSeeded(done: Boolean) =
        context.dataStore.edit { it[Keys.DEFAULTS_SEEDED] = done }.let { }

    /** Marca a versão atual como já vista, para a aba Novidades não repetir. */
    suspend fun setLastSeenVersion(versionCode: Int) =
        context.dataStore.edit { it[Keys.LAST_SEEN_VERSION] = versionCode }.let { }

    suspend fun setPersistentNotification(enabled: Boolean) =
        context.dataStore.edit { it[Keys.PERSISTENT_NOTIFICATION] = enabled }.let { }

    suspend fun setBubbleEnabled(enabled: Boolean) =
        context.dataStore.edit { it[Keys.BUBBLE_ENABLED] = enabled }.let { }

    suspend fun setBubbleExcluded(packages: Set<String>) =
        context.dataStore.edit { it[Keys.BUBBLE_EXCLUDED] = packages }.let { }

    suspend fun setBubbleOpacity(percent: Int) =
        context.dataStore.edit { it[Keys.BUBBLE_OPACITY] = percent.coerceIn(0, 100) }.let { }

    suspend fun setBubbleSize(dp: Int) =
        context.dataStore.edit { it[Keys.BUBBLE_SIZE] = dp.coerceIn(36, 96) }.let { }

    /**
     * Guarda onde o usuário largou a bolha. Sem isto ela voltava para o canto
     * superior a cada vez que o serviço a recriava — ao sair e voltar do app,
     * ao trocar de aplicativo ou ao reiniciar o aparelho.
     */
    suspend fun setBubblePosition(x: Int, y: Int) =
        context.dataStore.edit {
            it[Keys.BUBBLE_X] = x
            it[Keys.BUBBLE_Y] = y
        }.let { }

    suspend fun setOverlayPromptShown(shown: Boolean) =
        context.dataStore.edit { it[Keys.OVERLAY_PROMPT] = shown }.let { }

    suspend fun setQuickTileAdded(added: Boolean) =
        context.dataStore.edit { it[Keys.QUICK_TILE_ADDED] = added }.let { }

    suspend fun setLayoutAnimations(enabled: Boolean) =
        context.dataStore.edit { it[Keys.LAYOUT_ANIMATIONS] = enabled }.let { }

    suspend fun setHapticsEnabled(enabled: Boolean) =
        context.dataStore.edit { it[Keys.HAPTICS] = enabled }.let { }

    suspend fun setAppLayout(layout: AppLayout) =
        context.dataStore.edit { it[Keys.APP_LAYOUT] = layout.name }.let { }

    suspend fun setCancelShortcut(shortcut: CancelShortcut) =
        context.dataStore.edit { it[Keys.CANCEL_SHORTCUT] = shortcut.name }.let { }

    suspend fun setBatteryDialogShown(shown: Boolean) =
        context.dataStore.edit { it[Keys.BATTERY_DIALOG] = shown }.let { }
}
