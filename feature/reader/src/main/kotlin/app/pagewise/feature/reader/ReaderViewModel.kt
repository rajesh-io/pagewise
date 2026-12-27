package app.pagewise.feature.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pagewise.core.database.PagewiseDataRepository
import app.pagewise.core.datastore.SettingsRepository
import app.pagewise.core.model.Book
import app.pagewise.core.model.BookPosition
import app.pagewise.core.model.BookSettingsOverride
import app.pagewise.core.model.Bookmark
import app.pagewise.core.model.Highlight
import app.pagewise.core.model.HighlightColor
import app.pagewise.core.model.HighlightStyle
import app.pagewise.core.model.LayoutMode
import app.pagewise.core.model.PublicationError
import app.pagewise.core.model.ReaderSettings
import app.pagewise.core.model.ReadingFontFamily
import app.pagewise.core.model.ReadingProgressMath
import app.pagewise.core.model.ReadingSession
import app.pagewise.core.model.ReadingTheme
import app.pagewise.core.model.TimeLeftEstimate
import app.pagewise.core.model.VocabularyEntry
import app.pagewise.core.model.applyOverride
import app.pagewise.core.readium.PublicationEngine
import app.pagewise.core.readium.PublicationException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.epub.landmarks
import org.readium.r2.shared.publication.epub.pageList
import org.readium.r2.shared.publication.services.positions
import java.time.LocalDate
import javax.inject.Inject

data class PendingNoteHighlight(
    val locator: Locator,
    val selectedText: String,
    val style: HighlightStyle = HighlightStyle.HIGHLIGHT,
)

data class FootnotePopup(
    val title: String,
    val noteContent: String,
    val targetLink: Link,
)

data class ReaderUiState(
    val book: Book? = null,
    val publication: Publication? = null,
    val initialLocator: Locator? = null,
    val currentLocator: Locator? = null,
    val currentChapterTitle: String? = null,
    val progressPercent: Int = 0,
    val timeLeft: TimeLeftEstimate? = null,
    val settings: ReaderSettings = ReaderSettings(),
    val bookOverride: BookSettingsOverride? = null,
    val highlights: List<Highlight> = emptyList(),
    val bookmarks: List<Bookmark> = emptyList(),
    val toc: List<Link> = emptyList(),
    val landmarks: List<Link> = emptyList(),
    val pageList: List<Link> = emptyList(),
    val positions: List<Locator> = emptyList(),
    val chapterTickFractions: List<Float> = emptyList(),
    val previousJumpLocator: Locator? = null,
    val chromeVisible: Boolean = false,
    val isLoading: Boolean = true,
    val error: PublicationError? = null,
    val pendingExternalUrl: String? = null,
    val pendingNoteHighlight: PendingNoteHighlight? = null,
    val footnotePopup: FootnotePopup? = null,
    val brightnessOverride: Float? = null,
)

