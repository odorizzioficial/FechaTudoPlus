package com.bgcontrol.plus

import android.content.Intent
import androidx.activity.OnBackPressedCallback
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.runtime.rememberUpdatedState
import com.bgcontrol.plus.ui.components.Haptics
import com.bgcontrol.plus.ui.theme.neonPageEntrance
import com.bgcontrol.plus.ui.components.rememberTapHaptic
import android.os.Build
import android.os.Bundle
import android.widget.FrameLayout
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.bgcontrol.plus.preferences.AppLanguage
import com.bgcontrol.plus.preferences.AppLayout
import com.bgcontrol.plus.preferences.AppSettings
import com.bgcontrol.plus.quick.QuickNav
import com.bgcontrol.plus.ui.components.AppTab
import com.bgcontrol.plus.ui.components.BottomNavBar
import com.bgcontrol.plus.ui.components.BottomNavContent
import com.bgcontrol.plus.ui.components.LanguageSelector
import com.bgcontrol.plus.ui.screens.BlockedScreen
import com.bgcontrol.plus.ui.screens.CacheScreen
import com.bgcontrol.plus.ui.screens.cleanup.CleanupScreen
import com.bgcontrol.plus.ui.screens.FrozenScreen
import com.bgcontrol.plus.ui.screens.OnboardingDialog
import com.bgcontrol.plus.ui.screens.WhatsNewDialog
import com.bgcontrol.plus.ui.screens.RestrictedScreen
import com.bgcontrol.plus.ui.screens.RunningScreen
import com.bgcontrol.plus.ui.screens.ScheduleScreen
import com.bgcontrol.plus.ui.screens.SettingsScreen
import com.bgcontrol.plus.ui.theme.glassContainerColor
import com.bgcontrol.plus.ui.theme.BgControlTheme
import com.bgcontrol.plus.ui.theme.GlassBackground
import com.bgcontrol.plus.ui.theme.ProvideAppLocale
import com.example.liquidglass.LiquidGlassView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private val settingsState = MutableStateFlow(AppSettings())
    private val settingsFlow: StateFlow<AppSettings> = settingsState.asStateFlow()

    /** Aba atual, compartilhada entre o conteúdo e a barra dentro do vidro. */
    private val selectedTab: MutableState<AppTab> = mutableStateOf(AppTab.RUNNING)

    /**
     * Pedido da permissão de notificações.
     *
     * Sem ela, a partir do Android 13, a notificação fixa nunca aparecia: o
     * serviço subia normalmente, a notificação era montada e o sistema a
     * descartava em silêncio. Nada no aplicativo pedia essa permissão.
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        esconderBarraDeNavegacao()
        setContentView(R.layout.activity_main)

        val container = (application as BgControlApp).container

        tratarIntent(intent)

        // Procura versão nova em silêncio, no máximo a cada 12 horas, e some
        // com o aviso de "atualizado" (o app já abriu).
        com.bgcontrol.plus.update.UpdateNotifier.cancelUpdated(this)
        lifecycleScope.launch { com.bgcontrol.plus.update.UpdateManager.autoCheck(applicationContext) }

        // Vibração de toque também no voltar (botão ou gesto). As telas que
        // tratam o voltar por conta própria têm prioridade; esta só pega o
        // voltar que sairia do app, vibra e deixa o Android seguir normal.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (settingsState.value.hapticsEnabled) {
                    Haptics.press(this@MainActivity, window.decorView)
                }
                isEnabled = false
                onBackPressedDispatcher.onBackPressed()
                isEnabled = true
            }
        })

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                container.settingsRepository.settings.collect { settingsState.value = it }
            }
        }

        val conteudo = findViewById<ComposeView>(R.id.content_compose)
        val vidro = findViewById<LiquidGlassView>(R.id.glass_nav)
        val barra = findViewById<ComposeView>(R.id.nav_compose)

        // Sem isto o fundo é capturado uma única vez e o vidro parece congelado.
        vidro.enableDynamicBackground = true

        // A barra de vidro acompanha o interruptor da tela Aparência.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                // No layout Moderno a barra é desenhada pelo Compose, com o
                // cartão grafite e a aba ativa em verde — o vidro líquido some.
                settingsFlow.collect {
                    vidro.isVisible = it.glassEnabled && it.appLayout == AppLayout.GLASS
                }
            }
        }

        // A barra flutuante sobe conforme a barra de navegação do sistema.
        ViewCompat.setOnApplyWindowInsetsListener(vidro) { view, insets ->
            val barrasSistema = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.updateLayoutParams<FrameLayout.LayoutParams> {
                bottomMargin = barrasSistema.bottom +
                    (16 * view.resources.displayMetrics.density).toInt()
            }
            insets
        }

        conteudo.setContent {
            val settings by settingsFlow.collectAsStateWithLifecycle()
            BgControlTheme(
                themeMode = settings.themeMode,
                glassEnabled = settings.glassEnabled,
                glassIntensity = settings.glassIntensity,
                layout = settings.appLayout,
                haptics = settings.hapticsEnabled,
                animations = settings.layoutAnimations
            ) {
                ProvideAppLocale(settings.language) {
                  GlassBackground(modifier = Modifier.fillMaxSize()) {
                    AppContent(
                        selectedTab = selectedTab,
                        language = settings.language,
                        onLanguageChange = ::trocarIdioma,
                        onOnboardingDone = ::concluirOnboarding,
                        // Sem vidro líquido, a barra é desenhada aqui dentro.
                        drawNavBar = !settings.glassEnabled ||
                            settings.appLayout != AppLayout.GLASS,
                        showOnboarding = !settings.onboardingDone,
                        // O convite da sobreposição só aparece depois da
                        // apresentação inicial, uma única vez, e some assim que
                        // a permissão for concedida por qualquer caminho.
                        showOverlayInvite = false,
                        onOverlayAllow = {},
                        onOverlayDismiss = {},
                        // Novidades aparece depois do onboarding (ou já na
                        // primeira tela, se o onboarding tinha sido feito numa
                        // versão anterior) sempre que o versionCode instalado
                        // for mais novo que o último visto.
                        showWhatsNew = settings.onboardingDone &&
                            settings.lastSeenVersionCode < BuildConfig.VERSION_CODE,
                        onWhatsNewDismiss = ::marcarNovidadesVistas
                    )
                  }
                }
            }
        }

        barra.setContent {
            val settings by settingsFlow.collectAsStateWithLifecycle()
            BgControlTheme(
                themeMode = settings.themeMode,
                glassEnabled = settings.glassEnabled,
                glassIntensity = settings.glassIntensity,
                layout = settings.appLayout,
                haptics = settings.hapticsEnabled,
                animations = settings.layoutAnimations
            ) {
                ProvideAppLocale(settings.language) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        BottomNavContent(
                            selected = selectedTab.value,
                            onSelect = { selectedTab.value = it }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        tratarIntent(intent)
    }

    /** O toque longo na bolha chega aqui e leva direto aos ajustes dela. */
    private fun tratarIntent(intent: Intent?) {
        // Toque na notificação de versão nova: Configurações > Atualizações.
        if (intent?.getBooleanExtra(com.bgcontrol.plus.update.UpdateNav.EXTRA_ABRIR_ATUALIZACAO, false) == true) {
            selectedTab.value = AppTab.SETTINGS
            com.bgcontrol.plus.update.UpdateNav.abrir.value = true
            intent.removeExtra(com.bgcontrol.plus.update.UpdateNav.EXTRA_ABRIR_ATUALIZACAO)
        }
        if (intent?.getBooleanExtra(QuickNav.EXTRA_ABRIR_BOLHA, false) == true) {
            selectedTab.value = AppTab.SETTINGS
            QuickNav.pedirConfiguracoesBolha()
            intent.removeExtra(QuickNav.EXTRA_ABRIR_BOLHA)
        }
    }

    /**
     * Só grava a preferência. Quem aplica o idioma é o ProvideAppLocale, que
     * recompõe na hora — sem reiniciar a Activity e sem piscar a tela.
     */
    private fun concluirOnboarding() {
        lifecycleScope.launch {
            (application as BgControlApp).container.settingsRepository.setOnboardingDone(true)
        }
    }

    /** Grava a versão atual como já vista, para a aba Novidades não repetir. */
    private fun marcarNovidadesVistas() {
        lifecycleScope.launch {
            (application as BgControlApp).container.settingsRepository
                .setLastSeenVersion(BuildConfig.VERSION_CODE)
        }
    }

    private fun trocarIdioma(language: AppLanguage) {
        lifecycleScope.launch {
            (application as BgControlApp).container.settingsRepository.setLanguage(language)
        }
    }

    override fun onResume() {
        super.onResume()
        (application as BgControlApp).container.shizukuManager.refresh()
        esconderBarraDeNavegacao()
    }

    /**
     * Esconde a barra de navegação do Android (gestos ou os três botões).
     *
     * O usuário ainda consegue trazer ela de volta temporariamente arrastando
     * da borda da tela — ela some sozinha de novo depois de um tempo sem uso,
     * ou na próxima vez que o app ganhar foco. Reaplicado em onResume e em
     * onWindowFocusChanged porque o sistema costuma trazer a barra de volta
     * ao alternar de app, abrir um diálogo do sistema (como o de permissões)
     * ou voltar de segundo plano.
     */
    private fun esconderBarraDeNavegacao() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.navigationBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) esconderBarraDeNavegacao()
    }
}

