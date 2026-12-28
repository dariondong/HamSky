package dev.dariondong.hamsky.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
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

// QQ-inspired bright blue + white + soft grey. No Tencent assets are used.
val QqBlue = Color(0xFF12B7F5)
val QqBlueDeep = Color(0xFF0099FF)
val QqSky = Color(0xFF55D0FF)
val QqGreen = Color(0xFF22C55E)
val QqAmber = Color(0xFFFF9F0A)
val QqRed = Color(0xFFFF4D4F)
val QqViolet = Color(0xFF7C5CFF)
val QqInk = Color(0xFF0F172A)

private val LightColors = lightColorScheme(
    primary = QqBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDFF5FF),
    onPrimaryContainer = Color(0xFF004E6B),
    secondary = Color(0xFF4C8DFF),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE8F0FF),
    onSecondaryContainer = Color(0xFF143B7A),
    tertiary = QqViolet,
    onTertiary = Color.White,
    background = Color(0xFFF3F6FA),
    onBackground = QqInk,
    surface = Color.White,
    onSurface = QqInk,
    surfaceVariant = Color(0xFFEDF3F9),
    onSurfaceVariant = Color(0xFF5A6779),
    outline = Color(0xFFD6E0EA),
    outlineVariant = Color(0xFFE6EDF4),
    error = QqRed,
    onError = Color.White,
    errorContainer = Color(0xFFFFE8E8),
    onErrorContainer = Color(0xFF7A1010),
    inverseSurface = Color(0xFF1B2430),
    inverseOnSurface = Color(0xFFF1F5F9),
    scrim = Color(0x99000000),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF3AC9FF),
    onPrimary = Color(0xFF003548),
    primaryContainer = Color(0xFF0A3B50),
    onPrimaryContainer = Color(0xFFC2ECFF),
    secondary = Color(0xFF8CB4FF),
    onSecondary = Color(0xFF0A2A56),
    secondaryContainer = Color(0xFF1C3154),
    onSecondaryContainer = Color(0xFFD6E4FF),
    tertiary = Color(0xFFB7A3FF),
    onTertiary = Color(0xFF2A1765),
    background = Color(0xFF0D1117),
    onBackground = Color(0xFFE6EDF5),
    surface = Color(0xFF161C24),
    onSurface = Color(0xFFE6EDF5),
    surfaceVariant = Color(0xFF1D2631),
    onSurfaceVariant = Color(0xFF96A4B7),
    outline = Color(0xFF334150),
    outlineVariant = Color(0xFF222D39),
    error = Color(0xFFFF7B7B),
    onError = Color(0xFF3B0808),
    errorContainer = Color(0xFF4A1414),
    onErrorContainer = Color(0xFFFFD2D2),
    inverseSurface = Color(0xFFE6EDF5),
    inverseOnSurface = Color(0xFF1B2430),
    scrim = Color(0xCC000000),
)

private val HamTypography = Typography(
    displaySmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.4).sp,
    ),
    headlineLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 27.sp,
        lineHeight = 33.sp,
        letterSpacing = (-0.3).sp,
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 23.sp,
        lineHeight = 29.sp,
    ),
    headlineSmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 27.sp,
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 19.sp,
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    ),
)

private val HamShapes = Shapes(
    extraSmall = RoundedCornerShape(7.dp),
    small = RoundedCornerShape(11.dp),
    medium = RoundedCornerShape(15.dp),
    large = RoundedCornerShape(21.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun HamSkyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = HamTypography,
        shapes = HamShapes,
        content = content,
    )
}
