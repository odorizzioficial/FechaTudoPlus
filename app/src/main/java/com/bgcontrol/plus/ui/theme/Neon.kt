package com.bgcontrol.plus.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.bgcontrol.plus.preferences.AppLayout
import kotlin.math.PI
import kotlin.math.sin

/**
 * Layout "Neon": azul-marinho bem escuro com faixas de luz roxa e azul que se
 * mexem devagar, cartões de vidro escuro com borda lilás, botões roxos cheios
 * com brilho e títulos com a última palavra em degradê roxo.
 *
 * Como os outros layouts, entra pelo [glassSurface] e pelo fundo — as telas
 * continuam as mesmas, com as mesmas fontes e a mesma posição dos textos.
 */
object Neon {
    val Purple = Color(0xFFA66BFF)
    val PurpleBright = Color(0xFFC9A6FF)
    val PurpleDeep = Color(0xFF6D35E8)
    val Violet = Color(0xFF8B3DFF)
    val Blue = Color(0xFF3B6BFF)
    val Cyan = Color(0xFF3FD6F5)
    val OnPurple = Color(0xFF14082E)
    val Green = Color(0xFF34E39B)
    val Pink = Color(0xFFFF7EB6)
    val Yellow = Color(0xFFFFD34D)

    val SkyTop = Color(0xFF0D0B24)
    val SkyBottom = Color(0xFF05050D)
    val Card = Color(0xFF17152F)
    val CardLow = Color(0xFF100E22)
    val CardHigh = Color(0xFF1F1C3B)
    val CardHighest = Color(0xFF2A2650)

    /** Degradê dos botões cheios e da palavra em destaque do título. */
    val ButtonBrush: Brush
        get() = Brush.horizontalGradient(listOf(PurpleDeep, Purple))
    val TitleBrush: Brush
        get() = Brush.horizontalGradient(listOf(Purple, PurpleBright))
}

val AppLayout.isNeon: Boolean get() = this == AppLayout.NEON

/**
 * Cartão de vidro escuro: degradê azul-violeta translúcido, borda fina lilás
 * que some para baixo e o véu da [tint] por cima. Destaques ([destaque]) ficam
 * mais coloridos e ganham um brilho em volta.
 */
fun Modifier.neonSurface(shape: Shape, tint: Color, destaque: Boolean): Modifier {
    val comBrilho = if (destaque) {
        shadow(
            elevation = 10.dp,
            shape = shape,
            clip = false,
            ambientColor = tint,
            spotColor = tint
        )
    } else {
        this
    }
    return comBrilho
        .clip(shape)
        .background(
            Brush.verticalGradient(
                listOf(Neon.Card.copy(alpha = 0.78f), Neon.CardLow.copy(alpha = 0.84f))
            ),
            shape
        )
        .background(tint.copy(alpha = if (destaque) 0.22f else 0.09f), shape)
        .border(
            width = 1.dp,
            brush = if (destaque) {
                Brush.verticalGradient(listOf(tint.copy(alpha = 0.85f), tint.copy(alpha = 0.40f)))
            } else {
                Brush.verticalGradient(
                    listOf(Neon.PurpleBright.copy(alpha = 0.30f), Neon.Blue.copy(alpha = 0.10f))
                )
            },
            shape = shape
        )
}

/** Botão principal: roxo cheio em degradê, borda clara e brilho roxo em volta. */
fun Modifier.neonButtonSurface(shape: Shape): Modifier = this
    .shadow(
        elevation = 14.dp,
        shape = shape,
        clip = false,
        ambientColor = Neon.Purple,
        spotColor = Neon.Purple
    )
    .clip(shape)
    .background(Neon.ButtonBrush, shape)
    .border(
        width = 1.dp,
        brush = Brush.verticalGradient(
            listOf(Neon.PurpleBright.copy(alpha = 0.85f), Neon.Purple.copy(alpha = 0.30f))
        ),
        shape = shape
    )

/**
 * Entrada suave de página: ao aparecer, o conteúdo sobe alguns pontos e
 * acende. O pager cria cada página quando ela começa a entrar na tela, então
 * a animação roda enquanto o usuário arrasta — sem piscar no fim.
 * Fora do Neon não faz nada.
 */
@Composable
fun Modifier.neonPageEntrance(): Modifier {
    if (!LocalAppLayout.current.isNeon || !LocalLayoutAnimations.current) return this
    val progresso = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progresso.animateTo(1f, tween(durationMillis = 480, easing = FastOutSlowInEasing))
    }
    return graphicsLayer {
        val v = progresso.value
        alpha = 0.35f + 0.65f * v
        translationY = (1f - v) * 18.dp.toPx()
    }
}

