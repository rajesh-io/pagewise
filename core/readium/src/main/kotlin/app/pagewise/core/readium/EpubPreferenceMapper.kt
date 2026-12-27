package app.pagewise.core.readium

import app.pagewise.core.model.LayoutMode
import app.pagewise.core.model.ReaderSettings
import app.pagewise.core.model.ReadingFontFamily
import app.pagewise.core.model.ReadingTheme
import app.pagewise.core.model.TextAlignment
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.preferences.Color
import org.readium.r2.navigator.preferences.ColumnCount
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.navigator.preferences.Spread
import org.readium.r2.navigator.preferences.TextAlign
import org.readium.r2.navigator.preferences.Theme
import org.readium.r2.shared.ExperimentalReadiumApi

/**
 * Translates Pagewise [ReaderSettings] into Readium [EpubPreferences].
 * Applying updated preferences updates the live WebView instantly without reloading the book.
 */
@OptIn(ExperimentalReadiumApi::class)
object EpubPreferenceMapper {
    private const val BASE_FONT_SIZE_SP = 16.0

    fun toEpubPreferences(
        settings: ReaderSettings,
        isSystemDark: Boolean,
        isLargeScreenLandscape: Boolean = false,
    ): EpubPreferences {
        val effectiveTheme = settings.effectiveTheme(isSystemDark)
        val (bgHex, textHex) = when (effectiveTheme) {
            ReadingTheme.CUSTOM -> settings.customTheme.backgroundHex to settings.customTheme.bodyTextHex
            else -> effectiveTheme.backgroundHex to effectiveTheme.bodyTextHex
        }

        val readiumTheme = if (effectiveTheme.isDark) Theme.DARK else when (effectiveTheme) {
            ReadingTheme.SEPIA -> Theme.SEPIA
            else -> Theme.LIGHT
        }

        val fontFamily = when {
            settings.fontFamily == ReadingFontFamily.PUBLISHER_DEFAULT && !settings.forceFont -> null
            settings.fontFamily == ReadingFontFamily.PUBLISHER_DEFAULT -> FontFamily("Literata")
            else -> FontFamily(settings.fontFamily.displayName)
        }

        val scroll = settings.layoutMode == LayoutMode.SCROLL
        val spread = when {
            settings.layoutMode == LayoutMode.TWO_PAGE_SPREAD -> Spread.ALWAYS
            settings.layoutMode == LayoutMode.PAGED && isLargeScreenLandscape -> Spread.ALWAYS
            else -> Spread.NEVER
        }
        val columns = if (spread == Spread.ALWAYS) ColumnCount.TWO else ColumnCount.ONE

        val textAlign = when {
            !settings.forceAlignment && settings.publisherStyles -> null
            settings.textAlignment == TextAlignment.JUSTIFY -> TextAlign.JUSTIFY
            else -> TextAlign.START
        }

        val publisherStyles = if (settings.forceFont || settings.forceAlignment || settings.ignorePublisherMargins) {
            false
        } else {
            settings.publisherStyles
        }

        return EpubPreferences(
            backgroundColor = Color(bgHex.toInt()),
            textColor = Color(textHex.toInt()),
            theme = readiumTheme,
            fontFamily = fontFamily,
            fontSize = (settings.fontSizeSp.toDouble() / BASE_FONT_SIZE_SP).coerceIn(0.6, 2.5),
            fontWeight = (settings.fontWeight.toDouble() / 400.0).coerceIn(0.5, 2.0),
            lineHeight = settings.lineHeight.toDouble().coerceIn(1.0, 2.5),
            paragraphSpacing = settings.paragraphSpacing.toDouble().coerceIn(0.0, 2.0),
            paragraphIndent = settings.paragraphIndent.toDouble().coerceIn(0.0, 2.0),
            letterSpacing = settings.letterSpacing.toDouble().coerceIn(0.0, 0.5),
            wordSpacing = settings.wordSpacing.toDouble().coerceIn(0.0, 1.0),
            pageMargins = settings.pageMargins.toDouble().coerceIn(0.25, 3.0),
            hyphens = settings.hyphenation,
            textAlign = textAlign,
            publisherStyles = publisherStyles,
            scroll = scroll,
            spread = spread,
            columnCount = columns,
        )
    }
}
