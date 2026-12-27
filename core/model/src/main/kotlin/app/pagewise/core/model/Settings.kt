package app.pagewise.core.model

import kotlinx.serialization.Serializable
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Reading surface themes defined in the Pagewise design spec.
 * Paper and Night target >= 7:1 contrast; every other theme targets >= 4.5:1.
 */
@Serializable
enum class ReadingTheme(
    val displayName: String,
    val backgroundHex: Long,
    val bodyTextHex: Long,
    val linkHex: Long,
    val secondaryTextHex: Long,
    val highlightHexMap: Map<HighlightColor, Long>,
    val isDark: Boolean,
) {
    PAPER(
        displayName = "Paper",
        backgroundHex = 0xFFFBF8F3,
        bodyTextHex = 0xFF1F1B16,
        linkHex = 0xFF1D4F7A,
        secondaryTextHex = 0xFF5A5248,
        highlightHexMap = mapOf(
            HighlightColor.AMBER to 0x66F2C94C,
            HighlightColor.TEAL to 0x552E9EA6,
            HighlightColor.CORAL to 0x55E07A5F,
            HighlightColor.SLATE_BLUE to 0x554E79A7,
            HighlightColor.SAGE to 0x556D9B6E,
        ),
        isDark = false,
    ),
    SEPIA(
        displayName = "Sepia",
        backgroundHex = 0xFFF2E8D5,
        bodyTextHex = 0xFF3B2F20,
        linkHex = 0xFF6B3F1E,
        secondaryTextHex = 0xFF5C4B36,
        highlightHexMap = mapOf(
            HighlightColor.AMBER to 0x66D9A520,
            HighlightColor.TEAL to 0x552B7A78,
            HighlightColor.CORAL to 0x55C85A3F,
            HighlightColor.SLATE_BLUE to 0x553B5E82,
            HighlightColor.SAGE to 0x55527A54,
        ),
        isDark = false,
    ),
    GRAY(
        displayName = "Gray",
        backgroundHex = 0xFFE6E4E0,
        bodyTextHex = 0xFF222222,
        linkHex = 0xFF1A4E73,
        secondaryTextHex = 0xFF4E4C49,
        highlightHexMap = mapOf(
            HighlightColor.AMBER to 0x66E0B42A,
            HighlightColor.TEAL to 0x55238A92,
            HighlightColor.CORAL to 0x55CC664D,
            HighlightColor.SLATE_BLUE to 0x553B6B9B,
            HighlightColor.SAGE to 0x55538255,
        ),
        isDark = false,
    ),
    NIGHT(
        displayName = "Night",
        backgroundHex = 0xFF1A1917,
        bodyTextHex = 0xFFE4DFD6,
        linkHex = 0xFF8AB9E6,
        secondaryTextHex = 0xFFADA69A,
        highlightHexMap = mapOf(
            HighlightColor.AMBER to 0x55D4A73C,
            HighlightColor.TEAL to 0x553FA8AF,
            HighlightColor.CORAL to 0x55D67B63,
            HighlightColor.SLATE_BLUE to 0x556495C9,
            HighlightColor.SAGE to 0x5573A876,
        ),
        isDark = true,
    ),
    BLACK(
        displayName = "Black",
        backgroundHex = 0xFF000000,
        bodyTextHex = 0xFFCFC9BF,
        linkHex = 0xFF86B4E0,
        secondaryTextHex = 0xFF9E988E,
        highlightHexMap = mapOf(
            HighlightColor.AMBER to 0x55C79B30,
            HighlightColor.TEAL to 0x5537949B,
            HighlightColor.CORAL to 0x55C96D56,
            HighlightColor.SLATE_BLUE to 0x555C8BBF,
            HighlightColor.SAGE to 0x5569996C,
        ),
        isDark = true,
    ),
    HIGH_CONTRAST(
        displayName = "High Contrast",
        backgroundHex = 0xFFFFFFFF,
        bodyTextHex = 0xFF000000,
        linkHex = 0xFF0038A8,
        secondaryTextHex = 0xFF2B2B2B,
        highlightHexMap = mapOf(
            HighlightColor.AMBER to 0x80FFEA00,
            HighlightColor.TEAL to 0x7000BCD4,
            HighlightColor.CORAL to 0x70FF7043,
            HighlightColor.SLATE_BLUE to 0x70448AFF,
            HighlightColor.SAGE to 0x7066BB6A,
        ),
        isDark = false,
    ),
    CUSTOM(
        displayName = "Custom",
        backgroundHex = 0xFFFBF8F3,
        bodyTextHex = 0xFF1F1B16,
        linkHex = 0xFF1D4F7A,
        secondaryTextHex = 0xFF5A5248,
        highlightHexMap = PAPER.highlightHexMap,
        isDark = false,
    ),
}

