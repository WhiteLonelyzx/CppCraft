package com.cppcraft.studio.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.cppcraft.studio.editor.EditorPalette

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7CC6FF),
    onPrimary = Color(0xFF00243A),
    primaryContainer = Color(0xFF00496B),
    onPrimaryContainer = Color(0xFFCBE6FF),
    secondary = Color(0xFFB7CADC),
    onSecondary = Color(0xFF21323F),
    secondaryContainer = Color(0xFF374957),
    onSecondaryContainer = Color(0xFFD3E5F7),
    tertiary = Color(0xFFFFC55C),
    onTertiary = Color(0xFF412D00),
    background = Color(0xFF10131A),
    onBackground = Color(0xFFE2E6EC),
    surface = Color(0xFF10131A),
    onSurface = Color(0xFFE2E6EC),
    surfaceVariant = Color(0xFF1B2029),
    onSurfaceVariant = Color(0xFFA9B4C0),
    outline = Color(0xFF3A4552),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    surfaceContainer = Color(0xFF161B23),
    surfaceContainerHigh = Color(0xFF1C222C),
    surfaceContainerHighest = Color(0xFF222933),
    surfaceContainerLow = Color(0xFF141922),
    surfaceContainerLowest = Color(0xFF0C0F14),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF00639B),
    onPrimary = Color.White,
    secondary = Color(0xFF50606E),
    tertiary = Color(0xFF7A5900),
    background = Color(0xFFF7FAFD),
    surface = Color(0xFFF7FAFD),
    surfaceVariant = Color(0xFFE8EEF4),
    onSurfaceVariant = Color(0xFF41474D),
    surfaceContainer = Color(0xFFEDF2F7),
    surfaceContainerHigh = Color(0xFFE5EBF1),
    surfaceContainerHighest = Color(0xFFDDE4EA),
)

val DarkEditor = EditorPalette(
    background = Color(0xFF0E1116),
    text = Color(0xFFD6DEE8),
    keyword = Color(0xFFC792EA),
    type = Color(0xFF7FDBCA),
    string = Color(0xFFA8D08D),
    comment = Color(0xFF6B7A8F),
    preprocessor = Color(0xFFFFB86C),
    number = Color(0xFFF78C6C),
    function = Color(0xFF82AAFF),
    gutterText = Color(0xFF4B5563),
    gutterBackground = Color(0xFF0E1116),
    selection = Color(0xFF264F78),
    cursor = Color(0xFF7CC6FF),
    errorLine = Color(0x33FF5370),
    warningLine = Color(0x33FFCB6B),
)

val LightEditor = EditorPalette(
    background = Color(0xFFFFFFFF),
    text = Color(0xFF1F2430),
    keyword = Color(0xFF8F3FBF),
    type = Color(0xFF00796B),
    string = Color(0xFF2E7D32),
    comment = Color(0xFF8A94A6),
    preprocessor = Color(0xFFB26A00),
    number = Color(0xFFD84315),
    function = Color(0xFF1565C0),
    gutterText = Color(0xFF9AA5B1),
    gutterBackground = Color(0xFFF4F6F9),
    selection = Color(0xFFBBDEFB),
    cursor = Color(0xFF1565C0),
    errorLine = Color(0x22E53935),
    warningLine = Color(0x22FFB300),
)

val Mono = FontFamily.Monospace

val AppTypography = Typography(
    titleLarge = TextStyle(fontSize = 21.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp),
    bodyMedium = TextStyle(fontSize = 13.5.sp),
    bodySmall = TextStyle(fontSize = 12.sp),
    labelLarge = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp),
)

@Composable
fun CppCraftTheme(dark: Boolean = true, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = AppTypography,
        content = content,
    )
}