@HiltViewModel
class ReaderViewModel @Inject constructor(
    private val repository: PagewiseDataRepository,
    private val settingsRepository: SettingsRepository,
    private val publicationEngine: PublicationEngine,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ReaderUiState())
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

    private var activeBookId: String? = null
    private var sessionStartMillis: Long = 0L
    private var sessionStartProgression: Double = 0.0
    private var deviceId: String = "local"

    fun loadBook(bookId: String, overrideLocatorJson: String? = null) {
        if (activeBookId == bookId && _uiState.value.publication != null && overrideLocatorJson == null) return
        activeBookId = bookId

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            deviceId = settingsRepository.getOrCreateDeviceId()
            val book = repository.getBook(bookId)
            if (book == null) {
                _uiState.update {
                    it.copy(isLoading = false, error = PublicationError.MissingFile("Book not found in library"))
                }
                return@launch
            }

            val savedLocator = (overrideLocatorJson ?: repository.getPosition(bookId)?.locatorJson)
                ?.let { runCatching { Locator.fromJSON(JSONObject(it)) }.getOrNull() }

            val pubResult = publicationEngine.openPublication(book.uri)
            pubResult.onFailure { err ->
                val mapped = (err as? PublicationException)?.publicationError ?: publicationEngine.mapError(err)
                _uiState.update { it.copy(book = book, isLoading = false, error = mapped) }
                return@launch
            }

            val publication = pubResult.getOrThrow()
            sessionStartMillis = System.currentTimeMillis()
            sessionStartProgression = savedLocator?.locations?.totalProgression ?: book.totalProgression

            _uiState.update {
                it.copy(
                    book = book,
                    publication = publication,
                    initialLocator = savedLocator,
                    currentLocator = savedLocator,
                    toc = publication.tableOfContents,
                    landmarks = publication.landmarks,
                    pageList = publication.pageList,
                    progressPercent = ((savedLocator?.locations?.totalProgression ?: book.totalProgression) * 100).toInt(),
                    isLoading = false,
                )
            }

            // Compute positions & chapter tick fractions off the main thread for fast open.
            launch {
                val positions = withContext(Dispatchers.IO) {
                    runCatching { publication.positions() }.getOrDefault(emptyList())
                }
                val tocHrefs = publication.tableOfContents.map { it.href.toString().substringBefore('#') }.toSet()
                val ticks = positions
                    .filter { it.href.toString().substringBefore('#') in tocHrefs }
                    .distinctBy { it.href.toString().substringBefore('#') }
                    .mapNotNull { it.locations.totalProgression?.toFloat() }
                    .filter { it in 0.01f..0.99f }
                    .sorted()
                _uiState.update { it.copy(positions = positions, chapterTickFractions = ticks) }
            }

            launch {
                combine(
                    settingsRepository.settingsFlow,
                    repository.observeBookOverride(bookId),
                    repository.observeHighlights(bookId),
                    repository.observeBookmarks(bookId),
                ) { global, override, highlights, bookmarks ->
                    Quadruple(global, override, highlights, bookmarks)
                }.collect { (global, override, highlights, bookmarks) ->
                    _uiState.update {
                        it.copy(
                            settings = global.applyOverride(override),
                            bookOverride = override,
                            highlights = highlights,
                            bookmarks = bookmarks,
                        )
                    }
                }
            }
        }
    }

    fun locatorForFraction(fraction: Float): Locator? {
        val positions = _uiState.value.positions
        if (positions.isEmpty()) return null
        val index = (fraction.coerceIn(0f, 1f) * (positions.size - 1)).toInt()
        return positions.getOrNull(index)
    }

    fun onLocatorChanged(locator: Locator) {
        val bookId = activeBookId ?: return
        val total = locator.locations.totalProgression ?: 0.0
        val chapterProg = locator.locations.progression ?: 0.0
        val book = _uiState.value.book
        val chapterTitle = locator.title ?: resolveChapterTitle(locator)
        val estimate = ReadingProgressMath.estimateTimeLeft(
            totalProgression = total,
            chapterProgression = chapterProg,
            totalWordCount = book?.totalWordCount,
            totalChapters = _uiState.value.toc.size.coerceAtLeast(1),
        )

        _uiState.update {
            it.copy(
                currentLocator = locator,
                currentChapterTitle = chapterTitle,
                progressPercent = (total * 100.0).toInt().coerceIn(0, 100),
                timeLeft = estimate,
            )
        }

        viewModelScope.launch {
            repository.savePosition(
                BookPosition(
                    bookId = bookId,
                    deviceId = deviceId,
                    locatorJson = locator.toJSON().toString(),
                    href = locator.href.toString(),
                    progression = chapterProg,
                    totalProgression = total,
                    chapterTitle = chapterTitle,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    fun recordJumpOrigin() {
        _uiState.update { it.copy(previousJumpLocator = it.currentLocator) }
    }

    fun consumeJumpOrigin(): Locator? {
        val origin = _uiState.value.previousJumpLocator
        _uiState.update { it.copy(previousJumpLocator = null) }
        return origin
    }

    fun toggleChrome() {
        _uiState.update { it.copy(chromeVisible = !it.chromeVisible) }
    }

    fun setBrightnessOverride(value: Float?) {
        _uiState.update { it.copy(brightnessOverride = value?.coerceIn(0.05f, 1f)) }
    }

    fun requestExternalLink(url: String) {
        _uiState.update { it.copy(pendingExternalUrl = url) }
    }

    fun dismissExternalLink() {
        _uiState.update { it.copy(pendingExternalUrl = null) }
    }

    fun showFootnote(title: String, noteContent: String, targetLink: Link) {
        _uiState.update { it.copy(footnotePopup = FootnotePopup(title, noteContent, targetLink)) }
    }

    fun dismissFootnote() {
        _uiState.update { it.copy(footnotePopup = null) }
    }

    fun startHighlightEditor(locator: Locator, style: HighlightStyle = HighlightStyle.HIGHLIGHT) {
        val text = locator.text.highlight?.takeIf { it.isNotBlank() } ?: return
        _uiState.update { it.copy(pendingNoteHighlight = PendingNoteHighlight(locator, text, style)) }
    }

    fun dismissHighlightEditor() {
        _uiState.update { it.copy(pendingNoteHighlight = null) }
    }

    fun addBookmark(label: String? = null) {
        val bookId = activeBookId ?: return
        val locator = _uiState.value.currentLocator ?: return
        viewModelScope.launch {
            repository.saveBookmark(
                Bookmark(
                    bookId = bookId,
                    locatorJson = locator.toJSON().toString(),
                    href = locator.href.toString(),
                    totalProgression = locator.locations.totalProgression ?: 0.0,
                    chapterTitle = _uiState.value.currentChapterTitle,
                    label = label,
                ),
            )
        }
    }

    fun addHighlight(
        locator: Locator,
        color: HighlightColor = HighlightColor.AMBER,
        style: HighlightStyle = HighlightStyle.HIGHLIGHT,
        note: String? = null,
    ) {
        val bookId = activeBookId ?: return
        val text = locator.text.highlight?.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            repository.saveHighlight(
                Highlight(
                    bookId = bookId,
                    locatorJson = locator.toJSON().toString(),
                    href = locator.href.toString(),
                    totalProgression = locator.locations.totalProgression ?: 0.0,
                    chapterTitle = _uiState.value.currentChapterTitle,
                    selectedText = text,
                    note = note?.takeIf { it.isNotBlank() },
                    color = color,
                    style = style,
                ),
            )
        }
    }

    fun saveVocabularyWord(word: String, contextSentence: String) {
        val cleaned = word.trim()
        if (cleaned.isEmpty()) return
        val book = _uiState.value.book
        viewModelScope.launch {
            repository.saveVocabulary(
                VocabularyEntry(
                    bookId = book?.id,
                    bookTitle = book?.title,
                    word = cleaned,
                    contextSentence = contextSentence.trim(),
                    language = book?.language,
                ),
            )
        }
    }

    fun deleteHighlight(id: String) {
        viewModelScope.launch { repository.deleteHighlight(id) }
    }

    fun deleteBookmark(id: String) {
        viewModelScope.launch { repository.deleteBookmark(id) }
    }

    fun updateGlobalSettings(transform: (ReaderSettings) -> ReaderSettings) {
        viewModelScope.launch { settingsRepository.updateSettings(transform) }
    }

    fun setThemeForBook(theme: ReadingTheme, applyGlobally: Boolean) {
        val bookId = activeBookId ?: return
        viewModelScope.launch {
            if (applyGlobally) {
                settingsRepository.updateSettings { it.copy(theme = theme) }
            } else {
                val existing = repository.getBookOverride(bookId) ?: BookSettingsOverride(bookId)
                repository.saveBookOverride(existing.copy(theme = theme))
            }
        }
    }

    fun setLayoutMode(mode: LayoutMode) {
        updateGlobalSettings { it.copy(layoutMode = mode) }
    }

    fun setFontFamily(family: ReadingFontFamily) {
        updateGlobalSettings { it.copy(fontFamily = family) }
    }

    fun flushReadingSession() {
        val bookId = activeBookId ?: return
        if (!_uiState.value.settings.statsEnabled) return
        val now = System.currentTimeMillis()
        if (sessionStartMillis <= 0L) return
        val elapsedSeconds = ((now - sessionStartMillis) / 1000L).coerceAtLeast(0L)
        if (elapsedSeconds < 5L) return

        val endProg = _uiState.value.currentLocator?.locations?.totalProgression ?: sessionStartProgression
        val bookWords = _uiState.value.book?.totalWordCount ?: ReadingProgressMath.DEFAULT_BOOK_WORDS
        val deltaProg = (endProg - sessionStartProgression).coerceAtLeast(0.0)
        val estimatedWords = (bookWords * deltaProg).toInt()

        sessionStartMillis = now
        sessionStartProgression = endProg

        viewModelScope.launch {
            repository.recordSession(
                ReadingSession(
                    bookId = bookId,
                    startedAt = now - (elapsedSeconds * 1000L),
                    endedAt = now,
                    activeDurationSeconds = elapsedSeconds,
                    startProgression = sessionStartProgression,
                    endProgression = endProg,
                    wordsReadEstimate = estimatedWords,
                    dayEpoch = LocalDate.now().toEpochDay(),
                ),
            )
        }
    }

    override fun onCleared() {
        flushReadingSession()
        _uiState.value.publication?.close()
        super.onCleared()
    }

    private fun resolveChapterTitle(locator: Locator): String? {
        val target = locator.href.toString()
        fun searchLinks(links: List<Link>): String? {
            for (link in links) {
                if (link.href.toString() == target) return link.title
                searchLinks(link.children)?.let { return it }
            }
            return null
        }
        return searchLinks(_uiState.value.toc)
    }

    private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}
