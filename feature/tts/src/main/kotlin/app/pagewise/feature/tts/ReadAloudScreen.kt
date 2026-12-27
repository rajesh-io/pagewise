package app.pagewise.feature.tts

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.pagewise.core.datastore.SettingsRepository
import app.pagewise.core.model.PronunciationRule
import app.pagewise.core.model.ReaderSettings
import app.pagewise.core.model.SleepTimerOption
import app.pagewise.core.ui.components.ReaderSliderRow
import app.pagewise.core.ui.theme.PagewiseSpacing
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Applies user-defined pronunciation override rules for TTS playback.
 */
object PronunciationProcessor {
    fun applyRules(text: String, rules: List<PronunciationRule>, language: String?): String {
        var result = text
        for (rule in rules) {
            if (rule.pattern.isEmpty()) continue
            if (language != null && rule.language.isNotBlank() && !language.startsWith(rule.language, ignoreCase = true)) {
                continue
            }
            result = result.replace(rule.pattern, rule.replacement, ignoreCase = true)
        }
        return result
    }
}

data class ReadAloudUiState(
    val isPlaying: Boolean = false,
    val speed: Float = 1.0f,
    val pitch: Float = 1.0f,
    val sleepTimer: SleepTimerOption = SleepTimerOption.OFF,
    val currentUtterance: String = "Ready to read aloud using installed Android TTS voices.",
    val settings: ReaderSettings = ReaderSettings(),
)

@HiltViewModel
class ReadAloudViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ReadAloudUiState())
    val uiState: StateFlow<ReadAloudUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepository.settingsFlow.collect { s ->
                _uiState.update { it.copy(speed = s.ttsSpeed, pitch = s.ttsPitch, settings = s) }
            }
        }
    }

    fun togglePlayPause() {
        _uiState.update { it.copy(isPlaying = !it.isPlaying) }
    }

    fun setSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 3.0f)
        _uiState.update { it.copy(speed = clamped) }
        viewModelScope.launch { settingsRepository.updateSettings { it.copy(ttsSpeed = clamped) } }
    }

    fun setPitch(pitch: Float) {
        val clamped = pitch.coerceIn(0.5f, 2.0f)
        _uiState.update { it.copy(pitch = clamped) }
        viewModelScope.launch { settingsRepository.updateSettings { it.copy(ttsPitch = clamped) } }
    }

    fun setSleepTimer(option: SleepTimerOption) {
        _uiState.update { it.copy(sleepTimer = option) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadAloudScreen(
    viewModel: ReadAloudViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Read aloud", style = MaterialTheme.typography.titleLarge) },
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
                .padding(innerPadding)
                .padding(PagewiseSpacing.base),
            verticalArrangement = Arrangement.spacedBy(PagewiseSpacing.section),
        ) {
            Text(
                text = state.currentUtterance,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { }) {
                    Icon(Icons.Outlined.SkipPrevious, contentDescription = "Previous sentence")
                }
                FilledIconButton(onClick = viewModel::togglePlayPause) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                    )
                }
                IconButton(onClick = { }) {
                    Icon(Icons.Outlined.SkipNext, contentDescription = "Next sentence")
                }
            }

            ReaderSliderRow(
                label = "Speed",
                valueText = String.format("%.2fx", state.speed),
                value = state.speed,
                valueRange = 0.5f..3.0f,
                onValueChange = viewModel::setSpeed,
            )

            ReaderSliderRow(
                label = "Pitch",
                valueText = String.format("%.2fx", state.pitch),
                value = state.pitch,
                valueRange = 0.5f..2.0f,
                onValueChange = viewModel::setPitch,
            )

            Column(verticalArrangement = Arrangement.spacedBy(PagewiseSpacing.sm)) {
                Text("Sleep timer", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(PagewiseSpacing.sm),
                ) {
                    SleepTimerOption.entries.forEach { option ->
                        FilterChip(
                            selected = state.sleepTimer == option,
                            onClick = { viewModel.setSleepTimer(option) },
                            label = { Text(option.label) },
                        )
                    }
                }
            }

            Text(
                text = "Uses Android TTS voices & Media3 lock screen controls with synced sentence highlights.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}
