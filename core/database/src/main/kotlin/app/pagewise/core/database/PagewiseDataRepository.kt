package app.pagewise.core.database

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import app.pagewise.core.model.BackupPayload
import app.pagewise.core.model.Book
import app.pagewise.core.model.BookCollection
import app.pagewise.core.model.BookMetadataUpdate
import app.pagewise.core.model.BookPosition
import app.pagewise.core.model.BookSettingsOverride
import app.pagewise.core.model.Bookmark
import app.pagewise.core.model.Highlight
import app.pagewise.core.model.LibraryFilter
import app.pagewise.core.model.OpdsCatalog
import app.pagewise.core.model.ReadingProgressMath
import app.pagewise.core.model.ReadingSession
import app.pagewise.core.model.ReadingStatus
import app.pagewise.core.model.SyncMergeEngine
import app.pagewise.core.model.TextNormalization
import app.pagewise.core.model.VocabularyEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single source of truth for Pagewise library, positions, annotations, stats, and backups.
 */
@Singleton
class PagewiseDataRepository @Inject constructor(
    private val bookDao: BookDao,
    private val positionDao: PositionDao,
    private val annotationDao: AnnotationDao,
    private val collectionDao: CollectionDao,
    private val statsDao: StatsDao,
    private val opdsDao: OpdsDao,
    private val overrideDao: BookOverrideDao,
) {
    // --- Books ---
    fun observeBooks(): Flow<List<Book>> =
        bookDao.observeAllBooks().map { list -> list.map { it.toModel() } }

    fun observePagedBooks(filter: LibraryFilter): Flow<PagingData<Book>> =
        Pager(
            config = PagingConfig(pageSize = 60, prefetchDistance = 20, enablePlaceholders = false),
            pagingSourceFactory = {
                bookDao.pagedBooks(
                    searchKey = TextNormalization.toSearchKey(filter.query),
                    status = filter.status?.name,
                    language = filter.language,
                    fixedLayout = filter.fixedLayoutOnly,
                )
            },
        ).flow.map { paging -> paging.map { it.toModel() } }

    fun observeBook(id: String): Flow<Book?> =
        bookDao.observeBookById(id).map { it?.toModel() }

    suspend fun getBook(id: String): Book? =
        bookDao.getBookById(id)?.toModel()

    fun observeLastReadBook(): Flow<Book?> =
        bookDao.observeLastReadBook().map { it?.toModel() }

    fun observeBookCount(): Flow<Int> = bookDao.observeBookCount()

    suspend fun findDuplicate(contentHash: String, identifier: String?): Book? =
        bookDao.findDuplicate(contentHash, identifier)?.toModel()

    suspend fun saveBook(book: Book) {
        bookDao.upsert(BookEntity.fromModel(book))
    }

    suspend fun updateBookMetadata(bookId: String, update: BookMetadataUpdate) {
        val current = bookDao.getBookById(bookId)?.toModel() ?: return
        val updated = current.copy(
            title = update.title.trim().ifEmpty { current.title },
            sortTitle = update.title.trim().ifEmpty { current.title },
            authors = update.authors.map { it.trim() }.filter { it.isNotEmpty() },
            series = update.series?.trim()?.ifEmpty { null },
            seriesIndex = update.seriesIndex,
            language = update.language?.trim()?.ifEmpty { null },
            description = update.description?.trim()?.ifEmpty { null },
            publisher = update.publisher?.trim()?.ifEmpty { null },
            tags = update.tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
            updatedAt = System.currentTimeMillis(),
        )
        bookDao.upsert(BookEntity.fromModel(updated))
    }

    suspend fun updateBookStatus(bookId: String, status: ReadingStatus) {
        val current = bookDao.getBookById(bookId)?.toModel() ?: return
        val now = System.currentTimeMillis()
        bookDao.upsert(
            BookEntity.fromModel(
                current.copy(
                    status = status,
                    finishedAt = if (status == ReadingStatus.FINISHED) now else null,
                    totalProgression = if (status == ReadingStatus.FINISHED) 1.0 else current.totalProgression,
                    updatedAt = now,
                )
            )
        )
    }

    suspend fun removeBook(bookId: String) {
        bookDao.softDelete(bookId)
    }

    // --- Positions ---
    fun observePosition(bookId: String): Flow<BookPosition?> =
        positionDao.observeLatestPosition(bookId).map { it?.toModel() }

    suspend fun getPosition(bookId: String): BookPosition? =
        positionDao.getLatestPosition(bookId)?.toModel()

    suspend fun savePosition(position: BookPosition) {
        positionDao.upsert(BookPositionEntity.fromModel(position))
        val existingBook = bookDao.getBookById(position.bookId)?.toModel() ?: return
        val newStatus = when {
            ReadingProgressMath.shouldMarkFinished(position.totalProgression) -> ReadingStatus.FINISHED
            position.totalProgression > 0.0 -> ReadingStatus.READING
            else -> existingBook.status
        }
        val finishedAt = if (newStatus == ReadingStatus.FINISHED) {
            existingBook.finishedAt ?: position.updatedAt
        } else {
            null
        }
        bookDao.updateProgress(
            id = position.bookId,
            progression = position.totalProgression.coerceIn(0.0, 1.0),
            chapterTitle = position.chapterTitle ?: existingBook.currentChapterTitle,
            status = newStatus.name,
            openedAt = position.updatedAt,
            finishedAt = finishedAt,
        )
    }

    // --- Highlights & Bookmarks & Vocabulary ---
    fun observeHighlights(bookId: String): Flow<List<Highlight>> =
        annotationDao.observeHighlightsForBook(bookId).map { list -> list.map { it.toModel() } }

    fun observeAllHighlights(): Flow<List<Highlight>> =
        annotationDao.observeAllHighlights().map { list -> list.map { it.toModel() } }

    suspend fun saveHighlight(highlight: Highlight) {
        annotationDao.upsertHighlight(HighlightEntity.fromModel(highlight))
    }

    suspend fun deleteHighlight(id: String) {
        annotationDao.softDeleteHighlight(id)
    }

    fun observeBookmarks(bookId: String): Flow<List<Bookmark>> =
        annotationDao.observeBookmarksForBook(bookId).map { list -> list.map { it.toModel() } }

    fun observeAllBookmarks(): Flow<List<Bookmark>> =
        annotationDao.observeAllBookmarks().map { list -> list.map { it.toModel() } }

    suspend fun saveBookmark(bookmark: Bookmark) {
        annotationDao.upsertBookmark(BookmarkEntity.fromModel(bookmark))
    }

    suspend fun deleteBookmark(id: String) {
        annotationDao.softDeleteBookmark(id)
    }

    fun observeVocabulary(): Flow<List<VocabularyEntry>> =
        annotationDao.observeVocabulary().map { list -> list.map { it.toModel() } }

    suspend fun saveVocabulary(entry: VocabularyEntry) {
        annotationDao.upsertVocabulary(VocabularyEntity.fromModel(entry))
    }

    suspend fun deleteVocabulary(id: String) {
        annotationDao.softDeleteVocabulary(id)
    }

    // --- Collections ---
    fun observeCollections(): Flow<List<BookCollection>> =
        collectionDao.observeCollections().map { list -> list.map { it.toModel() } }

    fun observeCollectionIdsForBook(bookId: String): Flow<List<String>> =
        collectionDao.observeCollectionIdsForBook(bookId)

    suspend fun saveCollection(collection: BookCollection) {
        collectionDao.upsertCollection(CollectionEntity.fromModel(collection))
    }

    suspend fun deleteCollection(id: String) {
        collectionDao.softDeleteCollection(id)
    }

    suspend fun setBookInCollection(bookId: String, collectionId: String, member: Boolean) {
        if (member) {
            collectionDao.addBookToCollection(BookCollectionCrossRef(bookId, collectionId))
        } else {
            collectionDao.removeBookFromCollection(bookId, collectionId)
        }
    }

    // --- Reading Sessions ---
    fun observeAllSessions(): Flow<List<ReadingSession>> =
        statsDao.observeAllSessions().map { list -> list.map { it.toModel() } }

    fun observeSessionsForBook(bookId: String): Flow<List<ReadingSession>> =
        statsDao.observeSessionsForBook(bookId).map { list -> list.map { it.toModel() } }

    fun observeSessionsSince(sinceDayEpoch: Long): Flow<List<ReadingSession>> =
        statsDao.observeSessionsSince(sinceDayEpoch).map { list -> list.map { it.toModel() } }

    suspend fun recordSession(session: ReadingSession) {
        if (session.activeDurationSeconds <= 0L) return
        statsDao.upsertSession(ReadingSessionEntity.fromModel(session))
    }

    // --- OPDS Catalogs ---
    fun observeOpdsCatalogs(): Flow<List<OpdsCatalog>> =
        opdsDao.observeCatalogs().map { list -> list.map { it.toModel() } }

    suspend fun ensureDefaultOpdsCatalogs() {
        val existing = opdsDao.getAllCatalogs().map { it.id }.toSet()
        val missing = OpdsCatalog.BUILT_IN_CATALOGS.filter { it.id !in existing }
        if (missing.isNotEmpty()) {
            opdsDao.upsertCatalogs(missing.map { OpdsCatalogEntity.fromModel(it) })
        }
    }

    suspend fun saveOpdsCatalog(catalog: OpdsCatalog) {
        opdsDao.upsertCatalog(OpdsCatalogEntity.fromModel(catalog))
    }

    suspend fun deleteOpdsCatalog(id: String) {
        opdsDao.softDeleteCatalog(id)
    }

    // --- Per-book Overrides ---
    fun observeBookOverride(bookId: String): Flow<BookSettingsOverride?> =
        overrideDao.observeOverride(bookId).map { it?.toModel() }

    suspend fun getBookOverride(bookId: String): BookSettingsOverride? =
        overrideDao.getOverride(bookId)?.toModel()

    suspend fun saveBookOverride(override: BookSettingsOverride) {
        overrideDao.upsert(BookOverrideEntity.fromModel(override))
    }

    suspend fun clearBookOverride(bookId: String) {
        overrideDao.delete(bookId)
    }

    // --- Backup / Restore ---
    suspend fun buildBackupPayload(settings: app.pagewise.core.model.ReaderSettings?): BackupPayload {
        val refs = collectionDao.getAllRefs()
            .groupBy { it.bookId }
            .mapValues { entry -> entry.value.map { it.collectionId } }

        return BackupPayload(
            books = bookDao.getAllBooksIncludingDeleted().map { it.toModel() },
            positions = positionDao.getAllPositions().map { it.toModel() },
            highlights = annotationDao.getAllHighlightsIncludingDeleted().map { it.toModel() },
            bookmarks = annotationDao.getAllBookmarksIncludingDeleted().map { it.toModel() },
            collections = collectionDao.getAllCollectionsIncludingDeleted().map { it.toModel() },
            bookCollectionRefs = refs,
            sessions = statsDao.getAllSessionsIncludingDeleted().map { it.toModel() },
            vocabulary = annotationDao.getAllVocabulary().map { it.toModel() },
            catalogs = opdsDao.getAllCatalogs().map { it.toModel() },
            settings = settings,
            bookOverrides = overrideDao.getAllOverrides().map { it.toModel() },
        )
    }

    suspend fun restoreFromBackup(payload: BackupPayload) {
        if (payload.books.isNotEmpty()) {
            bookDao.upsertAll(payload.books.map { BookEntity.fromModel(it) })
        }
        val existingPositions = positionDao.getAllPositions().map { it.toModel() }.associateBy { it.bookId }
        val mergedPositions = payload.positions.mapNotNull { remote ->
            SyncMergeEngine.mergePosition(existingPositions[remote.bookId], remote)?.winner
        }
        if (mergedPositions.isNotEmpty()) {
            positionDao.upsertAll(mergedPositions.map { BookPositionEntity.fromModel(it) })
        }
        val mergedHighlights = SyncMergeEngine.mergeHighlights(
            annotationDao.getAllHighlightsIncludingDeleted().map { it.toModel() },
            payload.highlights,
        )
        if (mergedHighlights.isNotEmpty()) {
            annotationDao.upsertHighlights(mergedHighlights.map { HighlightEntity.fromModel(it) })
        }
        val mergedBookmarks = SyncMergeEngine.mergeBookmarks(
            annotationDao.getAllBookmarksIncludingDeleted().map { it.toModel() },
            payload.bookmarks,
        )
        if (mergedBookmarks.isNotEmpty()) {
            annotationDao.upsertBookmarks(mergedBookmarks.map { BookmarkEntity.fromModel(it) })
        }
        if (payload.collections.isNotEmpty()) {
            collectionDao.upsertCollections(payload.collections.map { CollectionEntity.fromModel(it) })
        }
        for ((bookId, colIds) in payload.bookCollectionRefs) {
            for (colId in colIds) {
                collectionDao.addBookToCollection(BookCollectionCrossRef(bookId, colId))
            }
        }
        if (payload.sessions.isNotEmpty()) {
            statsDao.upsertSessions(payload.sessions.map { ReadingSessionEntity.fromModel(it) })
        }
        if (payload.vocabulary.isNotEmpty()) {
            annotationDao.upsertVocabularyAll(payload.vocabulary.map { VocabularyEntity.fromModel(it) })
        }
        if (payload.catalogs.isNotEmpty()) {
            opdsDao.upsertCatalogs(payload.catalogs.map { OpdsCatalogEntity.fromModel(it) })
        }
        if (payload.bookOverrides.isNotEmpty()) {
            overrideDao.upsertAll(payload.bookOverrides.map { BookOverrideEntity.fromModel(it) })
        }
    }
}
