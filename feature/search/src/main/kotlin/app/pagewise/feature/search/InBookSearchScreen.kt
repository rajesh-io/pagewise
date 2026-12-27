package app.pagewise.feature.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.pagewise.core.readium.PublicationEngine
import app.pagewise.core.readium.SearchHit
import app.pagewise.core.ui.theme.PagewiseSpacing
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class InBookSearchUiState(
    val query: String = "",
    val hits: List<SearchHit> = emptyList(),
    val history: List<String> = emptyList(),
    val isSearching: Boolean = false,
)

@HiltViewModel
class InBookSearchViewModel @Inject constructor(
    private val publicationEngine: PublicationEngine,
) : ViewModel() {
    private val _uiState = MutableStateFlow(InBookSearchUiState())
    val uiState: StateFlow<InBookSearchUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var currentBookPath: String? = null

    fun bindBook(filePath: String) {
        currentBookPath = filePath
    }

    fun updateQuery(query: String) {
        _uiState.update { it.copy(query = query) }
    }

    fun runSearch(query: String = _uiState.value.query) {
        val trimmed = query.trim()
        val path = currentBookPath ?: return
        if (trimmed.isEmpty()) return
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    query = trimmed,
                    hits = emptyList(),
                    isSearching = true,
                    history = (listOf(trimmed) + it.history).distinct().take(10),
                )
            }
            val pub = publicationEngine.openPublication(path).getOrNull()
            if (pub == null) {
                _uiState.update { it.copy(isSearching = false) }
                return@launch
            }
            try {
                publicationEngine.search(pub, trimmed).collect { hit ->
                    _uiState.update { it.copy(hits = it.hits + hit) }
                }
            } finally {
                pub.close()
                _uiState.update { it.copy(isSearching = false) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InBookSearchScreen(
    viewModel: InBookSearchViewModel,
    onBack: () -> Unit,
    onSelectHit: (locatorJson: String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = {
                            viewModel.updateQuery(it)
                            if (it.length >= 3) viewModel.runSearch(it)
                        },
                        placeholder = { Text("Search in book") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        trailingIcon = {
                            if (state.query.isNotEmpty()) {
                                IconButton(onClick = { viewModel.updateQuery("") }) {
                                    Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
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
            if (state.isSearching) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            val grouped = state.hits.groupBy { it.chapterTitle ?: "Book" }
            LazyColumn(contentPadding = PaddingValues(vertical = PagewiseSpacing.sm)) {
                if (state.hits.isEmpty() && !state.isSearching && state.history.isNotEmpty()) {
                    item {
                        Text(
                            "Recent searches",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(PagewiseSpacing.base),
                        )
                    }
                    items(state.history) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.runSearch(item) }
                                .padding(horizontal = PagewiseSpacing.base, vertical = PagewiseSpacing.md),
                        ) {
                            Text(item, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                } else {
                    grouped.forEach { (chapter, hits) ->
                        item(key = "header-$chapter") {
                            Text(
                                text = "$chapter (${hits.size})",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(
                                    horizontal = PagewiseSpacing.base,
                                    vertical = PagewiseSpacing.sm,
                                ),
                            )
                        }
                        items(hits) { hit ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectHit(hit.locatorJson) }
                                    .padding(horizontal = PagewiseSpacing.base, vertical = PagewiseSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(PagewiseSpacing.xs),
                            ) {
                                Text(
                                    text = buildAnnotatedString {
                                        append(hit.beforeText)
                                        withStyle(
                                            SpanStyle(
                                                fontWeight = FontWeight.Bold,
                                                background = MaterialTheme.colorScheme.primaryContainer,
                                            ),
                                        ) {
                                            append(hit.matchText)
                                        }
                                        append(hit.afterText)
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                    text = "${(hit.totalProgression * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }
    }
}
