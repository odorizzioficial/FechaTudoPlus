package com.bgcontrol.plus.ui.theme

import androidx.compose.animation.core.Easing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay

/**
 * Relógio dos fundos animados: segundos desde que a tela abriu, atualizados
 * só ~24 vezes por segundo em vez de a cada quadro (60/90/120 Hz). As ondas
 * e o pulso são lentos, então o olho não nota diferença — mas a GPU redesenha
 * o fundo inteiro 3 a 5 vezes menos, o que é o que esquentava o aparelho.
 * Usa o relógio de quadros: com a tela apagada ou o app fechado, para sozinho.
 */
@Composable
fun rememberSlowClock(fps: Int = 24): State<Float> {
    val segundos = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(fps) {
        var inicio = -1L
        val pausa = 1_000L / fps
        while (true) {
            withFrameNanos { agora ->
                if (inicio < 0) inicio = agora
                segundos.floatValue = (agora - inicio) / 1_000_000_000f
            }
            delay(pausa)
        }
    }
    return segundos
}

/** Vai de 0 a 1 e volta em [periodo] segundos, com a curva dada (como RepeatMode.Reverse). */
fun vaiEVolta(t: Float, periodo: Float, easing: Easing): Float {
    val ciclo = (t / periodo) % 2f
    val linear = if (ciclo <= 1f) ciclo else 2f - ciclo
    return easing.transform(linear)
}
