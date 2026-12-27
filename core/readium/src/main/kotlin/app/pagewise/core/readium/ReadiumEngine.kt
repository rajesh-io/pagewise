package app.pagewise.core.readium

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import app.pagewise.core.model.Book
import app.pagewise.core.model.PublicationError
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.ReadingProgression
import org.readium.r2.shared.publication.epub.EpubLayout
import org.readium.r2.shared.publication.epub.layout
import org.readium.r2.shared.publication.services.cover
import org.readium.r2.shared.publication.services.search.search
import org.readium.r2.shared.util.AbsoluteUrl
import org.readium.r2.shared.util.Try
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.shared.util.toAbsoluteUrl
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Search hit emitted incrementally while scanning a publication.
 */
data class SearchHit(
    val locatorJson: String,
    val href: String,
    val chapterTitle: String?,
    val beforeText: String,
    val matchText: String,
    val afterText: String,
    val totalProgression: Double,
)

/**
 * Clean abstraction over the Readium Kotlin Toolkit so callers never couple tightly
 * to Readium internals and future toolkit upgrades stay isolated in `:core:readium`.
 */
interface PublicationEngine {
    suspend fun importEpubFromUri(uri: Uri, displayNameHint: String? = null): Result<Book>
    suspend fun openPublication(filePathOrUri: String): Result<Publication>
    fun mapError(throwable: Throwable): PublicationError
    fun search(publication: Publication, query: String): Flow<SearchHit>
}

