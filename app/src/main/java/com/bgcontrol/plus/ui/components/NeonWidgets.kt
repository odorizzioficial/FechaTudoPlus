package com.bgcontrol.plus.ui.components

import android.app.ActivityManager
import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import com.bgcontrol.plus.R
import com.bgcontrol.plus.ui.theme.LocalAppLayout
import com.bgcontrol.plus.ui.theme.Neon
import com.bgcontrol.plus.ui.theme.glassSurface
import com.bgcontrol.plus.ui.theme.isNeon
import com.bgcontrol.plus.ui.theme.neonButtonSurface
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

/*
 * Peças visuais do layout Neon, desenhadas a partir das telas de referência:
 * botões lado a lado, cartões de números, anel de RAM, selo "App do sistema",
 * pílula de memória, bolha de ícone com brilho e as ilustrações das telas
 * vazias. Tudo em Compose/Canvas — nada de imagem, então fica nítido em
 * qualquer tela e acompanha o tema.
 */

/** O layout atual é o Neon? Atalho para as telas decidirem o que mostrar. */
@Composable
fun isNeonLayout(): Boolean = LocalAppLayout.current.isNeon

// ---- RAM do aparelho -------------------------------------------------------

/** Memória do aparelho: total e em uso, em bytes. */
data class DeviceRam(val totalBytes: Long, val usedBytes: Long) {
    val fraction: Float
        get() = if (totalBytes <= 0L) 0f else (usedBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
}

/** Lê a RAM do aparelho a cada 2 s enquanto a tela está na frente. */
@Composable
fun rememberDeviceRam(): State<DeviceRam?> {
    val context = LocalContext.current
    return produceState<DeviceRam?>(initialValue = lerRam(context)) {
        while (true) {
            delay(2_000)
            value = lerRam(context)
        }
    }
}

private fun lerRam(context: Context): DeviceRam? = runCatching {
    val am = context.getSystemService(ActivityManager::class.java) ?: return null
    val info = ActivityManager.MemoryInfo()
    am.getMemoryInfo(info)
    DeviceRam(totalBytes = info.totalMem, usedBytes = info.totalMem - info.availMem)
}.getOrNull()

// ---- Botões lado a lado ("Aplicativos" | "Apps do Sistema") -----------------

@Composable
fun NeonSegmented(
    leftText: String,
    leftIcon: ImageVector,
    rightText: String,
    rightIcon: ImageVector,
    rightSelected: Boolean,
    onLeft: () -> Unit,
    onRight: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        NeonSegment(leftText, leftIcon, !rightSelected, onLeft, Modifier.weight(1f))
        NeonSegment(rightText, rightIcon, rightSelected, onRight, Modifier.weight(1f))
    }
}

