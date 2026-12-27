package app.pagewise.feature.opds

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.pagewise.core.database.PagewiseDataRepository
import app.pagewise.core.model.OpdsCatalog
import app.pagewise.core.model.OpdsEntry
import app.pagewise.core.model.OpdsFeed
import app.pagewise.core.ui.theme.PagewiseSpacing
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.readium.r2.opds.OPDS1Parser
import org.readium.r2.opds.OPDS2Parser
import org.readium.r2.shared.util.Url
import javax.inject.Inject

data class OpdsUiState(
    val catalogs: List<OpdsCatalog> = emptyList(),
    val activeFeed: OpdsFeed? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class OpdsViewModel @Inject constructor(
    private val repository: PagewiseDataRepository,
) : ViewModel() {
    private val client = OkHttpClient()
    private val feedState = MutableStateFlow<OpdsFeed?>(null)
    private val loadingState = MutableStateFlow(false)
    private val errorState = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch { repository.ensureDefaultOpdsCatalogs() }
    }

    val uiState: StateFlow<OpdsUiState> = combine(
        repository.observeOpdsCatalogs(),
        feedState,
        loadingState,
        errorState,
    ) { catalogs, feed, loading, error ->
        OpdsUiState(catalogs, feed, loading, error)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OpdsUiState())

    fun openCatalog(url: String, title: String) {
        viewModelScope.launch {
            loadingState.value = true
            errorState.value = null
            val result = withContext(Dispatchers.IO) { fetchAndParseFeed(url, title) }
            result.onSuccess { feedState.value = it }
                .onFailure { errorState.value = it.message ?: "Offline or unreachable catalog" }
            loadingState.value = false
        }
    }

    fun closeFeed() {
        feedState.value = null
        errorState.value = null
    }

    fun addCatalog(name: String, url: String) {
        if (name.isBlank() || url.isBlank()) return
        viewModelScope.launch {
            repository.saveOpdsCatalog(OpdsCatalog(name = name.trim(), url = url.trim()))
        }
    }

    private fun fetchAndParseFeed(urlString: String, fallbackTitle: String): Result<OpdsFeed> = runCatching {
        val request = Request.Builder().url(urlString).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Catalog returned HTTP ${response.code}")
            val bytes = response.body?.bytes() ?: error("Empty response")
            val contentType = response.header("Content-Type").orEmpty()
            val url = Url(urlString) ?: error("Invalid catalog URL")
            val parsed = if (contentType.contains("json") || bytes.firstOrNull() == '{'.code.toByte()) {
                OPDS2Parser.parse(bytes, url)
            } else {
                OPDS1Parser.parse(bytes, url)
            }
            val feed = parsed.feed ?: error("Unrecognized OPDS feed")
            OpdsFeed(
                title = feed.title.ifBlank { fallbackTitle },
                url = urlString,
                entries = feed.publications.mapIndexed { idx, pub ->
                    val acq = pub.links.firstOrNull { it.rels.any { r -> r.contains("acquisition") } }
                    OpdsEntry(
                        id = pub.metadata.identifier ?: "$urlString#$idx",
                        title = pub.metadata.title ?: "Untitled",
                        authors = pub.metadata.authors.map { it.name },
                        summary = pub.metadata.description,
                        acquisitionUrl = acq?.href?.toString(),
                        acquisitionMimeType = acq?.mediaType?.toString(),
                        language = pub.metadata.languages.firstOrNull(),
                    )
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpdsScreen(
    viewModel: OpdsViewModel,
    onBack: () -> Unit,
    onDownloadEpub: (url: String) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showAddDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.activeFeed?.title ?: "OPDS Catalogs", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (state.activeFeed != null) viewModel.closeFeed() else onBack()
                        },
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (state.activeFeed == null) {
                        IconButton(onClick = { showAddDialog = true }) {
                            Icon(Icons.Outlined.Add, contentDescription = "Add OPDS catalog")
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            if (state.isLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.error?.let { err ->
                Text(
                    text = err,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(PagewiseSpacing.base),
                )
            }
            val feed = state.activeFeed
            if (feed == null) {
                LazyColumn {
                    items(state.catalogs, key = { it.id }) { catalog ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.openCatalog(catalog.url, catalog.name) }
                                .padding(PagewiseSpacing.base),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(catalog.name, style = MaterialTheme.typography.titleMedium)
                            catalog.description?.let {
                                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(catalog.url, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            } else {
                LazyColumn {
                    items(feed.entries, key = { it.id }) { entry ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(PagewiseSpacing.base),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(entry.title, style = MaterialTheme.typography.titleMedium)
                                if (entry.authors.isNotEmpty()) {
                                    Text(entry.authors.joinToString(", "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            entry.acquisitionUrl?.let { url ->
                                IconButton(onClick = { onDownloadEpub(url) }) {
                                    Icon(Icons.Outlined.Download, contentDescription = "Download ${entry.title}")
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add OPDS catalog") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(PagewiseSpacing.sm)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") })
                    OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("OPDS URL") })
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.addCatalog(name, url); showAddDialog = false }) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
            },
        )
    }
}
