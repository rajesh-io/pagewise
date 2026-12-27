package app.pagewise.core.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import app.pagewise.core.model.Book
import app.pagewise.core.model.BookCollection
import app.pagewise.core.model.BookPosition
import app.pagewise.core.model.BookSettingsOverride
import app.pagewise.core.model.Bookmark
import app.pagewise.core.model.Highlight
import app.pagewise.core.model.HighlightColor
import app.pagewise.core.model.HighlightStyle
import app.pagewise.core.model.LayoutMode
import app.pagewise.core.model.OpdsCatalog
import app.pagewise.core.model.ReadingFontFamily
import app.pagewise.core.model.ReadingSession
import app.pagewise.core.model.ReadingStatus
import app.pagewise.core.model.ReadingTheme
import app.pagewise.core.model.VocabularyEntry
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val dbJson = Json { ignoreUnknownKeys = true }

@Entity(
    tableName = "books",
    indices = [
        Index(value = ["content_hash"]),
        Index(value = ["identifier"]),
        Index(value = ["status"]),
        Index(value = ["last_opened_at"]),
        Index(value = ["sort_title"]),
        Index(value = ["deleted_at"]),
    ],
)
data class BookEntity(
    @PrimaryKey val id: String,
    val uri: String,
    @ColumnInfo(name = "content_hash") val contentHash: String,
    @ColumnInfo(name = "file_size_bytes") val fileSizeBytes: Long,
    val title: String,
    @ColumnInfo(name = "sort_title") val sortTitle: String,
    @ColumnInfo(name = "authors_json") val authorsJson: String,
    val series: String?,
    @ColumnInfo(name = "series_index") val seriesIndex: Double?,
    val language: String?,
    val description: String?,
    val publisher: String?,
    val isbn: String?,
    val identifier: String?,
    @ColumnInfo(name = "subjects_json") val subjectsJson: String,
    @ColumnInfo(name = "tags_json") val tagsJson: String,
    @ColumnInfo(name = "cover_path") val coverPath: String?,
    val status: String,
    @ColumnInfo(name = "total_progression") val totalProgression: Double,
    @ColumnInfo(name = "current_chapter_title") val currentChapterTitle: String?,
    @ColumnInfo(name = "total_word_count") val totalWordCount: Int?,
    @ColumnInfo(name = "is_fixed_layout") val isFixedLayout: Boolean,
    @ColumnInfo(name = "is_rtl") val isRtl: Boolean,
    @ColumnInfo(name = "added_at") val addedAt: Long,
    @ColumnInfo(name = "last_opened_at") val lastOpenedAt: Long?,
    @ColumnInfo(name = "finished_at") val finishedAt: Long?,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long?,
    @ColumnInfo(name = "search_key") val searchKey: String,
) {
    fun toModel(): Book = Book(
        id = id,
        uri = uri,
        contentHash = contentHash,
        fileSizeBytes = fileSizeBytes,
        title = title,
        sortTitle = sortTitle,
        authors = runCatching { dbJson.decodeFromString<List<String>>(authorsJson) }.getOrDefault(emptyList()),
        series = series,
        seriesIndex = seriesIndex,
        language = language,
        description = description,
        publisher = publisher,
        isbn = isbn,
        identifier = identifier,
        subjects = runCatching { dbJson.decodeFromString<List<String>>(subjectsJson) }.getOrDefault(emptyList()),
        tags = runCatching { dbJson.decodeFromString<List<String>>(tagsJson) }.getOrDefault(emptyList()),
        coverPath = coverPath,
        status = runCatching { ReadingStatus.valueOf(status) }.getOrDefault(ReadingStatus.UNREAD),
        totalProgression = totalProgression,
        currentChapterTitle = currentChapterTitle,
        totalWordCount = totalWordCount,
        isFixedLayout = isFixedLayout,
        isRtl = isRtl,
        addedAt = addedAt,
        lastOpenedAt = lastOpenedAt,
        finishedAt = finishedAt,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
        searchKey = searchKey,
    )

    companion object {
        fun fromModel(book: Book): BookEntity = BookEntity(
            id = book.id,
            uri = book.uri,
            contentHash = book.contentHash,
            fileSizeBytes = book.fileSizeBytes,
            title = book.title,
            sortTitle = book.sortTitle,
            authorsJson = dbJson.encodeToString(book.authors),
            series = book.series,
            seriesIndex = book.seriesIndex,
            language = book.language,
            description = book.description,
            publisher = book.publisher,
            isbn = book.isbn,
            identifier = book.identifier,
            subjectsJson = dbJson.encodeToString(book.subjects),
            tagsJson = dbJson.encodeToString(book.tags),
            coverPath = book.coverPath,
            status = book.status.name,
            totalProgression = book.totalProgression,
            currentChapterTitle = book.currentChapterTitle,
            totalWordCount = book.totalWordCount,
            isFixedLayout = book.isFixedLayout,
            isRtl = book.isRtl,
            addedAt = book.addedAt,
            lastOpenedAt = book.lastOpenedAt,
            finishedAt = book.finishedAt,
            updatedAt = book.updatedAt,
            deletedAt = book.deletedAt,
            searchKey = book.searchKey,
        )
    }
}

