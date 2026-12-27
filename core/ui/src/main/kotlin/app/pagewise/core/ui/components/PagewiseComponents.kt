package app.pagewise.core.ui.components

import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pagewise.core.model.Book
import app.pagewise.core.model.ReadingProgressMath
import app.pagewise.core.model.ReadingTheme
import app.pagewise.core.ui.theme.LocalEinkMode
import app.pagewise.core.ui.theme.LocalReduceMotion
import app.pagewise.core.ui.theme.PagewiseMotion
import app.pagewise.core.ui.theme.PagewiseShapes
import app.pagewise.core.ui.theme.PagewiseSpacing
import coil3.compose.AsyncImage
import java.io.File
import kotlin.math.abs

private val GeneratedCoverPalettes = listOf(
    Color(0xFF2B4154) to Color(0xFFF3ECE1),
    Color(0xFF5C4338) to Color(0xFFF5EFE6),
    Color(0xFF3E5245) to Color(0xFFF2EFE8),
    Color(0xFF4A3D54) to Color(0xFFF4EFF2),
    Color(0xFF6B5B45) to Color(0xFFF7F2E8),
    Color(0xFF354A4F) to Color(0xFFECEFED),
)

/**
 * Deterministic typographic cover for books without embedded cover art.
 */
@Composable
fun GeneratedBookCover(
    title: String,
    author: String,
    modifier: Modifier = Modifier,
) {
    val paletteIndex = abs((title + author).hashCode()) % GeneratedCoverPalettes.size
    val (bg, fg) = GeneratedCoverPalettes[paletteIndex]
    val eink = LocalEinkMode.current
    val effectiveBg = if (eink) Color.White else bg
    val effectiveFg = if (eink) Color.Black else fg

    Box(
        modifier = modifier
            .background(effectiveBg)
            .padding(PagewiseSpacing.md),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .border(BorderStroke(1.dp, effectiveFg.copy(alpha = 0.25f)))
                .padding(PagewiseSpacing.sm),
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = author.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = effectiveFg.copy(alpha = 0.8f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = effectiveFg,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(
                    modifier = Modifier
                        .width(24.dp)
                        .height(2.dp)
                        .background(effectiveFg.copy(alpha = 0.55f)),
                )
            }
        }
    }
}

/**
 * 2:3 book cover card with hairline border (so light covers never vanish), one subtle shadow,
 * and a thin reading progress bar along the bottom edge.
 */
