package com.hackyourmates.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val SecurityDeskColorScheme = lightColorScheme(
    primary = Teal,
    onPrimary = White,
    primaryContainer = TealSoft,
    onPrimaryContainer = TealDark,
    secondary = Sun,
    onSecondary = Ink,
    secondaryContainer = SunSoft,
    onSecondaryContainer = Ink,
    tertiary = Coral,
    onTertiary = White,
    tertiaryContainer = CoralSoft,
    onTertiaryContainer = ErrorText,
    background = Paper,
    onBackground = Ink,
    surface = White,
    onSurface = Ink,
    surfaceVariant = Stone,
    onSurfaceVariant = Muted,
    outline = Line,
    outlineVariant = Ink,
    error = Coral,
    onError = White,
    errorContainer = CoralSoft,
    onErrorContainer = ErrorText,
)

@Composable
fun HackYourMatesTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SecurityDeskColorScheme,
        typography = HackYourMatesTypography,
        content = content,
    )
}