@Singleton
class ReadiumPublicationEngine @Inject constructor(
    @ApplicationContext private val context: Context,
) : PublicationEngine {
    private val httpClient = DefaultHttpClient()
    private val assetRetriever = AssetRetriever(context.contentResolver, httpClient)
    private val publicationOpener = PublicationOpener(
        publicationParser = DefaultPublicationParser(
            context = context,
            assetRetriever = assetRetriever,
            httpClient = httpClient,
            pdfFactory = null, // EPUB-first in v1
        ),
        contentProtections = emptyList(),
    )

    private val booksDir: File
        get() = File(context.filesDir, "books").apply { mkdirs() }

    private val coversDir: File
        get() = File(context.filesDir, "covers").apply { mkdirs() }

    override suspend fun importEpubFromUri(uri: Uri, displayNameHint: String?): Result<Book> =
        withContext(Dispatchers.IO) {
            val tempFile = File(booksDir, "import-${UUID.randomUUID()}.epub.tmp")
            try {
                val input = context.contentResolver.openInputStream(uri)
                    ?: return@withContext Result.failure(
                        PublicationException(PublicationError.PermissionDenied("Unable to open URI: $uri")),
                    )
                input.use { src ->
                    FileOutputStream(tempFile).use { dst ->
                        src.copyTo(dst, bufferSize = 32 * 1024)
                    }
                }

                // Security validation before Readium touches the archive.
                val validation = EpubSecurityValidator.validateEpubFile(tempFile)
                if (!validation.isSafe) {
                    tempFile.delete()
                    return@withContext Result.failure(
                        PublicationException(validation.error ?: PublicationError.CorruptFile("Unsafe EPUB")),
                    )
                }

                val hash = EpubSecurityValidator.sha256Hex(tempFile)
                val bookId = UUID.randomUUID().toString()
                val finalFile = File(booksDir, "$bookId.epub")
                if (!tempFile.renameTo(finalFile)) {
                    tempFile.copyTo(finalFile, overwrite = true)
                    tempFile.delete()
                }

                val pubResult = openPublication(finalFile.absolutePath)
                if (pubResult.isFailure) {
                    finalFile.delete()
                    return@withContext Result.failure(pubResult.exceptionOrNull()!!)
                }

                val publication = pubResult.getOrThrow()
                try {
                    val coverPath = extractCover(bookId, publication)
                    val metadata = publication.metadata
                    val title = metadata.title?.trim()?.takeIf { it.isNotEmpty() }
                        ?: displayNameHint?.removeSuffix(".epub")?.takeIf { it.isNotBlank() }
                        ?: "Untitled Book"
                    val authors = metadata.authors.mapNotNull { it.name.trim().takeIf(String::isNotEmpty) }
                    val series = metadata.belongsToSeries.firstOrNull()
                    val isFixedLayout = publication.readingOrder.any { it.properties.layout == EpubLayout.FIXED } ||
                        (publication.metadata.otherMetadata["presentation"] as? Map<*, *>)?.get("layout") == "fixed"
                    val isRtl = metadata.readingProgression == ReadingProgression.RTL

                    Result.success(
                        Book(
                            id = bookId,
                            uri = finalFile.absolutePath,
                            contentHash = hash,
                            fileSizeBytes = finalFile.length(),
                            title = title,
                            sortTitle = title,
                            authors = authors,
                            series = series?.name,
                            seriesIndex = series?.position,
                            language = metadata.languages.firstOrNull(),
                            description = metadata.description,
                            publisher = metadata.publishers.firstOrNull()?.name,
                            identifier = metadata.identifier,
                            subjects = metadata.subjects.map { it.name },
                            coverPath = coverPath,
                            isFixedLayout = isFixedLayout,
                            isRtl = isRtl,
                        ),
                    )
                } finally {
                    publication.close()
                }
            } catch (e: PublicationException) {
                tempFile.delete()
                Result.failure(e)
            } catch (t: Throwable) {
                tempFile.delete()
                Timber.e(t, "Failed to import EPUB from %s", uri)
                Result.failure(PublicationException(mapError(t)))
            }
        }

    override suspend fun openPublication(filePathOrUri: String): Result<Publication> =
        withContext(Dispatchers.IO) {
            try {
                val url: AbsoluteUrl = when {
                    filePathOrUri.startsWith("content://") || filePathOrUri.startsWith("file://") -> {
                        Uri.parse(filePathOrUri).toAbsoluteUrl()
                            ?: return@withContext Result.failure(
                                PublicationException(PublicationError.MissingFile("Invalid URI: $filePathOrUri")),
                            )
                    }
                    else -> {
                        val file = File(filePathOrUri)
                        if (!file.exists()) {
                            return@withContext Result.failure(
                                PublicationException(PublicationError.MissingFile("Missing file: $filePathOrUri")),
                            )
                        }
                        Uri.fromFile(file).toAbsoluteUrl()
                            ?: return@withContext Result.failure(
                                PublicationException(PublicationError.MissingFile("Unresolvable file URL: $filePathOrUri")),
                            )
                    }
                }

                val asset = when (val retrieved = assetRetriever.retrieve(url)) {
                    is Try.Success -> retrieved.value
                    is Try.Failure -> {
                        return@withContext Result.failure(
                            PublicationException(
                                PublicationError.UnsupportedFormat(retrieved.value.message),
                            ),
                        )
                    }
                }

                when (val opened = publicationOpener.open(asset, allowUserInteraction = false)) {
                    is Try.Success -> Result.success(opened.value)
                    is Try.Failure -> {
                        val error = opened.value
                        val mapped = when (error) {
                            is PublicationOpener.OpenError.FormatNotSupported -> PublicationError.UnsupportedFormat(error.message)
                            is PublicationOpener.OpenError.Reading -> PublicationError.MissingFile(error.message)
                        }
                        Result.failure(PublicationException(mapped))
                    }
                }
            } catch (t: Throwable) {
                Timber.e(t, "Failed to open publication %s", filePathOrUri)
                Result.failure(PublicationException(mapError(t)))
            }
        }

    private suspend fun extractCover(bookId: String, publication: Publication): String? =
        runCatching {
            val bitmap = publication.cover() ?: return null
            val outFile = File(coversDir, "$bookId.jpg")
            FileOutputStream(outFile).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 86, stream)
            }
            outFile.absolutePath
        }.getOrNull()

    @OptIn(ExperimentalReadiumApi::class)
    override fun search(publication: Publication, query: String): Flow<SearchHit> = flow {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@flow
        val iterator = publication.search(trimmed) ?: return@flow
        try {
            while (true) {
                val page = iterator.next().getOrNull() ?: break
                for (locator: Locator in page.locators) {
                    emit(
                        SearchHit(
                            locatorJson = locator.toJSON().toString(),
                            href = locator.href.toString(),
                            chapterTitle = locator.title,
                            beforeText = locator.text.before.orEmpty(),
                            matchText = locator.text.highlight.orEmpty().ifEmpty { trimmed },
                            afterText = locator.text.after.orEmpty(),
                            totalProgression = locator.locations.totalProgression ?: 0.0,
                        ),
                    )
                }
            }
        } finally {
            iterator.close()
        }
    }.flowOn(Dispatchers.IO)

    override fun mapError(throwable: Throwable): PublicationError = when (throwable) {
        is PublicationException -> throwable.publicationError
        is SecurityException -> PublicationError.PermissionDenied(throwable.message ?: "SecurityException")
        is java.io.FileNotFoundException -> PublicationError.MissingFile(throwable.message ?: "File not found")
        else -> PublicationError.Unexpected(throwable.message ?: throwable::class.simpleName.orEmpty())
    }
}

class PublicationException(
    val publicationError: PublicationError,
) : Exception(publicationError.userMessage)
