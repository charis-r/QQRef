package com.michrohm.qqref.ui.theme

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

private val DarkColorScheme = darkColorScheme(
    primary = GreenAccent,
    secondary = GoldPrimary,
    tertiary = PurplePrimary,
    background = GreenDark,
    surface = GreenDark,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = Color(0xFFE3F2E7),
    onSurface = Color(0xFFE3F2E7),
    surfaceContainerHigh = Color(0xFF274734),
    surfaceVariant = Color(0xFF2C503B),
    onSurfaceVariant = Color(0xFFC3DFCC)
)

private val LightColorScheme = lightColorScheme(
    primary = GreenPrimary,
    secondary = GoldPrimary,
    tertiary = PurplePrimary,
    background = GreenLight,
    surface = GreenLight,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = Color(0xFF193022),
    onSurface = Color(0xFF193022),
    surfaceContainerHigh = Color(0xFFD4EAD9),
    surfaceVariant = Color(0xFFD9EFE0),
    onSurfaceVariant = Color(0xFF335740)
)

@Composable
fun QQRefTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false, // Set to false to ensure custom Green palette on Android 12+ (Material You override disabled)
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
