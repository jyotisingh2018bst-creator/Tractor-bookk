package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme =
    darkColorScheme(
        primary = HarvestYellow,
        onPrimary = DarkCharcoal,
        secondary = ForestGreen,
        background = Color(0xFF0F172A),
        surface = Color(0xFF1E293B),
        onSurface = Color.White
    )

private val LightColorScheme =
    lightColorScheme(
        primary = ForestGreen,
        onPrimary = Color.White,
        secondary = HarvestYellow,
        onSecondary = DarkCharcoal,
        background = LightBackground,
        surface = CardBackground,
        onSurface = DarkCharcoal
    )

@Composable
fun TractorBookTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false, // Use custom brand colors by default
    content: @Composable () -> Unit,
) {
    val colorScheme =
        when {
            dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                val context = LocalContext.current
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }
            darkTheme -> DarkColorScheme
            else -> LightColorScheme
        }

    MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}