@Serializable
data class CustomThemeColors(
    val backgroundHex: Long = 0xFFFBF8F3,
    val bodyTextHex: Long = 0xFF1F1B16,
    val linkHex: Long = 0xFF1D4F7A,
)

/**
 * Pure Kotlin WCAG 2.2 contrast ratio utilities so unit tests verify every theme.
 */
object ContrastUtils {
    fun relativeLuminance(argb: Long): Double {
        val r = ((argb shr 16) and 0xFF) / 255.0
        val g = ((argb shr 8) and 0xFF) / 255.0
        val b = (argb and 0xFF) / 255.0

        fun linearize(c: Double): Double =
            if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)

        return 0.2126 * linearize(r) + 0.7152 * linearize(g) + 0.0722 * linearize(b)
    }

    fun contrastRatio(foregroundArgb: Long, backgroundArgb: Long): Double {
        val l1 = relativeLuminance(foregroundArgb)
        val l2 = relativeLuminance(backgroundArgb)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }
}

@Serializable
enum class ReadingFontFamily(val displayName: String, val cssFamily: String, val isDyslexiaFriendly: Boolean = false) {
    LITERATA("Literata", "Literata, Georgia, serif"),
    SOURCE_SERIF_4("Source Serif 4", "'Source Serif 4', Georgia, serif"),
    EB_GARAMOND("EB Garamond", "'EB Garamond', Georgia, serif"),
    ATKINSON_HYPERLEGIBLE("Atkinson Hyperlegible", "'Atkinson Hyperlegible', sans-serif", isDyslexiaFriendly = true),
    LEXEND("Lexend", "Lexend, sans-serif", isDyslexiaFriendly = true),
    OPEN_DYSLEXIC("OpenDyslexic", "OpenDyslexic, sans-serif", isDyslexiaFriendly = true),
    PUBLISHER_DEFAULT("Publisher Default", "inherit"),
}

@Serializable
enum class LayoutMode(val label: String) {
    PAGED("Paged"),
    SCROLL("Scroll"),
    TWO_PAGE_SPREAD("Two-page"),
}

@Serializable
enum class PageTurnAnimation(val label: String) {
    SLIDE("Slide"),
    CURL("Curl"),
    FADE("Fade"),
    NONE("None (E-ink)"),
}

@Serializable
enum class TextAlignment(val label: String) {
    START("Left"),
    JUSTIFY("Justify"),
}

@Serializable
enum class OrientationLock(val label: String) {
    SYSTEM("System"),
    PORTRAIT("Portrait"),
    LANDSCAPE("Landscape"),
}

@Serializable
enum class TapZoneAction {
    PREVIOUS_PAGE,
    NEXT_PAGE,
    TOGGLE_CHROME,
    NONE,
}

@Serializable
data class TapZoneConfig(
    val leftAction: TapZoneAction = TapZoneAction.PREVIOUS_PAGE,
    val centerAction: TapZoneAction = TapZoneAction.TOGGLE_CHROME,
    val rightAction: TapZoneAction = TapZoneAction.NEXT_PAGE,
    val inverted: Boolean = false,
) {
    fun resolveLeft(): TapZoneAction = if (inverted) rightAction else leftAction
    fun resolveRight(): TapZoneAction = if (inverted) leftAction else rightAction
}

@Serializable
enum class SleepTimerOption(val label: String, val minutes: Int?) {
    OFF("Off", null),
    MIN_15("15 minutes", 15),
    MIN_30("30 minutes", 30),
    MIN_60("60 minutes", 60),
    END_OF_CHAPTER("End of chapter", null),
}

@Serializable
data class PronunciationRule(
    val id: String,
    val language: String,
    val pattern: String,
    val replacement: String,
)

