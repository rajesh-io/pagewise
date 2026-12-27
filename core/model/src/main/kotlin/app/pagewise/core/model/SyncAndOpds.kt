package app.pagewise.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.Normalizer
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID

/**
 * Diacritic-insensitive normalization helper for fast library search.
 */
object TextNormalization {
    private val diacriticsRegex = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val whitespaceRegex = Regex("\\s+")

    fun toSearchKey(input: String): String {
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
        return diacriticsRegex.replace(decomposed, "")
            .lowercase()
            .replace(whitespaceRegex, " ")
            .trim()
    }

    fun matches(candidate: String, query: String): Boolean {
        val normalizedQuery = toSearchKey(query)
        if (normalizedQuery.isEmpty()) return true
        return toSearchKey(candidate).contains(normalizedQuery)
    }
}

@Serializable
data class OpdsCatalog(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val url: String,
    val description: String? = null,
    val username: String? = null,
    val hasCredentials: Boolean = false,
    val isBuiltIn: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null,
) {
    companion object {
        val BUILT_IN_CATALOGS: List<OpdsCatalog> = listOf(
            OpdsCatalog(
                id = "builtin-standard-ebooks",
                name = "Standard Ebooks",
                url = "https://standardebooks.org/feeds/opds",
                description = "Free, carefully formatted public-domain ebooks",
                isBuiltIn = true,
            ),
            OpdsCatalog(
                id = "builtin-project-gutenberg",
                name = "Project Gutenberg",
                url = "https://m.gutenberg.org/ebooks.opds/",
                description = "Over 70,000 free public-domain ebooks",
                isBuiltIn = true,
            ),
        )
    }
}

@Serializable
data class OpdsLink(
    val href: String,
    val title: String? = null,
    val type: String? = null,
    val rel: String? = null,
)

@Serializable
data class OpdsEntry(
    val id: String,
    val title: String,
    val authors: List<String> = emptyList(),
    val summary: String? = null,
    val coverUrl: String? = null,
    val acquisitionUrl: String? = null,
    val acquisitionMimeType: String? = null,
    val navigationUrl: String? = null,
    val language: String? = null,
)

@Serializable
data class OpdsFeed(
    val title: String,
    val url: String,
    val entries: List<OpdsEntry> = emptyList(),
    val navigationLinks: List<OpdsLink> = emptyList(),
    val searchTemplate: String? = null,
    val nextPageUrl: String? = null,
)

@Serializable
enum class SyncProviderType(val label: String) {
    NONE("Local only"),
    WEBDAV("WebDAV"),
    GOOGLE_DRIVE("Google Drive (appData)"),
    KOSYNC("KOReader / KOSync"),
}

@Serializable
data class SyncState(
    val provider: SyncProviderType = SyncProviderType.NONE,
    val lastSyncedAt: Long? = null,
    val isSyncing: Boolean = false,
    val errorMessage: String? = null,
)

@Serializable
data class PositionConflict(
    val bookId: String,
    val localPosition: BookPosition,
    val remotePosition: BookPosition,
    val furthestPosition: BookPosition,
)

/**
 * Single-file backup format containing all user data (metadata, positions, annotations,
 * bookmarks, collections, settings, stats, vocabulary, and OPDS catalog definitions).
 */
@Serializable
data class BackupPayload(
    val formatVersion: Int = CURRENT_VERSION,
    val exportedAt: Long = System.currentTimeMillis(),
    val deviceId: String = "local",
    val books: List<Book> = emptyList(),
    val positions: List<BookPosition> = emptyList(),
    val highlights: List<Highlight> = emptyList(),
    val bookmarks: List<Bookmark> = emptyList(),
    val collections: List<BookCollection> = emptyList(),
    val bookCollectionRefs: Map<String, List<String>> = emptyMap(),
    val sessions: List<ReadingSession> = emptyList(),
    val vocabulary: List<VocabularyEntry> = emptyList(),
    val catalogs: List<OpdsCatalog> = emptyList(),
    val settings: ReaderSettings? = null,
    val bookOverrides: List<BookSettingsOverride> = emptyList(),
) {
    companion object {
        const val CURRENT_VERSION = 1
    }
}

/**
 * Deterministic merge logic for backup restore and multi-device sync:
 * - Positions: last-write-wins, surfacing a [PositionConflict] when another device is ahead.
 * - Highlights & Bookmarks: merge-by-UUID using `updatedAt`, preserving `deletedAt` tombstones.
 */
object SyncMergeEngine {
    data class PositionMergeResult(
        val winner: BookPosition,
        val conflictPrompt: PositionConflict? = null,
    )

