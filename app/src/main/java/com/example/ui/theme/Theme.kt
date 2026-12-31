package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val EntrenchedDarkColorScheme = darkColorScheme(
    primary = BrassGold,
    onPrimary = SepiaInk,
    primaryContainer = BrassContainer,
    onPrimaryContainer = BrassBright,
    secondary = OliveDrab,
    onSecondary = ParchmentLight,
    secondaryContainer = OliveContainer,
    onSecondaryContainer = ParchmentMid,
    tertiary = CrimsonAlert,
    onTertiary = ParchmentLight,
    tertiaryContainer = CrimsonContainer,
    onTertiaryContainer = ParchmentLight,
    background = WalnutDeep,
    onBackground = ParchmentLight,
    surface = WalnutSurface,
    onSurface = ParchmentLight,
    surfaceVariant = WalnutElevated,
    onSurfaceVariant = ParchmentMuted,
    outline = WalnutBorder,
    outlineVariant = Color(0xFF3A3026),
    error = CrimsonAlert,
    onError = ParchmentLight
)

@Composable
fun EntrenchedTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = EntrenchedDarkColorScheme,
        typography = Typography,
        content = content
    )
}