@Serializable
data class ReaderSettings(
    // Appearance & typography
    val theme: ReadingTheme = ReadingTheme.PAPER,
    val customTheme: CustomThemeColors = CustomThemeColors(),
    val followSystemDarkMode: Boolean = true,
    val useDynamicColorForChrome: Boolean = false,
    val fontFamily: ReadingFontFamily = ReadingFontFamily.LITERATA,
    val customFontPath: String? = null,
    val fontSizeSp: Float = 18f,
    val fontWeight: Int = 400,
    val lineHeight: Float = 1.45f,
    val paragraphSpacing: Float = 0.5f,
    val paragraphIndent: Float = 1.0f,
    val letterSpacing: Float = 0.0f,
    val wordSpacing: Float = 0.0f,
    val pageMargins: Float = 1.0f,
    val textAlignment: TextAlignment = TextAlignment.START,
    val hyphenation: Boolean = true,
    val publisherStyles: Boolean = true,
    val forceFont: Boolean = false,
    val forceAlignment: Boolean = false,
    val ignorePublisherMargins: Boolean = false,
    val bionicReading: Boolean = false,

    // Layout & reading behavior
    val layoutMode: LayoutMode = LayoutMode.PAGED,
    val pageTurnAnimation: PageTurnAnimation = PageTurnAnimation.SLIDE,
    val tapZones: TapZoneConfig = TapZoneConfig(),
    val volumeKeysTurnPages: Boolean = true,
    val hardwareKeyboardEnabled: Boolean = true,
    val keepScreenOn: Boolean = true,
    val orientationLock: OrientationLock = OrientationLock.SYSTEM,
    val immersiveMode: Boolean = true,
    val showReaderStatusInfo: Boolean = true,
    val edgeBrightnessSwipe: Boolean = true,
    val warmFilterStrength: Float = 0.0f,
    val warmFilterScheduled: Boolean = false,
    val hapticsEnabled: Boolean = true,

    // Accessibility & e-ink
    val reduceMotion: Boolean = false,
    val einkMode: Boolean = false,
    val einkFullRefreshOnChapter: Boolean = false,

    // Library & app chrome
    val libraryGridColumns: Int = 3,
    val libraryViewMode: LibraryViewMode = LibraryViewMode.GRID,
    val onboardingCompleted: Boolean = false,

    // Privacy, security & advanced
    val enableJavaScriptInBooksDefault: Boolean = false,
    val allowRemoteResources: Boolean = false,
    val statsEnabled: Boolean = true,
    val appLockEnabled: Boolean = false,
    val crashLogOptIn: Boolean = false,
    val readingGoal: ReadingGoal = ReadingGoal(),

    // Read aloud
    val ttsSpeed: Float = 1.0f,
    val ttsPitch: Float = 1.0f,
    val ttsVoiceName: String? = null,
    val pronunciationRules: List<PronunciationRule> = emptyList(),

    // Annotations
    val defaultHighlightColor: HighlightColor = HighlightColor.AMBER,
    val defaultExportFormat: AnnotationExportFormat = AnnotationExportFormat.MARKDOWN,

    // Dictionary & translation
    val preferredDictionaryPackage: String? = null,
    val webLookupSource: String = "Wikipedia",
) {
    /**
     * Effective animation respecting Reduce Motion and E-ink mode.
     */
    val effectivePageTurnAnimation: PageTurnAnimation
        get() = if (einkMode || reduceMotion) PageTurnAnimation.NONE else pageTurnAnimation

    /**
     * Effective theme honoring E-ink high-contrast black-and-white override and system dark mode.
     */
    fun effectiveTheme(isSystemDark: Boolean): ReadingTheme = when {
        einkMode -> ReadingTheme.HIGH_CONTRAST
        followSystemDarkMode && isSystemDark && !theme.isDark -> ReadingTheme.NIGHT
        else -> theme
    }
}

/**
 * Per-book override values; null fields fall back to global [ReaderSettings].
 */
@Serializable
data class BookSettingsOverride(
    val bookId: String,
    val theme: ReadingTheme? = null,
    val layoutMode: LayoutMode? = null,
    val fontSizeSp: Float? = null,
    val fontFamily: ReadingFontFamily? = null,
    val publisherStyles: Boolean? = null,
    val enableJavaScript: Boolean? = null,
    val customCss: String? = null,
)

fun ReaderSettings.applyOverride(override: BookSettingsOverride?): ReaderSettings {
    if (override == null) return this
    return copy(
        theme = override.theme ?: theme,
        layoutMode = override.layoutMode ?: layoutMode,
        fontSizeSp = override.fontSizeSp ?: fontSizeSp,
        fontFamily = override.fontFamily ?: fontFamily,
        publisherStyles = override.publisherStyles ?: publisherStyles,
        enableJavaScriptInBooksDefault = override.enableJavaScript ?: enableJavaScriptInBooksDefault,
    )
}
