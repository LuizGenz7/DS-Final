package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

@Immutable
data class DevSphereColors(
  val isDark: Boolean,
  val colorBackground: Color,
  val colorSurface: Color,
  val colorSurfaceElevated: Color,
  val colorBottomNavGlass: Color,
  val colorBottomNavGlassSheen: Color,
  val colorBottomNavGlassBorder: Color,
  val colorTextPrimary: Color,
  val colorTextSecondary: Color,
  val colorTextTertiary: Color,
  val colorAccent: Color,
  val colorAccentOn: Color,
  val colorAccentContainer: Color,
  val colorAccentContainerOn: Color,
  val colorSuccess: Color,
  val colorWarning: Color,
  val colorError: Color,
  val colorDivider: Color,
  val colorScrim: Color,
  val colorCodeBackground: Color,
)

val LightDevSphereColors = DevSphereColors(
  isDark = false,
  colorBackground = Color(0xFFF6F7FB),
  colorSurface = Color(0xFFFFFFFF),
  colorSurfaceElevated = Color(0xFFEDF0F7),
  colorBottomNavGlass = Color(0xE0FFFFFF),
  colorBottomNavGlassSheen = Color(0x66FFFFFF),
  colorBottomNavGlassBorder = Color(0x4DCBD5E1),
  colorTextPrimary = Color(0xFF10141D),
  colorTextSecondary = Color(0xFF4B5565),
  colorTextTertiary = Color(0xFF7B8494),
  colorAccent = Color(0xFF3B5BDB),
  colorAccentOn = Color(0xFFFFFFFF),
  colorAccentContainer = Color(0xFFE8EDFF),
  colorAccentContainerOn = Color(0xFF1A2B7A),
  colorSuccess = Color(0xFF15803D),
  colorWarning = Color(0xFFB45309),
  colorError = Color(0xFFB91C1C),
  colorDivider = Color(0xFFE3E7F0),
  colorScrim = Color(0x660D1017),
  colorCodeBackground = Color(0xFFF1F4F9),
)

val DarkDevSphereColors = DevSphereColors(
  isDark = true,
  colorBackground = Color(0xFF0D1017),
  colorSurface = Color(0xFF141923),
  colorSurfaceElevated = Color(0xFF1D2432),
  colorBottomNavGlass = Color(0xD6161D2B),
  colorBottomNavGlassSheen = Color(0x26FFFFFF),
  colorBottomNavGlassBorder = Color(0x4094A3B8),
  colorTextPrimary = Color(0xFFF1F4F9),
  colorTextSecondary = Color(0xFFA6B0C2),
  colorTextTertiary = Color(0xFF707B90),
  colorAccent = Color(0xFF6E8BFF),
  colorAccentOn = Color(0xFF0A122E),
  colorAccentContainer = Color(0xFF202C56),
  colorAccentContainerOn = Color(0xFFDCE3FF),
  colorSuccess = Color(0xFF4ADE80),
  colorWarning = Color(0xFFFBBF24),
  colorError = Color(0xFFF87171),
  colorDivider = Color(0xFF232B3B),
  colorScrim = Color(0x9905070B),
  colorCodeBackground = Color(0xFF0A0D13),
)
