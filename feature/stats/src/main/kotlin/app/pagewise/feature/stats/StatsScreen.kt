package app.pagewise.feature.stats

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.pagewise.core.database.PagewiseDataRepository
import app.pagewise.core.datastore.SettingsRepository
import app.pagewise.core.model.Book
import app.pagewise.core.model.DailyReadingStats
import app.pagewise.core.model.ReadingProgressMath
import app.pagewise.core.model.ReadingSession
import app.pagewise.core.model.ReadingStatus
import app.pagewise.core.model.YearlyRecap
import app.pagewise.core.ui.theme.PagewiseShapes
import app.pagewise.core.ui.theme.PagewiseSpacing
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate
import javax.inject.Inject

/**
 * Pure Kotlin statistics calculator for streaks, measured WPM, daily bars, and yearly recap.
 */
object StatsCalculator {
    fun computeWeeklyBars(sessions: List<ReadingSession>, todayEpoch: Long, goalMinutes: Int): List<DailyReadingStats> {
        val byDay = sessions.groupBy { it.dayEpoch }
        return (6 downTo 0).map { offset ->
            val day = todayEpoch - offset
            val daySessions = byDay[day].orEmpty()
            DailyReadingStats(
                dayEpoch = day,
                activeSeconds = daySessions.sumOf { it.activeDurationSeconds },
                wordsRead = daySessions.sumOf { it.wordsReadEstimate },
                goalMinutes = goalMinutes,
            )
        }
    }

    fun computeCurrentStreak(sessions: List<ReadingSession>, todayEpoch: Long): Int {
        val activeDays = sessions.filter { it.activeDurationSeconds >= 60L }.map { it.dayEpoch }.toSet()
        var streak = 0
        var day = if (todayEpoch in activeDays) todayEpoch else todayEpoch - 1
        while (day in activeDays) {
            streak++
            day--
        }
        return streak
    }

    fun computeMeasuredWpm(sessions: List<ReadingSession>): Int {
        val valid = sessions.filter { it.activeDurationSeconds >= 60L && it.wordsReadEstimate > 50 }
        if (valid.isEmpty()) return ReadingProgressMath.DEFAULT_WORDS_PER_MINUTE
        val totalWords = valid.sumOf { it.wordsReadEstimate.toDouble() }
        val totalMinutes = valid.sumOf { it.activeDurationSeconds.toDouble() } / 60.0
        if (totalMinutes <= 0.0) return ReadingProgressMath.DEFAULT_WORDS_PER_MINUTE
        return (totalWords / totalMinutes).toInt().coerceIn(80, 900)
    }

    fun computeYearlyRecap(year: Int, books: List<Book>, sessions: List<ReadingSession>): YearlyRecap {
        val yearBooks = books.filter { book ->
            book.status == ReadingStatus.FINISHED && book.finishedAt != null
        }
        val totalMinutes = (sessions.sumOf { it.activeDurationSeconds } / 60L).toInt()
        val totalWords = sessions.sumOf { it.wordsReadEstimate.toLong() }
        val topAuthor = yearBooks.flatMap { it.authors }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
        return YearlyRecap(
            year = year,
            booksFinished = yearBooks.size,
            totalMinutesRead = totalMinutes,
            totalWordsRead = totalWords,
            longestStreakDays = computeCurrentStreak(sessions, LocalDate.now().toEpochDay()),
            topAuthor = topAuthor,
            averageWordsPerMinute = computeMeasuredWpm(sessions),
        )
    }
}

data class StatsUiState(
    val weeklyBars: List<DailyReadingStats> = emptyList(),
    val streakDays: Int = 0,
    val totalMinutes: Int = 0,
    val booksFinished: Int = 0,
    val measuredWpm: Int = ReadingProgressMath.DEFAULT_WORDS_PER_MINUTE,
    val yearlyRecap: YearlyRecap? = null,
    val statsEnabled: Boolean = true,
)

