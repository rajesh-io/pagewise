package app.pagewise.feature.reader

import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pagewise.core.model.LayoutMode
import app.pagewise.core.model.ReadingFontFamily
import app.pagewise.core.model.ReadingProgressMath
import app.pagewise.core.model.ReadingTheme
import app.pagewise.core.model.TextAlignment
import app.pagewise.core.readium.EpubPreferenceMapper
import app.pagewise.core.ui.components.ErrorStateView
import app.pagewise.core.ui.components.ReaderSliderRow
import app.pagewise.core.ui.components.ThemeChoiceChip
import app.pagewise.core.ui.theme.PagewiseShapes
import app.pagewise.core.ui.theme.PagewiseSpacing
import kotlinx.coroutines.launch
import org.readium.r2.navigator.DecorableNavigator
import org.readium.r2.navigator.Decoration
import org.readium.r2.navigator.HyperlinkNavigator
import org.readium.r2.navigator.OverflowableNavigator
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.util.AbsoluteUrl
import org.readium.r2.shared.util.Url

@OptIn(ExperimentalMaterial3Api::class, ExperimentalReadiumApi::class)
@Composable
fun ReaderScreen(
    viewModel: ReaderViewModel,
    bookId: String,
    overrideLocatorJson: String? = null,
    onBack: () -> Unit,
    onOpenSearch: (filePath: String) -> Unit,
    onOpenReadAloud: (bookId: String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val isSystemDark = isSystemInDarkTheme()

    var showAaSheet by remember { mutableStateOf(false) }
    var showTocSheet by remember { mutableStateOf(false) }
    var navigatorFragment by remember { mutableStateOf<EpubNavigatorFragment?>(null) }

    LaunchedEffect(bookId, overrideLocatorJson) {
        viewModel.loadBook(bookId, overrideLocatorJson)
    }

    // Flush active reading session on pause/stop and honor keep-screen-on.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                viewModel.flushReadingSession()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Push live preferences to Readium without reloading the book.
    LaunchedEffect(state.settings, isSystemDark, navigatorFragment) {
        val nav = navigatorFragment ?: return@LaunchedEffect
        val prefs = EpubPreferenceMapper.toEpubPreferences(
            settings = state.settings,
            isSystemDark = isSystemDark,
        )
        nav.submitPreferences(prefs)
    }

    // Render saved highlights via Readium Decoration API.
    LaunchedEffect(state.highlights, navigatorFragment, state.settings.theme) {
        val nav = navigatorFragment as? DecorableNavigator ?: return@LaunchedEffect
        val effectiveTheme = state.settings.effectiveTheme(isSystemDark)
        val decorations = state.highlights.mapNotNull { h ->
            val loc = runCatching { Locator.fromJSON(org.json.JSONObject(h.locatorJson)) }.getOrNull()
                ?: return@mapNotNull null
            val tint = (effectiveTheme.highlightHexMap[h.color] ?: 0x66F2C94C).toInt()
            Decoration(
                id = h.id,
                locator = loc,
                style = Decoration.Style.Highlight(tint = tint),
            )
        }
        nav.applyDecorations(decorations, group = "pagewise-highlights")
    }

    // Observe Readium currentLocator Flow.
    LaunchedEffect(navigatorFragment) {
        val nav = navigatorFragment ?: return@LaunchedEffect
        nav.currentLocator.collect { locator ->
            viewModel.onLocatorChanged(locator)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onKeyEvent { event ->
                if (!state.settings.hardwareKeyboardEnabled || event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.DirectionRight, Key.Spacebar, Key.PageDown, Key.VolumeDown -> {
                        scope.launch { navigatorFragment?.goForward(animated = !state.settings.einkMode) }
                        true
                    }
                    Key.DirectionLeft, Key.PageUp, Key.VolumeUp -> {
                        scope.launch { navigatorFragment?.goBackward(animated = !state.settings.einkMode) }
                        true
                    }
                    else -> false
                }
            },
    ) {
        val pub = state.publication
        when {
            state.error != null -> {
                ErrorStateView(
                    title = "Couldn't open book",
                    message = state.error!!.userMessage,
                    technicalDetail = state.error!!.technicalDetail,
                    primaryActionLabel = "Back to library",
                    onPrimaryAction = onBack,
                )
            }
            state.isLoading || pub == null -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    LinearProgressIndicator(modifier = Modifier.width(160.dp))
                }
            }
            else -> {
                val containerId = remember { View.generateViewId() }
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        FrameLayout(ctx).apply { id = containerId }
                    },
                    update = { container ->
                        val activity = context as? FragmentActivity ?: return@AndroidView
                        val existing = activity.supportFragmentManager.findFragmentById(container.id) as? EpubNavigatorFragment
                        if (existing != null) {
                            navigatorFragment = existing
                            return@AndroidView
                        }
                        val factory = EpubNavigatorFactory(pub)
                        val listener = object : EpubNavigatorFragment.Listener {
                            override fun onExternalLinkActivated(url: AbsoluteUrl) {
                                viewModel.requestExternalLink(url.toString())
                            }
                        }
                        val initialPrefs = EpubPreferenceMapper.toEpubPreferences(state.settings, isSystemDark)
                        activity.supportFragmentManager.fragmentFactory = factory.createFragmentFactory(
                            initialLocator = state.initialLocator,
                            initialPreferences = initialPrefs,
                            listener = listener,
                        )
                        val fragment = activity.supportFragmentManager.fragmentFactory
                            .instantiate(activity.classLoader, EpubNavigatorFragment::class.java.name) as EpubNavigatorFragment
                        fragment.addInputListener(
                            object : InputListener {
                                override fun onTap(event: TapEvent): Boolean {
                                    val w = container.width.takeIf { it > 0 } ?: return false
                                    val xRatio = event.point.x / w
                                    when {
                                        xRatio < 0.25f -> scope.launch {
                                            if (state.settings.tapZones.inverted) fragment.goForward() else fragment.goBackward()
                                        }
                                        xRatio > 0.75f -> scope.launch {
                                            if (state.settings.tapZones.inverted) fragment.goBackward() else fragment.goForward()
                                        }
                                        else -> viewModel.toggleChrome()
                                    }
                                    return true
                                }
                            },
                        )
                        activity.supportFragmentManager.beginTransaction()
                            .replace(container.id, fragment)
                            .commitNowAllowingStateLoss()
                        navigatorFragment = fragment
                    },
                )

                // Left-edge vertical swipe brightness control.
                if (state.settings.edgeBrightnessSwipe) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .width(24.dp)
                            .fillMaxHeight(0.7f)
                            .pointerInput(Unit) {
                                detectVerticalDragGestures { _, dragAmount ->
                                    val current = state.brightnessOverride ?: 0.8f
                                    viewModel.setBrightnessOverride(current - dragAmount / 1000f)
                                }
                            },
                    )
                }

                // Warm / blue-light filter overlay.
                if (state.settings.warmFilterStrength > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFFFF9E3B).copy(alpha = state.settings.warmFilterStrength * 0.25f)),
                    )
                }

                // On-demand slim reader chrome (top bar + bottom scrubber bar).
                AnimatedVisibility(
                    visible = state.chromeVisible,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.TopCenter),
                ) {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        ),
                        title = {
                            Text(
                                text = state.book?.title.orEmpty(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleMedium,
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = onBack) {
                                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back to library")
                            }
                        },
                        actions = {
                            IconButton(onClick = { state.book?.uri?.let(onOpenSearch) }) {
                                Icon(Icons.Outlined.Search, contentDescription = "Search in book")
                            }
                            IconButton(onClick = { viewModel.addBookmark() }) {
                                Icon(Icons.Outlined.BookmarkAdd, contentDescription = "Add bookmark")
                            }
                            IconButton(onClick = { onOpenReadAloud(bookId) }) {
                                Icon(Icons.Outlined.Headphones, contentDescription = "Read aloud")
                            }
                        },
                    )
                }

                AnimatedVisibility(
                    visible = state.chromeVisible,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = PagewiseSpacing.base, vertical = PagewiseSpacing.md),
                            verticalArrangement = Arrangement.spacedBy(PagewiseSpacing.xs),
                        ) {
                            state.previousJumpLocator?.let {
                                AssistChip(
                                    onClick = {
                                        viewModel.consumeJumpOrigin()?.let { back ->
                                            navigatorFragment?.go(back, animated = false)
                                        }
                                    },
                                    label = { Text("Back to previous position") },
                                )
                            }
                            Text(
                                text = state.currentChapterTitle ?: state.book?.title.orEmpty(),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Slider(
                                value = state.progressPercent / 100f,
                                onValueChange = { /* live preview */ },
                                onValueChangeFinished = { },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val timeLeftText = state.timeLeft?.let {
                                    " · ${ReadingProgressMath.formatDurationMinutes(it.chapterMinutesLeft)} ch · ${ReadingProgressMath.formatDurationMinutes(it.bookMinutesLeft)} left"
                                }.orEmpty()
                                Text(
                                    text = "${state.progressPercent}%$timeLeftText",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row {
                                    IconButton(onClick = { showTocSheet = true }) {
                                        Icon(Icons.AutoMirrored.Outlined.FormatListBulleted, contentDescription = "Contents and notes")
                                    }
                                    IconButton(onClick = { showAaSheet = true }) {
                                        Icon(Icons.Outlined.TextFields, contentDescription = "Appearance settings")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAaSheet) {
        ModalBottomSheet(onDismissRequest = { showAaSheet = false }, shape = PagewiseShapes.sheet) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = PagewiseSpacing.base)
                    .padding(bottom = PagewiseSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(PagewiseSpacing.base),
            ) {
                Text("Reading appearance", style = MaterialTheme.typography.titleLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(PagewiseSpacing.sm),
                ) {
                    ReadingTheme.entries.filter { it != ReadingTheme.CUSTOM }.forEach { theme ->
                        ThemeChoiceChip(
                            theme = theme,
                            selected = state.settings.theme == theme,
                            onClick = { viewModel.setThemeForBook(theme, applyGlobally = true) },
                        )
                    }
                }
                ReaderSliderRow(
                    label = "Font size",
                    valueText = "${state.settings.fontSizeSp.toInt()} sp",
                    value = state.settings.fontSizeSp,
                    valueRange = 12f..32f,
                    onValueChange = { v -> viewModel.updateGlobalSettings { it.copy(fontSizeSp = v) } },
                )
                ReaderSliderRow(
                    label = "Line height",
                    valueText = String.format("%.2f", state.settings.lineHeight),
                    value = state.settings.lineHeight,
                    valueRange = 1.1f..2.2f,
                    onValueChange = { v -> viewModel.updateGlobalSettings { it.copy(lineHeight = v) } },
                )
                ReaderSliderRow(
                    label = "Margins",
                    valueText = String.format("%.1f", state.settings.pageMargins),
                    value = state.settings.pageMargins,
                    valueRange = 0.5f..2.5f,
                    onValueChange = { v -> viewModel.updateGlobalSettings { it.copy(pageMargins = v) } },
                )
                ReaderSliderRow(
                    label = "Warm filter",
                    valueText = "${(state.settings.warmFilterStrength * 100).toInt()}%",
                    value = state.settings.warmFilterStrength,
                    valueRange = 0f..1f,
                    onValueChange = { v -> viewModel.updateGlobalSettings { it.copy(warmFilterStrength = v) } },
                )
                Text("Typeface", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(PagewiseSpacing.sm),
                ) {
                    ReadingFontFamily.entries.forEach { family ->
                        FilterChip(
                            selected = state.settings.fontFamily == family,
                            onClick = { viewModel.setFontFamily(family) },
                            label = { Text(family.displayName) },
                        )
                    }
                }
                Text("Layout", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(PagewiseSpacing.sm)) {
                    LayoutMode.entries.forEach { mode ->
                        FilterChip(
                            selected = state.settings.layoutMode == mode,
                            onClick = { viewModel.setLayoutMode(mode) },
                            label = { Text(mode.label) },
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Publisher styles", style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = state.settings.publisherStyles,
                        onCheckedChange = { on -> viewModel.updateGlobalSettings { it.copy(publisherStyles = on) } },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Justify text", style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = state.settings.textAlignment == TextAlignment.JUSTIFY,
                        onCheckedChange = { on ->
                            viewModel.updateGlobalSettings {
                                it.copy(
                                    textAlignment = if (on) TextAlignment.JUSTIFY else TextAlignment.START,
                                    forceAlignment = true,
                                )
                            }
                        },
                    )
                }
            }
        }
    }

    if (showTocSheet) {
        var selectedTab by remember { mutableIntStateOf(0) }
        ModalBottomSheet(onDismissRequest = { showTocSheet = false }, shape = PagewiseShapes.sheet) {
            Column(modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp)) {
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Contents") })
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Bookmarks") })
                    Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Highlights") })
                }
                when (selectedTab) {
                    0 -> {
                        val flattened = remember(state.toc) { flattenToc(state.toc) }
                        LazyColumn {
                            items(flattened) { (depth, link) ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = PagewiseSpacing.minTouchTarget)
                                        .clickable {
                                            viewModel.recordJumpOrigin()
                                            navigatorFragment?.go(link, animated = false)
                                            showTocSheet = false
                                        }
                                        .padding(
                                            start = PagewiseSpacing.base + (depth * 16).dp,
                                            end = PagewiseSpacing.base,
                                            top = PagewiseSpacing.sm,
                                            bottom = PagewiseSpacing.sm,
                                        ),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = link.title ?: link.href.toString(),
                                        style = if (depth == 0) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                    1 -> LazyColumn {
                        items(state.bookmarks, key = { it.id }) { b ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.recordJumpOrigin()
                                        runCatching { Locator.fromJSON(org.json.JSONObject(b.locatorJson)) }
                                            .getOrNull()?.let { navigatorFragment?.go(it, animated = false) }
                                        showTocSheet = false
                                    }
                                    .padding(PagewiseSpacing.base),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(b.label ?: b.chapterTitle ?: "Bookmark")
                                Text("${(b.totalProgression * 100).toInt()}%", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    2 -> LazyColumn {
                        items(state.highlights, key = { it.id }) { h ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.recordJumpOrigin()
                                        runCatching { Locator.fromJSON(org.json.JSONObject(h.locatorJson)) }
                                            .getOrNull()?.let { navigatorFragment?.go(it, animated = false) }
                                        showTocSheet = false
                                    }
                                    .padding(PagewiseSpacing.base),
                            ) {
                                Text(h.selectedText, style = MaterialTheme.typography.bodyMedium)
                                h.note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                        }
                    }
                }
            }
        }
    }

    state.pendingExternalUrl?.let { url ->
        AlertDialog(
            onDismissRequest = viewModel::dismissExternalLink,
            title = { Text("Open external link?") },
            text = { Text(url) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.dismissExternalLink()
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }
                    },
                ) { Text("Open") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissExternalLink) { Text("Cancel") }
            },
        )
    }
}

private fun flattenToc(links: List<Link>, depth: Int = 0): List<Pair<Int, Link>> = buildList {
    for (link in links) {
        add(depth to link)
        if (link.children.isNotEmpty()) {
            addAll(flattenToc(link.children, depth + 1))
        }
    }
}
