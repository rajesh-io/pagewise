package app.pagewise.core.database

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Query("SELECT * FROM books WHERE deleted_at IS NULL ORDER BY COALESCE(last_opened_at, added_at) DESC")
    fun observeAllBooks(): Flow<List<BookEntity>>

    @Query(
        """
        SELECT * FROM books
        WHERE deleted_at IS NULL
          AND (:status IS NULL OR status = :status)
          AND (:language IS NULL OR language = :language)
          AND (:fixedLayout IS NULL OR is_fixed_layout = :fixedLayout)
          AND (:searchKey = '' OR search_key LIKE '%' || :searchKey || '%')
        ORDER BY COALESCE(last_opened_at, added_at) DESC
        """
    )
    fun pagedBooks(
        searchKey: String,
        status: String?,
        language: String?,
        fixedLayout: Boolean?,
    ): PagingSource<Int, BookEntity>

    @Query("SELECT * FROM books WHERE id = :id AND deleted_at IS NULL LIMIT 1")
    fun observeBookById(id: String): Flow<BookEntity?>

    @Query("SELECT * FROM books WHERE id = :id LIMIT 1")
    suspend fun getBookById(id: String): BookEntity?

    @Query("SELECT * FROM books WHERE deleted_at IS NULL")
    suspend fun getAllActiveBooks(): List<BookEntity>

    @Query("SELECT * FROM books")
    suspend fun getAllBooksIncludingDeleted(): List<BookEntity>

    @Query("SELECT * FROM books WHERE (content_hash = :hash OR (identifier IS NOT NULL AND identifier = :identifier)) AND deleted_at IS NULL LIMIT 1")
    suspend fun findDuplicate(hash: String, identifier: String?): BookEntity?

    @Query("SELECT * FROM books WHERE deleted_at IS NULL AND last_opened_at IS NOT NULL ORDER BY last_opened_at DESC LIMIT 1")
    fun observeLastReadBook(): Flow<BookEntity?>

    @Query("SELECT COUNT(*) FROM books WHERE deleted_at IS NULL")
    fun observeBookCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(book: BookEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(books: List<BookEntity>)

    @Update
    suspend fun update(book: BookEntity)

    @Query("UPDATE books SET deleted_at = :timestamp, updated_at = :timestamp WHERE id = :id")
    suspend fun softDelete(id: String, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE books SET total_progression = :progression, current_chapter_title = :chapterTitle, status = :status, last_opened_at = :openedAt, finished_at = :finishedAt, updated_at = :openedAt WHERE id = :id")
    suspend fun updateProgress(
        id: String,
        progression: Double,
        chapterTitle: String?,
        status: String,
        openedAt: Long,
        finishedAt: Long?,
    )
}

@Dao
interface PositionDao {
    @Query("SELECT * FROM book_positions WHERE book_id = :bookId AND deleted_at IS NULL ORDER BY updated_at DESC LIMIT 1")
    fun observeLatestPosition(bookId: String): Flow<BookPositionEntity?>

    @Query("SELECT * FROM book_positions WHERE book_id = :bookId AND deleted_at IS NULL ORDER BY updated_at DESC LIMIT 1")
    suspend fun getLatestPosition(bookId: String): BookPositionEntity?

    @Query("SELECT * FROM book_positions")
    suspend fun getAllPositions(): List<BookPositionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(position: BookPositionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(positions: List<BookPositionEntity>)
}

@Dao
interface AnnotationDao {
    @Query("SELECT * FROM highlights WHERE book_id = :bookId AND deleted_at IS NULL ORDER BY total_progression ASC, created_at ASC")
    fun observeHighlightsForBook(bookId: String): Flow<List<HighlightEntity>>

    @Query("SELECT * FROM highlights WHERE deleted_at IS NULL ORDER BY updated_at DESC")
    fun observeAllHighlights(): Flow<List<HighlightEntity>>

    @Query("SELECT * FROM highlights")
    suspend fun getAllHighlightsIncludingDeleted(): List<HighlightEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHighlight(highlight: HighlightEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHighlights(highlights: List<HighlightEntity>)

    @Query("UPDATE highlights SET deleted_at = :timestamp, updated_at = :timestamp WHERE id = :id")
    suspend fun softDeleteHighlight(id: String, timestamp: Long = System.currentTimeMillis())

    @Query("SELECT * FROM bookmarks WHERE book_id = :bookId AND deleted_at IS NULL ORDER BY total_progression ASC, created_at ASC")
    fun observeBookmarksForBook(bookId: String): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE deleted_at IS NULL ORDER BY updated_at DESC")
    fun observeAllBookmarks(): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks")
    suspend fun getAllBookmarksIncludingDeleted(): List<BookmarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBookmark(bookmark: BookmarkEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBookmarks(bookmarks: List<BookmarkEntity>)

    @Query("UPDATE bookmarks SET deleted_at = :timestamp, updated_at = :timestamp WHERE id = :id")
    suspend fun softDeleteBookmark(id: String, timestamp: Long = System.currentTimeMillis())

    @Query("SELECT * FROM vocabulary WHERE deleted_at IS NULL ORDER BY created_at DESC")
    fun observeVocabulary(): Flow<List<VocabularyEntity>>

    @Query("SELECT * FROM vocabulary")
    suspend fun getAllVocabulary(): List<VocabularyEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVocabulary(entry: VocabularyEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVocabularyAll(entries: List<VocabularyEntity>)

    @Query("UPDATE vocabulary SET deleted_at = :timestamp, updated_at = :timestamp WHERE id = :id")
    suspend fun softDeleteVocabulary(id: String, timestamp: Long = System.currentTimeMillis())
}

@Dao
interface CollectionDao {
    @Query("SELECT * FROM collections WHERE deleted_at IS NULL ORDER BY sort_order ASC, name ASC")
    fun observeCollections(): Flow<List<CollectionEntity>>

    @Query("SELECT * FROM collections")
    suspend fun getAllCollectionsIncludingDeleted(): List<CollectionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCollection(collection: CollectionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCollections(collections: List<CollectionEntity>)

    @Query("UPDATE collections SET deleted_at = :timestamp, updated_at = :timestamp WHERE id = :id")
    suspend fun softDeleteCollection(id: String, timestamp: Long = System.currentTimeMillis())

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addBookToCollection(ref: BookCollectionCrossRef)

    @Query("DELETE FROM book_collection_refs WHERE book_id = :bookId AND collection_id = :collectionId")
    suspend fun removeBookFromCollection(bookId: String, collectionId: String)

    @Query("SELECT collection_id FROM book_collection_refs WHERE book_id = :bookId")
    fun observeCollectionIdsForBook(bookId: String): Flow<List<String>>

    @Query("SELECT * FROM book_collection_refs")
    suspend fun getAllRefs(): List<BookCollectionCrossRef>

    @Query("SELECT book_id FROM book_collection_refs WHERE collection_id = :collectionId")
    fun observeBookIdsInCollection(collectionId: String): Flow<List<String>>
}

@Dao
interface StatsDao {
    @Query("SELECT * FROM reading_sessions WHERE deleted_at IS NULL ORDER BY started_at DESC")
    fun observeAllSessions(): Flow<List<ReadingSessionEntity>>

    @Query("SELECT * FROM reading_sessions WHERE book_id = :bookId AND deleted_at IS NULL ORDER BY started_at DESC")
    fun observeSessionsForBook(bookId: String): Flow<List<ReadingSessionEntity>>

    @Query("SELECT * FROM reading_sessions WHERE day_epoch >= :sinceDayEpoch AND deleted_at IS NULL ORDER BY day_epoch ASC")
    fun observeSessionsSince(sinceDayEpoch: Long): Flow<List<ReadingSessionEntity>>

    @Query("SELECT * FROM reading_sessions")
    suspend fun getAllSessionsIncludingDeleted(): List<ReadingSessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(session: ReadingSessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSessions(sessions: List<ReadingSessionEntity>)
}

@Dao
interface OpdsDao {
    @Query("SELECT * FROM opds_catalogs WHERE deleted_at IS NULL ORDER BY is_built_in DESC, name ASC")
    fun observeCatalogs(): Flow<List<OpdsCatalogEntity>>

    @Query("SELECT * FROM opds_catalogs")
    suspend fun getAllCatalogs(): List<OpdsCatalogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCatalog(catalog: OpdsCatalogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCatalogs(catalogs: List<OpdsCatalogEntity>)

    @Query("UPDATE opds_catalogs SET deleted_at = :timestamp, updated_at = :timestamp WHERE id = :id")
    suspend fun softDeleteCatalog(id: String, timestamp: Long = System.currentTimeMillis())
}

@Dao
interface BookOverrideDao {
    @Query("SELECT * FROM book_overrides WHERE book_id = :bookId LIMIT 1")
    fun observeOverride(bookId: String): Flow<BookOverrideEntity?>

    @Query("SELECT * FROM book_overrides WHERE book_id = :bookId LIMIT 1")
    suspend fun getOverride(bookId: String): BookOverrideEntity?

    @Query("SELECT * FROM book_overrides")
    suspend fun getAllOverrides(): List<BookOverrideEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(override: BookOverrideEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(overrides: List<BookOverrideEntity>)

    @Query("DELETE FROM book_overrides WHERE book_id = :bookId")
    suspend fun delete(bookId: String)
}