@Composable
private fun NeonSegment(
    text: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier
) {
    val toque = remember { MutableInteractionSource() }
    val forma = CircleShape
    Row(
        modifier = modifier
            .pressFeel(toque)
            .then(
                if (selected) {
                    Modifier.neonButtonSurface(forma)
                } else {
                    Modifier.glassSurface(shape = forma)
                }
            )
            .clickable(
                interactionSource = toque,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .height(52.dp)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        // O texto sempre aparece inteiro: se não couber na largura do botão,
        // a letra diminui um pouco até caber, em vez de cortar com "…".
        val estilo = MaterialTheme.typography.titleSmall
        var escala by remember(text) { mutableFloatStateOf(1f) }
        var pronto by remember(text) { mutableStateOf(false) }
        Text(
            text = text,
            style = if (estilo.fontSize.isSpecified) {
                estilo.copy(fontSize = estilo.fontSize * escala)
            } else {
                estilo
            },
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            onTextLayout = { resultado ->
                if (resultado.hasVisualOverflow && escala > 0.6f) {
                    escala -= 0.05f
                } else {
                    pronto = true
                }
            },
            modifier = Modifier
                .padding(start = 8.dp)
                .drawWithContent { if (pronto) drawContent() }
        )
    }
}

// ---- Cartões de números -----------------------------------------------------

/** Cartão com ícone em cima, número grande e rótulo — "26 / Processos". */
@Composable
fun NeonStatTile(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit
) {
    GlassCard(modifier = modifier.height(118.dp)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            icon()
            Column {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Anel de uso da RAM, roxo → ciano, com a porcentagem no meio. */
@Composable
fun NeonRamRing(
    fraction: Float?,
    modifier: Modifier = Modifier
) {
    val animado by animateFloatAsState(
        targetValue = (fraction ?: 0f).coerceIn(0f, 1f),
        animationSpec = tween(900),
        label = "ram-ring"
    )
    GlassCard(modifier = modifier.height(118.dp)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(94.dp)) {
                val largura = 8.dp.toPx()
                val raio = (size.minDimension - largura) / 2f
                val canto = Offset(center.x - raio, center.y - raio)
                val area = Size(raio * 2, raio * 2)
                drawArc(
                    color = Color.White.copy(alpha = 0.08f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = canto,
                    size = area,
                    style = Stroke(largura)
                )
                rotate(-90f) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            listOf(Neon.Purple, Neon.Violet, Neon.Blue, Neon.Cyan, Neon.Purple),
                            center = center
                        ),
                        startAngle = 0f,
                        sweepAngle = 360f * animado,
                        useCenter = false,
                        topLeft = canto,
                        size = area,
                        style = Stroke(largura, cap = StrokeCap.Round)
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (fraction == null) "—" else "${(fraction * 100).toInt()}%",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.neon_ram),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** Ícone de pente de memória (RAM), desenhado: não existe um igual no Material. */
@Composable
fun RamIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(width = 30.dp, height = 24.dp)) {
        val t = 2.dp.toPx()
        val corpoAlto = size.height * 0.66f
        drawRoundRect(
            color = tint,
            topLeft = Offset(t / 2, t / 2),
            size = Size(size.width - t, corpoAlto - t / 2),
            cornerRadius = CornerRadius(3.dp.toPx()),
            style = Stroke(t)
        )
        // Três chips por dentro.
        val chipL = size.width * 0.18f
        val gap = (size.width - t * 2 - chipL * 3) / 4f
        repeat(3) { i ->
            drawRoundRect(
                color = tint,
                topLeft = Offset(t + gap + i * (chipL + gap), corpoAlto * 0.28f),
                size = Size(chipL, corpoAlto * 0.40f),
                cornerRadius = CornerRadius(1.dp.toPx())
            )
        }
        // Pinos embaixo.
        val pinos = 6
        val passo = (size.width - t * 4) / (pinos - 1)
        repeat(pinos) { i ->
            val x = t * 2 + i * passo
            drawLine(tint, Offset(x, corpoAlto), Offset(x, size.height - t / 2), t * 0.8f, StrokeCap.Round)
        }
    }
}

// ---- Selo, pílula e bolha ---------------------------------------------------

/** "🤖 App do sistema", em ciano, numa linha própria. */
@Composable
fun NeonSystemBadge(modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Rounded.Android,
            contentDescription = null,
            tint = Neon.Cyan,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = stringResource(R.string.system_app),
            style = MaterialTheme.typography.labelMedium,
            color = Neon.Cyan,
            modifier = Modifier.padding(start = 4.dp)
        )
    }
}

/** Pílula escura com o valor de memória — "533 MB". */
@Composable
fun NeonValuePill(text: String, color: Color = MaterialTheme.colorScheme.onSurface) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), CircleShape)
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = color,
            maxLines = 1
        )
    }
}

/** Barra de memória em degradê roxo, com trilho escuro. */
@Composable
fun NeonProgressBar(progress: Float, modifier: Modifier = Modifier) {
    val animado by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        label = "neon-bar"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.08f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(animado)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(Brush.horizontalGradient(listOf(Neon.PurpleDeep, Neon.Purple, Neon.PurpleBright)))
        )
    }
}

/** Bolha de ícone com brilho, como nos cartões das Configurações. */
@Composable
fun NeonIconBubble(icon: ImageVector, tint: Color, size: Dp = 44.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.32f))
            .background(
                Brush.radialGradient(listOf(tint.copy(alpha = 0.38f), tint.copy(alpha = 0.10f)))
            )
            .border(1.dp, tint.copy(alpha = 0.45f), RoundedCornerShape(size * 0.32f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size * 0.52f)
        )
    }
}

/** Ícone do app dentro de um quadrado de vidro, como nos cartões de referência. */
@Composable
fun NeonAppIcon(packageName: String, size: Dp = 56.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(size * 0.28f)),
        contentAlignment = Alignment.Center
    ) {
        AppIconTile(packageName = packageName, size = size * 0.78f)
    }
}

// ---- Ilustrações das telas vazias -------------------------------------------

enum class NeonIllustration { CALENDAR, ICE_CUBE, BLOCKED }

