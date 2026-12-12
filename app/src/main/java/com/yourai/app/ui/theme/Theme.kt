package com.yourai.app.ui.theme

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object YC {
    val Bg = Color(0xFF050509)
    val Deep = Color(0xFF14082B)
    val Violet = Color(0xFF8B5CF6)
    val VioletLight = Color(0xFFC4B5FD)
    val Blue = Color(0xFF3B82F6)
    val Cyan = Color(0xFF22D3EE)
    val Danger = Color(0xFFEF4444)
    val Ok = Color(0xFF34D399)
    val Warn = Color(0xFFFBBF24)
    val Text = Color(0xFFF1F0FA)
    val Muted = Color(0xFFA09EBB)
}

private val scheme = darkColorScheme(
    primary = YC.Violet, onPrimary = Color.White,
    secondary = YC.Blue, background = YC.Bg, onBackground = YC.Text,
    surface = Color(0xFF120A24), onSurface = YC.Text, surfaceVariant = Color(0xFF1C1236), onSurfaceVariant = YC.Muted,
    error = YC.Danger, outline = Color(0x33FFFFFF),
)

private val base = FontFamily.SansSerif
private val typo = Typography(
    headlineMedium = TextStyle(fontFamily = base, fontWeight = FontWeight.Bold, fontSize = 26.sp, letterSpacing = (-0.4).sp),
    titleLarge = TextStyle(fontFamily = base, fontWeight = FontWeight.SemiBold, fontSize = 20.sp),
    titleMedium = TextStyle(fontFamily = base, fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    bodyLarge = TextStyle(fontFamily = base, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = base, fontSize = 14.sp, lineHeight = 21.sp),
    labelLarge = TextStyle(fontFamily = base, fontWeight = FontWeight.Medium, fontSize = 14.sp),
    labelMedium = TextStyle(fontFamily = base, fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.3.sp),
)

@Composable
fun YourAITheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typo, content = content)
}
