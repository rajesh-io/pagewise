package app.pagewise.core.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pagewise.core.model.HighlightColor
import app.pagewise.core.model.ReadingTheme

/**
 * Single source of truth for Pagewise spacing, shapes, motion durations, and color tokens.
 * Follows a 4 dp base grid, warm neutral surfaces, and a single muted ink-blue accent.
 */
object PagewiseSpacing {
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val base: Dp = 16.dp
    val lg: Dp = 20.dp
    val section: Dp = 24.dp
    val xl: Dp = 32.dp
    val minTouchTarget: Dp = 48.dp
    val maxReadingLineWidth: Dp = 640.dp
}

object PagewiseShapes {
    val cover = RoundedCornerShape(4.dp)
    val card = RoundedCornerShape(12.dp)
    val sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val pill = RoundedCornerShape(percent = 50)
}

object PagewiseMotion {
    const val FAST_MS = 160
    const val STANDARD_MS = 240
    const val EMPHASIZED_MS = 300
}

@Immutable
data class PagewiseReadingColors(
    val background: Color,
    val bodyText: Color,
    val secondaryText: Color,
    val link: Color,
    val hairline: Color,
    val accent: Color,
    val isDark: Boolean,
    val isEink: Boolean,
    val highlightColors: Map<HighlightColor, Color>,
)

val PagewiseInkBlue = Color(0xFF28557A)
val PagewiseInkBlueLight = Color(0xFF9AC2E4)

val PagewiseLightColorScheme = lightColorScheme(
    primary = PagewiseInkBlue,
    onPrimary = Color(0xFFFBF8F3),
    primaryContainer = Color(0xFFDCE8F2),
    onPrimaryContainer = Color(0xFF142D42),
    secondary = Color(0xFF5D534A),
    onSecondary = Color(0xFFFBF8F3),
    secondaryContainer = Color(0xFFEAE3DA),
    onSecondaryContainer = Color(0xFF231C16),
    background = Color(0xFFFBF8F3),
    onBackground = Color(0xFF1F1B16),
    surface = Color(0xFFFBF8F3),
    onSurface = Color(0xFF1F1B16),
    surfaceVariant = Color(0xFFF1ECE4),
    onSurfaceVariant = Color(0xFF5A5248),
    outline = Color(0xFFD4CBC0),
    outlineVariant = Color(0xFFE5DDD2),
    error = Color(0xFFA63A2E),
    onError = Color(0xFFFFFFFF),
)

val PagewiseDarkColorScheme = darkColorScheme(
    primary = PagewiseInkBlueLight,
    onPrimary = Color(0xFF102A40),
    primaryContainer = Color(0xFF1E3F5B),
    onPrimaryContainer = Color(0xFFDCE8F2),
    secondary = Color(0xFFC5BBB0),
    onSecondary = Color(0xFF2E2720),
    secondaryContainer = Color(0xFF332F2A),
    onSecondaryContainer = Color(0xFFE4DFD6),
    background = Color(0xFF1A1917),
    onBackground = Color(0xFFE4DFD6),
    surface = Color(0xFF1A1917),
    onSurface = Color(0xFFE4DFD6),
    surfaceVariant = Color(0xFF262420),
    onSurfaceVariant = Color(0xFFADA69A),
    outline = Color(0xFF47423B),
    outlineVariant = Color(0xFF302D28),
    error = Color(0xFFF29B92),
    onError = Color(0xFF4B120C),
)

val PagewiseEinkColorScheme = lightColorScheme(
    primary = Color(0xFF000000),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE0E0E0),
    onPrimaryContainer = Color(0xFF000000),
    secondary = Color(0xFF000000),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF000000),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF000000),
    surfaceVariant = Color(0xFFF0F0F0),
    onSurfaceVariant = Color(0xFF000000),
    outline = Color(0xFF000000),
    outlineVariant = Color(0xFF000000),
)

val PagewiseMaterialShapes = Shapes(
    extraSmall = PagewiseShapes.cover,
    small = RoundedCornerShape(8.dp),
    medium = PagewiseShapes.card,
    large = RoundedCornerShape(16.dp),
    extraLarge = PagewiseShapes.sheet,
)

/**
 * UI typography scale: humanist sans for chrome, serif display for bookish titles.
 * Never drops below 12 sp so system font scaling stays crisp up to 200%.
 */
val PagewiseTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Medium,
        fontSize = 28.sp,
        lineHeight = 34.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Medium,
        fontSize = 22.sp,
        lineHeight = 28.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
)

fun ReadingTheme.toReadingColors(isEink: Boolean = false): PagewiseReadingColors {
    val effective = if (isEink) ReadingTheme.HIGH_CONTRAST else this
    return PagewiseReadingColors(
        background = Color(effective.backgroundHex),
        bodyText = Color(effective.bodyTextHex),
        secondaryText = Color(effective.secondaryTextHex),
        link = Color(effective.linkHex),
        hairline = if (effective.isDark) Color(0xFF3A352E) else Color(0xFFDCD4C9),
        accent = if (isEink) Color.Black else if (effective.isDark) PagewiseInkBlueLight else PagewiseInkBlue,
        isDark = effective.isDark,
        isEink = isEink,
        highlightColors = effective.highlightHexMap.mapValues { Color(it.value) },
    )
}

val LocalReadingColors = staticCompositionLocalOf {
    ReadingTheme.PAPER.toReadingColors()
}

val LocalReduceMotion = staticCompositionLocalOf { false }
val LocalEinkMode = staticCompositionLocalOf { false }

@Composable
fun PagewiseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    readingTheme: ReadingTheme = if (darkTheme) ReadingTheme.NIGHT else ReadingTheme.PAPER,
    dynamicColor: Boolean = false,
    einkMode: Boolean = false,
    reduceMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = when {
        einkMode -> PagewiseEinkColorScheme
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> PagewiseDarkColorScheme
        else -> PagewiseLightColorScheme
    }

    CompositionLocalProvider(
        LocalReadingColors provides readingTheme.toReadingColors(isEink = einkMode),
        LocalReduceMotion provides (reduceMotion || einkMode),
        LocalEinkMode provides einkMode,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PagewiseTypography,
            shapes = PagewiseMaterialShapes,
            content = content,
        )
    }
}
