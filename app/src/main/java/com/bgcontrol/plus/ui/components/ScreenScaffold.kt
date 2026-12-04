package com.bgcontrol.plus.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.bgcontrol.plus.ui.theme.LocalAppLayout
import com.bgcontrol.plus.ui.theme.Neon
import com.bgcontrol.plus.ui.theme.isNeon

/** Cabeçalho de tela: título grande + subtítulo, como nas quatro telas do layout. */
@Composable
fun ScreenHeader(
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(bottom = 16.dp),
    trailing: (@Composable () -> Unit)? = null
) {
    val neon = LocalAppLayout.current.isNeon
    Column(modifier = modifier.fillMaxWidth().padding(contentPadding)) {
        Text(
            // Neon: a última palavra do título em degradê roxo ("Apps em
            // *Execução*"). Mesma fonte, mesmo tamanho, mesmo lugar.
            text = if (neon) tituloNeon(title) else AnnotatedString(title),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        if (neon) {
            // Tracinho roxo embaixo do cabeçalho, como nas telas de referência.
            Box(
                modifier = Modifier
                    .padding(top = 10.dp)
                    .size(width = 44.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Neon.ButtonBrush)
            )
        }
        trailing?.invoke()
    }
}

/** Título com a última palavra pintada em degradê; uma palavra só fica toda colorida. */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun tituloNeon(title: String): AnnotatedString {
    val corte = title.trimEnd().lastIndexOf(' ')
    return buildAnnotatedString {
        if (corte > 0) append(title.substring(0, corte + 1))
        withStyle(SpanStyle(brush = Neon.TitleBrush)) {
            append(if (corte > 0) title.substring(corte + 1) else title)
        }
    }
}
