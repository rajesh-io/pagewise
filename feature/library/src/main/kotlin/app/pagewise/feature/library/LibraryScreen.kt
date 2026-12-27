package app.pagewise.feature.library

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pagewise.core.model.Book
import app.pagewise.core.model.BookMetadataUpdate
import app.pagewise.core.model.DuplicateResolution
import app.pagewise.core.model.LibrarySort
import app.pagewise.core.model.LibraryViewMode
import app.pagewise.core.model.ReadingStatus
import app.pagewise.core.ui.components.BookCoverCard
import app.pagewise.core.ui.components.ContinueReadingCard
import app.pagewise.core.ui.components.EmptyStateView
import app.pagewise.core.ui.components.ErrorStateView
import app.pagewise.core.ui.components.SectionHeader
import app.pagewise.core.ui.components.ShelfRow
import app.pagewise.core.ui.components.ThinProgressBar
import app.pagewise.core.ui.theme.PagewiseShapes
import app.pagewise.core.ui.theme.PagewiseSpacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onOpenBook: (String) -> Unit,
    onOpenBookDetails: (String) -> Unit,
    onOpenAnnotations: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenOpds: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var searchExpanded by remember { mutableStateOf(false) }
    var showSortSheet by remember { mutableStateOf(false) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        viewModel.importBooks(uris)
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            viewModel.addWatchedFolder(uri)
        }
    }

    LaunchedEffect(state.importMessage) {
        state.importMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissMessage()
        }
    }

    val isMultiSelect = state.selectedBookIds.isNotEmpty()

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (isMultiSelect) {
                TopAppBar(
                    title = { Text("${state.selectedBookIds.size} selected") },
                    navigationIcon = {
                        IconButton(onClick = viewModel::clearSelection) {
                            Icon(Icons.Outlined.Close, contentDescription = "Cancel selection")
                        }
                    },
                    actions = {
                        IconButton(onClick = { viewModel.markSelectedAs(ReadingStatus.FINISHED) }) {
                            Icon(Icons.Outlined.DoneAll, contentDescription = "Mark finished")
                        }
                        IconButton(onClick = { viewModel.removeSelected(deleteFile = false) }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove selected")
                        }
                    },
                )
            } else if (searchExpanded) {
                TopAppBar(
                    title = {
                        OutlinedTextField(
                            value = state.filter.query,
                            onValueChange = viewModel::updateSearchQuery,
                            placeholder = { Text("Title, author, series, tag") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                viewModel.updateSearchQuery("")
                                searchExpanded = false
                            },
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Close search")
                        }
                    },
                )
            } else {
                TopAppBar(
                    title = { Text("Library", style = MaterialTheme.typography.headlineSmall) },
                    actions = {
                        IconButton(onClick = { searchExpanded = true }) {
                            Icon(Icons.Outlined.Search, contentDescription = "Search library")
                        }
                        IconButton(onClick = { showSortSheet = true }) {
                            Icon(Icons.Outlined.FilterList, contentDescription = "Filter and sort")
                        }
                        IconButton(onClick = viewModel::toggleViewMode) {
                            Icon(
                                imageVector = if (state.settings.libraryViewMode == LibraryViewMode.GRID) {
                                    Icons.AutoMirrored.Outlined.ViewList
                                } else {
                                    Icons.Outlined.GridView
                                },
                                contentDescription = "Toggle grid or list view",
                            )
                        }
                        IconButton(onClick = onOpenSettings) {
                            Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                        }
                    },
                )
            }
        },
        floatingActionButton = {
            if (!isMultiSelect) {
                FloatingActionButton(
                    onClick = { filePickerLauncher.launch(arrayOf("application/epub+zip", "*/*")) },
                    shape = PagewiseShapes.pill,
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "Add EPUB book")
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (state.isImporting) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (state.allBooks.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyStateView(
                        title = "Your library is quiet",
                        message = "Add an EPUB file or pick a folder. No account needed — everything stays on your device.",
                        primaryActionLabel = "Add a book",
                        onPrimaryAction = { filePickerLauncher.launch(arrayOf("application/epub+zip", "*/*")) },
                        secondaryActionLabel = "Pick a folder",
                        onSecondaryAction = { folderPickerLauncher.launch(null) },
                    )
                }
            } else if (state.settings.libraryViewMode == LibraryViewMode.GRID) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(state.settings.libraryGridColumns.coerceIn(2, 5)),
                    contentPadding = PaddingValues(
                        start = PagewiseSpacing.base,
                        end = PagewiseSpacing.base,
                        bottom = 96.dp,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(PagewiseSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(PagewiseSpacing.base),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (state.filter.query.isBlank() && state.continueReadingBook != null) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            ContinueReadingCard(
                                book = state.continueReadingBook!!,
                                wordsPerMinute = state.wordsPerMinute,
                                onContinue = { onOpenBook(state.continueReadingBook!!.id) },
                            )
                        }
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            QuickLibraryLinks(
                                onOpenAnnotations = onOpenAnnotations,
                                onOpenStats = onOpenStats,
                                onOpenOpds = onOpenOpds,
                                onPickFolder = { folderPickerLauncher.launch(null) },
                            )
                        }
                        if (state.recentBooks.size > 1) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                ShelfRow(
                                    title = "Recent",
                                    books = state.recentBooks,
                                    onBookClick = { onOpenBookDetails(it.id) },
                                )
                            }
                        }
                    }

                    item(span = { GridItemSpan(maxLineSpan) }) {
                        SectionHeader(title = "All books (${state.filteredBooks.size})")
                    }

                    items(state.filteredBooks, key = { it.id }) { book ->
                        BookCoverCard(
                            book = book,
                            selected = book.id in state.selectedBookIds,
                            onClick = {
                                if (isMultiSelect) viewModel.toggleSelection(book.id)
                                else onOpenBookDetails(book.id)
                            },
                            onLongClick = { viewModel.toggleSelection(book.id) },
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 96.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(state.filteredBooks, key = { it.id }) { book ->
                        BookListRow(
                            book = book,
                            onClick = {
                                if (isMultiSelect) viewModel.toggleSelection(book.id)
                                else onOpenBookDetails(book.id)
                            },
                        )
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(horizontal = PagewiseSpacing.base),
                        )
                    }
                }
            }
        }
    }

    if (showSortSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSortSheet = false },
            shape = PagewiseShapes.sheet,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PagewiseSpacing.base)
                    .padding(bottom = PagewiseSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(PagewiseSpacing.md),
            ) {
                Text("Filter by status", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(PagewiseSpacing.sm)) {
                    FilterChip(
                        selected = state.filter.status == null,
                        onClick = { viewModel.updateStatusFilter(null) },
                        label = { Text("All") },
                    )
                    ReadingStatus.entries.forEach { status ->
                        FilterChip(
                            selected = state.filter.status == status,
                            onClick = { viewModel.updateStatusFilter(status) },
                            label = { Text(status.name.lowercase().replaceFirstChar(Char::uppercase)) },
                        )
                    }
                }
                Text("Sort by", style = MaterialTheme.typography.titleMedium)
                LibrarySort.entries.forEach { sort ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = PagewiseSpacing.minTouchTarget)
                            .clickable {
                                viewModel.updateSort(sort)
                                showSortSheet = false
                            }
                            .padding(vertical = PagewiseSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = sort.name.replace('_', ' ').lowercase().replaceFirstChar(Char::uppercase),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (state.filter.sort == sort) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }

    state.pendingDuplicate?.let { dup ->
        AlertDialog(
            onDismissRequest = { viewModel.resolveDuplicate(DuplicateResolution.SKIP) },
            title = { Text("Already in your library") },
            text = { Text("\"${dup.incoming.title}\" matches an existing book. What would you like to do?") },
            confirmButton = {
                TextButton(onClick = { viewModel.resolveDuplicate(DuplicateResolution.MERGE_METADATA) }) {
                    Text("Merge metadata")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.resolveDuplicate(DuplicateResolution.SKIP) }) {
                    Text("Skip")
                }
            },
        )
    }

    state.error?.let { err ->
        AlertDialog(
            onDismissRequest = viewModel::dismissError,
            title = { Text("Couldn't import book") },
            text = {
                ErrorStateView(
                    title = "",
                    message = err.userMessage,
                    technicalDetail = err.technicalDetail,
                    primaryActionLabel = "OK",
                    onPrimaryAction = viewModel::dismissError,
                )
            },
            confirmButton = {},
        )
    }
}

