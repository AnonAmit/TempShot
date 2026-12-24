package dev.tempshot.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

enum class AppTheme(val title: String) { SYSTEM("System default"), LIGHT("Light"), DARK("Dark") }

private val Day = lightColorScheme(
    primary = Color(0xFF096554),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6F3E6),
    onPrimaryContainer = Color(0xFF054B40),
    secondary = Color(0xFF5C5297),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFECE8FA),
    onSecondaryContainer = Color(0xFF473D7A),
    tertiary = Color(0xFF925018),
    tertiaryContainer = Color(0xFFFFEBD5),
    onTertiaryContainer = Color(0xFF703807),
    background = Color(0xFFF6F8F6),
    onBackground = Color(0xFF132521),
    surface = Color(0xFFF6F8F6),
    onSurface = Color(0xFF132521),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF1F5F2),
    surfaceContainer = Color(0xFFECF1EE),
    surfaceContainerHigh = Color(0xFFE5ECE7),
    surfaceContainerHighest = Color(0xFFDFE8E3),
    surfaceVariant = Color(0xFFE8EFEB),
    onSurfaceVariant = Color(0xFF50645E),
    outline = Color(0xFF748780),
    outlineVariant = Color(0xFFDCE5E0),
    error = Color(0xFFAC302B),
    inverseSurface = Color(0xFF18322B),
    inverseOnSurface = Color(0xFFF1F7F4),
    inversePrimary = Color(0xFFC7F889)
)

private val Night = darkColorScheme(
    primary = Color(0xFF7DDBBC),
    onPrimary = Color(0xFF00382C),
    primaryContainer = Color(0xFF16483C),
    onPrimaryContainer = Color(0xFFAAEFD8),
    secondary = Color(0xFFCBC1FF),
    onSecondary = Color(0xFF302753),
    secondaryContainer = Color(0xFF383155),
    onSecondaryContainer = Color(0xFFE4DEFF),
    tertiary = Color(0xFFFFBC83),
    tertiaryContainer = Color(0xFF53341F),
    onTertiaryContainer = Color(0xFFFFDABB),
    background = Color(0xFF101715),
    onBackground = Color(0xFFE5F1EB),
    surface = Color(0xFF101715),
    onSurface = Color(0xFFE5F1EB),
    surfaceContainerLowest = Color(0xFF18221F),
    surfaceContainerLow = Color(0xFF1A2421),
    surfaceContainer = Color(0xFF1F2C28),
    surfaceContainerHigh = Color(0xFF25342F),
    surfaceContainerHighest = Color(0xFF31413B),
    surfaceVariant = Color(0xFF2B3833),
    onSurfaceVariant = Color(0xFFAFC4BB),
    outline = Color(0xFF899D94),
    outlineVariant = Color(0xFF31443D),
    error = Color(0xFFFFB4AA),
    inverseSurface = Color(0xFFDBEAE3),
    inverseOnSurface = Color(0xFF12251E),
    inversePrimary = Color(0xFF075141)
)

@Immutable
data class Accents(
    val hero: Color = Color(0xFF084E43),
    val highlight: Color = Color(0xFFCBF98E),
    val ink: Color = Color(0xFF123C2C),
    val heroMuted: Color = Color(0xFFC3E6D8)
)

val LocalAccents = staticCompositionLocalOf { Accents() }

private val Type = Typography(
    displaySmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 38.sp, lineHeight = 44.sp, letterSpacing = (-1.4).sp),
    headlineLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 37.sp, letterSpacing = (-0.9).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 33.sp, letterSpacing = (-0.7).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 28.sp, letterSpacing = (-0.4).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 16.sp)
)

@Composable
fun TempShotTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalAccents provides Accents()) {
        MaterialTheme(colorScheme = if (dark) Night else Day, typography = Type, content = content)
    }
}