@Composable
private fun AppContent(
    selectedTab: MutableState<AppTab>,
    language: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    onOnboardingDone: () -> Unit,
    drawNavBar: Boolean,
    showOnboarding: Boolean,
    showOverlayInvite: Boolean,
    onOverlayAllow: () -> Unit,
    onOverlayDismiss: () -> Unit,
    showWhatsNew: Boolean,
    onWhatsNewDismiss: () -> Unit
) {
    var onboardingVisivel by remember(showOnboarding) { mutableStateOf(showOnboarding) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val showMessage: (String) -> Unit = { mensagem ->
        scope.launch { snackbarHostState.showSnackbar(mensagem) }
    }

    var languageDialog by remember { mutableStateOf(false) }

    val pagerState = rememberPagerState(
        initialPage = selectedTab.value.ordinal,
        pageCount = { AppTab.entries.size }
    )

    // Vibração ao trocar de aba arrastando para o lado. Só conta o arraste do
    // dedo: tocar no ícone da barra já vibra pelo próprio botão.
    val vibrarAba by rememberUpdatedState(rememberTapHaptic())
    var veioDeArraste by remember { mutableStateOf(false) }
    LaunchedEffect(pagerState) {
        pagerState.interactionSource.interactions.collect { interacao ->
            if (interacao is DragInteraction.Start) veioDeArraste = true
        }
    }

    // O pager só assume a aba quando o gesto termina (settledPage). Usar
    // currentPage aqui fazia a animação programada brigar com o dedo do usuário
    // e a tela parava no meio do caminho entre duas abas.
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { pagina ->
            val nova = AppTab.entries[pagina]
            if (veioDeArraste && nova != selectedTab.value) vibrarAba()
            veioDeArraste = false
            selectedTab.value = nova
        }
    }
    LaunchedEffect(selectedTab.value) {
        val destino = selectedTab.value.ordinal
        if (pagerState.currentPage != destino && !pagerState.isScrollInProgress) {
            pagerState.animateScrollToPage(destino)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Faixa superior, na altura do relógio do sistema.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 16.dp, vertical = 0.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                LanguageSelector(
                    current = language,
                    onChange = onLanguageChange,
                    onOpenList = { languageDialog = true }
                )
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                pageSpacing = 8.dp
            ) { page ->
                // Neon: cada página entra subindo de leve e acendendo.
                Box(modifier = Modifier.fillMaxSize().neonPageEntrance()) {
                when (AppTab.entries[page]) {
                    AppTab.RUNNING -> RunningScreen(
                        onOpenSettings = { selectedTab.value = AppTab.SETTINGS },
                        onMessage = showMessage
                    )
                    AppTab.RESTRICTED -> RestrictedScreen(onMessage = showMessage)
                    AppTab.BLOCKED -> BlockedScreen(onMessage = showMessage)
                    AppTab.FROZEN -> FrozenScreen(onMessage = showMessage)
                    AppTab.CACHE -> CacheScreen(onMessage = showMessage)
                    AppTab.CLEANUP -> CleanupScreen(onMessage = showMessage)
                    AppTab.SCHEDULE -> ScheduleScreen()
                    AppTab.SETTINGS -> SettingsScreen()
                }
                }
            }
        }

        Column(
            modifier = Modifier.align(Alignment.BottomCenter),
            verticalArrangement = Arrangement.Bottom
        ) {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            if (drawNavBar) {
                BottomNavBar(
                    selected = selectedTab.value,
                    onSelect = { selectedTab.value = it }
                )
            } else {
                Box(modifier = Modifier.padding(bottom = 96.dp))
            }
        }
    }

    if (onboardingVisivel) {
        OnboardingDialog(
            onFinish = {
                onboardingVisivel = false
                onOnboardingDone()
            }
        )
    }

    // Aparece assim que o onboarding termina (ou já na primeira tela, se o
    // usuário já tinha passado pelo onboarding numa versão anterior). Some
    // sozinha depois que o convite de sobreposição for resolvido, para não
    // empilhar dois diálogos ao mesmo tempo.
    if (!onboardingVisivel && !showOverlayInvite && showWhatsNew) {
        WhatsNewDialog(onDismiss = onWhatsNewDismiss)
    }

    // Convite logo no começo: sem a sobreposição a bolha não existe, e o
    // usuário só descobriria isso ao ligar o recurso e não ver nada. Recusar é
    // legítimo — nesse caso o aviso vermelho continua na tela de notificações.
    if (!onboardingVisivel && showOverlayInvite) {
        AlertDialog(
            onDismissRequest = onOverlayDismiss,
            containerColor = glassContainerColor(),
            title = { Text(stringResource(R.string.overlay_permission)) },
            text = { Text(stringResource(R.string.overlay_invite_message)) },
            confirmButton = {
                TextButton(onClick = onOverlayAllow) {
                    Text(stringResource(R.string.allow))
                }
            },
            dismissButton = {
                TextButton(onClick = onOverlayDismiss) {
                    Text(stringResource(R.string.not_now))
                }
            }
        )
    }

    if (languageDialog) {
        LanguageDialog(
            current = language,
            onSelect = {
                onLanguageChange(it)
                languageDialog = false
            },
            onDismiss = { languageDialog = false }
        )
    }
}

/** Lista completa de idiomas, aberta ao tocar no seletor do topo. */
@Composable
private fun LanguageDialog(
    current: AppLanguage,
    onSelect: (AppLanguage) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
        title = { Text(stringResource(R.string.language_title)) },
        containerColor = glassContainerColor(),
        text = {
            LazyColumn {
                items(AppLanguage.entries) { idioma ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(idioma) }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = idioma == current,
                            onClick = { onSelect(idioma) }
                        )
                        Text(
                            text = "${idioma.flag} ${idioma.displayName}",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
            }
        }
    )
}