@Composable
private fun QuickLibraryLinks(
    onOpenAnnotations: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenOpds: () -> Unit,
    onPickFolder: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(PagewiseSpacing.sm),
    ) {
        FilterChip(
            selected = false,
            onClick = onOpenAnnotations,
            label = { Text("Notes") },
            leadingIcon = { Icon(Icons.Outlined.Bookmarks, null, Modifier.size(18.dp)) },
        )
        FilterChip(
            selected = false,
            onClick = onOpenStats,
            label = { Text("Stats") },
            leadingIcon = { Icon(Icons.Outlined.BarChart, null, Modifier.size(18.dp)) },
        )
        FilterChip(
            selected = false,
            onClick = onOpenOpds,
            label = { Text("Catalogs") },
            leadingIcon = { Icon(Icons.Outlined.Public, null, Modifier.size(18.dp)) },
        )
        FilterChip(
            selected = false,
            onClick = onPickFolder,
            label = { Text("Folder") },
            leadingIcon = { Icon(Icons.Outlined.FolderOpen, null, Modifier.size(18.dp)) },
        )
    }
}

@Composable
private fun BookListRow(
    book: Book,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = PagewiseSpacing.base, vertical = PagewiseSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(PagewiseSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BookCoverCard(
            book = book,
            onClick = onClick,
            showCaption = false,
            modifier = Modifier.width(52.dp),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = book.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = book.displayAuthor,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            ThinProgressBar(progress = book.totalProgression.toFloat())
        }
        Text(
            text = "${book.progressPercent}%",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookDetailsScreen(
    book: Book,
    onBack: () -> Unit,
    onRead: () -> Unit,
    onMarkFinished: () -> Unit,
    onUpdateMetadata: (BookMetadataUpdate) -> Unit,
    onShare: () -> Unit,
    onRemove: (deleteFile: Boolean) -> Unit,
    onOpenAnnotations: () -> Unit,
) {
    var showEditSheet by remember { mutableStateOf(false) }
    var showRemoveDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showEditSheet = true }) {
                        Icon(Icons.Outlined.Edit, contentDescription = "Edit metadata")
                    }
                    IconButton(onClick = onShare) {
                        Icon(Icons.Outlined.Share, contentDescription = "Share book")
                    }
                    IconButton(onClick = { showRemoveDialog = true }) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove book")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(PagewiseSpacing.base),
            verticalArrangement = Arrangement.spacedBy(PagewiseSpacing.base),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(PagewiseSpacing.base),
                verticalAlignment = Alignment.Top,
            ) {
                BookCoverCard(
                    book = book,
                    onClick = onRead,
                    showCaption = false,
                    modifier = Modifier.width(120.dp),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(PagewiseSpacing.xs),
                ) {
                    Text(book.title, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        book.displayAuthor,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    book.series?.let { series ->
                        val idx = book.seriesIndex?.let { " #$it" }.orEmpty()
                        Text(
                            "$series$idx",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Spacer(Modifier.height(PagewiseSpacing.xs))
                    ThinProgressBar(progress = book.totalProgression.toFloat(), heightDp = 4)
                    Text(
                        "${book.progressPercent}% · ${book.status.name.lowercase().replaceFirstChar(Char::uppercase)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PagewiseSpacing.sm),
            ) {
                Button(
                    onClick = onRead,
                    modifier = Modifier.weight(1f).heightIn(min = PagewiseSpacing.minTouchTarget),
                    shape = PagewiseShapes.pill,
                ) {
                    Text(if (book.totalProgression > 0.0) "Continue reading" else "Read")
                }
                OutlinedButton(
                    onClick = onMarkFinished,
                    modifier = Modifier.heightIn(min = PagewiseSpacing.minTouchTarget),
                    shape = PagewiseShapes.pill,
                ) {
                    Text("Finished")
                }
            }

            OutlinedButton(
                onClick = onOpenAnnotations,
                modifier = Modifier.fillMaxWidth().heightIn(min = PagewiseSpacing.minTouchTarget),
                shape = PagewiseShapes.pill,
            ) {
                Icon(Icons.Outlined.Bookmarks, contentDescription = null)
                Spacer(Modifier.width(PagewiseSpacing.sm))
                Text("Highlights & bookmarks")
            }

            book.description?.takeIf { it.isNotBlank() }?.let { desc ->
                Text("About", style = MaterialTheme.typography.titleLarge)
                Text(desc, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            }

            if (book.publisher != null || book.language != null) {
                Text("Details", style = MaterialTheme.typography.titleMedium)
                book.publisher?.let { Text("Publisher: $it", style = MaterialTheme.typography.bodyMedium) }
                book.language?.let { Text("Language: $it", style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }

    if (showEditSheet) {
        var title by remember { mutableStateOf(book.title) }
        var author by remember { mutableStateOf(book.authors.joinToString(", ")) }
        var series by remember { mutableStateOf(book.series.orEmpty()) }
        ModalBottomSheet(onDismissRequest = { showEditSheet = false }, shape = PagewiseShapes.sheet) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PagewiseSpacing.base)
                    .padding(bottom = PagewiseSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(PagewiseSpacing.md),
            ) {
                Text("Edit metadata", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = author, onValueChange = { author = it }, label = { Text("Authors (comma-separated)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = series, onValueChange = { series = it }, label = { Text("Series") }, modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = {
                        onUpdateMetadata(
                            BookMetadataUpdate(
                                title = title,
                                authors = author.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                                series = series.ifBlank { null },
                            ),
                        )
                        showEditSheet = false
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = PagewiseSpacing.minTouchTarget),
                    shape = PagewiseShapes.pill,
                ) {
                    Text("Save changes")
                }
            }
        }
    }

    if (showRemoveDialog) {
        AlertDialog(
            onDismissRequest = { showRemoveDialog = false },
            title = { Text("Remove from library?") },
            text = { Text("You can keep the EPUB file on disk or delete the imported copy.") },
            confirmButton = {
                TextButton(onClick = { showRemoveDialog = false; onRemove(true) }) { Text("Delete file too") }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveDialog = false; onRemove(false) }) { Text("Keep file") }
            },
        )
    }
}

/**
 * Three calm, skippable onboarding screens ending in Add a book or Pick a folder.
 * Never requests accounts or upfront permissions.
 */
@Composable
fun OnboardingScreen(
    onAddBook: () -> Unit,
    onPickFolder: () -> Unit,
    onSkip: () -> Unit,
) {
    val pages = listOf(
        "Reading comes first" to "Pagewise stays quiet, warm, and out of your way so every book feels like a well-made paperback.",
        "Private and offline" to "No account, no ads, no tracking. Your books, highlights, and progress belong solely to you.",
        "Ready when you are" to "Import an EPUB file or pick a folder on your device to start reading right away.",
    )
    var page by remember { mutableStateOf(0) }
    val (title, body) = pages[page]

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(PagewiseSpacing.xl),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onSkip) { Text("Skip") }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(PagewiseSpacing.base),
        ) {
            Text(title, style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
            Text(
                body,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(PagewiseSpacing.sm),
        ) {
            if (page < pages.lastIndex) {
                Button(
                    onClick = { page++ },
                    modifier = Modifier.fillMaxWidth().heightIn(min = PagewiseSpacing.minTouchTarget),
                    shape = PagewiseShapes.pill,
                ) {
                    Text("Continue")
                }
            } else {
                Button(
                    onClick = onAddBook,
                    modifier = Modifier.fillMaxWidth().heightIn(min = PagewiseSpacing.minTouchTarget),
                    shape = PagewiseShapes.pill,
                ) {
                    Text("Add a book")
                }
                OutlinedButton(
                    onClick = onPickFolder,
                    modifier = Modifier.fillMaxWidth().heightIn(min = PagewiseSpacing.minTouchTarget),
                    shape = PagewiseShapes.pill,
                ) {
                    Text("Pick a folder")
                }
            }
        }
    }
}