/**
 * Ilustração "3D" das telas vazias: agenda com relógio, cubo de gelo com
 * floco de neve, e o sinal de proibido — com brilho roxo e um pedestal de
 * vidro embaixo (menos no proibido, como nas telas de referência).
 */
@Composable
fun NeonEmptyIllustration(kind: NeonIllustration, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(width = 200.dp, height = 170.dp)) {
        when (kind) {
            NeonIllustration.CALENDAR -> {
                pedestal()
                agenda()
            }
            NeonIllustration.ICE_CUBE -> {
                pedestal()
                cuboDeGelo()
            }
            NeonIllustration.BLOCKED -> proibido()
        }
    }
}

private fun DrawScope.brilho(centro: Offset, raio: Float, cor: Color, alfa: Float) {
    drawCircle(
        brush = Brush.radialGradient(listOf(cor.copy(alpha = alfa), Color.Transparent), centro, raio),
        radius = raio,
        center = centro
    )
}

/** Disco de vidro achatado com borda acesa, onde o objeto "pousa". */
private fun DrawScope.pedestal() {
    val w = size.width
    val h = size.height
    val cy = h * 0.86f
    brilho(Offset(w / 2, cy), w * 0.48f, Neon.Violet, 0.35f)
    // Lateral do disco.
    drawOval(
        brush = Brush.verticalGradient(listOf(Color(0xFF2C2557), Color(0xFF140F2C))),
        topLeft = Offset(w * 0.14f, cy - h * 0.06f),
        size = Size(w * 0.72f, h * 0.15f)
    )
    // Tampo.
    drawOval(
        brush = Brush.verticalGradient(listOf(Color(0xFF3A3170), Color(0xFF231C47))),
        topLeft = Offset(w * 0.14f, cy - h * 0.10f),
        size = Size(w * 0.72f, h * 0.13f)
    )
    drawOval(
        color = Neon.PurpleBright.copy(alpha = 0.55f),
        topLeft = Offset(w * 0.14f, cy - h * 0.10f),
        size = Size(w * 0.72f, h * 0.13f),
        style = Stroke(1.5.dp.toPx())
    )
}

private fun DrawScope.agenda() {
    val w = size.width
    val h = size.height
    val esq = w * 0.26f
    val topo = h * 0.14f
    val larg = w * 0.48f
    val alt = h * 0.56f
    brilho(Offset(w / 2, topo + alt / 2), w * 0.42f, Neon.Purple, 0.30f)

    // Corpo.
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(Color(0xFFA78BFF), Color(0xFF6A47E0)), topo, topo + alt),
        topLeft = Offset(esq, topo),
        size = Size(larg, alt),
        cornerRadius = CornerRadius(16.dp.toPx())
    )
    // Faixa de cima, mais escura.
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(Color(0xFF8C6BFF), Color(0xFF7552F0)), topo, topo + alt * 0.28f),
        topLeft = Offset(esq, topo),
        size = Size(larg, alt * 0.28f),
        cornerRadius = CornerRadius(16.dp.toPx())
    )
    // Argolas.
    listOf(0.30f, 0.70f).forEach { f ->
        drawRoundRect(
            color = Color(0xFFE6DCFF),
            topLeft = Offset(esq + larg * f - 4.dp.toPx(), topo - 8.dp.toPx()),
            size = Size(8.dp.toPx(), 18.dp.toPx()),
            cornerRadius = CornerRadius(4.dp.toPx())
        )
    }
    // Dias.
    val cel = larg * 0.14f
    val gap = larg * 0.09f
    val x0 = esq + larg * 0.14f
    val y0 = topo + alt * 0.40f
    for (linha in 0 until 2) {
        for (col in 0 until 3) {
            if (linha == 1 && col == 2) continue
            drawRoundRect(
                color = Color(0xFF3F2A9C).copy(alpha = 0.75f),
                topLeft = Offset(x0 + col * (cel + gap), y0 + linha * (cel + gap)),
                size = Size(cel, cel * 0.8f),
                cornerRadius = CornerRadius(3.dp.toPx())
            )
        }
    }
    // Relógio no canto.
    val rc = larg * 0.25f
    val c = Offset(esq + larg * 0.86f, topo + alt * 0.86f)
    brilho(c, rc * 1.8f, Neon.PurpleBright, 0.30f)
    drawCircle(color = Color(0xFF2A1F63), radius = rc, center = c)
    drawCircle(color = Color(0xFFD9C8FF), radius = rc, center = c, style = Stroke(3.dp.toPx()))
    drawLine(Color(0xFFD9C8FF), c, Offset(c.x, c.y - rc * 0.55f), 2.5.dp.toPx(), StrokeCap.Round)
    drawLine(Color(0xFFD9C8FF), c, Offset(c.x + rc * 0.45f, c.y + rc * 0.15f), 2.5.dp.toPx(), StrokeCap.Round)
}

