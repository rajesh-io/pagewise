package app.pagewise.feature.library

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.hilt.work.HiltWorker
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import app.pagewise.core.database.PagewiseDataRepository
import app.pagewise.core.datastore.SettingsRepository
import app.pagewise.core.model.Book
import app.pagewise.core.model.BookCollection
import app.pagewise.core.model.BookMetadataUpdate
import app.pagewise.core.model.DuplicateResolution
import app.pagewise.core.model.LibraryFilter
import app.pagewise.core.model.LibrarySort
import app.pagewise.core.model.LibraryViewMode
import app.pagewise.core.model.PublicationError
import app.pagewise.core.model.ReaderSettings
import app.pagewise.core.model.ReadingProgressMath
import app.pagewise.core.model.ReadingStatus
import app.pagewise.core.model.TextNormalization
import app.pagewise.core.readium.PublicationEngine
import app.pagewise.core.readium.PublicationException
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber
import java.io.File
import javax.inject.Inject

data class PendingDuplicate(
    val incoming: Book,
    val existing: Book,
)

data class LibraryUiState(
    val allBooks: List<Book> = emptyList(),
    val filteredBooks: List<Book> = emptyList(),
    val continueReadingBook: Book? = null,
    val recentBooks: List<Book> = emptyList(),
    val finishedBooks: List<Book> = emptyList(),
    val collections: List<BookCollection> = emptyList(),
    val filter: LibraryFilter = LibraryFilter(),
    val settings: ReaderSettings = ReaderSettings(),
    val selectedBookIds: Set<String> = emptySet(),
    val isImporting: Boolean = false,
    val importMessage: String? = null,
    val error: PublicationError? = null,
    val pendingDuplicate: PendingDuplicate? = null,
    val wordsPerMinute: Int = ReadingProgressMath.DEFAULT_WORDS_PER_MINUTE,
)

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val repository: PagewiseDataRepository,
    private val settingsRepository: SettingsRepository,
    private val publicationEngine: PublicationEngine,
) : ViewModel() {
    private val filterFlow = MutableStateFlow(LibraryFilter())
    private val selectionFlow = MutableStateFlow<Set<String>>(emptySet())
    private val statusFlow = MutableStateFlow(ImportUiState())

    private data class ImportUiState(
        val isImporting: Boolean = false,
        val message: String? = null,
        val error: PublicationError? = null,
        val pendingDuplicate: PendingDuplicate? = null,
    )

    val uiState: StateFlow<LibraryUiState> = combine(
        repository.observeBooks(),
        repository.observeCollections(),
        settingsRepository.settingsFlow,
        filterFlow,
        selectionFlow,
        statusFlow,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val books = values[0] as List<Book>
        @Suppress("UNCHECKED_CAST")
        val collections = values[1] as List<BookCollection>
        val settings = values[2] as ReaderSettings
        val filter = values[3] as LibraryFilter
        @Suppress("UNCHECKED_CAST")
        val selected = values[4] as Set<String>
        val importState = values[5] as ImportUiState

        val filtered = applyFilterAndSort(books, filter)
        val continueBook = books
            .filter { it.lastOpenedAt != null && it.status != ReadingStatus.FINISHED }
            .maxByOrNull { it.lastOpenedAt ?: 0L }
            ?: books.maxByOrNull { it.lastOpenedAt ?: it.addedAt }

        LibraryUiState(
            allBooks = books,
            filteredBooks = filtered,
            continueReadingBook = continueBook,
            recentBooks = books.sortedByDescending { it.lastOpenedAt ?: it.addedAt }.take(10),
            finishedBooks = books.filter { it.status == ReadingStatus.FINISHED },
            collections = collections,
            filter = filter,
            settings = settings,
            selectedBookIds = selected,
            isImporting = importState.isImporting,
            importMessage = importState.message,
            error = importState.error,
            pendingDuplicate = importState.pendingDuplicate,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LibraryUiState(),
    )

    fun updateSearchQuery(query: String) {
        filterFlow.update { it.copy(query = query) }
    }

    fun updateStatusFilter(status: ReadingStatus?) {
        filterFlow.update { it.copy(status = status) }
    }

    fun updateSort(sort: LibrarySort) {
        filterFlow.update { current ->
            if (current.sort == sort) current.copy(ascending = !current.ascending)
            else current.copy(sort = sort, ascending = sort == LibrarySort.TITLE || sort == LibrarySort.AUTHOR)
        }
    }

    fun toggleViewMode() {
        viewModelScope.launch {
            settingsRepository.updateSettings { s ->
                val next = if (s.libraryViewMode == LibraryViewMode.GRID) LibraryViewMode.LIST else LibraryViewMode.GRID
                s.copy(libraryViewMode = next)
            }
        }
    }

    fun setGridColumns(columns: Int) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(libraryGridColumns = columns.coerceIn(2, 5)) }
        }
    }

    fun toggleSelection(bookId: String) {
        selectionFlow.update { current ->
            if (bookId in current) current - bookId else current + bookId
        }
    }

    fun clearSelection() {
        selectionFlow.value = emptySet()
    }

    fun markSelectedAs(status: ReadingStatus) {
        val ids = selectionFlow.value.toList()
        clearSelection()
        viewModelScope.launch {
            ids.forEach { repository.updateBookStatus(it, status) }
        }
    }

    fun removeSelected(deleteFile: Boolean = false) {
        val ids = selectionFlow.value.toList()
        clearSelection()
        viewModelScope.launch {
            ids.forEach { removeBook(it, deleteFile) }
        }
    }

    fun removeBook(bookId: String, deleteFile: Boolean = false) {
        viewModelScope.launch {
            if (deleteFile) {
                repository.getBook(bookId)?.uri?.let { path ->
                    runCatching { File(path).takeIf { it.exists() }?.delete() }
                }
            }
            repository.removeBook(bookId)
        }
    }

    fun importBooks(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            statusFlow.update { it.copy(isImporting = true, message = "Importing ${uris.size} book(s)…", error = null) }
            var imported = 0
            for (uri in uris) {
                val result = publicationEngine.importEpubFromUri(uri)
                result.onSuccess { incoming ->
                    val existing = repository.findDuplicate(incoming.contentHash, incoming.identifier)
                    if (existing != null) {
                        statusFlow.update { it.copy(pendingDuplicate = PendingDuplicate(incoming, existing)) }
                    } else {
                        repository.saveBook(incoming)
                        imported++
                    }
                }.onFailure { err ->
                    val pubError = (err as? PublicationException)?.publicationError
                        ?: publicationEngine.mapError(err)
                    statusFlow.update { it.copy(error = pubError) }
                }
            }
            statusFlow.update {
                it.copy(
                    isImporting = false,
                    message = if (imported > 0) "Added $imported book(s)" else null,
                )
            }
        }
    }

    fun resolveDuplicate(resolution: DuplicateResolution) {
        val pending = statusFlow.value.pendingDuplicate ?: return
        statusFlow.update { it.copy(pendingDuplicate = null) }
        viewModelScope.launch {
            when (resolution) {
                DuplicateResolution.SKIP -> {
                    runCatching { File(pending.incoming.uri).delete() }
                }
                DuplicateResolution.MERGE_METADATA -> {
                    val merged = pending.existing.copy(
                        description = pending.existing.description ?: pending.incoming.description,
                        publisher = pending.existing.publisher ?: pending.incoming.publisher,
                        coverPath = pending.existing.coverPath ?: pending.incoming.coverPath,
                        series = pending.existing.series ?: pending.incoming.series,
                        seriesIndex = pending.existing.seriesIndex ?: pending.incoming.seriesIndex,
                        tags = (pending.existing.tags + pending.incoming.tags).distinct(),
                        updatedAt = System.currentTimeMillis(),
                    )
                    repository.saveBook(merged)
                    runCatching { File(pending.incoming.uri).delete() }
                }
                DuplicateResolution.KEEP_BOTH -> {
                    repository.saveBook(pending.incoming)
                }
            }
        }
    }

    fun addWatchedFolder(uri: Uri) {
        viewModelScope.launch {
            settingsRepository.addWatchedFolder(uri.toString())
            statusFlow.update { it.copy(message = "Folder saved. Pull to refresh to scan.") }
        }
    }

    fun updateMetadata(bookId: String, update: BookMetadataUpdate) {
        viewModelScope.launch { repository.updateBookMetadata(bookId, update) }
    }

    fun updateStatus(bookId: String, status: ReadingStatus) {
        viewModelScope.launch { repository.updateBookStatus(bookId, status) }
    }

    fun createCollection(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            repository.saveCollection(BookCollection(name = trimmed))
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(onboardingCompleted = true) }
        }
    }

    fun dismissError() {
        statusFlow.update { it.copy(error = null) }
    }

    fun dismissMessage() {
        statusFlow.update { it.copy(message = null) }
    }

    private fun applyFilterAndSort(books: List<Book>, filter: LibraryFilter): List<Book> {
        val normalizedQuery = TextNormalization.toSearchKey(filter.query)
        val filtered = books.filter { book ->
            (filter.status == null || book.status == filter.status) &&
                (filter.language == null || book.language == filter.language) &&
                (filter.tag == null || filter.tag in book.tags) &&
                (filter.fixedLayoutOnly == null || book.isFixedLayout == filter.fixedLayoutOnly) &&
                (normalizedQuery.isEmpty() || book.searchKey.contains(normalizedQuery))
        }
        val comparator = when (filter.sort) {
            LibrarySort.RECENT -> compareBy<Book> { it.lastOpenedAt ?: it.addedAt }
            LibrarySort.TITLE -> compareBy { it.sortTitle.lowercase() }
            LibrarySort.AUTHOR -> compareBy { it.displayAuthor.lowercase() }
            LibrarySort.SERIES -> compareBy({ it.series?.lowercase() ?: "\uFFFF" }, { it.seriesIndex ?: Double.MAX_VALUE })
            LibrarySort.DATE_ADDED -> compareBy { it.addedAt }
            LibrarySort.PROGRESS -> compareBy { it.totalProgression }
        }
        return if (filter.ascending) filtered.sortedWith(comparator)
        else filtered.sortedWith(comparator.reversed())
    }
}

/**
 * WorkManager worker that scans persisted SAF folders for new EPUBs in the background.
 */
@HiltWorker
class FolderScanWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val settingsRepository: SettingsRepository,
    private val publicationEngine: PublicationEngine,
    private val repository: PagewiseDataRepository,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val folders = settingsRepository.watchedFolderUrisFlow.first()
        for (folderUriString in folders) {
            runCatching {
                val root = DocumentFile.fromTreeUri(applicationContext, Uri.parse(folderUriString)) ?: return@runCatching
                scanTree(root)
            }.onFailure { Timber.w(it, "Failed scanning folder %s", folderUriString) }
        }
        return Result.success()
    }

    private suspend fun scanTree(dir: DocumentFile) {
        for (file in dir.listFiles()) {
            if (file.isDirectory) {
                scanTree(file)
            } else if (file.name?.endsWith(".epub", ignoreCase = true) == true) {
                publicationEngine.importEpubFromUri(file.uri, file.name).onSuccess { book ->
                    if (repository.findDuplicate(book.contentHash, book.identifier) == null) {
                        repository.saveBook(book)
                    } else {
                        runCatching { File(book.uri).delete() }
                    }
                }
            }
        }
    }
}
