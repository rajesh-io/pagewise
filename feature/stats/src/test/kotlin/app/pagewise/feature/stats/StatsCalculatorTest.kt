package app.pagewise.feature.stats

import app.pagewise.core.model.ReadingSession
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class StatsCalculatorTest {
    @Test
    fun computesStreakWeeklyBarsAndWpm() {
        val today = 20_000L
        val sessions = listOf(
            ReadingSession("s1", "b1", 0, 1200_000, 600, 0.0, 0.04, 2400, today),
            ReadingSession("s2", "b1", 0, 1200_000, 600, 0.04, 0.08, 2400, today - 1),
            ReadingSession("s3", "b1", 0, 1200_000, 300, 0.08, 0.10, 1200, today - 3),
        )
        assertThat(StatsCalculator.computeCurrentStreak(sessions, today)).isEqualTo(2)
        assertThat(StatsCalculator.computeWeeklyBars(sessions, today, 20)).hasSize(7)
        assertThat(StatsCalculator.computeMeasuredWpm(sessions)).isEqualTo(240)
    }
}
