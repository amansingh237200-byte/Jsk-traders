package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val JskLightColorScheme = lightColorScheme(
  primary = TealPrimary,
  onPrimary = Color.White,
  primaryContainer = TealPrimaryContainer,
  onPrimaryContainer = OnTealPrimaryContainer,
  secondary = AmberSecondary,
  onSecondary = Color.White,
  secondaryContainer = AmberSecondaryContainer,
  onSecondaryContainer = OnAmberSecondaryContainer,
  tertiary = SteelTertiary,
  onTertiary = Color.White,
  tertiaryContainer = SteelTertiaryContainer,
  onTertiaryContainer = OnSteelTertiaryContainer,
  background = LightBackground,
  onBackground = LightOnSurface,
  surface = LightSurface,
  onSurface = LightOnSurface,
  surfaceVariant = LightSurfaceVariant,
  onSurfaceVariant = LightOnSurfaceVariant,
  outline = LightOutline,
  outlineVariant = LightOutlineVariant,
  error = StatusCrimson,
  onError = Color.White,
  errorContainer = StatusCrimsonContainer,
  onErrorContainer = Color(0xFF7F1D1D),
)

private val JskDarkColorScheme = darkColorScheme(
  primary = DarkPrimary,
  onPrimary = Color(0xFF042630),
  primaryContainer = DarkPrimaryContainer,
  onPrimaryContainer = OnDarkPrimaryContainer,
  secondary = DarkSecondary,
  onSecondary = Color(0xFF2D1902),
  secondaryContainer = DarkSecondaryContainer,
  onSecondaryContainer = OnDarkSecondaryContainer,
  tertiary = DarkTertiary,
  onTertiary = Color(0xFF092033),
  background = DarkBackground,
  onBackground = DarkOnSurface,
  surface = DarkSurface,
  onSurface = DarkOnSurface,
  surfaceVariant = DarkSurfaceVariant,
  onSurfaceVariant = DarkOnSurfaceVariant,
  outline = DarkOutline,
  outlineVariant = DarkSurfaceVariant,
  error = Color(0xFFFCA5A5),
  onError = Color(0xFF450A0A),
  errorContainer = Color(0xFF7F1D1D),
  onErrorContainer = Color(0xFFFEE2E2),
)

val JskShapes = Shapes(
  extraSmall = RoundedCornerShape(8.dp),
  small = RoundedCornerShape(12.dp),
  medium = RoundedCornerShape(16.dp),
  large = RoundedCornerShape(22.dp),
  extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun JskTradersTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) JskDarkColorScheme else JskLightColorScheme

  MaterialTheme(
    colorScheme = colorScheme,
    typography = JskTypography,
    shapes = JskShapes,
    content = content,
  )
}
