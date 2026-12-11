package com.amuka.alarm.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val DarkScheme = darkColorScheme(
    primary = AmukaAmber,
    onPrimary = DarkBackground,
    secondary = AmukaAmberDark,
    background = DarkBackground,
    onBackground = OnDarkPrimary,
    surface = DarkSurface,
    onSurface = OnDarkPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = OnDarkSecondary,
    error = AmukaRed,
)

private val LightScheme = lightColorScheme(
    primary = AmukaAmberDark,
    onPrimary = LightSurface,
    secondary = AmukaAmber,
    background = LightBackground,
    onBackground = OnLightPrimary,
    surface = LightSurface,
    onSurface = OnLightPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = OnLightSecondary,
    error = AmukaRed,
)

/** App theme. Brand colors are fixed — no dynamic color — for consistency. */
@Composable
fun AmukaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        typography = AmukaTypography,
        content = content,
    )
}
