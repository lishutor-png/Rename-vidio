package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val LishDarkColorScheme = darkColorScheme(
  primary = ElectricBlue,
  onPrimary = TextWhite,
  primaryContainer = ElectricBlueContainer,
  onPrimaryContainer = ElectricBlueBright,
  secondary = GoldenAmber,
  onSecondary = NavyVoid,
  secondaryContainer = GoldenAmberContainer,
  onSecondaryContainer = GoldenAmber,
  tertiary = EmeraldSuccess,
  onTertiary = NavyVoid,
  tertiaryContainer = EmeraldContainer,
  onTertiaryContainer = EmeraldSuccess,
  background = NavyVoid,
  onBackground = TextWhite,
  surface = NavySurface,
  onSurface = TextWhite,
  surfaceVariant = NavyCard,
  onSurfaceVariant = TextSecondary,
  surfaceContainerLowest = NavyVoid,
  surfaceContainerLow = NavySurface,
  surfaceContainer = NavyCard,
  surfaceContainerHigh = NavyCardElevated,
  outline = NavyBorder,
  outlineVariant = NavyBorder,
  error = ErrorCoral,
  onError = NavyVoid,
  errorContainer = ErrorContainerDark,
  onErrorContainer = ErrorCoral,
)

private val LishShapes = Shapes(
  extraSmall = RoundedCornerShape(8.dp),
  small = RoundedCornerShape(12.dp),
  medium = RoundedCornerShape(16.dp),
  large = RoundedCornerShape(20.dp),
  extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun LishNameVidioTheme(
  content: @Composable () -> Unit,
) {
  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      val window = (view.context as? Activity)?.window
      if (window != null) {
        WindowCompat.getInsetsController(window, view).apply {
          isAppearanceLightStatusBars = false
          isAppearanceLightNavigationBars = false
        }
      }
    }
  }

  MaterialTheme(
    colorScheme = LishDarkColorScheme,
    typography = LishTypography,
    shapes = LishShapes,
    content = content,
  )
}
