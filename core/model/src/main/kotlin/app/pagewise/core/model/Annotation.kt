package app.pagewise.core.model

import kotlinx.serialization.Serializable
import java.util.UUID

/**
 * Color-blind-safe highlight palette with non-color cues ([label] and [patternHint]).
 */
@Serializable
enum class HighlightColor(
    val label: String,
    val patternHint: String,
) {
    AMBER("Amber", "Solid"),
    TEAL("Teal", "Double underline"),
    CORAL("Coral", "Wavy"),
    SLATE_BLUE("Blue", "Dashed"),
    SAGE("Green", "Dotted"),
}

@Serializable
enum class HighlightStyle {
    HIGHLIGHT,
    UNDERLINE,
}

/**
 * Highlight or underline attached to a Readium Locator range.
 * Uses stable UUID + soft-delete tombstone for backup/sync merges.
 */
@Serializable
data class Highlight(
    val id: String = UUID.randomUUID().toString(),
    val bookId: String,
    val locatorJson: String,
    val href: String,
    val totalProgression: Double = 0.0,
    val chapterTitle: String? = null,
    val selectedText: String,
    val note: String? = null,
    val color: HighlightColor = HighlightColor.AMBER,
    val style: HighlightStyle = HighlightStyle.HIGHLIGHT,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null,
) {
    val isDeleted: Boolean
        get() = deletedAt != null
}

/**
 * Standalone bookmark referencing a Readium Locator.
 */
@Serializable
data class Bookmark(
    val id: String = UUID.randomUUID().toString(),
    val bookId: String,
    val locatorJson: String,
    val href: String,
    val totalProgression: Double = 0.0,
    val chapterTitle: String? = null,
    val label: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null,
) {
    val isDeleted: Boolean
        get() = deletedAt != null
}

@Serializable
enum class AnnotationTypeFilter {
    ALL,
    HIGHLIGHTS,
    NOTES,
    UNDERLINES,
    BOOKMARKS,
}

@Serializable
data class AnnotationFilter(
    val type: AnnotationTypeFilter = AnnotationTypeFilter.ALL,
    val color: HighlightColor? = null,
    val chapterTitle: String? = null,
    val query: String = "",
)

@Serializable
enum class AnnotationExportFormat(val extension: String, val mimeType: String, val label: String) {
    MARKDOWN("md", "text/markdown", "Markdown (Obsidian / Notion)"),
    HTML("html", "text/html", "HTML"),
    JSON("json", "application/json", "JSON"),
    PLAIN_TEXT("txt", "text/plain", "Plain text"),
}

/**
 * Optional vocabulary entry saved from dictionary lookup with its surrounding sentence.
 */
@Serializable
data class VocabularyEntry(
    val id: String = UUID.randomUUID().toString(),
    val bookId: String?,
    val bookTitle: String? = null,
    val word: String,
    val contextSentence: String,
    val definition: String? = null,
    val language: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null,
)
