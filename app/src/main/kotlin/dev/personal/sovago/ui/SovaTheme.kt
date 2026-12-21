package dev.personal.sovago.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val SovaDarkColors = darkColorScheme(
    primary = Color(0xFF38BDF8),
    onPrimary = Color(0xFF06131F),
    secondary = Color(0xFF22C55E),
    background = Color(0xFF0E1117),
    surface = Color(0xFF161B22),
    onBackground = Color(0xFFF1F5F9),
    onSurface = Color(0xFFF1F5F9),
    error = Color(0xFFEF4444),
)

@Composable
fun SovaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SovaDarkColors,
        content = content,
    )
}
