package br.ufpi.esp32app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Visual minimalista: base neutra, uma única cor de destaque (verde-azulado)
 * e cores de estado (tertiary = online, error = offline) usadas só para indicar status.
 */
private val Claro = lightColorScheme(
    primary = Color(0xFF0F766E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCCEBE7),
    onPrimaryContainer = Color(0xFF053B37),
    secondaryContainer = Color(0xFFE3F1EF),
    onSecondaryContainer = Color(0xFF0B3B37),
    tertiary = Color(0xFF16A34A),
    error = Color(0xFFDC2626),
    background = Color(0xFFF6F7F8),
    onBackground = Color(0xFF14181B),
    surface = Color.White,
    onSurface = Color(0xFF14181B),
    surfaceVariant = Color(0xFFE6E9EC),
    onSurfaceVariant = Color(0xFF5B656D),
    outline = Color(0xFF9AA4AB),
    outlineVariant = Color(0xFFE1E5E8),
)

private val Escuro = darkColorScheme(
    primary = Color(0xFF5EEAD4),
    onPrimary = Color(0xFF00201C),
    primaryContainer = Color(0xFF134E48),
    onPrimaryContainer = Color(0xFFCCEBE7),
    secondaryContainer = Color(0xFF1C3A37),
    onSecondaryContainer = Color(0xFFD5F0EC),
    tertiary = Color(0xFF4ADE80),
    error = Color(0xFFF87171),
    background = Color(0xFF0E1113),
    onBackground = Color(0xFFE8ECEE),
    surface = Color(0xFF171B1E),
    onSurface = Color(0xFFE8ECEE),
    surfaceVariant = Color(0xFF2A3034),
    onSurfaceVariant = Color(0xFF9BA6AD),
    outline = Color(0xFF6B757C),
    outlineVariant = Color(0xFF282E32),
)

private val Formas = Shapes(
    small = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
)

private val Tipografia = Typography(
    headlineMedium = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
    titleLarge = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.8.sp),
    titleSmall = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.6.sp),
    bodyLarge = TextStyle(fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    bodySmall = TextStyle(fontSize = 12.sp),
    labelLarge = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp),
)

@Composable
fun TemaPainel(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Escuro else Claro,
        shapes = Formas,
        typography = Tipografia,
        content = content,
    )
}
