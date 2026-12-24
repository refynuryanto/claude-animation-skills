package com.tebakbola.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tebakbola.app.R

/** Warna merek: sama di mode terang dan gelap, dipakai di header, papan skor, dan layar kuis. */
object Brand {
    val Pitch = Color(0xFF06301D)
    val PitchStripe = Color(0xFF083924)
    val Tile = Color(0xFF04170E)
    val Lime = Color(0xFFD4F53C)
    val Ink = Color(0xFF04170E)
    val OnPitch = Color(0xFFF4F8F1)
    val OnPitchMuted = Color(0xFFA9C4B4)
    val Red = Color(0xFFFF7A66)
    val Gold = Color(0xFFFFC83D)
    val Silver = Color(0xFFCBD5DA)
    val Bronze = Color(0xFFE09A62)
}

private val Light = lightColorScheme(
    primary = Color(0xFF0A5C36),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD9EFDF),
    onPrimaryContainer = Brand.Pitch,
    secondary = Brand.Ink,
    secondaryContainer = Brand.Lime,
    onSecondaryContainer = Brand.Ink,
    tertiary = Color(0xFF7A5200),
    background = Color(0xFFEFF3EC),
    onBackground = Brand.Ink,
    surface = Color(0xFFEFF3EC),
    onSurface = Brand.Ink,
    surfaceVariant = Color(0xFFDDE5DB),
    onSurfaceVariant = Color(0xFF46574C),
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color.White,
    outline = Color(0xFF8A9C90),
    outlineVariant = Color(0xFFD3DDD2),
    error = Color(0xFFB3261E),
)

private val Dark = darkColorScheme(
    primary = Brand.Lime,
    onPrimary = Brand.Ink,
    primaryContainer = Color(0xFF0F4A2E),
    onPrimaryContainer = Color(0xFFDDF3E3),
    secondary = Brand.Lime,
    secondaryContainer = Brand.Lime,
    onSecondaryContainer = Brand.Ink,
    tertiary = Brand.Gold,
    background = Color(0xFF07140D),
    onBackground = Brand.OnPitch,
    surface = Color(0xFF07140D),
    onSurface = Brand.OnPitch,
    surfaceVariant = Color(0xFF22352A),
    onSurfaceVariant = Brand.OnPitchMuted,
    surfaceContainerLow = Color(0xFF11231A),
    surfaceContainer = Color(0xFF0D1C14),
    surfaceContainerHigh = Color(0xFF162B20),
    surfaceContainerHighest = Color(0xFF11231A),
    outline = Color(0xFF6E8779),
    outlineVariant = Color(0xFF22352A),
    error = Brand.Red,
)

private val Barlow = FontFamily(
    Font(R.font.barlow_regular),
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_bold, FontWeight.Bold),
)

private val Condensed = FontFamily(
    Font(R.font.barlow_condensed_bold, FontWeight.Bold),
    Font(R.font.barlow_condensed_extrabold_italic, FontWeight.ExtraBold, FontStyle.Italic),
)

/** Angka skor, poin, dan peringkat: rapat dan besar seperti papan skor siaran. */
val ScoreStyle = TextStyle(fontFamily = Condensed, fontWeight = FontWeight.Bold, fontSize = 40.sp, lineHeight = 44.sp)

/** Judul layar dan nama merek. */
val DisplayStyle = TextStyle(
    fontFamily = Condensed, fontWeight = FontWeight.ExtraBold, fontStyle = FontStyle.Italic,
    fontSize = 32.sp, lineHeight = 34.sp,
)

private fun text(weight: FontWeight, size: Int, line: Int) =
    TextStyle(fontFamily = Barlow, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

private val AppTypography = Typography(
    displaySmall = DisplayStyle.copy(fontSize = 44.sp, lineHeight = 46.sp),
    headlineMedium = DisplayStyle,
    headlineSmall = text(FontWeight.SemiBold, 24, 30),
    titleLarge = text(FontWeight.Bold, 20, 26),
    titleMedium = text(FontWeight.SemiBold, 17, 22),
    titleSmall = text(FontWeight.SemiBold, 15, 20),
    bodyLarge = text(FontWeight.Medium, 17, 24),
    bodyMedium = text(FontWeight.Normal, 15, 21),
    bodySmall = text(FontWeight.Normal, 13, 18),
    labelLarge = text(FontWeight.SemiBold, 16, 20),
    labelMedium = text(FontWeight.SemiBold, 13, 16),
    labelSmall = text(FontWeight.Medium, 12, 16),
)

@Composable
fun TebakBolaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        typography = AppTypography,
        shapes = Shapes(
            small = RoundedCornerShape(8.dp),
            medium = RoundedCornerShape(12.dp),
            large = RoundedCornerShape(16.dp),
        ),
        content = content,
    )
}
