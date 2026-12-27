package app.pagewise.feature.settings

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.pagewise.core.database.PagewiseDataRepository
import app.pagewise.core.model.VocabularyEntry
import app.pagewise.core.ui.components.EmptyStateView
import app.pagewise.core.ui.theme.PagewiseShapes
import app.pagewise.core.ui.theme.PagewiseSpacing
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class VocabularyViewModel @Inject constructor(
    private val repository: PagewiseDataRepository,
) : ViewModel() {
    val entries: StateFlow<List<VocabularyEntry>> = repository.observeVocabulary()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun deleteEntry(id: String) {
        viewModelScope.launch { repository.deleteVocabulary(id) }
    }

    fun exportAsMarkdown(): String = buildString {
        appendLine("# Pagewise Vocabulary")
        appendLine()
        for (entry in entries.value) {
            appendLine("## ${entry.word}")
            entry.bookTitle?.let { appendLine("*From $it*") }
            if (entry.contextSentence.isNotBlank()) appendLine("> ${entry.contextSentence}")
            entry.definition?.let { appendLine("**Definition:** $it") }
            appendLine()
        }
    }.trimEnd()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VocabularyScreen(
    viewModel: VocabularyViewModel,
    onBack: () -> Unit,
) {
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Vocabulary", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (entries.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/markdown"
                                    putExtra(Intent.EXTRA_TEXT, viewModel.exportAsMarkdown())
                                }
                                context.startActivity(Intent.createChooser(intent, "Export vocabulary"))
                            },
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = "Export vocabulary")
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        if (entries.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                EmptyStateView(
                    title = "No saved words yet",
                    message = "Select a word while reading and choose \"Save word\" to keep it with its sentence context.",
                    primaryActionLabel = "Go back",
                    onPrimaryAction = onBack,
                )
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                items(entries, key = { it.id }) { entry ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(PagewiseSpacing.base),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(entry.word, style = MaterialTheme.typography.titleMedium)
                            if (entry.contextSentence.isNotBlank()) {
                                Text(
                                    "\"${entry.contextSentence}\"",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Serif),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            entry.bookTitle?.let {
                                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        IconButton(onClick = { viewModel.deleteEntry(entry.id) }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete word")
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

data class DiagnosticsSummary(
    val bookCount: Int = 0,
    val highlightCount: Int = 0,
    val bookmarkCount: Int = 0,
    val sessionCount: Int = 0,
    val vocabularyCount: Int = 0,
)

@HiltViewModel
class DiagnosticsViewModel @Inject constructor(
    repository: PagewiseDataRepository,
) : ViewModel() {
    val summary: StateFlow<DiagnosticsSummary> = combine(
        repository.observeBooks(),
        repository.observeAllHighlights(),
        repository.observeAllBookmarks(),
        repository.observeAllSessions(),
        repository.observeVocabulary(),
    ) { books, highlights, bookmarks, sessions, vocab ->
        DiagnosticsSummary(
            bookCount = books.size,
            highlightCount = highlights.size,
            bookmarkCount = bookmarks.size,
            sessionCount = sessions.size,
            vocabularyCount = vocab.size,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DiagnosticsSummary())
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsScreen(
    viewModel: DiagnosticsViewModel,
    onBack: () -> Unit,
) {
    val s by viewModel.summary.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Diagnostics", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val report = buildString {
                                appendLine("Pagewise Diagnostics")
                                appendLine("Books: ${s.bookCount}")
                                appendLine("Highlights: ${s.highlightCount}")
                                appendLine("Bookmarks: ${s.bookmarkCount}")
                                appendLine("Reading sessions: ${s.sessionCount}")
                                appendLine("Vocabulary entries: ${s.vocabularyCount}")
                                appendLine("Android SDK: ${android.os.Build.VERSION.SDK_INT}")
                            }
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, report)
                            }
                            context.startActivity(Intent.createChooser(intent, "Share diagnostics"))
                        },
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = "Share diagnostics")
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
            verticalArrangement = Arrangement.spacedBy(PagewiseSpacing.md),
        ) {
            Text(
                "Local-only health snapshot. Nothing leaves your device unless you tap share.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Surface(shape = PagewiseShapes.card, color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(PagewiseSpacing.base), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Books indexed: ${s.bookCount}", style = MaterialTheme.typography.bodyLarge)
                    Text("Highlights stored: ${s.highlightCount}", style = MaterialTheme.typography.bodyLarge)
                    Text("Bookmarks stored: ${s.bookmarkCount}", style = MaterialTheme.typography.bodyLarge)
                    Text("Reading sessions: ${s.sessionCount}", style = MaterialTheme.typography.bodyLarge)
                    Text("Saved vocabulary: ${s.vocabularyCount}", style = MaterialTheme.typography.bodyLarge)
                    Text("Android API level: ${android.os.Build.VERSION.SDK_INT}", style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}
