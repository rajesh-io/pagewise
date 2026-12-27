package app.pagewise.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.pagewise.core.datastore.SettingsRepository
import app.pagewise.core.model.ReaderSettings
import app.pagewise.core.ui.theme.PagewiseSpacing
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Dictionary & web lookup helper supporting offline ColorDict-compatible intents
 * and optional user-initiated Wikipedia / Wiktionary lookup fallback.
 */
object DictionaryHelper {
    fun buildLookupIntent(word: String): Intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, word.trim())
    }

    fun buildWikipediaUrl(word: String, language: String = "en"): String =
        "https://$language.wikipedia.org/wiki/${Uri.encode(word.trim())}"

    fun buildWiktionaryUrl(word: String, language: String = "en"): String =
        "https://$language.wiktionary.org/wiki/${Uri.encode(word.trim())}"

    fun launchWebLookup(context: Context, word: String, source: String) {
        val url = if (source.equals("Wiktionary", ignoreCase = true)) {
            buildWiktionaryUrl(word)
        } else {
            buildWikipediaUrl(word)
        }
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
) : ViewModel() {
    val settings: StateFlow<ReaderSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReaderSettings())

    fun update(transform: (ReaderSettings) -> ReaderSettings) {
        viewModelScope.launch { settingsRepository.updateSettings(transform) }
    }

    fun resetSettings() {
        viewModelScope.launch { settingsRepository.resetSettings() }
    }
}