@Entity(
    tableName = "book_positions",
    indices = [Index(value = ["book_id"], unique = false), Index(value = ["updated_at"])],
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["book_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class BookPositionEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "book_id") val bookId: String,
    @ColumnInfo(name = "device_id") val deviceId: String,
    @ColumnInfo(name = "locator_json") val locatorJson: String,
    val href: String,
    val progression: Double,
    @ColumnInfo(name = "total_progression") val totalProgression: Double,
    @ColumnInfo(name = "chapter_title") val chapterTitle: String?,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long?,
) {
    fun toModel() = BookPosition(id, bookId, deviceId, locatorJson, href, progression, totalProgression, chapterTitle, updatedAt, deletedAt)
    companion object {
        fun fromModel(p: BookPosition) = BookPositionEntity(p.id, p.bookId, p.deviceId, p.locatorJson, p.href, p.progression, p.totalProgression, p.chapterTitle, p.updatedAt, p.deletedAt)
    }
}

@Entity(
    tableName = "highlights",
    indices = [Index(value = ["book_id"]), Index(value = ["deleted_at"]), Index(value = ["updated_at"])],
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["book_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class HighlightEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "book_id") val bookId: String,
    @ColumnInfo(name = "locator_json") val locatorJson: String,
    val href: String,
    @ColumnInfo(name = "total_progression") val totalProgression: Double,
    @ColumnInfo(name = "chapter_title") val chapterTitle: String?,
    @ColumnInfo(name = "selected_text") val selectedText: String,
    val note: String?,
    val color: String,
    val style: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long?,
) {
    fun toModel() = Highlight(
        id = id,
        bookId = bookId,
        locatorJson = locatorJson,
        href = href,
        totalProgression = totalProgression,
        chapterTitle = chapterTitle,
        selectedText = selectedText,
        note = note,
        color = runCatching { HighlightColor.valueOf(color) }.getOrDefault(HighlightColor.AMBER),
        style = runCatching { HighlightStyle.valueOf(style) }.getOrDefault(HighlightStyle.HIGHLIGHT),
        createdAt = createdAt,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
    )

    companion object {
        fun fromModel(h: Highlight) = HighlightEntity(
            h.id, h.bookId, h.locatorJson, h.href, h.totalProgression, h.chapterTitle,
            h.selectedText, h.note, h.color.name, h.style.name, h.createdAt, h.updatedAt, h.deletedAt,
        )
    }
}

@Entity(
    tableName = "bookmarks",
    indices = [Index(value = ["book_id"]), Index(value = ["deleted_at"])],
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["book_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class BookmarkEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "book_id") val bookId: String,
    @ColumnInfo(name = "locator_json") val locatorJson: String,
    val href: String,
    @ColumnInfo(name = "total_progression") val totalProgression: Double,
    @ColumnInfo(name = "chapter_title") val chapterTitle: String?,
    val label: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long?,
) {
    fun toModel() = Bookmark(id, bookId, locatorJson, href, totalProgression, chapterTitle, label, createdAt, updatedAt, deletedAt)
    companion object {
        fun fromModel(b: Bookmark) = BookmarkEntity(b.id, b.bookId, b.locatorJson, b.href, b.totalProgression, b.chapterTitle, b.label, b.createdAt, b.updatedAt, b.deletedAt)
    }
}

@Entity(tableName = "collections")
data class CollectionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String?,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long?,
) {
    fun toModel() = BookCollection(id, name, description, sortOrder, createdAt, updatedAt, deletedAt)
    companion object {
        fun fromModel(c: BookCollection) = CollectionEntity(c.id, c.name, c.description, c.sortOrder, c.createdAt, c.updatedAt, c.deletedAt)
    }
}

@Entity(
    tableName = "book_collection_refs",
    primaryKeys = ["book_id", "collection_id"],
    indices = [Index(value = ["collection_id"])],
)
data class BookCollectionCrossRef(
    @ColumnInfo(name = "book_id") val bookId: String,
    @ColumnInfo(name = "collection_id") val collectionId: String,
)

@Entity(
    tableName = "reading_sessions",
    indices = [Index(value = ["book_id"]), Index(value = ["day_epoch"])],
)
data class ReadingSessionEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "book_id") val bookId: String,
    @ColumnInfo(name = "started_at") val startedAt: Long,
    @ColumnInfo(name = "ended_at") val endedAt: Long,
    @ColumnInfo(name = "active_duration_seconds") val activeDurationSeconds: Long,
    @ColumnInfo(name = "start_progression") val startProgression: Double,
    @ColumnInfo(name = "end_progression") val endProgression: Double,
    @ColumnInfo(name = "words_read_estimate") val wordsReadEstimate: Int,
    @ColumnInfo(name = "day_epoch") val dayEpoch: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long?,
) {
    fun toModel() = ReadingSession(id, bookId, startedAt, endedAt, activeDurationSeconds, startProgression, endProgression, wordsReadEstimate, dayEpoch, updatedAt, deletedAt)
    companion object {
        fun fromModel(s: ReadingSession) = ReadingSessionEntity(s.id, s.bookId, s.startedAt, s.endedAt, s.activeDurationSeconds, s.startProgression, s.endProgression, s.wordsReadEstimate, s.dayEpoch, s.updatedAt, s.deletedAt)
    }
}

