package app.pagewise.feature.annotations

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.pagewise.core.database.PagewiseDataRepository
import app.pagewise.core.model.AnnotationExportFormat
import app.pagewise.core.model.AnnotationExporter
import app.pagewise.core.model.AnnotationFilter
import app.pagewise.core.model.AnnotationTypeFilter
import app.pagewise.core.model.Book
import app.pagewise.core.model.Bookmark
import app.pagewise.core.model.Highlight
import app.pagewise.core.model.HighlightColor
import app.pagewise.core.model.HighlightStyle
import app.pagewise.core.ui.components.EmptyStateView
import app.pagewise.core.ui.theme.LocalReadingColors
import app.pagewise.core.ui.theme.PagewiseShapes
import app.pagewise.core.ui.theme.PagewiseSpacing
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AnnotationsUiState(
    val highlights: List<Highlight> = emptyList(),
    val bookmarks: List<Bookmark> = emptyList(),
    val booksById: Map<String, Book> = emptyMap(),
    val filter: AnnotationFilter = AnnotationFilter(),
    val scopedBookId: String? = null,
)

@HiltViewModel
class AnnotationsViewModel @Inject constructor(
    private val repository: PagewiseDataRepository,
) : ViewModel() {
    private val scopedBookIdFlow = MutableStateFlow<String?>(null)
    private val filterFlow = MutableStateFlow(AnnotationFilter())

    val uiState: StateFlow<AnnotationsUiState> = combine(
        repository.observeAllHighlights(),
        repository.observeAllBookmarks(),
        repository.observeBooks(),
        filterFlow,
        scopedBookIdFlow,
    ) { highlights, bookmarks, books, filter, scopedId ->
        val filteredHighlights = highlights.filter { h ->
            (scopedId == null || h.bookId == scopedId) &&
                (filter.color == null || h.color == filter.color) &&
                when (filter.type) {
                    AnnotationTypeFilter.ALL, AnnotationTypeFilter.HIGHLIGHTS -> true
                    AnnotationTypeFilter.NOTES -> !h.note.isNullOrBlank()
                    AnnotationTypeFilter.UNDERLINES -> h.style == HighlightStyle.UNDERLINE
                    AnnotationTypeFilter.BOOKMARKS -> false
                }
        }
        val filteredBookmarks = bookmarks.filter { b ->
            (scopedId == null || b.bookId == scopedId) &&
                (filter.type == AnnotationTypeFilter.ALL || filter.type == AnnotationTypeFilter.BOOKMARKS)
        }
        AnnotationsUiState(
            highlights = filteredHighlights,
            bookmarks = filteredBookmarks,
            booksById = books.associateBy { it.id },
            filter = filter,
            scopedBookId = scopedId,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AnnotationsUiState())

    fun scopeToBook(bookId: String?) {
        scopedBookIdFlow.value = bookId
    }

    fun setTypeFilter(type: AnnotationTypeFilter) {
        filterFlow.update { it.copy(type = type) }
    }

    fun setColorFilter(color: HighlightColor?) {
        filterFlow.update { it.copy(color = if (it.color == color) null else color) }
    }

    fun deleteHighlight(id: String) {
        viewModelScope.launch { repository.deleteHighlight(id) }
    }

    fun deleteBookmark(id: String) {
        viewModelScope.launch { repository.deleteBookmark(id) }
    }

    fun exportText(format: AnnotationExportFormat): String {
        val state = uiState.value
        val scopedBook = state.scopedBookId?.let { state.booksById[it] }
        return AnnotationExporter.export(
            format = format,
            bookTitle = scopedBook?.title ?: "Pagewise Notes",
            bookAuthor = scopedBook?.displayAuthor ?: "All books",
            highlights = state.highlights,
            bookmarks = state.bookmarks,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnnotationsScreen(
    viewModel: AnnotationsViewModel,
    onBack: () -> Unit,
    onJumpToLocator: (bookId: String, locatorJson: String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val readingColors = LocalReadingColors.current
    var showExportSheet by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val scopedTitle = state.scopedBookId?.let { state.booksById[it]?.title }
                    Text(scopedTitle ?: "Annotations", style = MaterialTheme.typography.titleLarge)
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showExportSheet = true }) {
                        Icon(Icons.Outlined.Share, contentDescription = "Export annotations")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = PagewiseSpacing.base, vertical = PagewiseSpacing.sm),
                horizontalArrangement = Arrangement.spacedBy(PagewiseSpacing.sm),
            ) {
                AnnotationTypeFilter.entries.forEach { type ->
                    FilterChip(
                        selected = state.filter.type == type,
                        onClick = { viewModel.setTypeFilter(type) },
                        label = { Text(type.name.lowercase().replaceFirstChar(Char::uppercase)) },
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = PagewiseSpacing.base),
                horizontalArrangement = Arrangement.spacedBy(PagewiseSpacing.sm),
            ) {
                HighlightColor.entries.forEach { color ->
                    FilterChip(
                        selected = state.filter.color == color,
                        onClick = { viewModel.setColorFilter(color) },
                        label = { Text("${color.label} (${color.patternHint})") },
                    )
                }
            }

            if (state.highlights.isEmpty() && state.bookmarks.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyStateView(
                        title = "No annotations yet",
                        message = "Select text while reading to highlight passages, add notes, or save bookmarks.",
                        primaryActionLabel = "Go back",
                        onPrimaryAction = onBack,
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(vertical = PagewiseSpacing.sm),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(state.highlights, key = { "h-${it.id}" }) { h ->
                        val stripeColor = readingColors.highlightColors[h.color] ?: MaterialTheme.colorScheme.primary
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onJumpToLocator(h.bookId, h.locatorJson) }
                                .padding(horizontal = PagewiseSpacing.base, vertical = PagewiseSpacing.md),
                            horizontalArrangement = Arrangement.spacedBy(PagewiseSpacing.md),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(48.dp)
                                    .background(stripeColor, PagewiseShapes.pill),
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = h.selectedText,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Serif),
                                )
                                h.note?.takeIf { it.isNotBlank() }?.let { note ->
                                    Text(
                                        text = note,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = listOfNotNull(
                                        state.booksById[h.bookId]?.title,
                                        h.chapterTitle,
                                        "${(h.totalProgression * 100).toInt()}%",
                                        h.color.label,
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { viewModel.deleteHighlight(h.id) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete highlight")
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }

                    items(state.bookmarks, key = { "b-${it.id}" }) { b ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onJumpToLocator(b.bookId, b.locatorJson) }
                                .padding(horizontal = PagewiseSpacing.base, vertical = PagewiseSpacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(PagewiseSpacing.md),
                        ) {
                            Icon(Icons.Outlined.BookmarkBorder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(b.label ?: b.chapterTitle ?: "Bookmark", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${state.booksById[b.bookId]?.title.orEmpty()} · ${(b.totalProgression * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { viewModel.deleteBookmark(b.id) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete bookmark")
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }

    if (showExportSheet) {
        ModalBottomSheet(onDismissRequest = { showExportSheet = false }, shape = PagewiseShapes.sheet) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PagewiseSpacing.base)
                    .padding(bottom = PagewiseSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(PagewiseSpacing.sm),
            ) {
                Text("Export annotations", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(PagewiseSpacing.xs))
                AnnotationExportFormat.entries.forEach { format ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = PagewiseSpacing.minTouchTarget)
                            .clickable {
                                shareText(context, viewModel.exportText(format), format.mimeType, format.label)
                                showExportSheet = false
                            }
                            .padding(vertical = PagewiseSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(format.label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
}

private fun shareText(context: Context, text: String, mimeType: String, title: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Export as $title"))
}
