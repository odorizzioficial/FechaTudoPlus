package com.bgcontrol.plus.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.bgcontrol.plus.R
import com.bgcontrol.plus.preferences.AppLayout
import com.bgcontrol.plus.ui.components.rememberTapHaptic
import com.bgcontrol.plus.ui.theme.Modern
import com.bgcontrol.plus.ui.theme.Neon
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Quantas voltas o carrossel tem para cada lado — na prática, infinito. */
private const val VOLTAS = 1_000

/**
 * Carrossel de layouts: o usuário arrasta para girar, os cartões dos lados
 * ficam menores e virados (efeito 3D), e o layout que parar no meio é aplicado
 * na hora, com uma vibração. Gira sem fim para os dois lados.
 */
@Composable
fun LayoutCarousel(
    layout: AppLayout,
    onLayoutChange: (AppLayout) -> Unit
) {
    val opcoes = AppLayout.entries
    val total = opcoes.size * VOLTAS
    val meio = (total / 2) - ((total / 2) % opcoes.size)
    val pager = rememberPagerState(initialPage = meio + opcoes.indexOf(layout)) { total }
    val aplicar by rememberUpdatedState(onLayoutChange)
    val vibrar by rememberUpdatedState(rememberTapHaptic())
    val escopo = rememberCoroutineScope()

    // Aplica quando o giro termina numa opção diferente da atual.
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }
            .distinctUntilChanged()
            .drop(1)
            .collect { pagina ->
                vibrar()
                aplicar(opcoes[pagina % opcoes.size])
            }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(
            state = pager,
            contentPadding = PaddingValues(horizontal = 72.dp),
            pageSpacing = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(270.dp)
        ) { pagina ->
            val opcao = opcoes[pagina % opcoes.size]
            // Distância desta página até o centro, em "páginas".
            val distancia = (pager.currentPage - pagina) + pager.currentPageOffsetFraction
            val perto = 1f - abs(distancia).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val escala = lerp(0.80f, 1f, perto)
                        scaleX = escala
                        scaleY = escala
                        alpha = lerp(0.45f, 1f, perto)
                        rotationY = distancia.coerceIn(-1f, 1f) * 32f
                        cameraDistance = 14f * density
                    },
                contentAlignment = Alignment.Center
            ) {
                LayoutCard(
                    layout = opcao,
                    selected = opcao == layout,
                    onClick = {
                        escopo.launch { pager.animateScrollToPage(pagina) }
                    }
                )
            }
        }

        // Pontinhos: qual dos layouts está no meio.
        Row(
            modifier = Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            opcoes.forEachIndexed { i, _ ->
                val ativo = pager.currentPage % opcoes.size == i
                Box(
                    modifier = Modifier
                        .size(width = if (ativo) 22.dp else 8.dp, height = 8.dp)
                        .clip(CircleShape)
                        .background(
                            if (ativo) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                            }
                        )
                )
            }
        }
    }
}

