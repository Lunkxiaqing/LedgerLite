package com.ledgerlite.app.ui.theme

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val LightColors = lightColorScheme(
    primary = Color(0xFF2F6B52),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB8EFD5),
    onPrimaryContainer = Color(0xFF002115),
    secondary = Color(0xFF5E6050),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3E4D0),
    onSecondaryContainer = Color(0xFF1B1D12),
    tertiary = Color(0xFF3C6475),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFC0E9FB),
    onTertiaryContainer = Color(0xFF001F29),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF6F8F3),
    onBackground = Color(0xFF181D19),
    surface = Color(0xFFF6F8F3),
    onSurface = Color(0xFF181D19),
    surfaceVariant = Color(0xFFDDE5DC),
    onSurfaceVariant = Color(0xFF414942),
    outline = Color(0xFF717970),
    outlineVariant = Color(0xFFC1C9C0),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF0F3ED),
    surfaceContainer = Color(0xFFEAEEE7),
    surfaceContainerHigh = Color(0xFFE4E9E1),
    surfaceContainerHighest = Color(0xFFDEE4DB),
    inverseSurface = Color(0xFF2D322D),
    inverseOnSurface = Color(0xFFEFF1EB),
    scrim = Color.Black,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9CD5B7),
    onPrimary = Color(0xFF003825),
    primaryContainer = Color(0xFF14513B),
    onPrimaryContainer = Color(0xFFB8EFD5),
    secondary = Color(0xFFC7C8B3),
    onSecondary = Color(0xFF303222),
    secondaryContainer = Color(0xFF464838),
    onSecondaryContainer = Color(0xFFE3E4D0),
    tertiary = Color(0xFFA4CCDD),
    onTertiary = Color(0xFF063543),
    tertiaryContainer = Color(0xFF234C5B),
    onTertiaryContainer = Color(0xFFC0E9FB),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF101511),
    onBackground = Color(0xFFDFE4DD),
    surface = Color(0xFF101511),
    onSurface = Color(0xFFDFE4DD),
    surfaceVariant = Color(0xFF414942),
    onSurfaceVariant = Color(0xFFC1C9C0),
    outline = Color(0xFF8B938A),
    outlineVariant = Color(0xFF414942),
    surfaceContainerLowest = Color(0xFF0B0F0C),
    surfaceContainerLow = Color(0xFF181D19),
    surfaceContainer = Color(0xFF1C211D),
    surfaceContainerHigh = Color(0xFF262C27),
    surfaceContainerHighest = Color(0xFF313732),
    inverseSurface = Color(0xFFDFE4DD),
    inverseOnSurface = Color(0xFF2D322D),
    scrim = Color.Black,
)

private val baseTypography = Typography()

private val LedgerTypography = baseTypography.copy(
    displayLarge = baseTypography.displayLarge.copy(
        fontWeight = FontWeight.Bold,
        letterSpacing = (-1.5).sp,
    ),
    displaySmall = baseTypography.displaySmall.copy(
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.8).sp,
    ),
    headlineLarge = baseTypography.headlineLarge.copy(
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = baseTypography.headlineMedium.copy(fontWeight = FontWeight.Bold),
    headlineSmall = baseTypography.headlineSmall.copy(fontWeight = FontWeight.Bold),
    titleLarge = baseTypography.titleLarge.copy(fontWeight = FontWeight.Bold),
    titleMedium = baseTypography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    titleSmall = baseTypography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = baseTypography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    labelMedium = baseTypography.labelMedium.copy(fontWeight = FontWeight.Medium),
)

private val LedgerShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/** Amount typography always sets fontFeatureSettings = "tnum". */
val TnumTextStyle: TextStyle
    @Composable get() = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")

@Composable
fun LedgerLiteTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colors = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }
    MaterialTheme(
        colorScheme = colors,
        typography = LedgerTypography,
        shapes = LedgerShapes,
        content = content,
    )
}
