package app.pagewise.feature.reader

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pagewise.core.model.HighlightColor
import app.pagewise.core.model.HighlightStyle
import app.pagewise.core.model.LayoutMode
import app.pagewise.core.model.OrientationLock
import app.pagewise.core.model.PageTurnAnimation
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
import org.json.JSONObject
import org.readium.r2.navigator.DecorableNavigator
import org.readium.r2.navigator.Decoration
import org.readium.r2.navigator.SelectableNavigator
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.epub.css.FontStyle
import org.readium.r2.navigator.epub.css.FontWeight
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.navigator.preferences.FontFamily as ReadiumFontFamily
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.navigator.HyperlinkNavigator
import org.readium.r2.shared.util.AbsoluteUrl

private const val MENU_HIGHLIGHT = 1001
private const val MENU_UNDERLINE = 1002
private const val MENU_SAVE_WORD = 1003
private const val MENU_COPY = 1004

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
    val activity = context as? FragmentActivity
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val isSystemDark = isSystemInDarkTheme()
    val isTabletWidth = LocalConfiguration.current.screenWidthDp >= 600

    var showAaSheet by remember { mutableStateOf(false) }
    var showTocPanel by remember { mutableStateOf(false) }
    var applyThemeGlobally by remember { mutableStateOf(true) }
    var scrubberPreview by remember { mutableFloatStateOf(-1f) }
    var navigatorFragment by remember { mutableStateOf<EpubNavigatorFragment?>(null) }

    LaunchedEffect(bookId) {
        viewModel.loadBook(bookId, overrideLocatorJson)
    }

    LaunchedEffect(overrideLocatorJson, navigatorFragment) {
        val nav = navigatorFragment ?: return@LaunchedEffect
        val json = overrideLocatorJson ?: return@LaunchedEffect
        val target = runCatching { Locator.fromJSON(JSONObject(json)) }.getOrNull() ?: return@LaunchedEffect
        nav.go(target, animated = false)
    }

    // Apply keep-screen-on, brightness override, and orientation lock to host Window.
    DisposableEffect(activity, state.settings.keepScreenOn, state.brightnessOverride, state.settings.orientationLock) {
        val window = activity?.window
        if (window != null) {
            if (state.settings.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val attrs = window.attributes
            attrs.screenBrightness = state.brightnessOverride ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            window.attributes = attrs
        }
        activity?.requestedOrientation = when (state.settings.orientationLock) {
            OrientationLock.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            OrientationLock.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            OrientationLock.SYSTEM -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        onDispose {
            (activity as? Activity)?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity?.window?.let { w ->
                val attrs = w.attributes
                attrs.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                w.attributes = attrs
            }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Flush active reading session on pause/stop.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                viewModel.flushReadingSession()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Push live typography preferences without reloading the book.
    LaunchedEffect(state.settings, isSystemDark, navigatorFragment) {
        val nav = navigatorFragment ?: return@LaunchedEffect
        nav.submitPreferences(
            EpubPreferenceMapper.toEpubPreferences(
                settings = state.settings,
                isSystemDark = isSystemDark,
                isLargeScreenLandscape = isTabletWidth,
            ),
        )
    }

    // Render saved highlights via Readium Decoration API.
    LaunchedEffect(state.highlights, navigatorFragment, state.settings.theme) {
        val nav = navigatorFragment as? DecorableNavigator ?: return@LaunchedEffect
        val effectiveTheme = state.settings.effectiveTheme(isSystemDark)
        val decorations = state.highlights.mapNotNull { h ->
            val loc = runCatching { Locator.fromJSON(JSONObject(h.locatorJson)) }.getOrNull() ?: return@mapNotNull null
            val tint = (effectiveTheme.highlightHexMap[h.color] ?: 0x66F2C94C).toInt()
            val style = if (h.style == HighlightStyle.UNDERLINE) {
                Decoration.Style.Underline(tint = tint)
            } else {
                Decoration.Style.Highlight(tint = tint)
            }
            Decoration(id = h.id, locator = loc, style = style)
        }
        nav.applyDecorations(decorations, group = "pagewise-highlights")
    }

    // Observe Readium currentLocator Flow.
    LaunchedEffect(navigatorFragment) {
        val nav = navigatorFragment ?: return@LaunchedEffect
        nav.currentLocator.collect { locator -> viewModel.onLocatorChanged(locator) }
    }

    Row(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .onKeyEvent { event ->
                    if (!state.settings.hardwareKeyboardEnabled || event.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (event.key) {
                        Key.DirectionRight, Key.Spacebar, Key.PageDown, Key.VolumeDown -> {
                            if (event.key == Key.VolumeDown && !state.settings.volumeKeysTurnPages) return@onKeyEvent false
                            scope.launch { navigatorFragment?.goForward(animated = !state.settings.einkMode) }
                            true
                        }
                        Key.DirectionLeft, Key.PageUp, Key.VolumeUp -> {
                            if (event.key == Key.VolumeUp && !state.settings.volumeKeysTurnPages) return@onKeyEvent false
                            scope.launch { navigatorFragment?.goBackward(animated = !state.settings.einkMode) }
                            true
                        }
                        else -> false
                    }
                },
        ) {
            val pub = state.publication
            when {
                state.error != null -> ErrorStateView(
                    title = "Couldn't open book",
                    message = state.error!!.userMessage,
                    technicalDetail = state.error!!.technicalDetail,
                    primaryActionLabel = "Back to library",
                    onPrimaryAction = onBack,
                )
                state.isLoading || pub == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    LinearProgressIndicator(modifier = Modifier.width(160.dp))
                }
                else -> {
                    val containerId = remember { View.generateViewId() }
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx -> FrameLayout(ctx).apply { id = containerId } },
                        update = { container ->
                            val host = activity ?: return@AndroidView
                            val existing = host.supportFragmentManager.findFragmentById(container.id) as? EpubNavigatorFragment
                            if (existing != null) {
                                navigatorFragment = existing
                                return@AndroidView
                            }
                            val factory = EpubNavigatorFactory(pub)
                            val listener = object : EpubNavigatorFragment.Listener {
                                override fun onExternalLinkActivated(url: AbsoluteUrl) {
                                    viewModel.requestExternalLink(url.toString())
                                }

                                override fun shouldFollowInternalLink(
                                    link: Link,
                                    context: HyperlinkNavigator.LinkContext?,
                                ): Boolean {
                                    if (context is HyperlinkNavigator.FootnoteContext) {
                                        val plainNote = android.text.Html.fromHtml(
                                            context.noteContent,
                                            android.text.Html.FROM_HTML_MODE_COMPACT,
                                        ).toString().trim()
                                        viewModel.showFootnote(
                                            title = link.title ?: "Footnote",
                                            noteContent = plainNote.ifEmpty { context.noteContent },
                                            targetLink = link,
                                        )
                                        return false
                                    }
                                    viewModel.recordJumpOrigin()
                                    return true
                                }
                            }
                            val config = EpubNavigatorFragment.Configuration {
                                servedAssets += "fonts/.*"
                                addFontFamilyDeclaration(ReadiumFontFamily("Literata")) {
                                    addFontFace { addSource("fonts/Literata.ttf") }
                                }
                                addFontFamilyDeclaration(ReadiumFontFamily("Source Serif 4")) {
                                    addFontFace { addSource("fonts/SourceSerif4.ttf") }
                                }
                                addFontFamilyDeclaration(ReadiumFontFamily("EB Garamond")) {
                                    addFontFace { addSource("fonts/EBGaramond.ttf") }
                                }
                                addFontFamilyDeclaration(ReadiumFontFamily("Atkinson Hyperlegible")) {
                                    addFontFace {
                                        addSource("fonts/AtkinsonHyperlegible.ttf")
                                        setFontStyle(FontStyle.NORMAL)
                                        setFontWeight(FontWeight.NORMAL)
                                    }
                                    addFontFace {
                                        addSource("fonts/AtkinsonHyperlegible-Bold.ttf")
                                        setFontStyle(FontStyle.NORMAL)
                                        setFontWeight(FontWeight.BOLD)
                                    }
                                }
                                addFontFamilyDeclaration(ReadiumFontFamily("Lexend")) {
                                    addFontFace { addSource("fonts/Lexend.ttf") }
                                }
                                selectionActionModeCallback = object : ActionMode.Callback {
                                    override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
                                        menu.add(0, MENU_HIGHLIGHT, 0, "Highlight")
                                        menu.add(0, MENU_UNDERLINE, 1, "Underline")
                                        menu.add(0, MENU_SAVE_WORD, 2, "Save word")
                                        menu.add(0, MENU_COPY, 3, "Copy")
                                        return true
                                    }

                                    override fun onPrepareActionMode(mode: ActionMode, menu: Menu) = false

                                    override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
                                        val frag = navigatorFragment as? SelectableNavigator ?: return false
                                        scope.launch {
                                            val selection = frag.currentSelection() ?: return@launch
                                            when (item.itemId) {
                                                MENU_HIGHLIGHT -> viewModel.startHighlightEditor(selection.locator, HighlightStyle.HIGHLIGHT)
                                                MENU_UNDERLINE -> viewModel.startHighlightEditor(selection.locator, HighlightStyle.UNDERLINE)
                                                MENU_SAVE_WORD -> {
                                                    val text = selection.locator.text.highlight.orEmpty()
                                                    val sentence = listOfNotNull(
                                                        selection.locator.text.before,
                                                        text,
                                                        selection.locator.text.after,
                                                    ).joinToString("")
                                                    viewModel.saveVocabularyWord(text, sentence)
                                                }
                                                MENU_COPY -> {
                                                    val clipboard = host.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                    clipboard.setPrimaryClip(ClipData.newPlainText("Pagewise quote", selection.locator.text.highlight.orEmpty()))
                                                }
                                            }
                                            frag.clearSelection()
                                            mode.finish()
                                        }
                                        return true
                                    }

                                    override fun onDestroyActionMode(mode: ActionMode) = Unit
                                }
                            }
                            val initialPrefs = EpubPreferenceMapper.toEpubPreferences(state.settings, isSystemDark, isTabletWidth)
                            host.supportFragmentManager.fragmentFactory = factory.createFragmentFactory(
                                initialLocator = state.initialLocator,
                                initialPreferences = initialPrefs,
                                listener = listener,
                                configuration = config,
                            )
                            val fragment = host.supportFragmentManager.fragmentFactory
                                .instantiate(host.classLoader, EpubNavigatorFragment::class.java.name) as EpubNavigatorFragment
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
                            host.supportFragmentManager.beginTransaction()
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

                    // Subtle bottom progress readout when chrome is hidden.
                    if (!state.chromeVisible && state.settings.showReaderStatusInfo) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(horizontal = PagewiseSpacing.base, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = state.currentChapterTitle.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "${state.progressPercent}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            )
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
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

                    androidx.compose.animation.AnimatedVisibility(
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
                                val sliderValue = if (scrubberPreview >= 0f) scrubberPreview else state.progressPercent / 100f
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    val tickColor = MaterialTheme.colorScheme.outline
                                    Canvas(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(10.dp)
                                            .align(Alignment.Center)
                                            .padding(horizontal = 10.dp),
                                    ) {
                                        for (tick in state.chapterTickFractions) {
                                            val x = size.width * tick.coerceIn(0f, 1f)
                                            drawLine(
                                                color = tickColor,
                                                start = Offset(x, 0f),
                                                end = Offset(x, size.height),
                                                strokeWidth = 2f,
                                            )
                                        }
                                    }
                                    Slider(
                                        value = sliderValue,
                                        onValueChange = { scrubberPreview = it },
                                        onValueChangeFinished = {
                                            val target = viewModel.locatorForFraction(scrubberPreview)
                                            if (target != null) {
                                                viewModel.recordJumpOrigin()
                                                navigatorFragment?.go(target, animated = false)
                                            }
                                            scrubberPreview = -1f
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    val timeLeftText = state.timeLeft?.let {
                                        " · ${it.pagesLeftInChapter}p ch · ${ReadingProgressMath.formatDurationMinutes(it.bookMinutesLeft)} left"
                                    }.orEmpty()
                                    Text(
                                        text = "${(sliderValue * 100).toInt()}%$timeLeftText",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Row {
                                        IconButton(onClick = { showTocPanel = !showTocPanel }) {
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

        // Tablet side panel for Contents / Bookmarks / Highlights.
        if (isTabletWidth && showTocPanel) {
            Surface(
                modifier = Modifier.width(320.dp).fillMaxHeight(),
                tonalElevation = 2.dp,
            ) {
                TocAndNotesPanel(
                    state = state,
                    onJump = { link ->
                        viewModel.recordJumpOrigin()
                        navigatorFragment?.go(link, animated = false)
                    },
                    onJumpLocator = { locator ->
                        viewModel.recordJumpOrigin()
                        navigatorFragment?.go(locator, animated = false)
                    },
                    onClose = { showTocPanel = false },
                )
            }
        }
    }

    if (!isTabletWidth && showTocPanel) {
        ModalBottomSheet(onDismissRequest = { showTocPanel = false }, shape = PagewiseShapes.sheet) {
            TocAndNotesPanel(
                state = state,
                onJump = { link ->
                    viewModel.recordJumpOrigin()
                    navigatorFragment?.go(link, animated = false)
                    showTocPanel = false
                },
                onJumpLocator = { locator ->
                    viewModel.recordJumpOrigin()
                    navigatorFragment?.go(locator, animated = false)
                    showTocPanel = false
                },
                onClose = { showTocPanel = false },
                modifier = Modifier.heightIn(max = 540.dp),
            )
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
                verticalArrangement = Arrangement.spacedBy(PagewiseSpacing.md),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Reading appearance", style = MaterialTheme.typography.titleLarge)
                    FilterChip(
                        selected = !applyThemeGlobally,
                        onClick = { applyThemeGlobally = !applyThemeGlobally },
                        label = { Text(if (applyThemeGlobally) "All books" else "This book") },
                    )
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(PagewiseSpacing.sm),
                ) {
                    ReadingTheme.entries.filter { it != ReadingTheme.CUSTOM }.forEach { theme ->
                        ThemeChoiceChip(
                            theme = theme,
                            selected = state.settings.theme == theme,
                            onClick = { viewModel.setThemeForBook(theme, applyGlobally = applyThemeGlobally) },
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
                    label = "Font weight",
                    valueText = "${state.settings.fontWeight}",
                    value = state.settings.fontWeight.toFloat(),
                    valueRange = 300f..700f,
                    steps = 3,
                    onValueChange = { v -> viewModel.updateGlobalSettings { it.copy(fontWeight = v.toInt()) } },
                )
                ReaderSliderRow(
                    label = "Line height",
                    valueText = String.format("%.2f", state.settings.lineHeight),
                    value = state.settings.lineHeight,
                    valueRange = 1.1f..2.2f,
                    onValueChange = { v -> viewModel.updateGlobalSettings { it.copy(lineHeight = v) } },
                )
                ReaderSliderRow(
                    label = "Paragraph spacing",
                    valueText = String.format("%.1f", state.settings.paragraphSpacing),
                    value = state.settings.paragraphSpacing,
                    valueRange = 0f..1.5f,
                    onValueChange = { v -> viewModel.updateGlobalSettings { it.copy(paragraphSpacing = v) } },
                )
                ReaderSliderRow(
                    label = "Paragraph indent",
                    valueText = String.format("%.1f", state.settings.paragraphIndent),
                    value = state.settings.paragraphIndent,
                    valueRange = 0f..2.0f,
                    onValueChange = { v -> viewModel.updateGlobalSettings { it.copy(paragraphIndent = v) } },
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
                Text("Page-turn animation", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(PagewiseSpacing.sm),
                ) {
                    PageTurnAnimation.entries.forEach { anim ->
                        FilterChip(
                            selected = state.settings.pageTurnAnimation == anim,
                            onClick = { viewModel.updateGlobalSettings { it.copy(pageTurnAnimation = anim) } },
                            label = { Text(anim.label) },
                        )
                    }
                }
                ToggleRow("Publisher styles", state.settings.publisherStyles) { on ->
                    viewModel.updateGlobalSettings { it.copy(publisherStyles = on) }
                }
                ToggleRow("Hyphenation", state.settings.hyphenation) { on ->
                    viewModel.updateGlobalSettings { it.copy(hyphenation = on) }
                }
                ToggleRow("Justify text", state.settings.textAlignment == TextAlignment.JUSTIFY) { on ->
                    viewModel.updateGlobalSettings {
                        it.copy(
                            textAlignment = if (on) TextAlignment.JUSTIFY else TextAlignment.START,
                            forceAlignment = true,
                        )
                    }
                }
                ToggleRow("E-ink mode", state.settings.einkMode) { on ->
                    viewModel.updateGlobalSettings { it.copy(einkMode = on) }
                }
            }
        }
    }

    // Highlight color & note editor sheet.
    state.pendingNoteHighlight?.let { pending ->
        var selectedColor by remember { mutableStateOf(state.settings.defaultHighlightColor) }
        var note by remember { mutableStateOf("") }
        ModalBottomSheet(onDismissRequest = viewModel::dismissHighlightEditor, shape = PagewiseShapes.sheet) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PagewiseSpacing.base)
                    .padding(bottom = PagewiseSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(PagewiseSpacing.md),
            ) {
                Text(
                    text = if (pending.style == HighlightStyle.UNDERLINE) "Add underline" else "Add highlight",
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = "\"${pending.selectedText}\"",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Serif),
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(PagewiseSpacing.sm),
                ) {
                    HighlightColor.entries.forEach { color ->
                        FilterChip(
                            selected = selectedColor == color,
                            onClick = { selectedColor = color },
                            label = { Text(color.label) },
                        )
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        viewModel.addHighlight(pending.locator, selectedColor, pending.style, note)
                        viewModel.dismissHighlightEditor()
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = PagewiseSpacing.minTouchTarget),
                    shape = PagewiseShapes.pill,
                ) {
                    Text("Save")
                }
            }
        }
    }

    // Inline footnote popup sheet.
    state.footnotePopup?.let { popup ->
        ModalBottomSheet(onDismissRequest = viewModel::dismissFootnote, shape = PagewiseShapes.sheet) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PagewiseSpacing.base)
                    .padding(bottom = PagewiseSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(PagewiseSpacing.md),
            ) {
                Text(popup.title, style = MaterialTheme.typography.titleLarge)
                Text(popup.noteContent, style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Serif))
                OutlinedButton(
                    onClick = {
                        viewModel.recordJumpOrigin()
                        navigatorFragment?.go(popup.targetLink, animated = false)
                        viewModel.dismissFootnote()
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = PagewiseSpacing.minTouchTarget),
                    shape = PagewiseShapes.pill,
                ) {
                    Text("Jump to note")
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
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                    },
                ) { Text("Open") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissExternalLink) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = PagewiseSpacing.minTouchTarget),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun TocAndNotesPanel(
    state: ReaderUiState,
    onJump: (Link) -> Unit,
    onJumpLocator: (Locator) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = PagewiseSpacing.base, vertical = PagewiseSpacing.sm),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Book outline", style = MaterialTheme.typography.titleMedium)
            IconButton(onClick = onClose) {
                Icon(Icons.Outlined.Close, contentDescription = "Close")
            }
        }
        TabRow(selectedTabIndex = selectedTab) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Contents") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Notes") })
            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Pages") })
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
                                .clickable { onJump(link) }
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
                items(state.highlights, key = { "h-${it.id}" }) { h ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                runCatching { Locator.fromJSON(JSONObject(h.locatorJson)) }
                                    .getOrNull()?.let(onJumpLocator)
                            }
                            .padding(PagewiseSpacing.base),
                    ) {
                        Text(h.selectedText, style = MaterialTheme.typography.bodyMedium)
                        h.note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                items(state.bookmarks, key = { "b-${it.id}" }) { b ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                runCatching { Locator.fromJSON(JSONObject(b.locatorJson)) }
                                    .getOrNull()?.let(onJumpLocator)
                            }
                            .padding(PagewiseSpacing.base),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(b.label ?: b.chapterTitle ?: "Bookmark")
                        Text("${(b.totalProgression * 100).toInt()}%", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
            2 -> LazyColumn {
                val list = state.pageList.ifEmpty { state.landmarks }
                items(list) { link ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = PagewiseSpacing.minTouchTarget)
                            .clickable { onJump(link) }
                            .padding(horizontal = PagewiseSpacing.base, vertical = PagewiseSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(link.title ?: link.href.toString())
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

private fun flattenToc(links: List<Link>, depth: Int = 0): List<Pair<Int, Link>> = buildList {
    for (link in links) {
        add(depth to link)
        if (link.children.isNotEmpty()) addAll(flattenToc(link.children, depth + 1))
    }
}
