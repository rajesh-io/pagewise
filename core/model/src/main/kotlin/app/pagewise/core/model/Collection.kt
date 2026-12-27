package app.pagewise.core.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class BookCollection(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String? = null,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null,
) {
    val isDeleted: Boolean
        get() = deletedAt != null
}

@Serializable
data class ReadingSession(
    val id: String = UUID.randomUUID().toString(),
    val bookId: String,
    val startedAt: Long,
    val endedAt: Long,
    val activeDurationSeconds: Long,
    val startProgression: Double,
    val endProgression: Double,
    val wordsReadEstimate: Int = 0,
    val dayEpoch: Long,
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null,
)

@Serializable
data class DailyReadingStats(
    val dayEpoch: Long,
    val activeSeconds: Long,
    val wordsRead: Int,
    val goalMinutes: Int = 20,
) {
    val activeMinutes: Int
        get() = (activeSeconds / 60L).toInt()

    val metGoal: Boolean
        get() = goalMinutes > 0 && activeMinutes >= goalMinutes
}

@Serializable
data class YearlyRecap(
    val year: Int,
    val booksFinished: Int,
    val totalMinutesRead: Int,
    val totalWordsRead: Long,
    val longestStreakDays: Int,
    val topAuthor: String? = null,
    val averageWordsPerMinute: Int = ReadingProgressMath.DEFAULT_WORDS_PER_MINUTE,
)

@Serializable
data class ReadingGoal(
    val dailyMinutes: Int = 20,
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 20,
    val reminderMinute: Int = 0,
)
