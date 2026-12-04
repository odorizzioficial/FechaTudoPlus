package com.bgcontrol.plus.cache

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.provider.Settings
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.LinearLayout
import android.widget.TextView
import com.bgcontrol.plus.R
import com.bgcontrol.plus.preferences.CancelShortcut
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Toca em "Limpar cache" na tela de armazenamento de um app, nas Configurações.
 *
 * É o único jeito de limpar o cache de UM app específico sem root: o Android
 * só deixa o próprio app Configurações fazer isso. O comando de shell
 * (`pm clear --cache-only`) é ignorado em silêncio para o Shizuku e fica
 * esperando para sempre — foi o que travava a versão anterior.
 *
 * O serviço não faz nada sozinho. Ele só age quando o [CacheCleaner] pede, e
 * fica ligado apenas durante a limpeza: o Shizuku liga antes e desliga depois.
 */
class CacheAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        hideStopOverlay()
        onStopRequested = null
        if (instance === this) instance = null
        super.onDestroy()
    }

    /**
     * Sem Shizuku, quem abre a tela do app é o próprio serviço: serviços de
     * acessibilidade podem abrir telas mesmo com o app em segundo plano.
     */
    fun openAppDetails(pacote: String): Boolean = runCatching {
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.fromParts("package", pacote, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
    }.isSuccess

    /** Traz o Fecha Tudo Plus de volta no fim da limpeza (modo sem Shizuku). */
    fun openOwnApp() {
        runCatching {
            packageManager.getLaunchIntentForPackage(packageName)?.let { intent ->
                startActivity(
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                )
            }
        }
    }

    // ---- Parada de emergência --------------------------------------------

    /** Atalho físico escolhido em Configurações > Atalhos. */
    @Volatile
    var shortcut: CancelShortcut = CancelShortcut.VOLUME_BOTH

    /**
     * Quem chamar isto para a limpeza. Só fica preenchido enquanto a limpeza
     * dos selecionados roda — fora disso o serviço não mexe em botão nenhum.
     */
    @Volatile
    var onStopRequested: (() -> Unit)? = null

    private val handler = Handler(Looper.getMainLooper())
    private val teclasPressionadas = mutableSetOf<Int>()
    private val disparoAtalho = Runnable { pedirParada() }

    private var overlay: View? = null
    private var overlayProgresso: TextView? = null
    private var overlayBotao: TextView? = null

    /**
     * Atalho de emergência pelos botões de volume. Enquanto limpa, o volume não
     * muda (os toques são consumidos); fora da limpeza tudo passa direto.
     */
    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (onStopRequested == null || shortcut == CancelShortcut.OFF) return false
        val codigo = event.keyCode
        if (codigo != KeyEvent.KEYCODE_VOLUME_UP && codigo != KeyEvent.KEYCODE_VOLUME_DOWN) {
            return false
        }
        when (event.action) {
            KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0) {
                teclasPressionadas.add(codigo)
                avaliarAtalho()
            }
            KeyEvent.ACTION_UP -> {
                teclasPressionadas.remove(codigo)
                handler.removeCallbacks(disparoAtalho)
            }
        }
        return true
    }

    private fun avaliarAtalho() {
        handler.removeCallbacks(disparoAtalho)
        val cima = KeyEvent.KEYCODE_VOLUME_UP in teclasPressionadas
        val baixo = KeyEvent.KEYCODE_VOLUME_DOWN in teclasPressionadas
        val (ativo, segurarMs) = when (shortcut) {
            CancelShortcut.VOLUME_BOTH -> (cima && baixo) to SEGURAR_DOIS_MS
            CancelShortcut.HOLD_VOLUME_DOWN -> (baixo && !cima) to SEGURAR_UM_MS
            CancelShortcut.HOLD_VOLUME_UP -> (cima && !baixo) to SEGURAR_UM_MS
            CancelShortcut.OFF -> false to 0L
        }
        if (ativo) handler.postDelayed(disparoAtalho, segurarMs)
    }

    private fun pedirParada() {
        val parar = onStopRequested ?: return
        onStopRequested = null
        teclasPressionadas.clear()
        overlayBotao?.text = getString(R.string.cache_stopping)
        overlayBotao?.isEnabled = false
        parar()
    }

    /** Botão vermelho "Parar" no topo da tela, por cima das Configurações. */
    fun showStopOverlay() = handler.post {
        if (overlay != null) return@post
        val dp = resources.displayMetrics.density
        val wm = getSystemService(WindowManager::class.java) ?: return@post

        val progresso = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
        }
        val botao = TextView(this).apply {
            text = getString(R.string.cache_stop_overlay)
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        val dica = TextView(this).apply {
            setTextColor(Color.argb(220, 255, 255, 255))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            gravity = Gravity.CENTER
            val atalho = shortcut
            visibility = if (atalho == CancelShortcut.OFF) View.GONE else View.VISIBLE
            if (atalho != CancelShortcut.OFF) {
                text = getString(R.string.cache_stop_overlay_hint, getString(atalhoRes(atalho)))
            }
        }
        val caixa = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding((22 * dp).toInt(), (10 * dp).toInt(), (22 * dp).toInt(), (10 * dp).toInt())
            background = GradientDrawable().apply {
                cornerRadius = 28 * dp
                setColor(Color.argb(235, 198, 40, 40))
                setStroke((1 * dp).toInt(), Color.argb(90, 255, 255, 255))
            }
            elevation = 8 * dp
            addView(progresso)
            addView(botao)
            addView(dica)
            setOnClickListener { pedirParada() }
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            // Não rouba o foco: a janela ativa continua sendo as Configurações,
            // que é onde o serviço procura o botão Limpar cache.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = (56 * dp).toInt()
        }
        runCatching { wm.addView(caixa, params) }.onSuccess {
            overlay = caixa
            overlayProgresso = progresso
            overlayBotao = botao
        }
    }

    fun updateStopOverlay(done: Int, total: Int) = handler.post {
        overlayProgresso?.text = getString(R.string.cache_cleaning, done, total)
    }

    fun hideStopOverlay() = handler.post {
        handler.removeCallbacks(disparoAtalho)
        teclasPressionadas.clear()
        val v = overlay ?: return@post
        runCatching { getSystemService(WindowManager::class.java)?.removeView(v) }
        overlay = null
        overlayProgresso = null
        overlayBotao = null
    }

    private fun atalhoRes(atalho: CancelShortcut): Int = when (atalho) {
        CancelShortcut.VOLUME_BOTH -> R.string.shortcut_volume_both
        CancelShortcut.HOLD_VOLUME_DOWN -> R.string.shortcut_hold_volume_down
        CancelShortcut.HOLD_VOLUME_UP -> R.string.shortcut_hold_volume_up
        CancelShortcut.OFF -> R.string.shortcut_off
    }

    /**
     * Com a tela de informações do app [appLabel] já aberta: entra em Armazenamento e
     * toca em Limpar cache. Devolve true se limpou ou se não havia o que limpar
     * (botão desativado), false se não achou a tela/botão a tempo.
     */
    suspend fun clearOpenAppInfo(textos: SettingsTexts, appLabel: String): Boolean {
        // 1) Tela de informações do app → item "Armazenamento".
        var tentativas = 0
        val armazenamento = waitForNode(textos.settingsPackage, TIMEOUT_TELA_MS) { raiz ->
            tentativas++
            // Enquanto a tela anterior ainda está na frente, o nome do app
            // certo não aparece: espera ele, para não tocar no app errado.
            val telaCerta = raiz.findAccessibilityNodeInfosByText(appLabel)?.isNotEmpty() == true
            if (!telaCerta) return@waitForNode null
            findByText(raiz, textos.storage, exigirClicavel = true) ?: run {
                // O item pode estar abaixo da dobra em telas pequenas. Só rola
                // depois de dar tempo da tela abrir, e não a cada consulta.
                if (tentativas % 6 == 0) scrollForward(raiz)
                null
            }
        } ?: return false
        if (!clickNode(armazenamento)) return false

        // 2) Tela de armazenamento → botão "Limpar cache". Só pelo texto exato:
        // nunca por posição ou ID, para jamais tocar em "Limpar dados".
        val botao = waitForNode(textos.settingsPackage, TIMEOUT_TELA_MS) { raiz ->
            findByText(raiz, textos.clearCache)
        } ?: return false

        val clicavel = clickableAncestor(botao) ?: botao
        // Botão desativado = cache já em zero. Não é falha.
        if (!clicavel.isEnabled) return true
        if (!clicavel.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return false

        // 3) Espera o botão ficar desativado: é o sinal de que o sistema apagou.
        withTimeoutOrNull(TIMEOUT_LIMPAR_MS) {
            while (true) {
                delay(INTERVALO_MS)
                val raiz = rootInActiveWindow ?: continue
                if (raiz.packageName?.toString() != textos.settingsPackage) break
                val atual = findByText(raiz, textos.clearCache)
                val alvo = atual?.let { clickableAncestor(it) ?: it }
                if (alvo == null || !alvo.isEnabled) break
            }
            true
        }
        // Mesmo sem ver o botão apagar a tempo, o clique foi feito; quem diz se
        // o cache saiu de verdade é a medição feita depois.
        return true
    }

    /** Só procura dentro da janela das Configurações — nunca em outro app. */
    private suspend fun waitForNode(
        pacote: String,
        timeoutMs: Long,
        busca: (AccessibilityNodeInfo) -> AccessibilityNodeInfo?
    ): AccessibilityNodeInfo? = withTimeoutOrNull(timeoutMs) {
        var achado: AccessibilityNodeInfo? = null
        while (achado == null) {
            delay(INTERVALO_MS)
            val raiz = rootInActiveWindow ?: continue
            if (raiz.packageName?.toString() != pacote) continue
            achado = busca(raiz)
        }
        achado
    }

    private fun findByText(
        raiz: AccessibilityNodeInfo,
        textos: List<String>,
        exigirClicavel: Boolean = false
    ): AccessibilityNodeInfo? {
        if (textos.isEmpty()) return null
        val alvos = textos.map { normalizar(it) }.toSet()
        // A busca do próprio Android é por "contém"; aqui exigimos igualdade
        // para não tocar em "Armazenamento usado" quando queremos "Armazenamento".
        textos.forEach { texto ->
            raiz.findAccessibilityNodeInfosByText(texto)?.forEach { no ->
                val t = normalizar(no.text?.toString() ?: no.contentDescription?.toString() ?: "")
                // Título de tela tem o mesmo texto do item, mas não é tocável.
                if (t in alvos && (!exigirClicavel || clickableAncestor(no) != null)) return no
            }
        }
        return null
    }

    private fun clickableAncestor(no: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var atual: AccessibilityNodeInfo? = no
        var passos = 0
        while (atual != null && passos < 8) {
            if (atual.isClickable) return atual
            atual = atual.parent
            passos++
        }
        return null
    }

    private fun clickNode(no: AccessibilityNodeInfo): Boolean =
        (clickableAncestor(no) ?: no).performAction(AccessibilityNodeInfo.ACTION_CLICK)

    private fun scrollForward(raiz: AccessibilityNodeInfo) {
        val fila = ArrayDeque<AccessibilityNodeInfo>()
        fila.add(raiz)
        var vistos = 0
        while (fila.isNotEmpty() && vistos < 400) {
            val no = fila.removeFirst()
            vistos++
            if (no.isScrollable) {
                no.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                return
            }
            for (i in 0 until no.childCount) no.getChild(i)?.let(fila::add)
        }
    }

    private fun normalizar(s: String): String = s.trim().lowercase().replace(' ', ' ')

    companion object {
        @Volatile
        var instance: CacheAccessibilityService? = null
            private set

        private const val INTERVALO_MS = 150L
        /** Volume + e − juntos: um instante basta, é difícil apertar sem querer. */
        private const val SEGURAR_DOIS_MS = 600L
        /** Um botão só: precisa segurar mais, para não parar ao mudar o volume. */
        private const val SEGURAR_UM_MS = 1_500L
        private const val TIMEOUT_TELA_MS = 5_000L
        private const val TIMEOUT_LIMPAR_MS = 3_000L
    }
}