/**
 * Fundo do Neon: céu azul-marinho com duas faixas de luz (roxo → azul) que
 * ondulam devagar, mais um brilho difuso no canto. Cada faixa é desenhada em
 * camadas — larga e transparente por baixo, fina e forte por cima — o que dá o
 * aspecto de luz desfocada sem depender do blur do Android 12+.
 * A animação roda só na fase de desenho: a tela não é recomposta por ela.
 */
@Composable
fun NeonBackdrop(modifier: Modifier = Modifier) {
    // Com as animações desligadas (celulares mais fracos), o desenho é o mesmo,
    // só que parado — nenhuma animação infinita fica rodando.
    val animar = LocalLayoutAnimations.current
    val fase = 0.6f
    val respiro = 0.5f
    if (animar) {
        // Mesmo movimento de antes (ondas em 16 s, respiro de 5 s), mas com o
        // fundo redesenhado ~24 vezes por segundo em vez de a cada quadro.
        val relogio = rememberSlowClock()
        Canvas(
            modifier = modifier.background(
                Brush.verticalGradient(listOf(Neon.SkyTop, Neon.SkyBottom))
            )
        ) {
            val t = relogio.value
            val f = (t % 16f) / 16f * 2f * PI.toFloat()
            val r = vaiEVolta(t, 5f, FastOutSlowInEasing)
            brilhoCanto(r)
            faixaTopo(f)
            faixaBase(f)
        }
        return
    }
    Canvas(
        modifier = modifier.background(
            Brush.verticalGradient(listOf(Neon.SkyTop, Neon.SkyBottom))
        )
    ) {
        brilhoCanto(respiro)
        faixaTopo(fase)
        faixaBase(fase)
    }
}

private fun DrawScope.brilhoCanto(respiro: Float) {
    val c = Offset(size.width * 0.92f, size.height * 0.10f)
    val r = size.minDimension * (0.65f + 0.08f * respiro)
    drawCircle(
        brush = Brush.radialGradient(
            listOf(Neon.Violet.copy(alpha = 0.22f + 0.08f * respiro), Color.Transparent),
            center = c,
            radius = r
        ),
        radius = r,
        center = c
    )
    val c2 = Offset(size.width * 0.05f, size.height * 0.95f)
    val r2 = size.minDimension * 0.55f
    drawCircle(
        brush = Brush.radialGradient(
            listOf(Neon.Violet.copy(alpha = 0.16f), Color.Transparent),
            center = c2,
            radius = r2
        ),
        radius = r2,
        center = c2
    )
}

/** Faixa que desce do canto superior direito, por trás do título. */
private fun DrawScope.faixaTopo(fase: Float) {
    val w = size.width
    val h = size.height
    val onda = sin(fase) * h * 0.018f
    val onda2 = sin(fase + 1.7f) * h * 0.022f
    val p = Path().apply {
        moveTo(w * 0.30f, h * 0.205f + onda)
        cubicTo(
            w * 0.55f, h * 0.215f + onda2,
            w * 0.66f, h * 0.05f - onda,
            w * 1.08f, h * 0.035f + onda2
        )
    }
    camadas(p, Brush.linearGradient(
        listOf(Neon.Violet.copy(alpha = 0f), Neon.Violet, Neon.Blue),
        start = Offset(w * 0.30f, 0f),
        end = Offset(w * 1.05f, 0f)
    ))
}

/** Faixa que sobe pelo canto inferior direito, atrás da barra de abas. */
private fun DrawScope.faixaBase(fase: Float) {
    val w = size.width
    val h = size.height
    val onda = sin(fase + 3.1f) * h * 0.015f
    val p = Path().apply {
        moveTo(w * 0.62f, h * 1.02f)
        cubicTo(
            w * 0.80f, h * 0.95f + onda,
            w * 0.90f, h * 0.90f - onda,
            w * 1.08f, h * 0.80f + onda
        )
    }
    camadas(p, Brush.linearGradient(
        listOf(Neon.Violet.copy(alpha = 0f), Neon.Blue, Neon.Cyan),
        start = Offset(w * 0.62f, h),
        end = Offset(w * 1.05f, h * 0.8f)
    ))
}

private fun DrawScope.camadas(path: Path, brush: Brush) {
    listOf(
        70.dp to 0.05f,
        40.dp to 0.08f,
        20.dp to 0.16f,
        8.dp to 0.38f,
        2.5.dp to 0.95f
    ).forEach { (largura, alfa) ->
        drawPath(
            path = path,
            brush = brush,
            alpha = alfa,
            style = Stroke(width = largura.toPx(), cap = StrokeCap.Round)
        )
    }
}
