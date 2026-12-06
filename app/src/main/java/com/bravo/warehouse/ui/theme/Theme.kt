package com.bravo.warehouse.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import com.bravo.warehouse.BravoWarehouseApplication
import com.bravo.warehouse.R

// Onyx Pro Inspired Enterprise Palette: Deep Navy + Pure White + Onyx Crimson Red
val BravoNavyDark = Color(0xFF06172E)
val BravoNavy = Color(0xFF0A2447)
val BravoNavyLight = Color(0xFF163D6E)
val BravoRed = Color(0xFFC81E2B)
val BravoRedDark = Color(0xFF9B1420)
val BravoRedContainer = Color(0xFFFDEBED)
val BravoGreen = Color(0xFF137C56)
val BravoGreenContainer = Color(0xFFE3F4EC)
val BravoAmber = Color(0xFFB45E00)
val BravoAmberContainer = Color(0xFFFFF4E3)
val BravoBackground = Color(0xFFF4F6FA)
val BravoSurface = Color(0xFFFFFFFF)
val BravoSurfaceVariant = Color(0xFFE9EFF7)
val BravoOnSurface = Color(0xFF0C1E35)
val BravoMuted = Color(0xFF566A82)
val BravoBorder = Color(0xFFD2DCE9)
val BravoDivider = Color(0xFFE4ECF4)

@Immutable
data class BravoExtendedColors(
    val isDark: Boolean,
    val navyDark: Color,
    val navy: Color,
    val navyLight: Color,
    val navyText: Color,
    val navyAccent: Color,
    val navyLightAccent: Color,
    val primaryButton: Color,
    val red: Color,
    val redDark: Color,
    val redButton: Color,
    val redContainer: Color,
    val green: Color,
    val greenButton: Color,
    val greenContainer: Color,
    val amber: Color,
    val amberButton: Color,
    val amberContainer: Color,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val onSurface: Color,
    val muted: Color,
    val border: Color,
    val divider: Color,
    val topBarGradient: List<Color>
)

private val LightBravoColors = BravoExtendedColors(
    isDark = false,
    navyDark = BravoNavyDark,
    navy = BravoNavy,
    navyLight = BravoNavyLight,
    navyText = BravoNavy,
    navyAccent = BravoNavy,
    navyLightAccent = BravoNavyLight,
    primaryButton = BravoNavy,
    red = BravoRed,
    redDark = BravoRedDark,
    redButton = BravoRed,
    redContainer = BravoRedContainer,
    green = BravoGreen,
    greenButton = BravoGreen,
    greenContainer = BravoGreenContainer,
    amber = BravoAmber,
    amberButton = BravoAmber,
    amberContainer = BravoAmberContainer,
    background = BravoBackground,
    surface = BravoSurface,
    surfaceVariant = BravoSurfaceVariant,
    onSurface = BravoOnSurface,
    muted = BravoMuted,
    border = BravoBorder,
    divider = BravoDivider,
    topBarGradient = listOf(BravoNavyDark, BravoNavy, BravoNavyLight)
)

private val DarkBravoColors = BravoExtendedColors(
    isDark = true,
    navyDark = Color(0xFF050E1C),
    navy = Color(0xFF0B1C36),
    navyLight = Color(0xFF153159),
    navyText = Color(0xFFD9E6F7),
    navyAccent = Color(0xFF5D9BE8),
    navyLightAccent = Color(0xFF7BB3F5),
    primaryButton = Color(0xFF235699),
    red = Color(0xFFFF707A),
    redDark = Color(0xFFFFB3B8),
    redButton = Color(0xFFC81E2B),
    redContainer = Color(0xFF3A1921),
    green = Color(0xFF4ADEA0),
    greenButton = Color(0xFF137C56),
    greenContainer = Color(0xFF113327),
    amber = Color(0xFFFFBC58),
    amberButton = Color(0xFFB45E00),
    amberContainer = Color(0xFF38260E),
    background = Color(0xFF0B1320),
    surface = Color(0xFF131E30),
    surfaceVariant = Color(0xFF1C2B42),
    onSurface = Color(0xFFEAF0F8),
    muted = Color(0xFF9DB0C7),
    border = Color(0xFF283A56),
    divider = Color(0xFF203048),
    topBarGradient = listOf(Color(0xFF050E1C), Color(0xFF0B1C36), Color(0xFF153159))
)

