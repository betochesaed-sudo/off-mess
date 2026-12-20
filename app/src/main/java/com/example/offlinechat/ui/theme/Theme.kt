package com.example.offlinechat.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Background = Color(0xFF1E1E1E)
val Surface = Color(0xFF262626)
val SurfaceVariant = Color(0xFF2D2D2D)
val OnBackground = Color(0xFFDCDDDE)
val Accent = Color(0xFFA88BFA)

private val ObsidianColors = darkColorScheme(
    background = Background,
    surface = Surface,
    surfaceVariant = SurfaceVariant,
    onBackground = OnBackground,
    onSurface = OnBackground,
    primary = Accent
)

@Composable
fun OfflineChatTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ObsidianColors,
        content = content
    )
}
