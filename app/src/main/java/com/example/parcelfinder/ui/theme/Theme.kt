package com.example.parcelfinder.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val LightColors = lightColorScheme(
    primary = ParcelStyle.Brand, onPrimary = Color.White,
    primaryContainer = Color(0xFFEEE8FA), onPrimaryContainer = Color(0xFF36245C),
    secondary = ParcelStyle.SecondaryInk, onSecondary = Color.White,
    background = ParcelStyle.Page, onBackground = ParcelStyle.Ink,
    surface = Color.White, onSurface = ParcelStyle.Ink,
    surfaceVariant = Color(0xFFEEF0F4), onSurfaceVariant = ParcelStyle.SecondaryInk,
    surfaceContainerLowest = Color.White, surfaceContainerLow = ParcelStyle.Page,
    surfaceContainer = Color(0xFFF0F1F5), surfaceContainerHigh = Color(0xFFE9EBF0),
    surfaceContainerHighest = Color(0xFFE2E5EC),
    outline = Color(0xFF737A87), outlineVariant = ParcelStyle.Outline,
    surfaceTint = Color.Transparent,
)
internal val CameraColors = darkColorScheme(
    primary = ParcelStyle.BrandOnDark, onPrimary = Color(0xFF352155),
    primaryContainer = Color(0xFF473961), onPrimaryContainer = ParcelStyle.OnOverlay,
    secondary = ParcelStyle.FoundOnDark, onSecondary = ParcelStyle.FoundSurface,
    background = ParcelStyle.OverlayBase, onBackground = ParcelStyle.OnOverlay,
    surface = ParcelStyle.OverlayBase, onSurface = ParcelStyle.OnOverlay,
    surfaceVariant = ParcelStyle.SearchingSurface, onSurfaceVariant = ParcelStyle.OverlaySecondary,
    surfaceContainerLowest = Color(0xFF191D25), surfaceContainerLow = ParcelStyle.OverlayBase,
    surfaceContainer = ParcelStyle.SearchingSurface, surfaceContainerHigh = Color(0xFF3B4350),
    surfaceContainerHighest = Color(0xFF424B59),
    outline = ParcelStyle.OverlayOutline, outlineVariant = ParcelStyle.OverlayOutline,
    error = ParcelStyle.ErrorOnDark, surfaceTint = Color.Transparent,
)
private val ParcelTypography = Typography(
    headlineSmall = ParcelStyle.PageTitle,
    titleLarge = ParcelStyle.CameraTitle,
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = ParcelStyle.Shelf,
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 12.sp, lineHeight = 18.sp),
)
private val ParcelShapes = Shapes(
    small = ParcelStyle.TagShape, medium = ParcelStyle.ControlShape,
    large = ParcelStyle.PanelShape, extraLarge = ParcelStyle.PanelShape,
)

@Composable
fun ParcelFinderTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) CameraColors else LightColors,
        typography = ParcelTypography,
        shapes = ParcelShapes,
        content = content,
    )
}

/** The same neutral dark palette for Camera, its target sheet and development tools. */
@Composable
internal fun CameraOverlayTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = CameraColors, typography = ParcelTypography,
        shapes = ParcelShapes, content = content)
}
