package com.bgcontrol.plus.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.bgcontrol.plus.preferences.AppLayout
import com.bgcontrol.plus.preferences.ThemeMode

private val DarkColors = darkColorScheme(
    primary = Palette.Primary,
    onPrimary = Palette.OnPrimary,
    primaryContainer = Palette.PrimaryContainer,
    onPrimaryContainer = Palette.OnPrimaryContainer,
    inversePrimary = Palette.InversePrimary,
    secondary = Palette.Secondary,
    onSecondary = Palette.OnSecondary,
    secondaryContainer = Palette.SecondaryContainer,
    onSecondaryContainer = Palette.OnSecondaryContainer,
    tertiary = Palette.Tertiary,
    onTertiary = Palette.OnTertiary,
    tertiaryContainer = Palette.TertiaryContainer,
    onTertiaryContainer = Palette.OnTertiaryContainer,
    error = Palette.ErrorColor,
    onError = Palette.OnErrorColor,
    errorContainer = Palette.ErrorContainer,
    onErrorContainer = Palette.OnErrorContainer,
    background = Palette.Background,
    onBackground = Palette.OnBackground,
    surface = Palette.Surface,
    onSurface = Palette.OnSurface,
    surfaceVariant = Palette.SurfaceVariant,
    onSurfaceVariant = Palette.OnSurfaceVariant,
    surfaceTint = Palette.SurfaceTint,
    inverseSurface = Palette.InverseSurface,
    inverseOnSurface = Palette.InverseOnSurface,
    outline = Palette.Outline,
    outlineVariant = Palette.OutlineVariant,
    surfaceBright = Palette.SurfaceBright,
    surfaceDim = Palette.SurfaceDim,
    surfaceContainerLowest = Palette.SurfaceContainerLowest,
    surfaceContainerLow = Palette.SurfaceContainerLow,
    surfaceContainer = Palette.SurfaceContainer,
    surfaceContainerHigh = Palette.SurfaceContainerHigh,
    surfaceContainerHighest = Palette.SurfaceContainerHighest
)

private val LightColors = lightColorScheme(
    primary = Palette.LightPrimary,
    onPrimary = Palette.LightOnPrimary,
    primaryContainer = Palette.LightPrimaryContainer,
    onPrimaryContainer = Palette.LightOnPrimaryContainer,
    secondary = Palette.LightSecondary,
    onSecondary = Palette.LightOnSecondary,
    secondaryContainer = Palette.LightSecondaryContainer,
    onSecondaryContainer = Palette.LightOnSecondaryContainer,
    tertiary = Palette.LightTertiary,
    onTertiary = Palette.LightOnTertiary,
    tertiaryContainer = Palette.LightTertiaryContainer,
    onTertiaryContainer = Palette.LightOnTertiaryContainer,
    error = Palette.LightError,
    onError = Palette.LightOnError,
    errorContainer = Palette.LightErrorContainer,
    onErrorContainer = Palette.LightOnErrorContainer,
    background = Palette.LightBackground,
    onBackground = Palette.LightOnBackground,
    surface = Palette.LightSurface,
    onSurface = Palette.LightOnSurface,
    surfaceVariant = Palette.LightSurfaceVariant,
    onSurfaceVariant = Palette.LightOnSurfaceVariant,
    outline = Palette.LightOutline,
    outlineVariant = Palette.LightOutlineVariant,
    surfaceContainerLowest = Palette.LightSurfaceContainerLowest,
    surfaceContainerLow = Palette.LightSurfaceContainerLow,
    surfaceContainer = Palette.LightSurfaceContainer,
    surfaceContainerHigh = Palette.LightSurfaceContainerHigh,
    surfaceContainerHighest = Palette.LightSurfaceContainerHighest
)

@Composable
fun BgControlTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    glassEnabled: Boolean = true,
    glassIntensity: Int = 65,
    layout: AppLayout = AppLayout.GLASS,
    haptics: Boolean = true,
    animations: Boolean = true,
    content: @Composable () -> Unit
) {
    // Moderno e Neon são sempre escuros: os fundos deles não têm versão clara.
    val moderno = layout.isModern
    val neon = layout.isNeon
    val dark = moderno || neon || themeMode == ThemeMode.DARK
    val colors = when {
        neon -> NeonColors
        moderno -> ModernColors
        dark -> DarkColors
        else -> LightColors
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }

    MaterialTheme(
        colorScheme = colors,
        typography = AppTypography,
        shapes = AppShapes
    ) {
        ProvideGlass(
            enabled = glassEnabled,
            intensity = glassIntensity,
            darkTheme = dark,
            layout = layout,
            haptics = haptics,
            animations = animations,
            content = content
        )
    }
}

/**
 * Paleta do Moderno: a mesma estrutura do escuro, com destaque esmeralda e
 * superfícies grafite.
 */
private val ModernColors = DarkColors.copy(
    primary = Modern.Accent,
    onPrimary = Modern.OnAccent,
    primaryContainer = Modern.AccentDeep,
    onPrimaryContainer = androidx.compose.ui.graphics.Color.White,
    secondary = Modern.Accent,
    secondaryContainer = Modern.AccentDeep,
    tertiaryContainer = Modern.Accent,
    surfaceTint = Modern.Accent,
    background = Modern.SkyBottom,
    surface = Modern.Card,
    surfaceContainerLowest = Modern.Card,
    surfaceContainerLow = Modern.Card,
    surfaceContainer = Modern.Card,
    surfaceContainerHigh = Modern.CardHigh,
    surfaceContainerHighest = Modern.CardHighest,
    outline = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.18f),
    outlineVariant = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.08f)
)

/** Paleta do Neon: roxo como destaque, ciano de apoio, superfícies azul-violeta. */
private val NeonColors = DarkColors.copy(
    primary = Neon.Purple,
    onPrimary = Neon.OnPurple,
    primaryContainer = Neon.PurpleDeep,
    onPrimaryContainer = androidx.compose.ui.graphics.Color.White,
    secondary = Neon.Cyan,
    secondaryContainer = Neon.PurpleDeep,
    surfaceTint = Neon.Purple,
    background = Neon.SkyBottom,
    surface = Neon.Card,
    surfaceContainerLowest = Neon.CardLow,
    surfaceContainerLow = Neon.CardLow,
    surfaceContainer = Neon.Card,
    surfaceContainerHigh = Neon.CardHigh,
    surfaceContainerHighest = Neon.CardHighest,
    outline = Neon.PurpleBright.copy(alpha = 0.35f),
    outlineVariant = Neon.PurpleBright.copy(alpha = 0.14f)
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
