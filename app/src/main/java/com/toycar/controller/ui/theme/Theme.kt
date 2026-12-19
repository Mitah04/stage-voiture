package com.toycar.controller.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Dashboard-style palette, always dark so the controls stay readable in a classroom. */
private val ToyCarColors = darkColorScheme(
    primary = Color(0xFF4FC3F7),
    onPrimary = Color(0xFF00243A),
    primaryContainer = Color(0xFF0A3A57),
    onPrimaryContainer = Color(0xFFCDEBFF),
    secondary = Color(0xFFFFB74D),
    onSecondary = Color(0xFF3D2600),
    secondaryContainer = Color(0xFF4A3200),
    onSecondaryContainer = Color(0xFFFFE0B2),
    tertiary = Color(0xFF81C784),
    onTertiary = Color(0xFF00390F),
    background = Color(0xFF0E1116),
    onBackground = Color(0xFFE6EDF7),
    surface = Color(0xFF141922),
    onSurface = Color(0xFFE6EDF7),
    surfaceVariant = Color(0xFF1F2836),
    onSurfaceVariant = Color(0xFFB4C0D3),
    surfaceContainer = Color(0xFF18202B),
    surfaceContainerHigh = Color(0xFF212B39),
    outline = Color(0xFF3A4558),
    outlineVariant = Color(0xFF2A3444),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF3A0000),
    errorContainer = Color(0xFF5A1515),
    onErrorContainer = Color(0xFFFFDAD6),
)

@Composable
fun ToyCarTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ToyCarColors,
        typography = Typography(),
        content = content,
    )
}
