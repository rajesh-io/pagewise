package app.pagewise.core.model

import kotlinx.serialization.Serializable
import java.util.UUID

/**
 * Reading progress lifecycle status for a book in the library.
 * Auto-transitions to [FINISHED] at ~98% progression unless overridden manually.
 */
@Serializable
enum class ReadingStatus {
    UNREAD,
    READING,
    FINISHED,
}

/**
 * Core library entity. All user-data fields are keyed by stable UUID and support
 * soft-delete tombstones so backup and multi-device sync merge cleanly.
 */
@Serializable
data class Book(
    val id: String = UUID.randomUUID().toString(),
    val uri: String,
    val contentHash: String,
    val fileSizeBytes: Long = 0L,
    val title: String,
    val sortTitle: String = title,
    val authors: List<String> = emptyList(),
    val series: String? = null,
    val seriesIndex: Double? = null,
    val language: String? = null,
    val description: String? = null,
    val publisher: String? = null,
    val isbn: String? = null,
    val identifier: String? = null,
    val subjects: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val coverPath: String? = null,
    val status: ReadingStatus = ReadingStatus.UNREAD,
    val totalProgression: Double = 0.0,
    val currentChapterTitle: String? = null,
    val totalWordCount: Int? = null,
    val isFixedLayout: Boolean = false,
    val isRtl: Boolean = false,
    val addedAt: Long = System.currentTimeMillis(),
    val lastOpenedAt: Long? = null,
    val finishedAt: Long? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null,
    val searchKey: String = TextNormalization.toSearchKey(
        buildString {
            append(title)
            append(' ')
            append(authors.joinToString(" "))
            if (series != null) {
                append(' ')
                append(series)
            }
            if (tags.isNotEmpty()) {
                append(' ')
                append(tags.joinToString(" "))
            }
        }
    ),
) {
    val displayAuthor: String
        get() = authors.joinToString(", ").ifBlank { "Unknown author" }

    val progressPercent: Int
        get() = (totalProgression.coerceIn(0.0, 1.0) * 100.0).toInt()

    val isDeleted: Boolean
        get() = deletedAt != null

    val isNearlyFinished: Boolean
        get() = totalProgression >= FINISHED_THRESHOLD

    companion object {
        const val FINISHED_THRESHOLD = 0.98
    }
}

/**
 * Editable local metadata override. The original EPUB file is never mutated.
 */
@Serializable
data class BookMetadataUpdate(
    val title: String,
    val authors: List<String>,
    val series: String? = null,
    val seriesIndex: Double? = null,
    val language: String? = null,
    val description: String? = null,
    val publisher: String? = null,
    val tags: List<String> = emptyList(),
)

/**
 * Stored reading position represented as a serialized Readium Locator JSON string
 * (href + progression + position + text snippet). Never stores raw page numbers.
 */
@Serializable
data class BookPosition(
    val id: String = UUID.randomUUID().toString(),
    val bookId: String,
    val deviceId: String = "local",
    val locatorJson: String,
    val href: String,
    val progression: Double = 0.0,
    val totalProgression: Double = 0.0,
    val chapterTitle: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null,
)

@Serializable
enum class LibrarySort {
    RECENT,
    TITLE,
    AUTHOR,
    SERIES,
    DATE_ADDED,
    PROGRESS,
}

@Serializable
enum class LibraryViewMode {
    GRID,
    LIST,
}

@Serializable
data class LibraryFilter(
    val query: String = "",
    val status: ReadingStatus? = null,
    val language: String? = null,
    val tag: String? = null,
    val collectionId: String? = null,
    val fixedLayoutOnly: Boolean? = null,
    val sort: LibrarySort = LibrarySort.RECENT,
    val ascending: Boolean = false,
)

@Serializable
enum class DuplicateResolution {
    SKIP,
    MERGE_METADATA,
    KEEP_BOTH,
}

/**
 * Typed publication errors mapped to calm, plain-language user messages.
 */
