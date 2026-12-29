package com.randomrestaurant.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

// Everything is built around the deep purple of the buttons, with amber as the one accent.
// primaryContainer is the solid button purple, and tertiaryContainer the amber.
private val Amber = Color(0xFFFFB74D)
private val OnAmber = Color(0xFF3A2100)

private val LightColors = lightColorScheme(
    primary = Color(DEFAULT_BUTTON_COLOR),
    onPrimary = Color.White,
    primaryContainer = Color(DEFAULT_BUTTON_COLOR),
    onPrimaryContainer = Color.White,
    inversePrimary = Color(0xFFD3BBFF),
    secondary = Color(0xFF65558F),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE6DAFB),
    onSecondaryContainer = Color(0xFF2A1158),
    tertiary = Color(0xFF8A5000),
    onTertiary = Color.White,
    tertiaryContainer = Amber,
    onTertiaryContainer = OnAmber,
    background = Color(0xFFFBF8FF),
    onBackground = Color(0xFF1D1A24),
    surface = Color(0xFFFBF8FF),
    onSurface = Color(0xFF1D1A24),
    surfaceVariant = Color(0xFFE7E0F0),
    onSurfaceVariant = Color(0xFF4B4556),
    surfaceTint = Color(DEFAULT_BUTTON_COLOR),
    inverseSurface = Color(0xFF322F39),
    inverseOnSurface = Color(0xFFF5EFFB),
    outline = Color(0xFF7C7488),
    outlineVariant = Color(0xFFCDC4DA),
    surfaceBright = Color(0xFFFBF8FF),
    surfaceDim = Color(0xFFDDD7E6),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF6F1FD),
    surfaceContainer = Color(0xFFF1EBFA),
    surfaceContainerHigh = Color(0xFFEBE4F6),
    surfaceContainerHighest = Color(0xFFE5DDF2),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFD3BBFF),
    onPrimary = Color(0xFF3B1080),
    // Deep purple all but disappears on a dark background, so buttons are lighter here.
    primaryContainer = Color(0xFF7446C4),
    onPrimaryContainer = Color.White,
    inversePrimary = Color(DEFAULT_BUTTON_COLOR),
    secondary = Color(0xFFCFC0F0),
    onSecondary = Color(0xFF352A55),
    secondaryContainer = Color(0xFF4A3D6E),
    onSecondaryContainer = Color(0xFFEADDFF),
    tertiary = Color(0xFFFFB870),
    onTertiary = Color(0xFF4A2800),
    tertiaryContainer = Amber,
    onTertiaryContainer = OnAmber,
    background = Color(0xFF141019),
    onBackground = Color(0xFFE8E0EE),
    surface = Color(0xFF141019),
    onSurface = Color(0xFFE8E0EE),
    surfaceVariant = Color(0xFF4B4556),
    onSurfaceVariant = Color(0xFFCCC3D8),
    surfaceTint = Color(0xFFD3BBFF),
    inverseSurface = Color(0xFFE8E0EE),
    inverseOnSurface = Color(0xFF322F39),
    outline = Color(0xFF968DA2),
    outlineVariant = Color(0xFF4B4556),
    surfaceBright = Color(0xFF3B3542),
    surfaceDim = Color(0xFF141019),
    surfaceContainerLowest = Color(0xFF0F0B14),
    surfaceContainerLow = Color(0xFF1C1723),
    surfaceContainer = Color(0xFF211B29),
    surfaceContainerHigh = Color(0xFF2B2534),
    surfaceContainerHighest = Color(0xFF36303F),
)

private val AppShapes = Shapes(
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

private val AppTypography = Typography().run {
    copy(
        displaySmall = displaySmall.copy(fontWeight = FontWeight.Bold),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
    )
}

@Composable
fun RandomRestaurantTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        shapes = AppShapes,
        typography = AppTypography,
        content = content,
    )
}

/** Button colors from ARGB values, falling back to the theme's purple with white text. */
@Composable
fun buttonColors(buttonColor: Int?, textColor: Int?): ButtonColors =
    ButtonDefaults.buttonColors(
        containerColor = buttonColor?.let { Color(it) } ?: MaterialTheme.colorScheme.primaryContainer,
        contentColor = Color(textColor ?: DEFAULT_TEXT_COLOR),
    )

/** Colors for the "I'm Feeling Lucky" button: the ones picked in settings, or the amber accent. */
@Composable
fun luckyButtonColors(data: AppData): ButtonColors =
    if (data.luckyButtonColor != null) {
        buttonColors(data.luckyButtonColor, data.luckyTextColor)
    } else {
        ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = data.luckyTextColor?.let { Color(it) } ?: MaterialTheme.colorScheme.onTertiaryContainer,
        )
    }
