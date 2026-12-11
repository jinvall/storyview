package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = AmberGold,
    onPrimary = AmberGoldDeep,
    primaryContainer = AmberGoldContainer,
    onPrimaryContainer = AmberGoldOnContainer,
    secondary = DirectorTeal,
    onSecondary = Color(0xFF002920),
    secondaryContainer = DirectorTealContainer,
    onSecondaryContainer = DirectorTealOnContainer,
    tertiary = CinemaRose,
    onTertiary = Color(0xFF3B120D),
    tertiaryContainer = CinemaRoseContainer,
    onTertiaryContainer = CinemaRoseOnContainer,
    background = StudioVoid,
    onBackground = StudioIvory,
    surface = StudioSlate,
    onSurface = StudioIvory,
    surfaceVariant = StudioCard,
    onSurfaceVariant = StudioMuted,
    surfaceContainerLowest = StudioVoid,
    surfaceContainerLow = StudioSlate,
    surfaceContainer = StudioCard,
    surfaceContainerHigh = StudioCardElevated,
    surfaceContainerHighest = Color(0xFF332F41),
    outline = StudioOutline,
    outlineVariant = StudioOutlineSubtle,
    error = StudioError,
    onError = Color(0xFF380909),
    errorContainer = StudioErrorContainer,
    onErrorContainer = Color(0xFFFFD6D6)
)

private val LightColorScheme = lightColorScheme(
    primary = LightAmberPrimary,
    onPrimary = Color.White,
    primaryContainer = LightAmberContainer,
    onPrimaryContainer = LightAmberOnContainer,
    secondary = LightTealSecondary,
    onSecondary = Color.White,
    secondaryContainer = LightTealContainer,
    onSecondaryContainer = LightTealOnContainer,
    tertiary = Color(0xFF9E473D),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDAD5),
    onTertiaryContainer = Color(0xFF3B120D),
    background = PaperCanvas,
    onBackground = PaperInk,
    surface = PaperSurface,
    onSurface = PaperInk,
    surfaceVariant = PaperCard,
    onSurfaceVariant = PaperMuted,
    surfaceContainerLowest = PaperSurface,
    surfaceContainerLow = PaperCanvas,
    surfaceContainer = PaperCard,
    surfaceContainerHigh = PaperCardHigh,
    surfaceContainerHighest = Color(0xFFDCD4C4),
    outline = PaperOutline,
    outlineVariant = Color(0xFFE3DDD0),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B)
)

val StoryForgeShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun StoryForgeTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = StoryForgeTypography,
        shapes = StoryForgeShapes,
        content = content
    )
}