@Composable
fun BookCoverCard(
    book: Book,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    selected: Boolean = false,
    showCaption: Boolean = true,
) {
    val eink = LocalEinkMode.current
    val borderStroke = when {
        selected -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        eink -> BorderStroke(1.dp, Color.Black)
        else -> BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
    }

    Column(
        modifier = modifier
            .semantics {
                contentDescription = "${book.title} by ${book.displayAuthor}, ${book.progressPercent}% read"
            }
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
                role = Role.Button,
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .then(
                    if (eink) Modifier
                    else Modifier.shadow(elevation = 3.dp, shape = PagewiseShapes.cover, clip = false),
                )
                .clip(PagewiseShapes.cover)
                .border(borderStroke, PagewiseShapes.cover),
        ) {
            val coverFile = book.coverPath?.let(::File)?.takeIf { it.exists() }
            if (coverFile != null) {
                AsyncImage(
                    model = coverFile,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                GeneratedBookCover(
                    title = book.title,
                    author = book.displayAuthor,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            if (book.totalProgression > 0.0) {
                ThinProgressBar(
                    progress = book.totalProgression.toFloat(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(),
                )
            }

            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .background(MaterialTheme.colorScheme.primary, PagewiseShapes.pill)
                        .padding(2.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = "Selected",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        if (showCaption) {
            Spacer(Modifier.height(PagewiseSpacing.xs))
            Text(
                text = book.title,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = book.displayAuthor,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun ThinProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    heightDp: Int = 3,
) {
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .height(heightDp.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(clamped)
                .height(heightDp.dp)
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}

/**
 * Leading library card highlighting the reader's most recent book with time-left estimate.
 */
@Composable
fun ContinueReadingCard(
    book: Book,
    wordsPerMinute: Int,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val estimate = ReadingProgressMath.estimateTimeLeft(
        totalProgression = book.totalProgression,
        chapterProgression = 0.5,
        totalWordCount = book.totalWordCount,
        wordsPerMinute = wordsPerMinute,
    )
    val eink = LocalEinkMode.current

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onContinue, role = Role.Button),
        shape = PagewiseShapes.card,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = if (eink) BorderStroke(1.dp, Color.Black) else null,
    ) {
        Row(
            modifier = Modifier.padding(PagewiseSpacing.base),
            horizontalArrangement = Arrangement.spacedBy(PagewiseSpacing.base),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BookCoverCard(
                book = book,
                onClick = onContinue,
                showCaption = false,
                modifier = Modifier.width(76.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(PagewiseSpacing.xs),
            ) {
                Text(
                    text = "CONTINUE READING",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = book.displayAuthor,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(PagewiseSpacing.xs))
                ThinProgressBar(progress = book.totalProgression.toFloat(), heightDp = 4)
                Text(
                    text = "${book.progressPercent}% · ${ReadingProgressMath.formatDurationMinutes(estimate.bookMinutesLeft)} left",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (actionLabel != null && onAction != null) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .heightIn(min = PagewiseSpacing.minTouchTarget)
                    .clickable(onClick = onAction, role = Role.Button)
                    .padding(horizontal = PagewiseSpacing.sm, vertical = PagewiseSpacing.md),
            )
        }
    }
}

@Composable
fun ShelfRow(
    title: String,
    books: List<Book>,
    onBookClick: (Book) -> Unit,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    if (books.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(
            title = title,
            actionLabel = actionLabel,
            onAction = onAction,
            modifier = Modifier.padding(horizontal = PagewiseSpacing.base),
        )
        Spacer(Modifier.height(PagewiseSpacing.sm))
        LazyRow(
            contentPadding = PaddingValues(horizontal = PagewiseSpacing.base),
            horizontalArrangement = Arrangement.spacedBy(PagewiseSpacing.md),
        ) {
            items(books, key = { it.id }) { book ->
                BookCoverCard(
                    book = book,
                    onClick = { onBookClick(book) },
                    modifier = Modifier.width(104.dp),
                )
            }
        }
    }
}

@Composable
fun ThemeChoiceChip(
    theme: ReadingTheme,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val border = if (selected) {
        BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    }

    Surface(
        modifier = modifier
            .heightIn(min = PagewiseSpacing.minTouchTarget)
            .clickable(onClick = onClick, role = Role.RadioButton),
        shape = PagewiseShapes.pill,
        color = Color(theme.backgroundHex),
        border = border,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = PagewiseSpacing.md, vertical = PagewiseSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PagewiseSpacing.xs),
        ) {
            Text(
                text = "Aa",
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Serif),
                color = Color(theme.bodyTextHex),
            )
            Text(
                text = theme.displayName,
                style = MaterialTheme.typography.labelMedium,
                color = Color(theme.bodyTextHex),
            )
        }
    }
}

@Composable
fun ReaderSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    steps: Int = 0,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
        )
    }
}

@Composable
fun EmptyStateView(
    title: String,
    message: String,
    primaryActionLabel: String,
    onPrimaryAction: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Outlined.AutoStories,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(PagewiseSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(40.dp),
        )
        Spacer(Modifier.height(PagewiseSpacing.base))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(PagewiseSpacing.sm))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(PagewiseSpacing.section))
        Button(
            onClick = onPrimaryAction,
            modifier = Modifier.heightIn(min = PagewiseSpacing.minTouchTarget),
            shape = PagewiseShapes.pill,
        ) {
            Text(primaryActionLabel)
        }
        if (secondaryActionLabel != null && onSecondaryAction != null) {
            Spacer(Modifier.height(PagewiseSpacing.sm))
            OutlinedButton(
                onClick = onSecondaryAction,
                modifier = Modifier.heightIn(min = PagewiseSpacing.minTouchTarget),
                shape = PagewiseShapes.pill,
            ) {
                Text(secondaryActionLabel)
            }
        }
    }
}

@Composable
fun ErrorStateView(
    title: String,
    message: String,
    primaryActionLabel: String,
    onPrimaryAction: () -> Unit,
    modifier: Modifier = Modifier,
    technicalDetail: String? = null,
    onShareDetails: (() -> Unit)? = null,
) {
    EmptyStateView(
        title = title,
        message = if (technicalDetail != null) "$message\n\n$technicalDetail" else message,
        primaryActionLabel = primaryActionLabel,
        onPrimaryAction = onPrimaryAction,
        icon = Icons.Outlined.ErrorOutline,
        secondaryActionLabel = if (onShareDetails != null) "Share details" else null,
        onSecondaryAction = onShareDetails,
        modifier = modifier,
    )
}

@Composable
fun SkeletonBookGrid(
    columns: Int = 3,
    rows: Int = 2,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val placeholderColor = MaterialTheme.colorScheme.surfaceVariant.copy(
        alpha = if (reduceMotion) 1f else 0.75f,
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PagewiseSpacing.base),
        verticalArrangement = Arrangement.spacedBy(PagewiseSpacing.base),
    ) {
        repeat(rows) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PagewiseSpacing.md),
            ) {
                repeat(columns) {
                    Column(modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(2f / 3f)
                                .clip(PagewiseShapes.cover)
                                .background(placeholderColor),
                        )
                        Spacer(Modifier.height(PagewiseSpacing.xs))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.8f)
                                .height(12.dp)
                                .clip(PagewiseShapes.pill)
                                .background(placeholderColor),
                        )
                    }
                }
            }
        }
    }
}

fun animationDurationMillis(reduceMotion: Boolean, standardMs: Int = PagewiseMotion.STANDARD_MS): Int =
    if (reduceMotion) 0 else standardMs

fun <T> pagewiseTween(reduceMotion: Boolean) = tween<T>(durationMillis = animationDurationMillis(reduceMotion))
