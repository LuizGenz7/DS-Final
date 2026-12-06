package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

val LocalDevSphereColors = staticCompositionLocalOf { DarkDevSphereColors }

val LocalReduceTransparency = staticCompositionLocalOf { false }
val LocalReduceMotion = staticCompositionLocalOf { false }

val DevSphereShapes = Shapes(
  extraSmall = RoundedCornerShape(10.dp),
  small = RoundedCornerShape(12.dp),
  medium = RoundedCornerShape(18.dp),
  large = RoundedCornerShape(22.dp),
  extraLarge = RoundedCornerShape(28.dp),
)

object DevSphereTheme {
  val colors: DevSphereColors
    @Composable get() = LocalDevSphereColors.current

  val reduceTransparency: Boolean
    @Composable get() = LocalReduceTransparency.current

  val reduceMotion: Boolean
    @Composable get() = LocalReduceMotion.current
}

@Composable
fun DevSphereTheme(
  darkTheme: Boolean = true,
  reduceTransparency: Boolean = false,
  reduceMotion: Boolean = false,
  content: @Composable () -> Unit,
) {
  val dsColors = if (darkTheme) DarkDevSphereColors else LightDevSphereColors

  val materialColorScheme = if (darkTheme) {
    darkColorScheme(
      primary = dsColors.colorAccent,
      onPrimary = dsColors.colorAccentOn,
      primaryContainer = dsColors.colorAccentContainer,
      onPrimaryContainer = dsColors.colorAccentContainerOn,
      secondary = dsColors.colorAccent,
      onSecondary = dsColors.colorAccentOn,
      secondaryContainer = dsColors.colorSurfaceElevated,
      onSecondaryContainer = dsColors.colorTextPrimary,
      background = dsColors.colorBackground,
      onBackground = dsColors.colorTextPrimary,
      surface = dsColors.colorSurface,
      onSurface = dsColors.colorTextPrimary,
      surfaceVariant = dsColors.colorSurfaceElevated,
      onSurfaceVariant = dsColors.colorTextSecondary,
      outline = dsColors.colorDivider,
      outlineVariant = dsColors.colorDivider,
      error = dsColors.colorError,
      scrim = dsColors.colorScrim,
    )
  } else {
    lightColorScheme(
      primary = dsColors.colorAccent,
      onPrimary = dsColors.colorAccentOn,
      primaryContainer = dsColors.colorAccentContainer,
      onPrimaryContainer = dsColors.colorAccentContainerOn,
      secondary = dsColors.colorAccent,
      onSecondary = dsColors.colorAccentOn,
      secondaryContainer = dsColors.colorSurfaceElevated,
      onSecondaryContainer = dsColors.colorTextPrimary,
      background = dsColors.colorBackground,
      onBackground = dsColors.colorTextPrimary,
      surface = dsColors.colorSurface,
      onSurface = dsColors.colorTextPrimary,
      surfaceVariant = dsColors.colorSurfaceElevated,
      onSurfaceVariant = dsColors.colorTextSecondary,
      outline = dsColors.colorDivider,
      outlineVariant = dsColors.colorDivider,
      error = dsColors.colorError,
      scrim = dsColors.colorScrim,
    )
  }

  CompositionLocalProvider(
    LocalDevSphereColors provides dsColors,
    LocalReduceTransparency provides reduceTransparency,
    LocalReduceMotion provides reduceMotion,
  ) {
    MaterialTheme(
      colorScheme = materialColorScheme,
      typography = DevSphereTypography,
      shapes = DevSphereShapes,
      content = content,
    )
  }
}