@Composable
private fun LayoutCard(
    layout: AppLayout,
    selected: Boolean,
    onClick: () -> Unit
) {
    val (titulo, descricao) = when (layout) {
        AppLayout.GLASS -> stringResource(R.string.layout_glass) to stringResource(R.string.layout_glass_desc)
        AppLayout.MODERN -> stringResource(R.string.layout_modern) to stringResource(R.string.layout_modern_desc)
        AppLayout.NEON -> stringResource(R.string.layout_neon) to stringResource(R.string.layout_neon_desc)
    }
    val destaque = when (layout) {
        AppLayout.GLASS -> Color(0xFF9ADCF2)
        AppLayout.MODERN -> Modern.Accent
        AppLayout.NEON -> Neon.Purple
    }
    val forma = RoundedCornerShape(26.dp)

    Column(
        modifier = Modifier
            .width(210.dp)
            .clip(forma)
            .background(Color(0xFF0E0D1A).copy(alpha = 0.55f))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) destaque else Color.White.copy(alpha = 0.12f),
                shape = forma
            )
            // Sem ondulação: o efeito aqui é o próprio giro do carrossel.
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box {
            LayoutMiniature(layout = layout, destaque = destaque)
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(destaque),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = Color(0xFF0E0D1A),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        Text(
            text = titulo,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 10.dp)
        )
        Text(
            text = descricao,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

/**
 * Miniatura do layout: o fundo dele, um título, dois cartões e a barra de
 * abas — o suficiente para reconhecer cada um de relance.
 */
@Composable
private fun LayoutMiniature(layout: AppLayout, destaque: Color) {
    val forma = RoundedCornerShape(18.dp)
    Box(
        modifier = Modifier
            .size(width = 186.dp, height = 150.dp)
            .clip(forma)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            when (layout) {
                AppLayout.GLASS -> {
                    drawRect(Brush.linearGradient(listOf(Color(0xFF2B2640), Color(0xFF1B3A44)), Offset.Zero, Offset(size.width, size.height)))
                    drawCircle(
                        brush = Brush.radialGradient(listOf(Color(0xFF8E7BFF).copy(alpha = 0.35f), Color.Transparent), Offset(0f, 0f), size.width * 0.8f),
                        radius = size.width * 0.8f,
                        center = Offset(0f, 0f)
                    )
                }
                AppLayout.MODERN -> {
                    drawRect(Brush.verticalGradient(listOf(Modern.SkyTop, Modern.SkyBottom)))
                    val c = Offset(size.width * 0.5f, size.height * 0.45f)
                    drawCircle(
                        brush = Brush.radialGradient(listOf(Modern.BlobPurple.copy(alpha = 0.55f), Color.Transparent), c, size.width * 0.55f),
                        radius = size.width * 0.55f,
                        center = c
                    )
                    val c2 = Offset(size.width * 0.62f, size.height * 0.55f)
                    drawCircle(
                        brush = Brush.radialGradient(listOf(Modern.BlobPink.copy(alpha = 0.40f), Color.Transparent), c2, size.width * 0.40f),
                        radius = size.width * 0.40f,
                        center = c2
                    )
                }
                AppLayout.NEON -> {
                    drawRect(Brush.verticalGradient(listOf(Neon.SkyTop, Neon.SkyBottom)))
                    val c = Offset(size.width * 0.95f, size.height * 0.05f)
                    drawCircle(
                        brush = Brush.radialGradient(listOf(Neon.Violet.copy(alpha = 0.55f), Color.Transparent), c, size.width * 0.7f),
                        radius = size.width * 0.7f,
                        center = c
                    )
                    drawLine(
                        brush = Brush.linearGradient(listOf(Neon.Violet, Neon.Blue), Offset(size.width * 0.4f, size.height * 0.3f), Offset(size.width, 0f)),
                        start = Offset(size.width * 0.35f, size.height * 0.32f),
                        end = Offset(size.width * 1.05f, size.height * 0.02f),
                        strokeWidth = 2.5.dp.toPx()
                    )
                }
            }
        }

        val cartao = when (layout) {
            AppLayout.GLASS -> Color.White.copy(alpha = 0.14f)
            AppLayout.MODERN -> Modern.Card.copy(alpha = 0.85f)
            AppLayout.NEON -> Neon.Card.copy(alpha = 0.85f)
        }
        val borda = when (layout) {
            AppLayout.GLASS -> Color.White.copy(alpha = 0.30f)
            AppLayout.MODERN -> Color.White.copy(alpha = 0.10f)
            AppLayout.NEON -> Neon.PurpleBright.copy(alpha = 0.35f)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // "Título" da tela.
            Box(
                Modifier
                    .size(width = 70.dp, height = 8.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.85f))
            )
            Box(
                Modifier
                    .size(width = 40.dp, height = 6.dp)
                    .clip(CircleShape)
                    .background(destaque)
            )
            repeat(2) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(cartao)
                        .border(1.dp, borda, RoundedCornerShape(8.dp))
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(14.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(destaque.copy(alpha = 0.8f))
                    )
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier
                            .size(width = 60.dp, height = 5.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.55f))
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            // Barra de abas.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(20.dp)
                    .clip(CircleShape)
                    .background(cartao)
                    .border(1.dp, borda, CircleShape)
                    .padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(5) { i ->
                    Box(
                        Modifier
                            .size(if (i == 0) 10.dp else 6.dp)
                            .clip(CircleShape)
                            .background(if (i == 0) destaque else Color.White.copy(alpha = 0.45f))
                    )
                }
            }
        }
    }
}