sealed class PublicationError(
    val userMessage: String,
    val technicalDetail: String,
) {
    class UnsupportedFormat(detail: String) : PublicationError(
        userMessage = "This file format isn't supported yet. Pagewise focuses on EPUB books.",
        technicalDetail = detail,
    )

    class ProtectedDrm(detail: String) : PublicationError(
        userMessage = "This book is protected by DRM and can't be opened without a supported license.",
        technicalDetail = detail,
    )

    class CorruptFile(detail: String) : PublicationError(
        userMessage = "This EPUB appears damaged or malformed and couldn't be opened.",
        technicalDetail = detail,
    )

    class MissingFile(detail: String) : PublicationError(
        userMessage = "The book file couldn't be found. It may have been moved or deleted.",
        technicalDetail = detail,
    )

    class PermissionDenied(detail: String) : PublicationError(
        userMessage = "Access to this file or folder was denied. Please grant permission again.",
        technicalDetail = detail,
    )

    class SecurityBlocked(detail: String) : PublicationError(
        userMessage = "This file was blocked for safety because it exceeded archive limits or used unsafe paths.",
        technicalDetail = detail,
    )

    class LowStorage(detail: String) : PublicationError(
        userMessage = "Not enough storage space to import this book.",
        technicalDetail = detail,
    )

    class Unexpected(detail: String) : PublicationError(
        userMessage = "Something went wrong while opening this book.",
        technicalDetail = detail,
    )
}

/**
 * Estimated remaining reading time based on the reader's measured reading speed.
 */
@Serializable
data class TimeLeftEstimate(
    val chapterMinutesLeft: Int,
    val bookMinutesLeft: Int,
    val pagesLeftInChapter: Int,
    val wordsPerMinuteUsed: Int,
)

object ReadingProgressMath {
    const val DEFAULT_WORDS_PER_MINUTE = 240
    const val DEFAULT_WORDS_PER_PAGE = 275
    const val DEFAULT_BOOK_WORDS = 75_000

    fun estimateTimeLeft(
        totalProgression: Double,
        chapterProgression: Double,
        totalWordCount: Int?,
        chapterWordCount: Int? = null,
        wordsPerMinute: Int = DEFAULT_WORDS_PER_MINUTE,
        totalChapters: Int = 12,
    ): TimeLeftEstimate {
        val safeWpm = wordsPerMinute.coerceIn(60, 1200)
        val clampedTotal = totalProgression.coerceIn(0.0, 1.0)
        val clampedChapter = chapterProgression.coerceIn(0.0, 1.0)
        val effectiveBookWords = (totalWordCount ?: DEFAULT_BOOK_WORDS).coerceAtLeast(100)
        val effectiveChapterWords = (chapterWordCount ?: (effectiveBookWords / totalChapters.coerceAtLeast(1)))
            .coerceAtLeast(50)

        val remainingBookWords = (effectiveBookWords * (1.0 - clampedTotal)).coerceAtLeast(0.0)
        val remainingChapterWords = (effectiveChapterWords * (1.0 - clampedChapter)).coerceAtLeast(0.0)

        val bookMinutes = kotlin.math.ceil(remainingBookWords / safeWpm).toInt()
        val chapterMinutes = kotlin.math.ceil(remainingChapterWords / safeWpm).toInt()
        val pagesLeft = kotlin.math.ceil(remainingChapterWords / DEFAULT_WORDS_PER_PAGE).toInt()

        return TimeLeftEstimate(
            chapterMinutesLeft = chapterMinutes,
            bookMinutesLeft = bookMinutes,
            pagesLeftInChapter = pagesLeft,
            wordsPerMinuteUsed = safeWpm,
        )
    }

    fun formatDurationMinutes(minutes: Int): String = when {
        minutes <= 0 -> "< 1m"
        minutes < 60 -> "${minutes}m"
        minutes % 60 == 0 -> "${minutes / 60}h"
        else -> "${minutes / 60}h ${minutes % 60}m"
    }

    fun shouldMarkFinished(totalProgression: Double): Boolean =
        totalProgression >= Book.FINISHED_THRESHOLD
}
