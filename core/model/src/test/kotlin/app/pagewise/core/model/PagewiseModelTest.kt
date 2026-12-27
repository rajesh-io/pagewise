package app.pagewise.core.model

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Test

class PagewiseModelTest {
    @Test
    fun readingThemes_meetWcagContrastTargets() {
        val paperRatio = ContrastUtils.contrastRatio(ReadingTheme.PAPER.bodyTextHex, ReadingTheme.PAPER.backgroundHex)
        val nightRatio = ContrastUtils.contrastRatio(ReadingTheme.NIGHT.bodyTextHex, ReadingTheme.NIGHT.backgroundHex)
        assertThat(paperRatio).isAtLeast(7.0)
        assertThat(nightRatio).isAtLeast(7.0)

        for (theme in ReadingTheme.entries) {
            val ratio = ContrastUtils.contrastRatio(theme.bodyTextHex, theme.backgroundHex)
            assertThat(ratio).isAtLeast(4.5)
        }
    }

    @Test
    fun textNormalization_matchesDiacriticsAndWhitespace() {
        assertThat(TextNormalization.matches("José Saramago — Blindness", "jose saramago")).isTrue()
        assertThat(TextNormalization.matches("Café   de Flore", "cafe de flore")).isTrue()
        assertThat(TextNormalization.matches("Dune", "hyperion")).isFalse()
    }

    @Test
    fun readingProgressMath_estimatesTimeLeftAndFinishThreshold() {
        val est = ReadingProgressMath.estimateTimeLeft(
            totalProgression = 0.5,
            chapterProgression = 0.25,
            totalWordCount = 60_000,
            wordsPerMinute = 250,
            totalChapters = 10,
        )
        assertThat(est.bookMinutesLeft).isEqualTo(120)
        assertThat(est.chapterMinutesLeft).isEqualTo(18)
        assertThat(est.pagesLeftInChapter).isGreaterThan(0)
        assertThat(ReadingProgressMath.shouldMarkFinished(0.98)).isTrue()
        assertThat(ReadingProgressMath.shouldMarkFinished(0.97)).isFalse()
        assertThat(ReadingProgressMath.formatDurationMinutes(125)).isEqualTo("2h 5m")
        assertThat(ReadingProgressMath.formatDurationMinutes(45)).isEqualTo("45m")
    }

    @Test
    fun syncMergeEngine_handlesFurthestReadAndTombstones() {
        val localPos = BookPosition(
            id = "p1",
            bookId = "b1",
            deviceId = "phone",
            locatorJson = "{}",
            href = "ch1.xhtml",
            totalProgression = 0.20,
            updatedAt = 200L,
        )
        val remotePos = BookPosition(
            id = "p2",
            bookId = "b1",
            deviceId = "tablet",
            locatorJson = "{}",
            href = "ch4.xhtml",
            totalProgression = 0.55,
            updatedAt = 100L,
        )
        val mergedPos = SyncMergeEngine.mergePosition(localPos, remotePos)!!
        assertThat(mergedPos.winner.deviceId).isEqualTo("phone") // last-write-wins
        assertThat(mergedPos.conflictPrompt).isNotNull()
        assertThat(mergedPos.conflictPrompt!!.furthestPosition.deviceId).isEqualTo("tablet")

        val active = Highlight(
            id = "h1",
            bookId = "b1",
            locatorJson = "{}",
            href = "ch1.xhtml",
            selectedText = "Quote",
            updatedAt = 100L,
            deletedAt = null,
        )
        val tombstone = active.copy(updatedAt = 100L, deletedAt = 100L)
        val merged = SyncMergeEngine.mergeHighlights(listOf(active), listOf(tombstone))
        assertThat(merged).hasSize(1)
        assertThat(merged.first().isDeleted).isTrue()
    }

    @Test
    fun annotationExporter_producesMarkdownHtmlJsonAndPlainText() {
        val highlight = Highlight(
            id = "h1",
            bookId = "b1",
            locatorJson = "{}",
            href = "ch1.xhtml",
            totalProgression = 0.35,
            chapterTitle = "Chapter 1",
            selectedText = "All we have to decide is what to do with the time that is given us.",
            note = "Key theme",
            color = HighlightColor.AMBER,
        )
        val bookmark = Bookmark(
            id = "bm1",
            bookId = "b1",
            locatorJson = "{}",
            href = "ch2.xhtml",
            totalProgression = 0.5,
            label = "Council",
        )

        val md = AnnotationExporter.export(AnnotationExportFormat.MARKDOWN, "LOTR", "Tolkien", listOf(highlight), listOf(bookmark))
        assertThat(md).contains("# LOTR")
        assertThat(md).contains("> All we have to decide")
        assertThat(md).contains("**Note:** Key theme")

        val html = AnnotationExporter.export(AnnotationExportFormat.HTML, "LOTR", "Tolkien", listOf(highlight), listOf(bookmark))
        assertThat(html).contains("<blockquote>")

        val json = AnnotationExporter.export(AnnotationExportFormat.JSON, "LOTR", "Tolkien", listOf(highlight), listOf(bookmark))
        assertThat(json).contains("\"selectedText\"")

        val txt = AnnotationExporter.export(AnnotationExportFormat.PLAIN_TEXT, "LOTR", "Tolkien", listOf(highlight), listOf(bookmark))
        assertThat(txt).contains("Note: Key theme")
    }

    @Test
    fun externalAnnotationImporter_parsesCalibreAndMoonPlus() {
        val calibreJson = """[{"highlighted_text":"A good quote","notes":"Nice","spine_name":"ch1.xhtml","toc_family_titles":["Part 1","Ch 1"]}]"""
        val fromCalibre = ExternalAnnotationImporter.fromCalibreJson("b1", calibreJson)
        assertThat(fromCalibre).hasSize(1)
        assertThat(fromCalibre.first().selectedText).isEqualTo("A good quote")
        assertThat(fromCalibre.first().chapterTitle).isEqualTo("Ch 1")

        val moonText = "Chapter 2\nHighlighted passage\n#\nChapter 3\nAnother passage"
        val fromMoon = ExternalAnnotationImporter.fromMoonPlusText("b1", moonText)
        assertThat(fromMoon).hasSize(2)
    }

    @Test
    fun backupPayload_roundTripsThroughKotlinxSerialization() {
        val payload = BackupPayload(
            books = listOf(Book(id = "b1", uri = "/books/b1.epub", contentHash = "abc", title = "Dune", authors = listOf("Frank Herbert"))),
            settings = ReaderSettings(fontSizeSp = 20f, theme = ReadingTheme.SEPIA),
        )
        val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
        val encoded = json.encodeToString(payload)
        val decoded = json.decodeFromString<BackupPayload>(encoded)
        assertThat(decoded.books.single().title).isEqualTo("Dune")
        assertThat(decoded.settings?.theme).isEqualTo(ReadingTheme.SEPIA)
        assertThat(decoded.settings?.fontSizeSp).isEqualTo(20f)
    }
}
