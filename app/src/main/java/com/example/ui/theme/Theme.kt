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
    primaryContainer = Color(0xFFDCE4FF),
    onPrimaryContainer = Color(0xFF0C1D4A),
    secondary = DeepAmberSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE5BE),
    onSecondaryContainer = Color(0xFF331E00),
    tertiary = Color(0xFF0D766E),
    onTertiary = Color.White,
    background = CreamBackground,
    onBackground = Color(0xFF131620),
    surface = PureWhiteSurface,
    onSurface = Color(0xFF131620),
    surfaceVariant = SoftSlateSurface,
    onSurfaceVariant = Color(0xFF4A5368),
    surfaceContainerLow = Color(0xFFF3F5FA),
    surfaceContainer = SoftSlateSurface,
    surfaceContainerHigh = Color(0xFFE3E7F2),
    outline = Color(0xFFC8D0E0),
    outlineVariant = Color(0xFFDFE4EF)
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
