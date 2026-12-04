package com.bgcontrol.plus.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.bgcontrol.plus.preferences.AppLayout

/**
 * Layout "Moderno": fundo escuro com uma mancha de luz roxa e rosa,
 * desfocada, girando bem devagar e pulsando (no estilo do fundo "Blurred" do
 * Backseasy), cartões escuros com borda fina e destaque roxo suave.
 *
 * Só muda superfícies e cores — fontes, tamanhos e posição dos textos são os
 * mesmos do layout de vidro. Quem aplica é o [glassSurface], então todas as
 * telas trocam juntas sem mexer nelas.
 */
object Modern {
    /** Roxo suave: o mesmo papel do verde de antes, com a mesma leveza. */
    val Accent = Color(0xFFB9A2FF)
    val AccentDeep = Color(0xFF5B3FB0)
    val OnAccent = Color(0xFF130A2B)

    val SkyTop = Color(0xFF0B0D14)
    val SkyBottom = Color(0xFF070A0F)
    val Card = Color(0xFF171923)
    val CardHigh = Color(0xFF1E2130)
    val CardHighest = Color(0xFF282B3C)

    /** Cores da mancha de luz do fundo. */
    val BlobPurple = Color(0xFF6E20FF)
    val BlobPink = Color(0xFFEF7BE9)

    const val CARD_ALPHA = 0.84f
}

/** Layout atual, para os poucos componentes que desenham diferente. */
val LocalAppLayout: ProvidableCompositionLocal<AppLayout> =
    staticCompositionLocalOf { AppLayout.GLASS }

val AppLayout.isModern: Boolean get() = this == AppLayout.MODERN

/**
 * Superfície dos cartões no Moderno: grafite quase opaco, borda clara bem fina
 * e um véu da [tint] por cima — cartões marcados, avisos e botões coloridos
 * continuam reconhecíveis.
 */
fun Modifier.modernSurface(shape: Shape, tint: Color, destaque: Boolean): Modifier = this
    .clip(shape)
    .background(Modern.Card.copy(alpha = Modern.CARD_ALPHA), shape)
    .background(tint.copy(alpha = if (destaque) 0.22f else 0.07f), shape)
    .border(
        width = 1.dp,
        brush = if (destaque) {
            Brush.verticalGradient(
                listOf(Modern.Accent.copy(alpha = 0.70f), Modern.Accent.copy(alpha = 0.35f))
            )
        } else {
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.13f), Color.White.copy(alpha = 0.04f))
            )
        },
        shape = shape
    )

/**
 * Fundo do Moderno: degradê grafite e formas geométricas em contorno, com um
 * leve brilho. Elas flutuam bem devagar (poucos pixels, ciclo longo), e a
 * animação roda só na fase de desenho — a tela não é recomposta por isso.
 */
@Composable
fun ModernBackdrop(modifier: Modifier = Modifier) {
    val fundo = modifier.background(
        Brush.verticalGradient(listOf(Modern.SkyTop, Modern.SkyBottom))
    )
    // Animações desligadas: a mancha fica parada no meio do pulso.
    if (!LocalLayoutAnimations.current) {
        Canvas(modifier = fundo) { mancha(giro = 120f, pulso = 0.5f) }
        return
    }
    // Gira de 0° a 460° em 50 s e volta, e pulsa a cada 4,5 s — igual antes,
    // mas redesenhando ~24 vezes por segundo em vez de a cada quadro.
    val relogio = rememberSlowClock()
    Canvas(modifier = fundo) {
        val t = relogio.value
        val giro = vaiEVolta(t, 50f, CubicBezierEasing(0.8f, 0.2f, 0.2f, 0.8f)) * 460f
        val pulso = vaiEVolta(t, 4.5f, FastOutSlowInEasing)
        mancha(giro, pulso)
    }
}

/** Liga ou desliga as animações de fundo e de entrada dos layouts. */
val LocalLayoutAnimations: ProvidableCompositionLocal<Boolean> =
    staticCompositionLocalOf { true }

/**
 * A mancha de luz: três brilhos radiais sobrepostos, fora de centro, formam um
 * borrão orgânico do roxo ao rosa. Degradês radiais já nascem "desfocados",
 * então funciona igual em qualquer Android (o blur de verdade só existe do 12
 * em diante) e custa pouco para desenhar.
 */
private fun DrawScope.mancha(giro: Float, pulso: Float) {
    val centro = Offset(size.width * 0.5f, size.height * 0.42f)
    // Pulso: de 92% a 110% do tamanho, e a luz de 80% a 115%.
    val r = size.minDimension * 0.62f * (0.92f + 0.18f * pulso)
    val luz = 0.80f + 0.35f * pulso
    rotate(giro, centro) {
        fun brilho(dx: Float, dy: Float, raio: Float, cor: Color, alfa: Float) {
            val c = Offset(centro.x + dx * r, centro.y + dy * r)
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(cor.copy(alpha = alfa), cor.copy(alpha = alfa * 0.35f), Color.Transparent),
                    center = c,
                    radius = raio * r
                ),
                radius = raio * r,
                center = c
            )
        }
        brilho(-0.28f, -0.18f, 1.05f, Modern.BlobPurple, (0.34f * luz).coerceAtMost(1f))
        brilho(0.30f, 0.22f, 0.90f, Modern.BlobPink, (0.24f * luz).coerceAtMost(1f))
        brilho(0.05f, 0.40f, 0.70f, Modern.BlobPurple, (0.20f * luz).coerceAtMost(1f))
    }
}
