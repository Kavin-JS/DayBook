package com.example.financeapp

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Every colour in the app, taken from painted shop signs: a deep wall colour for the sky and headers, cream
 * paper, brick, ochre and road brown. There are no cards; content sits straight on the paper.
 */
class Tokens(
    val dark: Boolean,
    val paper: Color,
    val track: Color,
    val rule: Color,
    val ink: Color,
    val muted: Color,
    /** Headers and the sky behind the street. */
    val sky: Color,
    val cream: Color,
    /** Buttons, and [actionText] for the same colour as words on paper. */
    val action: Color,
    val actionText: Color,
    val road: Color,
    val ochre: Color,
    val bar: Color,
    val brick: Color,
    val income: Color,
    val over: Color
) {
    fun street(ink: Ink): Color = when (ink) {
        Ink.CUT -> sky
        Ink.PAPER, Ink.FG -> if (dark) Color(0xFFD9CDB6) else Color(0xFFFFF4DE)
        Ink.MARK, Ink.ACCENT -> ochre
        Ink.MID -> lerp(sky, cream, 0.38f)
        Ink.RED -> brick
        Ink.NIGHT -> road
    }
}

/** Header colour in light and dark, and the button colour that stands against it. */
private class Wall(val light: Color, val dark: Color, val bar: Color, val action: Color, val lightText: Color, val darkText: Color)

private val BRICK = Color(0xFFB5472F)

private fun wall(p: Palette): Wall = when (p) {
    Palette.PAPER -> Wall(Color(0xFF2B6777), Color(0xFF1E4A56), Color(0xFF5E9DAC), BRICK, Color(0xFFA83F28), Color(0xFFEB9A7F))
    Palette.HARBOUR -> Wall(Color(0xFF3F6547), Color(0xFF2B4731), Color(0xFF7BA684), BRICK, Color(0xFFA83F28), Color(0xFFEB9A7F))
    Palette.CLAY -> Wall(Color(0xFF8E3F2B), Color(0xFF65301F), Color(0xFF5E9DAC), Color(0xFF2B6777), Color(0xFF235866), Color(0xFF85C0CE))
    Palette.OCHRE -> Wall(Color(0xFF35446B), Color(0xFF27324F), Color(0xFF7F91C0), BRICK, Color(0xFFA83F28), Color(0xFFEB9A7F))
}

private fun tokens(p: Palette, dark: Boolean): Tokens {
    val w = wall(p)
    return if (!dark) Tokens(
        dark = false,
        paper = Color(0xFFFBF8F2), track = Color(0xFFE9DFCD), rule = Color(0xFFE5DCCB),
        ink = Color(0xFF2A2320), muted = Color(0xFF6A5C54),
        sky = w.light, cream = Color(0xFFFFF8EA), action = w.action, actionText = w.lightText,
        road = Color(0xFF33241F), ochre = Color(0xFFE3A743), bar = if (p == Palette.CLAY) w.action else w.light, brick = BRICK,
        income = Color(0xFF1F6B4A), over = Color(0xFFA83F28)
    ) else Tokens(
        dark = true,
        paper = Color(0xFF1B1613), track = Color(0xFF3A302A), rule = Color(0xFF352C26),
        ink = Color(0xFFF1E8DA), muted = Color(0xFFB8A99D),
        sky = w.dark, cream = Color(0xFFF5EBD8), action = w.action, actionText = w.darkText,
        road = Color(0xFF0E0B09), ochre = Color(0xFFCB9440), bar = w.bar, brick = Color(0xFFB9553F),
        income = Color(0xFF82CBA4), over = Color(0xFFEE9A86)
    )
}

internal val LocalTokens = compositionLocalOf { tokens(Palette.PAPER, false) }

