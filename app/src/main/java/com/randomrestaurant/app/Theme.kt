package com.randomrestaurant.app

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

// The app is always dark, whatever the phone is set to.
// Everything is built around the purple of the buttons, with amber as the one accent.
// primaryContainer is the solid button purple, and tertiaryContainer the amber.
private val Amber = Color(0xFFFFB74D)
private val OnAmber = Color(0xFF3A2100)

private val AppColors = darkColorScheme(
    primary = Color(0xFFD3BBFF),
    onPrimary = Color(0xFF3B1080),
    primaryContainer = Color(DEFAULT_BUTTON_COLOR),
    onPrimaryContainer = Color.White,
    inversePrimary = Color(0xFF4A148C),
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

/** Fraunces, a soft serif, for headings. Its license is in assets/licenses. */
val HeadingFont = FontFamily(Font(R.font.fraunces_bold, FontWeight.Bold))

private val AppTypography = Typography().run {
    copy(
        displaySmall = displaySmall.copy(fontFamily = HeadingFont, fontWeight = FontWeight.Bold),
        headlineSmall = headlineSmall.copy(fontFamily = HeadingFont, fontWeight = FontWeight.Bold),
        titleLarge = titleLarge.copy(fontFamily = HeadingFont, fontWeight = FontWeight.Bold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
    )
}

@Composable
fun RandomRestaurantTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AppColors,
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