@Entity(tableName = "vocabulary")
data class VocabularyEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "book_id") val bookId: String?,
    @ColumnInfo(name = "book_title") val bookTitle: String?,
    val word: String,
    @ColumnInfo(name = "context_sentence") val contextSentence: String,
    val definition: String?,
    val language: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long?,
) {
    fun toModel() = VocabularyEntry(id, bookId, bookTitle, word, contextSentence, definition, language, createdAt, updatedAt, deletedAt)
    companion object {
        fun fromModel(v: VocabularyEntry) = VocabularyEntity(v.id, v.bookId, v.bookTitle, v.word, v.contextSentence, v.definition, v.language, v.createdAt, v.updatedAt, v.deletedAt)
    }
}

@Entity(tableName = "opds_catalogs")
data class OpdsCatalogEntity(
    @PrimaryKey val id: String,
    val name: String,
    val url: String,
    val description: String?,
    val username: String?,
    @ColumnInfo(name = "has_credentials") val hasCredentials: Boolean,
    @ColumnInfo(name = "is_built_in") val isBuiltIn: Boolean,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long?,
) {
    fun toModel() = OpdsCatalog(id, name, url, description, username, hasCredentials, isBuiltIn, createdAt, updatedAt, deletedAt)
    companion object {
        fun fromModel(c: OpdsCatalog) = OpdsCatalogEntity(c.id, c.name, c.url, c.description, c.username, c.hasCredentials, c.isBuiltIn, c.createdAt, c.updatedAt, c.deletedAt)
    }
}

@Entity(tableName = "book_overrides")
data class BookOverrideEntity(
    @PrimaryKey @ColumnInfo(name = "book_id") val bookId: String,
    val theme: String?,
    @ColumnInfo(name = "layout_mode") val layoutMode: String?,
    @ColumnInfo(name = "font_size_sp") val fontSizeSp: Float?,
    @ColumnInfo(name = "font_family") val fontFamily: String?,
    @ColumnInfo(name = "publisher_styles") val publisherStyles: Boolean?,
    @ColumnInfo(name = "enable_javascript") val enableJavaScript: Boolean?,
    @ColumnInfo(name = "custom_css") val customCss: String?,
) {
    fun toModel() = BookSettingsOverride(
        bookId = bookId,
        theme = theme?.let { runCatching { ReadingTheme.valueOf(it) }.getOrNull() },
        layoutMode = layoutMode?.let { runCatching { LayoutMode.valueOf(it) }.getOrNull() },
        fontSizeSp = fontSizeSp,
        fontFamily = fontFamily?.let { runCatching { ReadingFontFamily.valueOf(it) }.getOrNull() },
        publisherStyles = publisherStyles,
        enableJavaScript = enableJavaScript,
        customCss = customCss,
    )

    companion object {
        fun fromModel(o: BookSettingsOverride) = BookOverrideEntity(
            o.bookId, o.theme?.name, o.layoutMode?.name, o.fontSizeSp, o.fontFamily?.name,
            o.publisherStyles, o.enableJavaScript, o.customCss,
        )
    }
}
