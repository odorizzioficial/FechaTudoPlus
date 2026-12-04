package com.bgcontrol.plus.ui.components

import androidx.compose.runtime.remember
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import com.bgcontrol.plus.ui.theme.Glass
import com.bgcontrol.plus.ui.theme.glassPanelTint
import com.bgcontrol.plus.ui.theme.glassSurface

/** Cartão de vidro — substitui o Card opaco em todas as telas. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.medium,
    tint: Color = glassPanelTint(),
    alpha: Float = Glass.PANEL_ALPHA,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    // Cartões tocáveis afundam e vibram de leve ao toque; os outros, não.
    val toque = remember { MutableInteractionSource() }
    val sensivel = if (onClick != null) modifier.pressFeel(toque, pressedScale = 0.98f) else modifier
    val base = sensivel
        .fillMaxWidth()
        .glassSurface(shape = shape, tint = tint, alpha = alpha)
    Column(
        modifier = if (onClick != null) {
            base.clickable(
                interactionSource = toque,
                indication = LocalIndication.current,
                onClick = onClick
            )
        } else {
            base
        }
    ) {
        content()
    }
}
