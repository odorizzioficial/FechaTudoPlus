package com.bgcontrol.plus.ui.components

import androidx.compose.runtime.remember
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.bgcontrol.plus.ui.theme.LocalAppLayout
import com.bgcontrol.plus.ui.theme.glassSurface
import com.bgcontrol.plus.ui.theme.isNeon
import com.bgcontrol.plus.ui.theme.neonButtonSurface

/**
 * Botão flutuante em vidro — mesma linguagem da barra inferior.
 * Usado pelo "Fechar Tudo" e pelos botões "Adicionar" das listas.
 */
@Composable
fun GlassActionButton(
    text: String,
    icon: ImageVector,
    tint: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** Toque no botão desativado — para explicar por que ele está bloqueado. */
    onDisabledClick: (() -> Unit)? = null
) {
    val toque = remember { MutableInteractionSource() }
    // No Neon o botão é roxo cheio com brilho, e o texto fica branco para ler bem.
    val neon = LocalAppLayout.current.isNeon
    val corConteudo = if (neon) Color.White else contentColor
    val superficie = if (neon) {
        Modifier.neonButtonSurface(CircleShape)
    } else {
        Modifier.glassSurface(
            shape = CircleShape,
            tint = tint,
            alpha = 0.30f,
            borderAlpha = 0.34f,
            accent = true
        )
    }
    Row(
        modifier = modifier
            .pressFeel(toque, enabled = enabled)
            // Desativado: o botão apaga um pouco, em qualquer layout.
            .alpha(if (!enabled) 0.5f else 1f)
            .then(superficie)
            .clickable(
                interactionSource = toque,
                indication = LocalIndication.current,
                enabled = enabled || onDisabledClick != null,
                onClick = { if (enabled) onClick() else onDisabledClick?.invoke() }
            )
            .padding(horizontal = 22.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = corConteudo,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = corConteudo
        )
    }
}
