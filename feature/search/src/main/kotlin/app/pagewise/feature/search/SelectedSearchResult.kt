package app.pagewise.feature.search

import androidx.compose.runtime.Immutable

/**
 * In-memory handoff for returning the selected Readium Locator JSON from
 * InBookSearchScreen back to ReaderScreen cleanly across navigation.
 */
@Immutable
data class SelectedSearchResult(
    val locatorJson: String,
    val timestamp: Long = System.currentTimeMillis(),
)