private data class SettingRowItem(
    val section: String,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val checked: Boolean? = null,
    val onToggle: ((Boolean) -> Unit)? = null,
    val onClick: (() -> Unit)? = null,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onOpenGallery: (() -> Unit)? = null,
    onOpenVocabulary: (() -> Unit)? = null,
    onOpenDiagnostics: (() -> Unit)? = null,
    onExportBackup: (() -> Unit)? = null,
    onRestoreBackup: (() -> Unit)? = null,
) {
    val s by viewModel.settings.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }

    val items = listOf(
        SettingRowItem(
            "Appearance",
            "Follow system dark mode",
            "Automatically switch between Paper and Night themes.",
            Icons.Outlined.Palette,
            checked = s.followSystemDarkMode,
            onToggle = { v -> viewModel.update { it.copy(followSystemDarkMode = v) } },
        ),
        SettingRowItem(
            "Appearance",
            "Material You dynamic chrome",
            "Tint app chrome from your wallpaper while keeping reading pages untouched.",
            Icons.Outlined.Palette,
            checked = s.useDynamicColorForChrome,
            onToggle = { v -> viewModel.update { it.copy(useDynamicColorForChrome = v) } },
        ),
        SettingRowItem(
            "Reading behavior",
            "Volume keys turn pages",
            "Use hardware volume buttons to navigate forward and back.",
            Icons.Outlined.AutoStories,
            checked = s.volumeKeysTurnPages,
            onToggle = { v -> viewModel.update { it.copy(volumeKeysTurnPages = v) } },
        ),
        SettingRowItem(
            "Reading behavior",
            "Keep screen awake",
            "Prevent screen timeout while reading.",
            Icons.Outlined.AutoStories,
            checked = s.keepScreenOn,
            onToggle = { v -> viewModel.update { it.copy(keepScreenOn = v) } },
        ),
        SettingRowItem(
            "Reading behavior",
            "Edge brightness swipe",
            "Swipe vertically along the left edge to adjust brightness.",
            Icons.Outlined.AutoStories,
            checked = s.edgeBrightnessSwipe,
            onToggle = { v -> viewModel.update { it.copy(edgeBrightnessSwipe = v) } },
        ),
        SettingRowItem(
            "Reading behavior",
            "Haptic feedback",
            "Subtle tactile confirmation on toggles and highlights.",
            Icons.Outlined.AutoStories,
            checked = s.hapticsEnabled,
            onToggle = { v -> viewModel.update { it.copy(hapticsEnabled = v) } },
        ),
        SettingRowItem(
            "Accessibility",
            "E-ink mode",
            "Pure black-and-white palette, zero animations, thicker borders.",
            Icons.Outlined.AccessibilityNew,
            checked = s.einkMode,
            onToggle = { v -> viewModel.update { it.copy(einkMode = v) } },
        ),
        SettingRowItem(
            "Accessibility",
            "Reduce motion",
            "Disable page-turn and transition animations.",
            Icons.Outlined.AccessibilityNew,
            checked = s.reduceMotion,
            onToggle = { v -> viewModel.update { it.copy(reduceMotion = v) } },
        ),
        SettingRowItem(
            "Accessibility",
            "Bionic reading mode",
            "Optional bold word-lead emphasis (off by default).",
            Icons.Outlined.AccessibilityNew,
            checked = s.bionicReading,
            onToggle = { v -> viewModel.update { it.copy(bionicReading = v) } },
        ),
        SettingRowItem(
            "Stats & goals",
            "Local reading statistics",
            "Track active reading time and speed strictly on-device.",
            Icons.Outlined.BarChart,
            checked = s.statsEnabled,
            onToggle = { v -> viewModel.update { it.copy(statsEnabled = v) } },
        ),
        SettingRowItem(
            "Dictionary & translation",
            "Web lookup source: ${s.webLookupSource}",
            "Tap to toggle between Wikipedia and Wiktionary fallback.",
            Icons.Outlined.Translate,
            onClick = {
                viewModel.update {
                    it.copy(webLookupSource = if (it.webLookupSource == "Wikipedia") "Wiktionary" else "Wikipedia")
                }
            },
        ),
        SettingRowItem(
            "Backup & sync",
            "Export local backup",
            "Save library metadata, positions, annotations, and settings to one JSON file.",
            Icons.Outlined.Backup,
            onClick = onExportBackup,
        ),
        SettingRowItem(
            "Backup & sync",
            "Restore local backup",
            "Merge a Pagewise backup file with tombstone-safe conflict resolution.",
            Icons.Outlined.Backup,
            onClick = onRestoreBackup,
        ),
        SettingRowItem(
            "Privacy & security",
            "Block JavaScript in books",
            "Recommended for security. Toggle off to allow JavaScript globally.",
            Icons.Outlined.Lock,
            checked = !s.enableJavaScriptInBooksDefault,
            onToggle = { block -> viewModel.update { it.copy(enableJavaScriptInBooksDefault = !block) } },
        ),
        SettingRowItem(
            "Privacy & security",
            "Block remote resources",
            "Prevent EPUBs from making network requests while reading.",
            Icons.Outlined.Lock,
            checked = !s.allowRemoteResources,
            onToggle = { block -> viewModel.update { it.copy(allowRemoteResources = !block) } },
        ),
        SettingRowItem(
            "Dictionary & translation",
            "Saved vocabulary",
            "Review and export words looked up while reading.",
            Icons.Outlined.Translate,
            onClick = onOpenVocabulary,
        ),
        SettingRowItem(
            "Advanced",
            "Local diagnostics",
            "View database counts and share a local-only report.",
            Icons.Outlined.BugReport,
            onClick = onOpenDiagnostics,
        ),
        SettingRowItem(
            "Advanced",
            "Design Gallery",
            "Inspect all Pagewise components, themes, and WCAG contrast ratios.",
            Icons.Outlined.BugReport,
            onClick = onOpenGallery,
        ),
    )

    val filtered = if (query.isBlank()) items else items.filter {
        it.title.contains(query, ignoreCase = true) ||
            it.description.contains(query, ignoreCase = true) ||
            it.section.contains(query, ignoreCase = true)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search settings") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PagewiseSpacing.base, vertical = PagewiseSpacing.sm),
            )
            LazyColumn {
                val grouped = filtered.groupBy { it.section }
                grouped.forEach { (section, rows) ->
                    item(key = "sec-$section") {
                        Text(
                            text = section.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(
                                start = PagewiseSpacing.base,
                                end = PagewiseSpacing.base,
                                top = PagewiseSpacing.base,
                                bottom = PagewiseSpacing.xs,
                            ),
                        )
                    }
                    items(rows, key = { "${it.section}-${it.title}" }) { row ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 64.dp)
                                .clickable(enabled = row.onClick != null || row.onToggle != null) {
                                    row.onClick?.invoke() ?: row.checked?.let { row.onToggle?.invoke(!it) }
                                }
                                .padding(horizontal = PagewiseSpacing.base, vertical = PagewiseSpacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(PagewiseSpacing.base),
                        ) {
                            Icon(row.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Column(Modifier.weight(1f)) {
                                Text(row.title, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    row.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (row.checked != null && row.onToggle != null) {
                                Switch(checked = row.checked, onCheckedChange = row.onToggle)
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }
}