val LocalBravoColors = staticCompositionLocalOf { LightBravoColors }

object BravoTheme {
    val colors: BravoExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalBravoColors.current
}

val CairoFontFamily = FontFamily(
    Font(R.font.cairo, FontWeight.Normal),
    Font(R.font.cairo, FontWeight.Medium),
    Font(R.font.cairo, FontWeight.SemiBold),
    Font(R.font.cairo, FontWeight.Bold)
)

private val BravoLightColorScheme = lightColorScheme(
    primary = BravoNavy,
    onPrimary = Color.White,
    primaryContainer = BravoSurfaceVariant,
    onPrimaryContainer = BravoNavy,
    secondary = BravoRed,
    onSecondary = Color.White,
    secondaryContainer = BravoRedContainer,
    onSecondaryContainer = BravoRedDark,
    tertiary = BravoAmber,
    onTertiary = Color.White,
    tertiaryContainer = BravoAmberContainer,
    onTertiaryContainer = Color(0xFF5A3100),
    error = BravoRed,
    onError = Color.White,
    errorContainer = BravoRedContainer,
    onErrorContainer = Color(0xFF7F1D1D),
    background = BravoBackground,
    onBackground = BravoOnSurface,
    surface = BravoSurface,
    onSurface = BravoOnSurface,
    surfaceVariant = BravoSurfaceVariant,
    onSurfaceVariant = BravoMuted,
    outline = BravoBorder,
    outlineVariant = BravoDivider
)

private val BravoDarkColorScheme = darkColorScheme(
    primary = Color(0xFF5D9BE8),
    onPrimary = Color(0xFF06172E),
    primaryContainer = Color(0xFF1D3557),
    onPrimaryContainer = Color(0xFFD9E6F7),
    secondary = Color(0xFFFF707A),
    onSecondary = Color(0xFF3E060B),
    secondaryContainer = Color(0xFF3A1921),
    onSecondaryContainer = Color(0xFFFFB3B8),
    tertiary = Color(0xFFFFBC58),
    onTertiary = Color(0xFF382200),
    tertiaryContainer = Color(0xFF38260E),
    onTertiaryContainer = Color(0xFFFFDDA6),
    error = Color(0xFFFF707A),
    onError = Color(0xFF3E060B),
    errorContainer = Color(0xFF3A1921),
    onErrorContainer = Color(0xFFFFB3B8),
    background = Color(0xFF0B1320),
    onBackground = Color(0xFFEAF0F8),
    surface = Color(0xFF131E30),
    onSurface = Color(0xFFEAF0F8),
    surfaceVariant = Color(0xFF1C2B42),
    onSurfaceVariant = Color(0xFF9DB0C7),
    surfaceContainer = Color(0xFF131E30),
    surfaceContainerLow = Color(0xFF0F1929),
    surfaceContainerHigh = Color(0xFF18253B),
    surfaceContainerHighest = Color(0xFF1F2F4A),
    outline = Color(0xFF283A56),
    outlineVariant = Color(0xFF203048)
)

val BravoTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = CairoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 34.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = CairoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 30.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = CairoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 26.sp
    ),
    titleLarge = TextStyle(
        fontFamily = CairoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = CairoFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.5.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = CairoFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = CairoFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = CairoFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = CairoFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontFamily = CairoFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = CairoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = CairoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

val BravoShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

@Composable
fun BravoWarehouseTheme(
    darkTheme: Boolean? = null,
    content: @Composable () -> Unit
) {
    val application = LocalContext.current.applicationContext as? BravoWarehouseApplication
    val savedDarkTheme by (
        application?.container?.isDarkMode?.collectAsStateWithLifecycle()
            ?: remember { mutableStateOf(false) }
        )
    val useDarkTheme = darkTheme ?: savedDarkTheme

    val extendedColors = if (useDarkTheme) DarkBravoColors else LightBravoColors
    val colorScheme = if (useDarkTheme) BravoDarkColorScheme else BravoLightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = false
                controller.isAppearanceLightNavigationBars = !useDarkTheme
            }
        }
    }

    CompositionLocalProvider(LocalBravoColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = BravoTypography,
            shapes = BravoShapes,
            content = content
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
