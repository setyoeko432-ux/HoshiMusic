package com.naomi.hoshimusic.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

// ==========================================================================
// ADAPTIVE THEME — mengikuti sistem (gelap abu-abu / terang) + opsi Material You
// Kontras teks dijaga: onSurface selalu > 4.5:1 di atas background masing-masing.
// ==========================================================================

val HoshiExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

val HoshiExpressiveTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 36.sp,
        lineHeight = 42.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.5).sp,
    ),
    headlineLarge = TextStyle(
        fontSize = 32.sp,
        lineHeight = 38.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp,
    ),
    headlineMedium = TextStyle(
        fontSize = 26.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.25).sp,
    ),
    headlineSmall = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.15).sp,
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.1).sp,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp,
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.1.sp,
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.15.sp,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.2.sp,
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.3.sp,
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.1.sp,
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.3.sp,
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.4.sp,
    ),
)

// Gelap: abu-abu gelap hangat (bukan hitam pekat)
private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFAE45),          // Amber VU-meter
    onPrimary = Color(0xFF231A00),
    primaryContainer = Color(0xFF3D2E00),
    onPrimaryContainer = Color(0xFFFFDDB0),
    secondary = Color(0xFFD8C4A0),
    onSecondary = Color(0xFF3A2F15),
    secondaryContainer = Color(0xFF39302A),
    onSecondaryContainer = Color(0xFFF5EDE0),
    tertiary = Color(0xFF9CCAF0),
    onTertiary = Color(0xFF002F49),
    background = Color(0xFF15161A),       // Abu gelap
    onBackground = Color(0xFFECE2CF),     // Kertas hangat — kontras tinggi
    surface = Color(0xFF1B1D22),          // Nav bar / sheet
    onSurface = Color(0xFFECE2CF),
    surfaceVariant = Color(0xFF26282F),   // Chip / input
    onSurfaceVariant = Color(0xFFB5AEA0), // Teks sekunder — masih >4.5:1
    surfaceContainerLowest = Color(0xFF101116),
    surfaceContainerLow = Color(0xFF1B1D22),
    surfaceContainer = Color(0xFF202228),
    surfaceContainerHigh = Color(0xFF26282F),
    surfaceContainerHighest = Color(0xFF31333B),
    outline = Color(0xFF8B857A),
    outlineVariant = Color(0xFF3A3C44),   // Border/divider halus
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
)

// Terang: kertas terang bersih
private val LightColors = lightColorScheme(
    primary = Color(0xFF8A5300),          // Amber gelap agar kontras di atas putih
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDDB0),
    onPrimaryContainer = Color(0xFF2C1700),
    secondary = Color(0xFF6F5B3F),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF2E4CB),
    onSecondaryContainer = Color(0xFF271A04),
    tertiary = Color(0xFF31649E),
    onTertiary = Color.White,
    background = Color(0xFFF6F2EC),        // Kertas hangat
    onBackground = Color(0xFF1C1B17),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1C1B17),
    surfaceVariant = Color(0xFFEBE3D4),
    onSurfaceVariant = Color(0xFF4D4639),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF6F2EC),
    surfaceContainer = Color(0xFFF0ECE5),
    surfaceContainerHigh = Color(0xFFEAE6DF),
    surfaceContainerHighest = Color(0xFFE4E0D9),
    outline = Color(0xFF7E7667),
    outlineVariant = Color(0xFFCFC6B4),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
)

@Composable
fun HoshiMusicTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val baseColors = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        darkTheme -> DarkColors
        else -> LightColors
    }

    val colors = if (darkTheme) {
        baseColors.copy(
            background = baseColors.surfaceContainer,
            surface = baseColors.surfaceContainer,
            surfaceContainerLow = baseColors.surfaceContainerHigh,
            surfaceContainerHigh = baseColors.surfaceContainerHighest,
        )
    } else {
        baseColors
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        val statusBarColor = colors.surfaceContainer.toArgb()
        val navigationBarColor = colors.surfaceContainer.toArgb()
        LaunchedEffect(view, statusBarColor, navigationBarColor, darkTheme) {
            val activity = view.context as? Activity ?: return@LaunchedEffect
            val window = activity.window
            @Suppress("DEPRECATION")
            window.statusBarColor = statusBarColor
            @Suppress("DEPRECATION")
            window.navigationBarColor = navigationBarColor
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
    MaterialTheme(
        colorScheme = colors,
        shapes = HoshiExpressiveShapes,
        typography = HoshiExpressiveTypography,
        content = content,
    )
}
