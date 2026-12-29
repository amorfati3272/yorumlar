package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val YorumlarDarkColorScheme = darkColorScheme(
    primary = PeriwinklePrimary,
    onPrimary = PeriwinkleOnPrimary,
    primaryContainer = PeriwinkleContainer,
    onPrimaryContainer = PeriwinkleOnContainer,
    secondary = AmberSecondary,
    onSecondary = AmberOnSecondary,
    secondaryContainer = AmberContainer,
    onSecondaryContainer = AmberOnContainer,
    tertiary = TealTertiary,
    onTertiary = TealOnTertiary,
    background = VoidBlack,
    onBackground = Color(0xFFECEFF7),
    surface = ObsidianSurface,
    onSurface = Color(0xFFECEFF7),
    surfaceVariant = SlateCard,
    onSurfaceVariant = Color(0xFFA7B0C4),
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = SlateCard,
    surfaceContainerHigh = SlateCardElevated,
    outline = OutlineSubtle,
    outlineVariant = Color(0xFF23293A),
    error = SentimentNegative,
    onError = Color(0xFF3E0808)
)

private val YorumlarLightColorScheme = lightColorScheme(
    primary = DeepIndigoPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE5FF),
    onPrimaryContainer = Color(0xFF0C1D4A),
    secondary = DeepAmberSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE7C2),
    onSecondaryContainer = Color(0xFF3A2100),
    tertiary = Color(0xFF0D766E),
    onTertiary = Color.White,
    background = CreamBackground,
    onBackground = Color(0xFF121622),
    surface = PureWhiteSurface,
    onSurface = Color(0xFF121622),
    surfaceVariant = Color(0xFFFFFFFF),
    onSurfaceVariant = Color(0xFF424B60),
    surfaceContainerLow = Color(0xFFF3F5FA),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFE7ECF6),
    outline = Color(0xFFB7C2D6),
    outlineVariant = Color(0xFFD3DAE8),
    error = Color(0xFFB91C1C),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

val YorumlarShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun YorumlarTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> YorumlarDarkColorScheme
        else -> YorumlarLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = YorumlarTypography,
        shapes = YorumlarShapes,
        content = content
    )
}
