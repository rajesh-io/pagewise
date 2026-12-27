package app.pagewise.feature.opds

import android.content.Context
import android.net.Uri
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
import androidx.compose.material.icons.automirrored.outlined.NavigateNext
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.pagewise.core.database.PagewiseDataRepository
import app.pagewise.core.model.OpdsCatalog
import app.pagewise.core.model.OpdsEntry
import app.pagewise.core.model.OpdsFeed
import app.pagewise.core.model.OpdsLink
import app.pagewise.core.readium.PublicationEngine
import app.pagewise.core.ui.theme.PagewiseSpacing
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import org.readium.r2.opds.OPDS1Parser
import org.readium.r2.opds.OPDS2Parser
import org.readium.r2.shared.util.Url
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import javax.inject.Inject

data class OpdsUiState(
    val catalogs: List<OpdsCatalog> = emptyList(),
    val feedStack: List<OpdsFeed> = emptyList(),
    val activeCatalog: OpdsCatalog? = null,
    val isLoading: Boolean = false,
    val message: String? = null,
    val error: String? = null,
) {
    val activeFeed: OpdsFeed? get() = feedStack.lastOrNull()
}

@HiltViewModel
class OpdsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: PagewiseDataRepository,
    private val publicationEngine: PublicationEngine,
) : ViewModel() {
    private val client = OkHttpClient()
    private val feedStackState = MutableStateFlow<List<OpdsFeed>>(emptyList())
    private val activeCatalogState = MutableStateFlow<OpdsCatalog?>(null)
    private val loadingState = MutableStateFlow(false)
    private val messageState = MutableStateFlow<String?>(null)
    private val errorState = MutableStateFlow<String?>(null)
    private val passwords = mutableMapOf<String, String>()

    init {
        viewModelScope.launch { repository.ensureDefaultOpdsCatalogs() }
    }

    val uiState: StateFlow<OpdsUiState> = combine(
        repository.observeOpdsCatalogs(),
        feedStackState,
        activeCatalogState,
        loadingState,
        messageState,
        errorState,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        OpdsUiState(
            catalogs = values[0] as List<OpdsCatalog>,
            feedStack = values[1] as List<OpdsFeed>,
            activeCatalog = values[2] as OpdsCatalog?,
            isLoading = values[3] as Boolean,
            message = values[4] as String?,
            error = values[5] as String?,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OpdsUiState())

    fun openCatalog(catalog: OpdsCatalog) {
        activeCatalogState.value = catalog
        openFeedUrl(catalog.url, catalog.name, push = false)
    }

    fun openFeedUrl(url: String, title: String, push: Boolean = true) {
        viewModelScope.launch {
            loadingState.value = true
            errorState.value = null
            val catalog = activeCatalogState.value
            val result = withContext(Dispatchers.IO) { fetchAndParseFeed(url, title, catalog) }
            result.onSuccess { feed ->
                feedStackState.value = if (push) feedStackState.value + feed else listOf(feed)
            }.onFailure {
                errorState.value = it.message ?: "Offline or unreachable catalog"
            }
            loadingState.value = false
        }
    }

    fun navigateBack(): Boolean {
        val stack = feedStackState.value
        return when {
            stack.size > 1 -> {
                feedStackState.value = stack.dropLast(1)
                true
            }
            stack.size == 1 -> {
                feedStackState.value = emptyList()
                activeCatalogState.value = null
                errorState.value = null
                true
            }
            else -> false
        }
    }

    fun addCatalog(name: String, url: String, username: String?, password: String?) {
        if (name.isBlank() || url.isBlank()) return
        val catalog = OpdsCatalog(
            name = name.trim(),
            url = url.trim(),
            username = username?.trim()?.ifEmpty { null },
            hasCredentials = !username.isNullOrBlank() && !password.isNullOrEmpty(),
        )
        if (!password.isNullOrEmpty()) passwords[catalog.id] = password
        viewModelScope.launch { repository.saveOpdsCatalog(catalog) }
    }

    fun deleteCatalog(id: String) {
        passwords.remove(id)
        viewModelScope.launch { repository.deleteOpdsCatalog(id) }
    }

    fun downloadAndImport(entry: OpdsEntry) {
        val downloadUrl = entry.acquisitionUrl ?: return
        viewModelScope.launch {
            loadingState.value = true
            errorState.value = null
            val catalog = activeCatalogState.value
            val downloadResult = withContext(Dispatchers.IO) {
                downloadToCache(downloadUrl, entry.title, catalog)
            }
            downloadResult.onSuccess { tempFile ->
                val importResult = publicationEngine.importEpubFromUri(
                    Uri.fromFile(tempFile),
                    displayNameHint = entry.title,
                )
                tempFile.delete()
                importResult.onSuccess { book ->
                    val dup = repository.findDuplicate(book.contentHash, book.identifier)
                    if (dup == null) {
                        repository.saveBook(book)
                        messageState.value = "Downloaded \"${book.title}\""
                    } else {
                        File(book.uri).delete()
                        messageState.value = "\"${dup.title}\" is already in your library"
                    }
                }.onFailure { err ->
                    errorState.value = err.message ?: "Downloaded file could not be imported"
                }
            }.onFailure { err ->
                errorState.value = err.message ?: "Download failed"
            }
            loadingState.value = false
        }
    }

    fun clearMessage() {
        messageState.value = null
    }

    private fun downloadToCache(urlString: String, title: String, catalog: OpdsCatalog?): Result<File> = runCatching {
        val builder = Request.Builder().url(urlString)
        val user = catalog?.username
        val pass = catalog?.id?.let { passwords[it] }
        if (!user.isNullOrBlank() && !pass.isNullOrEmpty()) {
            builder.header("Authorization", Credentials.basic(user, pass))
        }
        client.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) error("Download returned HTTP ${response.code}")
            val body = response.body ?: error("Empty download response")
            val cacheDir = File(context.cacheDir, "opds").apply { mkdirs() }
            val safeName = title.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(40)
            val file = File(cacheDir, "${safeName}_${UUID.randomUUID()}.epub")
            body.byteStream().use { input ->
                FileOutputStream(file).use { output -> input.copyTo(output, bufferSize = 32 * 1024) }
            }
            file
        }
    }

    private fun fetchAndParseFeed(urlString: String, fallbackTitle: String, catalog: OpdsCatalog?): Result<OpdsFeed> = runCatching {
        val builder = Request.Builder().url(urlString)
        val user = catalog?.username
        val pass = catalog?.id?.let { passwords[it] }
        if (!user.isNullOrBlank() && !pass.isNullOrEmpty()) {
            builder.header("Authorization", Credentials.basic(user, pass))
        }
        client.newCall(builder.build()).execute().use { response ->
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
            val navLinks = feed.navigation.map { link ->
                OpdsLink(
                    href = link.href.toString(),
                    title = link.title ?: link.href.toString(),
                    type = link.mediaType?.toString(),
                    rel = link.rels.firstOrNull(),
                )
            }
            val nextPage = feed.links.firstOrNull { it.rels.any { r -> r.equals("next", ignoreCase = true) } }?.href?.toString()
            OpdsFeed(
                title = feed.title.ifBlank { fallbackTitle },
                url = urlString,
                navigationLinks = navLinks,
                nextPageUrl = nextPage,
                entries = feed.publications.mapIndexed { idx, pub ->
                    val acq = pub.links.firstOrNull { link ->
                        link.rels.any { r -> r.contains("acquisition") } &&
                            (link.mediaType?.toString()?.contains("epub", ignoreCase = true) != false)
                    } ?: pub.links.firstOrNull { it.rels.any { r -> r.contains("acquisition") } }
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
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showAddDialog by remember { mutableStateOf(false) }

    LaunchedEffect(state.message) {
        state.message?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(state.activeFeed?.title ?: "OPDS Catalogs", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = { if (!viewModel.navigateBack()) onBack() }) {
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
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.openCatalog(catalog) }
                                .padding(PagewiseSpacing.base),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(catalog.name, style = MaterialTheme.typography.titleMedium)
                                catalog.description?.let {
                                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(catalog.url, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (!catalog.isBuiltIn) {
                                IconButton(onClick = { viewModel.deleteCatalog(catalog.id) }) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove catalog")
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            } else {
                LazyColumn {
                    items(feed.navigationLinks) { nav ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.openFeedUrl(nav.href, nav.title ?: "Feed", push = true) }
                                .padding(PagewiseSpacing.base),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(nav.title ?: nav.href, style = MaterialTheme.typography.titleMedium)
                            Icon(Icons.AutoMirrored.Outlined.NavigateNext, contentDescription = null)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    items(feed.entries, key = { it.id }) { entry ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(PagewiseSpacing.base),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(entry.title, style = MaterialTheme.typography.titleMedium)
                                if (entry.authors.isNotEmpty()) {
                                    Text(
                                        entry.authors.joinToString(", "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            entry.acquisitionUrl?.let {
                                IconButton(onClick = { viewModel.downloadAndImport(entry) }) {
                                    Icon(Icons.Outlined.Download, contentDescription = "Download ${entry.title}")
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    feed.nextPageUrl?.let { nextUrl ->
                        item {
                            TextButton(
                                onClick = { viewModel.openFeedUrl(nextUrl, feed.title, push = true) },
                                modifier = Modifier.fillMaxWidth().padding(PagewiseSpacing.base),
                            ) {
                                Text("Load next page")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("") }
        var username by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add OPDS catalog") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(PagewiseSpacing.sm)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") })
                    OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("OPDS URL") })
                    OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Username (optional)") })
                    OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Password (optional)") })
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.addCatalog(name, url, username, password)
                        showAddDialog = false
                    },
                ) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
            },
        )
    }
}
