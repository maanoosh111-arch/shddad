package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.example.model.ThemeMode

private val ShaddadLightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = EmeraldOnPrimary,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = EmeraldOnContainer,
    secondary = GoldSecondary,
    onSecondary = GoldOnSecondary,
    secondaryContainer = GoldContainer,
    onSecondaryContainer = GoldOnContainer,
    tertiary = SageTertiary,
    tertiaryContainer = SageContainer,
    background = IvoryBackground,
    onBackground = InkOnSurface,
    surface = ParchmentSurface,
    onSurface = InkOnSurface,
    surfaceVariant = SandSurfaceVariant,
    onSurfaceVariant = MutedOliveOnSurface,
    outline = HairlineOutline,
    outlineVariant = SubtleOutlineVariant,
    error = AlertCoral,
)

private val ShaddadDarkColorScheme = darkColorScheme(
    primary = SeafoamPrimaryDark,
    onPrimary = SeafoamOnPrimaryDark,
    primaryContainer = SeafoamContainerDark,
    onPrimaryContainer = SeafoamOnContainerDark,
    secondary = ChampagneSecondaryDark,
    onSecondary = ChampagneOnSecondaryDark,
    secondaryContainer = ChampagneContainerDark,
    onSecondaryContainer = ChampagneOnContainerDark,
    tertiary = SeafoamPrimaryDark,
    tertiaryContainer = DuskSurfaceVariant,
    background = NightBackground,
    onBackground = WarmIvoryText,
    surface = DuskSurface,
    onSurface = WarmIvoryText,
    surfaceVariant = DuskSurfaceVariant,
    onSurfaceVariant = SoftSageMutedText,
    outline = DuskOutline,
    outlineVariant = DuskOutlineVariant,
    error = AlertCoralDark,
)

private val ShaddadShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
)

@Composable
fun ShaddadTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    MaterialTheme(
        colorScheme = if (useDark) ShaddadDarkColorScheme else ShaddadLightColorScheme,
        typography = Typography,
        shapes = ShaddadShapes,
        content = content,
    )
}