@HiltViewModel
class StatsViewModel @Inject constructor(
    repository: PagewiseDataRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {
    val uiState: StateFlow<StatsUiState> = combine(
        repository.observeAllSessions(),
        repository.observeBooks(),
        settingsRepository.settingsFlow,
    ) { sessions, books, settings ->
        val today = LocalDate.now().toEpochDay()
        StatsUiState(
            weeklyBars = StatsCalculator.computeWeeklyBars(sessions, today, settings.readingGoal.dailyMinutes),
            streakDays = StatsCalculator.computeCurrentStreak(sessions, today),
            totalMinutes = (sessions.sumOf { it.activeDurationSeconds } / 60L).toInt(),
            booksFinished = books.count { it.status == ReadingStatus.FINISHED },
            measuredWpm = StatsCalculator.computeMeasuredWpm(sessions),
            yearlyRecap = StatsCalculator.computeYearlyRecap(LocalDate.now().year, books, sessions),
            statsEnabled = settings.statsEnabled,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsUiState())

    fun exportStatsJson(): String = Json { prettyPrint = true }.encodeToString(uiState.value.yearlyRecap)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    viewModel: StatsViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val barColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.outlineVariant

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Reading stats", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/json"
                                putExtra(Intent.EXTRA_TEXT, viewModel.exportStatsJson())
                            }
                            context.startActivity(Intent.createChooser(intent, "Export reading stats"))
                        },
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = "Export stats")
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PagewiseSpacing.md),
            ) {
                StatTile("Streak", "${state.streakDays}d", Modifier.weight(1f))
                StatTile("Finished", "${state.booksFinished}", Modifier.weight(1f))
                StatTile("Speed", "${state.measuredWpm} wpm", Modifier.weight(1f))
            }

            Surface(
                shape = PagewiseShapes.card,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(PagewiseSpacing.base),
                    verticalArrangement = Arrangement.spacedBy(PagewiseSpacing.md),
                ) {
                    Text("Last 7 days", style = MaterialTheme.typography.titleMedium)
                    val maxSeconds = (state.weeklyBars.maxOfOrNull { it.activeSeconds } ?: 60L).coerceAtLeast(60L)
                    Canvas(modifier = Modifier.fillMaxWidth().height(140.dp)) {
                        val count = state.weeklyBars.size.coerceAtLeast(1)
                        val slotWidth = size.width / count
                        val barWidth = slotWidth * 0.56f
                        state.weeklyBars.forEachIndexed { idx, day ->
                            val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                            drawRoundRect(
                                color = trackColor,
                                topLeft = Offset(left, 0f),
                                size = Size(barWidth, size.height),
                                cornerRadius = CornerRadius(8f, 8f),
                            )
                            val frac = (day.activeSeconds.toFloat() / maxSeconds.toFloat()).coerceIn(0f, 1f)
                            val barH = size.height * frac
                            drawRoundRect(
                                color = barColor,
                                topLeft = Offset(left, size.height - barH),
                                size = Size(barWidth, barH),
                                cornerRadius = CornerRadius(8f, 8f),
                            )
                        }
                    }
                    Text(
                        text = "Total active reading: ${ReadingProgressMath.formatDurationMinutes(state.totalMinutes)} · Stored locally only.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            state.yearlyRecap?.let { recap ->
                Surface(
                    shape = PagewiseShapes.card,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(PagewiseSpacing.base),
                        verticalArrangement = Arrangement.spacedBy(PagewiseSpacing.xs),
                    ) {
                        Text("${recap.year} recap", style = MaterialTheme.typography.titleLarge)
                        Text("${recap.booksFinished} books finished · ${ReadingProgressMath.formatDurationMinutes(recap.totalMinutesRead)} read")
                        recap.topAuthor?.let { Text("Most read author: $it", style = MaterialTheme.typography.bodyMedium) }
                    }
                }
            }
            Spacer(Modifier.height(PagewiseSpacing.base))
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = PagewiseShapes.card,
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier = Modifier.padding(PagewiseSpacing.base),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(value, style = MaterialTheme.typography.headlineSmall)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
