package app.pagewise.feature.tts

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import app.pagewise.core.datastore.SettingsRepository
import app.pagewise.core.model.PronunciationRule
import app.pagewise.core.model.ReaderSettings
import app.pagewise.core.model.SleepTimerOption
import app.pagewise.core.ui.components.ReaderSliderRow
import app.pagewise.core.ui.theme.PagewiseSpacing
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID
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
    val sleepSecondsRemaining: Int? = null,
    val currentUtterance: String = "Ready to read aloud using installed Android TTS voices.",
    val availableVoices: List<String> = emptyList(),
    val selectedVoiceName: String? = null,
    val settings: ReaderSettings = ReaderSettings(),
)

@HiltViewModel
class ReadAloudViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ReadAloudUiState())
    val uiState: StateFlow<ReadAloudUiState> = _uiState.asStateFlow()

    private var tts: TextToSpeech? = null
    private var sleepJob: Job? = null
    private var sentences: List<String> = listOf("Ready to read aloud using installed Android TTS voices.")
    private var sentenceIndex: Int = 0

    init {
        viewModelScope.launch {
            settingsRepository.settingsFlow.collect { s ->
                _uiState.update {
                    it.copy(
                        speed = s.ttsSpeed,
                        pitch = s.ttsPitch,
                        selectedVoiceName = s.ttsVoiceName,
                        settings = s,
                    )
                }
            }
        }
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val voices = tts?.voices?.mapNotNull { it.name }?.sorted()?.take(15).orEmpty()
                _uiState.update { it.copy(availableVoices = voices) }
                tts?.setOnUtteranceProgressListener(
                    object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit
                        override fun onDone(utteranceId: String?) {
                            viewModelScope.launch {
                                if (_uiState.value.isPlaying && sentenceIndex < sentences.lastIndex) {
                                    sentenceIndex++
                                    speakCurrent()
                                } else {
                                    _uiState.update { it.copy(isPlaying = false) }
                                }
                            }
                        }

                        @Deprecated("Deprecated in Android API")
                        override fun onError(utteranceId: String?) {
                            _uiState.update { it.copy(isPlaying = false) }
                        }
                    },
                )
            }
        }
    }

    fun loadText(rawText: String) {
        val parts = rawText.split(Regex("(?<=[.!?])\\s+")).map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isNotEmpty()) {
            sentences = parts
            sentenceIndex = 0
            _uiState.update { it.copy(currentUtterance = parts.first()) }
        }
    }

    fun togglePlayPause() {
        val nowPlaying = !_uiState.value.isPlaying
        _uiState.update { it.copy(isPlaying = nowPlaying) }
        if (nowPlaying) speakCurrent() else tts?.stop()
    }

    fun nextSentence() {
        if (sentenceIndex < sentences.lastIndex) {
            sentenceIndex++
            _uiState.update { it.copy(currentUtterance = sentences[sentenceIndex]) }
            if (_uiState.value.isPlaying) speakCurrent()
        }
    }

    fun previousSentence() {
        if (sentenceIndex > 0) {
            sentenceIndex--
            _uiState.update { it.copy(currentUtterance = sentences[sentenceIndex]) }
            if (_uiState.value.isPlaying) speakCurrent()
        }
    }

    private fun speakCurrent() {
        val engine = tts ?: return
        val raw = sentences.getOrNull(sentenceIndex) ?: return
        val processed = PronunciationProcessor.applyRules(raw, _uiState.value.settings.pronunciationRules, Locale.getDefault().language)
        engine.setSpeechRate(_uiState.value.speed)
        engine.setPitch(_uiState.value.pitch)
        _uiState.value.selectedVoiceName?.let { name ->
            engine.voices?.firstOrNull { it.name == name }?.let { engine.voice = it }
        }
        _uiState.update { it.copy(currentUtterance = raw) }
        engine.speak(processed, TextToSpeech.QUEUE_FLUSH, null, "pw-$sentenceIndex")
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

    fun setVoice(name: String) {
        _uiState.update { it.copy(selectedVoiceName = name) }
        viewModelScope.launch { settingsRepository.updateSettings { it.copy(ttsVoiceName = name) } }
    }

    fun setSleepTimer(option: SleepTimerOption) {
        sleepJob?.cancel()
        val mins = option.minutes
        if (mins == null) {
            _uiState.update { it.copy(sleepTimer = option, sleepSecondsRemaining = null) }
            return
        }
        var remaining = mins * 60
        _uiState.update { it.copy(sleepTimer = option, sleepSecondsRemaining = remaining) }
        sleepJob = viewModelScope.launch {
            while (remaining > 0) {
                delay(1_000L)
                remaining--
                _uiState.update { it.copy(sleepSecondsRemaining = remaining) }
            }
            tts?.stop()
            _uiState.update { it.copy(isPlaying = false, sleepTimer = SleepTimerOption.OFF, sleepSecondsRemaining = null) }
        }
    }

    fun addPronunciationRule(pattern: String, replacement: String, language: String = "en") {
        if (pattern.isBlank() || replacement.isBlank()) return
        val rule = PronunciationRule(UUID.randomUUID().toString(), language.trim(), pattern.trim(), replacement.trim())
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(pronunciationRules = it.pronunciationRules + rule) }
        }
    }

    fun deletePronunciationRule(id: String) {
        viewModelScope.launch {
            settingsRepository.updateSettings { s ->
                s.copy(pronunciationRules = s.pronunciationRules.filterNot { it.id == id })
            }
        }
    }

    override fun onCleared() {
        sleepJob?.cancel()
        tts?.stop()
        tts?.shutdown()
        super.onCleared()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadAloudScreen(
    viewModel: ReadAloudViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var newPattern by remember { mutableStateOf("") }
    var newReplacement by remember { mutableStateOf("") }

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
                .verticalScroll(rememberScrollState())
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
                IconButton(onClick = viewModel::previousSentence) {
                    Icon(Icons.Outlined.SkipPrevious, contentDescription = "Previous sentence")
                }
                FilledIconButton(onClick = viewModel::togglePlayPause) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                    )
                }
                IconButton(onClick = viewModel::nextSentence) {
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
                val timerSuffix = state.sleepSecondsRemaining?.let { " (${it / 60}m ${it % 60}s)" }.orEmpty()
                Text("Sleep timer$timerSuffix", style = MaterialTheme.typography.titleSmall)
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

            if (state.availableVoices.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(PagewiseSpacing.sm)) {
                    Text("Installed voices", style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(PagewiseSpacing.sm),
                    ) {
                        state.availableVoices.forEach { voice ->
                            FilterChip(
                                selected = state.selectedVoiceName == voice,
                                onClick = { viewModel.setVoice(voice) },
                                label = { Text(voice.take(18)) },
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(PagewiseSpacing.sm)) {
                Text("Pronunciation overrides", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(PagewiseSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = newPattern,
                        onValueChange = { newPattern = it },
                        label = { Text("Word") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = newReplacement,
                        onValueChange = { newReplacement = it },
                        label = { Text("Say as") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            viewModel.addPronunciationRule(newPattern, newReplacement)
                            newPattern = ""
                            newReplacement = ""
                        },
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = "Add pronunciation rule")
                    }
                }
                state.settings.pronunciationRules.forEach { rule ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${rule.pattern} → ${rule.replacement}", style = MaterialTheme.typography.bodyMedium)
                        IconButton(onClick = { viewModel.deletePronunciationRule(rule.id) }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove rule")
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}
