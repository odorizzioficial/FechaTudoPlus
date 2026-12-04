package com.bgcontrol.plus.ui.components

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView

/** Vibração ao tocar ligada? Vem de Configurações > Aparência. */
val LocalHapticsEnabled: ProvidableCompositionLocal<Boolean> = staticCompositionLocalOf { true }

/**
 * Vibrações curtas e suaves ao tocar — inspiradas nas do GAMA (palincat/gama,
 * licença MIT): um toque firme ao apertar e um mais leve ao soltar, como uma
 * tecla que volta. Com controle de intensidade quando o aparelho tem; sem ele,
 * cai no retorno tátil padrão do Android.
 */
object Haptics {

    private fun vibrator(context: Context): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

    private fun pulso(context: Context, view: View, ms: Long, amplitude: Int, reserva: Int) {
        val v = vibrator(context)
        val feito = v != null && v.hasVibrator() && v.hasAmplitudeControl() && runCatching {
            v.vibrate(VibrationEffect.createOneShot(ms, amplitude))
        }.isSuccess
        if (!feito) view.performHapticFeedback(reserva)
    }

    /** Ao apertar. */
    fun press(context: Context, view: View) =
        pulso(context, view, 16L, 76, HapticFeedbackConstants.VIRTUAL_KEY)

    /** Ao soltar: mais curto e mais fraco, o "volta" da mola. */
    fun release(context: Context, view: View) =
        pulso(context, view, 10L, 40, HapticFeedbackConstants.CLOCK_TICK)
}

/**
 * Toque com mola: o elemento afunda um pouco ao apertar e volta com um
 * leve quique ao soltar, junto com a vibração. Só escala o desenho
 * (graphicsLayer) — não mexe no tamanho nem na posição de nada na tela.
 */
@Composable
fun Modifier.pressFeel(
    interactionSource: InteractionSource,
    enabled: Boolean = true,
    pressedScale: Float = 0.96f
): Modifier {
    val apertado by interactionSource.collectIsPressedAsState()
    val ativo = enabled && apertado
    val escala by animateFloatAsState(
        targetValue = if (ativo) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = 0.45f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "pressFeel"
    )

    val context = LocalContext.current
    val view = LocalView.current
    val vibrar = LocalHapticsEnabled.current
    var estavaApertado by remember { mutableStateOf(false) }
    LaunchedEffect(ativo) {
        if (!vibrar) return@LaunchedEffect
        if (ativo) {
            Haptics.press(context, view)
            estavaApertado = true
        } else if (estavaApertado) {
            Haptics.release(context, view)
            estavaApertado = false
        }
    }

    return this.graphicsLayer {
        scaleX = escala
        scaleY = escala
    }
}

/**
 * Vibração de toque para usar fora dos componentes (trocar de aba arrastando,
 * voltar de uma tela). Respeita o interruptor "Vibrar ao tocar".
 */
@Composable
fun rememberTapHaptic(): () -> Unit {
    val context = LocalContext.current
    val view = LocalView.current
    val vibrar = LocalHapticsEnabled.current
    return remember(vibrar, context, view) {
        { if (vibrar) Haptics.press(context, view) }
    }
}