private fun DrawScope.cuboDeGelo() {
    val w = size.width
    val h = size.height
    val cx = w / 2
    val lado = w * 0.26f
    val topoY = h * 0.08f
    brilho(Offset(cx, h * 0.45f), w * 0.45f, Neon.Blue, 0.32f)

    val a = Offset(cx, topoY)                         // topo de trás
    val b = Offset(cx + lado * 1.05f, topoY + lado * 0.55f) // direita
    val c = Offset(cx, topoY + lado * 1.10f)          // frente (centro)
    val d = Offset(cx - lado * 1.05f, topoY + lado * 0.55f) // esquerda
    val desce = lado * 1.15f
    val b2 = Offset(b.x, b.y + desce)
    val c2 = Offset(c.x, c.y + desce)
    val d2 = Offset(d.x, d.y + desce)

    // Lista, não vararg: Offset é value class e o Kotlin não aceita vararg dela.
    fun face(p: List<Offset>) = Path().apply {
        moveTo(p[0].x, p[0].y)
        for (i in 1 until p.size) lineTo(p[i].x, p[i].y)
        close()
    }
    val cima = face(listOf(a, b, c, d))
    val esquerda = face(listOf(d, c, c2, d2))
    val direita = face(listOf(c, b, b2, c2))

    drawPath(cima, Brush.linearGradient(listOf(Color(0xFFD6E6FF), Color(0xFF9DB7FF)), a, c), alpha = 0.92f)
    drawPath(esquerda, Brush.verticalGradient(listOf(Color(0xFF7C93FF), Color(0xFF4A4FD8)), d.y, d2.y), alpha = 0.88f)
    drawPath(direita, Brush.verticalGradient(listOf(Color(0xFF8F7BFF), Color(0xFF5A3FD8)), b.y, b2.y), alpha = 0.88f)
    listOf(cima, esquerda, direita).forEach {
        drawPath(it, Color(0xFFEAF2FF).copy(alpha = 0.75f), style = Stroke(1.5.dp.toPx()))
    }

    // Floco de neve na face da esquerda.
    val fc = Offset((d.x + c.x) / 2f, (d.y + c2.y) / 2f + lado * 0.02f)
    val r = lado * 0.42f
    brilho(fc, r * 1.6f, Color(0xFFBFE6FF), 0.45f)
    for (i in 0 until 6) {
        val ang = Math.toRadians((i * 60.0) - 90.0)
        val ponta = Offset(fc.x + (r * cos(ang)).toFloat(), fc.y + (r * sin(ang)).toFloat())
        drawLine(Color.White, fc, ponta, 2.5.dp.toPx(), StrokeCap.Round)
        val meio = Offset(fc.x + (r * 0.6f * cos(ang)).toFloat(), fc.y + (r * 0.6f * sin(ang)).toFloat())
        listOf(-0.6, 0.6).forEach { desvio ->
            val galho = Offset(
                meio.x + (r * 0.28f * cos(ang + desvio)).toFloat(),
                meio.y + (r * 0.28f * sin(ang + desvio)).toFloat()
            )
            drawLine(Color.White, meio, galho, 2.dp.toPx(), StrokeCap.Round)
        }
    }
}

private fun DrawScope.proibido() {
    val c = Offset(size.width / 2, size.height * 0.48f)
    val r = size.minDimension * 0.30f
    brilho(c, r * 2.0f, Neon.Violet, 0.30f)
    val pincel = Brush.linearGradient(listOf(Color(0xFFE08BFF), Neon.Violet), Offset(c.x - r, c.y - r), Offset(c.x + r, c.y + r))
    // Camadas largas e transparentes por baixo dão o brilho de neon.
    listOf(26.dp to 0.10f, 16.dp to 0.22f, 7.dp to 1f).forEach { (largura, alfa) ->
        drawCircle(brush = pincel, radius = r, center = c, alpha = alfa, style = Stroke(largura.toPx()))
        val d = r * 0.70f
        drawLine(
            brush = pincel,
            start = Offset(c.x + d, c.y - d),
            end = Offset(c.x - d, c.y + d),
            strokeWidth = largura.toPx(),
            cap = StrokeCap.Round,
            alpha = alfa
        )
    }
}