/** Maps the tokens onto Material, so dialogs, menus and text fields match without extra work. */
private fun scheme(t: Tokens): ColorScheme =
    if (t.dark) darkColorScheme(
        primary = t.actionText, onPrimary = t.paper, primaryContainer = t.action, onPrimaryContainer = t.cream,
        secondary = t.muted, onSecondary = t.paper, background = t.paper, onBackground = t.ink,
        surface = t.paper, onSurface = t.ink, surfaceVariant = t.track, onSurfaceVariant = t.muted,
        surfaceTint = Color.Transparent, surfaceBright = t.paper, surfaceDim = t.paper,
        surfaceContainerLowest = t.paper, surfaceContainerLow = t.paper, surfaceContainer = Color(0xFF261F1B),
        surfaceContainerHigh = Color(0xFF261F1B), surfaceContainerHighest = t.track,
        outline = Color(0xFF8A7A6E), outlineVariant = t.rule, error = t.over, onError = t.paper
    ) else lightColorScheme(
        primary = t.actionText, onPrimary = t.cream, primaryContainer = t.action, onPrimaryContainer = t.cream,
        secondary = t.muted, onSecondary = t.paper, background = t.paper, onBackground = t.ink,
        surface = t.paper, onSurface = t.ink, surfaceVariant = t.track, onSurfaceVariant = t.muted,
        surfaceTint = Color.Transparent, surfaceBright = t.paper, surfaceDim = t.paper,
        surfaceContainerLowest = t.paper, surfaceContainerLow = t.paper, surfaceContainer = t.paper,
        surfaceContainerHigh = t.paper, surfaceContainerHighest = t.track,
        outline = Color(0xFF9A8A7C), outlineVariant = t.rule, error = t.over, onError = t.cream
    )

/** Three colours used to preview a palette: paper, wall, button. The first also paints the window at launch. */
fun paletteSwatches(p: Palette, dark: Boolean): Triple<Color, Color, Color> {
    val t = tokens(p, dark)
    return Triple(t.paper, t.sky, t.action)
}

fun resolveDark(mode: ThemeMode, systemDark: Boolean): Boolean = when (mode) {
    ThemeMode.SYSTEM -> systemDark
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

/** Corners are nearly square, like a painted board. */
internal object Radius {
    val control = RoundedCornerShape(6.dp)
}

/** Mukta, by Ek Type in Mumbai. SIL Open Font License. It also covers Hindi and Marathi for later languages. */
val Mukta = FontFamily(
    Font(R.font.mukta_regular, FontWeight.Normal),
    Font(R.font.mukta_medium, FontWeight.Medium),
    Font(R.font.mukta_semibold, FontWeight.SemiBold),
    Font(R.font.mukta_bold, FontWeight.Bold)
)

// "tnum" gives every digit the same width, so amounts line up in a column.
private fun type(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) = TextStyle(
    fontFamily = Mukta, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, fontFeatureSettings = "tnum"
)

private val AppTypography = Typography(
    displayLarge = type(64, 70, FontWeight.Bold),
    displayMedium = type(48, 54, FontWeight.Bold),
    displaySmall = type(36, 42, FontWeight.Bold),
    headlineLarge = type(28, 36, FontWeight.Bold),
    headlineMedium = type(28, 36, FontWeight.Bold),
    headlineSmall = type(28, 36, FontWeight.Bold),
    titleLarge = type(21, 28, FontWeight.Bold),
    titleMedium = type(21, 28, FontWeight.Bold),
    titleSmall = type(17, 24, FontWeight.SemiBold),
    bodyLarge = type(17, 24),
    bodyMedium = type(16, 23),
    bodySmall = type(15, 21),
    labelLarge = type(17, 24, FontWeight.SemiBold),
    labelMedium = type(15, 20),
    labelSmall = type(13, 17)
)

private val AppShapes = Shapes(
    extraSmall = Radius.control,
    small = Radius.control,
    medium = Radius.control,
    large = Radius.control,
    extraLarge = Radius.control
)

@Composable
fun FinanceTheme(
    palette: Palette = Palette.PAPER,
    mode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val dark = resolveDark(mode, isSystemInDarkTheme())
    val t = remember(palette, dark) { tokens(palette, dark) }
    CompositionLocalProvider(LocalTokens provides t) {
        MaterialTheme(colorScheme = scheme(t), typography = AppTypography, shapes = AppShapes, content = content)
    }
}

/** Income is green; expenses stay in plain ink. The plus sign and arrow carry the meaning too. */
object MoneyColors {
    @Composable
    fun income(): Color = LocalTokens.current.income

    @Composable
    fun expense(): Color = LocalTokens.current.ink
}
