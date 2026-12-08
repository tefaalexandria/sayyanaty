package com.sayyanaty.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Scheme = lightColorScheme(
    primary = Color(0xFF0F3D3E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD3E7E4),
    onPrimaryContainer = Color(0xFF04201F),
    secondary = Color(0xFFB26A00),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFBE7C6),
    onSecondaryContainer = Color(0xFF3A2200),
    background = Color(0xFFF7F9FA),
    onBackground = Color(0xFF191C1C),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF191C1C),
    surfaceVariant = Color(0xFFEDF1F1),
    onSurfaceVariant = Color(0xFF40494A),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    outline = Color(0xFFC3CBCB)
)

@Composable
fun SayyanatyTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, content = content)
}

object StateStyle {
    fun color(state: String): Color = when (state) {
        "passed" -> Color(0xFF111111)
        "near" -> Color(0xFFB3261E)
        "mid" -> Color(0xFFB26A00)
        "check" -> Color(0xFF3D6373)
        else -> Color(0xFF1B6B3A)
    }

    fun label(state: String): String = when (state) {
        "passed" -> "عدّى الميعاد"
        "near" -> "قرّب الميعاد"
        "mid" -> "وسط"
        "check" -> "للفحص"
        else -> "لسه بدري"
    }
}