    fun mergePosition(local: BookPosition?, remote: BookPosition?): PositionMergeResult? {
        if (local == null) return remote?.let { PositionMergeResult(winner = it) }
        if (remote == null) return PositionMergeResult(winner = local)

        val winner = if (remote.updatedAt > local.updatedAt) remote else local
        val furthest = if (remote.totalProgression >= local.totalProgression) remote else local
        val delta = kotlin.math.abs(remote.totalProgression - local.totalProgression)
        val shouldPromptFurthest = remote.totalProgression > local.totalProgression && delta >= 0.02

        val conflict = if (shouldPromptFurthest && winner.deviceId != furthest.deviceId) {
            PositionConflict(
                bookId = local.bookId,
                localPosition = local,
                remotePosition = remote,
                furthestPosition = furthest,
            )
        } else {
            null
        }
        return PositionMergeResult(winner = winner, conflictPrompt = conflict)
    }

    fun mergeHighlights(local: List<Highlight>, remote: List<Highlight>): List<Highlight> {
        val byId = LinkedHashMap<String, Highlight>()
        for (item in local) {
            byId[item.id] = item
        }
        for (item in remote) {
            val existing = byId[item.id]
            if (existing == null || item.updatedAt > existing.updatedAt) {
                byId[item.id] = item
            } else if (item.updatedAt == existing.updatedAt && item.deletedAt != null && existing.deletedAt == null) {
                // Prefer tombstone on exact timestamp tie so deletes converge safely.
                byId[item.id] = item
            }
        }
        return byId.values.toList()
    }

    fun mergeBookmarks(local: List<Bookmark>, remote: List<Bookmark>): List<Bookmark> {
        val byId = LinkedHashMap<String, Bookmark>()
        for (item in local) {
            byId[item.id] = item
        }
        for (item in remote) {
            val existing = byId[item.id]
            if (existing == null || item.updatedAt > existing.updatedAt) {
                byId[item.id] = item
            } else if (item.updatedAt == existing.updatedAt && item.deletedAt != null && existing.deletedAt == null) {
                byId[item.id] = item
            }
        }
        return byId.values.toList()
    }
}

/**
 * Exports highlights and bookmarks in Markdown (Obsidian/Notion friendly), HTML, JSON, and Plain Text.
 */
object AnnotationExporter {
    private val json = Json { prettyPrint = true; encodeDefaults = true }
    private val isoFormatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME.withZone(ZoneOffset.UTC)

    @Serializable
    private data class ExportBundle(
        val exportedAt: String,
        val bookTitle: String,
        val bookAuthor: String,
        val highlights: List<Highlight>,
        val bookmarks: List<Bookmark>,
    )

    fun export(
        format: AnnotationExportFormat,
        bookTitle: String,
        bookAuthor: String,
        highlights: List<Highlight>,
        bookmarks: List<Bookmark>,
    ): String {
        val activeHighlights = highlights.filter { !it.isDeleted }.sortedBy { it.totalProgression }
        val activeBookmarks = bookmarks.filter { !it.isDeleted }.sortedBy { it.totalProgression }
        return when (format) {
            AnnotationExportFormat.MARKDOWN -> toMarkdown(bookTitle, bookAuthor, activeHighlights, activeBookmarks)
            AnnotationExportFormat.HTML -> toHtml(bookTitle, bookAuthor, activeHighlights, activeBookmarks)
            AnnotationExportFormat.JSON -> json.encodeToString(
                ExportBundle(
                    exportedAt = isoFormatter.format(Instant.now()),
                    bookTitle = bookTitle,
                    bookAuthor = bookAuthor,
                    highlights = activeHighlights,
                    bookmarks = activeBookmarks,
                )
            )
            AnnotationExportFormat.PLAIN_TEXT -> toPlainText(bookTitle, bookAuthor, activeHighlights, activeBookmarks)
        }
    }

    private fun toMarkdown(
        bookTitle: String,
        bookAuthor: String,
        highlights: List<Highlight>,
        bookmarks: List<Bookmark>,
    ): String = buildString {
        appendLine("# $bookTitle")
        appendLine("**Author:** $bookAuthor")
        appendLine()
        if (highlights.isNotEmpty()) {
            appendLine("## Highlights")
            appendLine()
            val grouped = highlights.groupBy { it.chapterTitle ?: "Untitled chapter" }
            for ((chapter, items) in grouped) {
                appendLine("### $chapter")
                appendLine()
                for (h in items) {
                    val date = isoFormatter.format(Instant.ofEpochMilli(h.createdAt)).substring(0, 10)
                    appendLine("> ${h.selectedText.replace("\n", "\n> ")}")
                    appendLine(">")
                    appendLine("> — *${h.color.label} · ${(h.totalProgression * 100).toInt()}% · $date*")
                    if (!h.note.isNullOrBlank()) {
                        appendLine()
                        appendLine("**Note:** ${h.note}")
                    }
                    appendLine()
                }
            }
        }
        if (bookmarks.isNotEmpty()) {
            appendLine("## Bookmarks")
            appendLine()
            for (b in bookmarks) {
                val label = b.label?.takeIf { it.isNotBlank() } ?: (b.chapterTitle ?: "Bookmark")
                appendLine("- **$label** — ${(b.totalProgression * 100).toInt()}%")
            }
        }
    }.trimEnd()

