package com.xiaoniu.music.ui.theme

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

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFF6F9F),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF7A0F35),
    onPrimaryContainer = Color(0xFFFFD9E1),
    secondary = Color(0xFFE5BDC6),
    onSecondary = Color(0xFF44262C),
    background = Color(0xFF171113),
    surface = Color(0xFF1E181A),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFFE91E63),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFD9E1),
    onPrimaryContainer = Color(0xFF3E001D),
    background = Color(0xFFFFF8F8),
    surface = Color(0xFFFFF8F8),
)

@Composable
fun XiaoNiuMusicTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }
    MaterialTheme(
        colorScheme = colorScheme,
        content = content,
    )
}
