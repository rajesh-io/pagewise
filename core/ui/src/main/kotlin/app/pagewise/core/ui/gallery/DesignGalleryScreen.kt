package app.pagewise.core.ui.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.pagewise.core.model.Book
import app.pagewise.core.model.ContrastUtils
import app.pagewise.core.model.ReadingStatus
import app.pagewise.core.model.ReadingTheme
import app.pagewise.core.ui.components.ContinueReadingCard
import app.pagewise.core.ui.components.EmptyStateView
import app.pagewise.core.ui.components.ReaderSliderRow
import app.pagewise.core.ui.components.ShelfRow
import app.pagewise.core.ui.components.SkeletonBookGrid
import app.pagewise.core.ui.components.ThemeChoiceChip
import app.pagewise.core.ui.theme.PagewiseShapes
import app.pagewise.core.ui.theme.PagewiseSpacing
import app.pagewise.core.ui.theme.PagewiseTheme
import java.util.Locale

private val SampleBooks = listOf(
    Book(
        id = "sample-1",
        uri = "",
        contentHash = "h1",
        title = "The Left Hand of Darkness",
        authors = listOf("Ursula K. Le Guin"),
        totalProgression = 0.42,
        totalWordCount = 85_000,
        status = ReadingStatus.READING,
    ),
    Book(
        id = "sample-2",
        uri = "",
        contentHash = "h2",
        title = "Invisible Cities",
        authors = listOf("Italo Calvino"),
        totalProgression = 0.78,
        totalWordCount = 35_000,
        status = ReadingStatus.READING,
    ),
    Book(
        id = "sample-3",
        uri = "",
        contentHash = "h3",
        title = "Piranesi",
        authors = listOf("Susanna Clarke"),
        totalProgression = 0.0,
        status = ReadingStatus.UNREAD,
    ),
)

/**
 * Debug-only design gallery rendering every Pagewise component and reading theme
 * along with live WCAG contrast ratio readouts.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DesignGalleryScreen(
    onBack: () -> Unit = {},
) {
    var selectedTheme by remember { mutableStateOf(ReadingTheme.PAPER) }
    var fontSize by remember { mutableFloatStateOf(18f) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Design Gallery", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Text("←") }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(vertical = PagewiseSpacing.base),
            verticalArrangement = Arrangement.spacedBy(PagewiseSpacing.section),
        ) {
            Column(modifier = Modifier.padding(horizontal = PagewiseSpacing.base)) {
                Text("Reading Themes & Contrast", style = MaterialTheme.typography.titleLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(PagewiseSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(PagewiseSpacing.sm),
                    modifier = Modifier.padding(top = PagewiseSpacing.sm),
                ) {
                    ReadingTheme.entries.filter { it != ReadingTheme.CUSTOM }.forEach { theme ->
                        ThemeChoiceChip(
                            theme = theme,
                            selected = selectedTheme == theme,
                            onClick = { selectedTheme = theme },
                        )
                    }
                }
                val ratio = ContrastUtils.contrastRatio(selectedTheme.bodyTextHex, selectedTheme.backgroundHex)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = PagewiseSpacing.md)
                        .background(Color(selectedTheme.backgroundHex), PagewiseShapes.card)
                        .padding(PagewiseSpacing.base),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(PagewiseSpacing.xs)) {
                        Text(
                            text = "It was the best of times, calm and warm like a paperback in morning light.",
                            style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Serif),
                            color = Color(selectedTheme.bodyTextHex),
                        )
                        Text(
                            text = String.format(Locale.US, "%s contrast ratio: %.2f:1", selectedTheme.displayName, ratio),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(selectedTheme.linkHex),
                        )
                    }
                }
            }

            ContinueReadingCard(
                book = SampleBooks.first(),
                wordsPerMinute = 240,
                onContinue = {},
                modifier = Modifier.padding(horizontal = PagewiseSpacing.base),
            )

            ShelfRow(
                title = "Recent",
                books = SampleBooks,
                onBookClick = {},
                actionLabel = "See all",
                onAction = {},
            )

            ReaderSliderRow(
                label = "Font size",
                valueText = "${fontSize.toInt()} sp",
                value = fontSize,
                valueRange = 12f..32f,
                onValueChange = { fontSize = it },
                modifier = Modifier.padding(horizontal = PagewiseSpacing.base),
            )

            SkeletonBookGrid(columns = 3, rows = 1)

            EmptyStateView(
                title = "Your library is quiet",
                message = "Add an EPUB file or pick a folder to start reading offline.",
                primaryActionLabel = "Add a book",
                onPrimaryAction = {},
                secondaryActionLabel = "Pick a folder",
                onSecondaryAction = {},
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 390)
@Composable
private fun DesignGalleryLightPreview() {
    PagewiseTheme(darkTheme = false) { DesignGalleryScreen() }
}

@Preview(showBackground = true, widthDp = 390)
@Composable
private fun DesignGalleryDarkPreview() {
    PagewiseTheme(darkTheme = true) { DesignGalleryScreen() }
}

@Preview(showBackground = true, widthDp = 390, fontScale = 2.0f)
@Composable
private fun DesignGalleryLargeFontPreview() {
    PagewiseTheme(darkTheme = false) { DesignGalleryScreen() }
}

@Preview(showBackground = true, widthDp = 840)
@Composable
private fun DesignGalleryTabletPreview() {
    PagewiseTheme(darkTheme = false) { DesignGalleryScreen() }
}