    private fun toHtml(
        bookTitle: String,
        bookAuthor: String,
        highlights: List<Highlight>,
        bookmarks: List<Bookmark>,
    ): String = buildString {
        appendLine("<!doctype html><html><head><meta charset=\"utf-8\">")
        appendLine("<title>${escapeHtml(bookTitle)} — Notes</title></head><body>")
        appendLine("<h1>${escapeHtml(bookTitle)}</h1>")
        appendLine("<p><strong>Author:</strong> ${escapeHtml(bookAuthor)}</p>")
        if (highlights.isNotEmpty()) {
            appendLine("<h2>Highlights</h2>")
            for (h in highlights) {
                appendLine("<article>")
                appendLine("<blockquote>${escapeHtml(h.selectedText)}</blockquote>")
                appendLine("<p><small>${escapeHtml(h.chapterTitle ?: "")} · ${h.color.label} · ${(h.totalProgression * 100).toInt()}%</small></p>")
                if (!h.note.isNullOrBlank()) {
                    appendLine("<p><strong>Note:</strong> ${escapeHtml(h.note)}</p>")
                }
                appendLine("</article>")
            }
        }
        if (bookmarks.isNotEmpty()) {
            appendLine("<h2>Bookmarks</h2><ul>")
            for (b in bookmarks) {
                val label = b.label?.takeIf { it.isNotBlank() } ?: (b.chapterTitle ?: "Bookmark")
                appendLine("<li>${escapeHtml(label)} (${(b.totalProgression * 100).toInt()}%)</li>")
            }
            appendLine("</ul>")
        }
        appendLine("</body></html>")
    }.trimEnd()

    private fun toPlainText(
        bookTitle: String,
        bookAuthor: String,
        highlights: List<Highlight>,
        bookmarks: List<Bookmark>,
    ): String = buildString {
        appendLine(bookTitle)
        appendLine("by $bookAuthor")
        appendLine("=".repeat(minOf(40, bookTitle.length.coerceAtLeast(10))))
        appendLine()
        for (h in highlights) {
            appendLine("[${h.chapterTitle ?: "Chapter"} · ${(h.totalProgression * 100).toInt()}% · ${h.color.label}]")
            appendLine("\"${h.selectedText}\"")
            if (!h.note.isNullOrBlank()) {
                appendLine("Note: ${h.note}")
            }
            appendLine()
        }
        for (b in bookmarks) {
            appendLine("Bookmark: ${b.label ?: b.chapterTitle ?: "Page"} (${(b.totalProgression * 100).toInt()}%)")
        }
    }.trimEnd()

    private fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}

/**
 * Best-effort importers for annotations exported from Calibre, Moon+ Reader, and Librera.
 */
object ExternalAnnotationImporter {
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class CalibreAnnotation(
        val type: String = "highlight",
        val highlighted_text: String? = null,
        val notes: String? = null,
        val spine_name: String? = null,
        val timestamp: String? = null,
        val toc_family_titles: List<String> = emptyList(),
    )

    fun fromCalibreJson(bookId: String, rawJson: String): List<Highlight> {
        val items = json.decodeFromString<List<CalibreAnnotation>>(rawJson)
        return items.mapNotNull { item ->
            val text = item.highlighted_text?.trim().orEmpty()
            if (text.isEmpty()) return@mapNotNull null
            Highlight(
                bookId = bookId,
                locatorJson = """{"href":"${item.spine_name ?: ""}"}""",
                href = item.spine_name ?: "",
                chapterTitle = item.toc_family_titles.lastOrNull(),
                selectedText = text,
                note = item.notes?.takeIf { it.isNotBlank() },
            )
        }
    }

    /**
     * Parses Moon+ Reader `.mrexpt` plain-text export blocks separated by `#`.
     */
    fun fromMoonPlusText(bookId: String, rawText: String): List<Highlight> {
        val blocks = rawText.split(Regex("(?m)^#\\s*$"))
        return blocks.mapNotNull { block ->
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.size < 2) return@mapNotNull null
            val quote = lines.lastOrNull()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            Highlight(
                bookId = bookId,
                locatorJson = """{"href":""}""",
                href = "",
                chapterTitle = lines.firstOrNull(),
                selectedText = quote,
            )
        }
    }
}
