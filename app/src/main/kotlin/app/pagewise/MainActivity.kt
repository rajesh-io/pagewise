package app.pagewise

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.pagewise.core.database.PagewiseDataRepository
import app.pagewise.core.datastore.SettingsRepository
import app.pagewise.core.model.ReaderSettings
import app.pagewise.core.model.ReadingStatus
import app.pagewise.core.ui.gallery.DesignGalleryScreen
import app.pagewise.core.ui.theme.PagewiseTheme
import app.pagewise.feature.annotations.AnnotationsScreen
import app.pagewise.feature.annotations.AnnotationsViewModel
import app.pagewise.feature.library.BookDetailsScreen
import app.pagewise.feature.library.LibraryScreen
import app.pagewise.feature.library.LibraryViewModel
import app.pagewise.feature.library.OnboardingScreen
import app.pagewise.feature.opds.OpdsScreen
import app.pagewise.feature.opds.OpdsViewModel
import app.pagewise.feature.reader.ReaderScreen
import app.pagewise.feature.reader.ReaderViewModel
import app.pagewise.feature.search.InBookSearchScreen
import app.pagewise.feature.search.InBookSearchViewModel
import app.pagewise.feature.settings.DiagnosticsScreen
import app.pagewise.feature.settings.DiagnosticsViewModel
import app.pagewise.feature.settings.SettingsScreen
import app.pagewise.feature.settings.SettingsViewModel
import app.pagewise.feature.settings.VocabularyScreen
import app.pagewise.feature.settings.VocabularyViewModel
import app.pagewise.feature.stats.StatsScreen
import app.pagewise.feature.stats.StatsViewModel
import app.pagewise.feature.sync.BackupManager
import app.pagewise.feature.tts.ReadAloudScreen
import app.pagewise.feature.tts.ReadAloudViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import javax.inject.Inject

private object Routes {
    const val ONBOARDING = "onboarding"
    const val LIBRARY = "library"
    const val DETAILS = "details/{bookId}"
    const val READER = "reader/{bookId}?locator={locator}"
    const val SEARCH = "search?path={path}"
    const val ANNOTATIONS = "annotations?bookId={bookId}"
    const val TTS = "tts/{bookId}"
    const val STATS = "stats"
    const val OPDS = "opds"
    const val SETTINGS = "settings"
    const val VOCABULARY = "vocabulary"
    const val DIAGNOSTICS = "diagnostics"
    const val GALLERY = "gallery"
}

private const val KEY_SEARCH_LOCATOR = "selected_search_locator_json"

@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var dataRepository: PagewiseDataRepository
    @Inject lateinit var backupManager: BackupManager

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val incomingUri = extractEpubUri(intent)
        val shortcutAction = intent?.action

        setContent {
            val settings by settingsRepository.settingsFlow.collectAsStateWithLifecycle(initialValue = ReaderSettings())
            val systemDark = isSystemInDarkTheme()
            val scope = rememberCoroutineScope()

            PagewiseTheme(
                darkTheme = (systemDark && settings.followSystemDarkMode) || settings.theme.isDark,
                readingTheme = settings.effectiveTheme(systemDark),
                dynamicColor = settings.useDynamicColorForChrome,
                einkMode = settings.einkMode,
                reduceMotion = settings.reduceMotion,
            ) {
                val navController = rememberNavController()
                val libraryViewModel: LibraryViewModel = hiltViewModel()

                val backupExportLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.CreateDocument("application/json"),
                ) { uri ->
                    if (uri != null) scope.launch { backupManager.exportToUri(uri) }
                }
                val backupRestoreLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocument(),
                ) { uri ->
                    if (uri != null) scope.launch { backupManager.restoreFromUri(uri) }
                }
                val onboardingPicker = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenMultipleDocuments(),
                ) { uris ->
                    libraryViewModel.completeOnboarding()
                    libraryViewModel.importBooks(uris)
                    navController.navigate(Routes.LIBRARY) {
                        popUpTo(Routes.ONBOARDING) { inclusive = true }
                    }
                }
                val onboardingFolderPicker = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocumentTree(),
                ) { uri ->
                    libraryViewModel.completeOnboarding()
                    if (uri != null) libraryViewModel.addWatchedFolder(uri)
                    navController.navigate(Routes.LIBRARY) {
                        popUpTo(Routes.ONBOARDING) { inclusive = true }
                    }
                }

                LaunchedEffect(incomingUri) {
                    if (incomingUri != null) {
                        libraryViewModel.importBooks(listOf(incomingUri))
                    }
                }

                LaunchedEffect(shortcutAction) {
                    when (shortcutAction) {
                        "app.pagewise.ACTION_OPEN_ANNOTATIONS" -> navController.navigate("annotations")
                        "app.pagewise.ACTION_OPEN_STATS" -> navController.navigate(Routes.STATS)
                        "app.pagewise.ACTION_CONTINUE_READING" -> {
                            dataRepository.observeLastReadBook().firstOrNull()?.let { book ->
                                navController.navigate("reader/${book.id}")
                            }
                        }
                    }
                }

                val startDestination = if (settings.onboardingCompleted) Routes.LIBRARY else Routes.ONBOARDING

                NavHost(
                    navController = navController,
                    startDestination = startDestination,
                ) {
                    composable(Routes.ONBOARDING) {
                        OnboardingScreen(
                            onAddBook = { onboardingPicker.launch(arrayOf("application/epub+zip", "*/*")) },
                            onPickFolder = { onboardingFolderPicker.launch(null) },
                            onSkip = {
                                libraryViewModel.completeOnboarding()
                                navController.navigate(Routes.LIBRARY) {
                                    popUpTo(Routes.ONBOARDING) { inclusive = true }
                                }
                            },
                        )
                    }

                    composable(Routes.LIBRARY) {
                        LibraryScreen(
                            viewModel = libraryViewModel,
                            onOpenBook = { bookId -> navController.navigate("reader/$bookId") },
                            onOpenBookDetails = { bookId -> navController.navigate("details/$bookId") },
                            onOpenAnnotations = { navController.navigate("annotations") },
                            onOpenStats = { navController.navigate(Routes.STATS) },
                            onOpenOpds = { navController.navigate(Routes.OPDS) },
                            onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                        )
                    }

                    composable(
                        route = Routes.DETAILS,
                        arguments = listOf(navArgument("bookId") { type = NavType.StringType }),
                    ) { backStack ->
                        val bookId = backStack.arguments?.getString("bookId").orEmpty()
                        val book by dataRepository.observeBook(bookId).collectAsStateWithLifecycle(initialValue = null)
                        book?.let { b ->
                            BookDetailsScreen(
                                book = b,
                                onBack = { navController.popBackStack() },
                                onRead = { navController.navigate("reader/${b.id}") },
                                onMarkFinished = { libraryViewModel.updateStatus(b.id, ReadingStatus.FINISHED) },
                                onUpdateMetadata = { libraryViewModel.updateMetadata(b.id, it) },
                                onShare = {
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, "${b.title} by ${b.displayAuthor}")
                                    }
                                    startActivity(Intent.createChooser(share, "Share book info"))
                                },
                                onRemove = { deleteFile ->
                                    libraryViewModel.removeBook(b.id, deleteFile)
                                    navController.popBackStack()
                                },
                                onOpenAnnotations = { navController.navigate("annotations?bookId=${b.id}") },
                            )
                        }
                    }

                    composable(
                        route = Routes.READER,
                        arguments = listOf(
                            navArgument("bookId") { type = NavType.StringType },
                            navArgument("locator") { type = NavType.StringType; nullable = true; defaultValue = null },
                        ),
                    ) { backStack ->
                        val bookId = backStack.arguments?.getString("bookId").orEmpty()
                        val routeLocator = backStack.arguments?.getString("locator")?.let(Uri::decode)
                        val searchLocator by backStack.savedStateHandle
                            .getStateFlow<String?>(KEY_SEARCH_LOCATOR, null)
                            .collectAsStateWithLifecycle()
                        val vm: ReaderViewModel = hiltViewModel()
                        LaunchedEffect(searchLocator) {
                            if (searchLocator != null) {
                                vm.recordJumpOrigin()
                                backStack.savedStateHandle.remove<String>(KEY_SEARCH_LOCATOR)
                            }
                        }
                        ReaderScreen(
                            viewModel = vm,
                            bookId = bookId,
                            overrideLocatorJson = searchLocator ?: routeLocator,
                            onBack = { navController.popBackStack() },
                            onOpenSearch = { path -> navController.navigate("search?path=${Uri.encode(path)}") },
                            onOpenReadAloud = { id -> navController.navigate("tts/$id") },
                        )
                    }

                    composable(
                        route = Routes.SEARCH,
                        arguments = listOf(navArgument("path") { type = NavType.StringType; defaultValue = "" }),
                    ) { backStack ->
                        val path = backStack.arguments?.getString("path")?.let(Uri::decode).orEmpty()
                        val vm: InBookSearchViewModel = hiltViewModel()
                        LaunchedEffect(path) { vm.bindBook(path) }
                        InBookSearchScreen(
                            viewModel = vm,
                            onBack = { navController.popBackStack() },
                            onSelectHit = { locatorJson ->
                                navController.previousBackStackEntry?.savedStateHandle?.set(KEY_SEARCH_LOCATOR, locatorJson)
                                navController.popBackStack()
                            },
                        )
                    }

                    composable(
                        route = Routes.ANNOTATIONS,
                        arguments = listOf(navArgument("bookId") { type = NavType.StringType; nullable = true; defaultValue = null }),
                    ) { backStack ->
                        val bookId = backStack.arguments?.getString("bookId")
                        val vm: AnnotationsViewModel = hiltViewModel()
                        LaunchedEffect(bookId) { vm.scopeToBook(bookId) }
                        AnnotationsScreen(
                            viewModel = vm,
                            onBack = { navController.popBackStack() },
                            onJumpToLocator = { id, locatorJson ->
                                navController.navigate("reader/$id?locator=${Uri.encode(locatorJson)}")
                            },
                        )
                    }

                    composable(
                        route = Routes.TTS,
                        arguments = listOf(navArgument("bookId") { type = NavType.StringType }),
                    ) {
                        val vm: ReadAloudViewModel = hiltViewModel()
                        ReadAloudScreen(viewModel = vm, onBack = { navController.popBackStack() })
                    }

                    composable(Routes.STATS) {
                        val vm: StatsViewModel = hiltViewModel()
                        StatsScreen(viewModel = vm, onBack = { navController.popBackStack() })
                    }

                    composable(Routes.OPDS) {
                        val vm: OpdsViewModel = hiltViewModel()
                        OpdsScreen(viewModel = vm, onBack = { navController.popBackStack() })
                    }

                    composable(Routes.SETTINGS) {
                        val vm: SettingsViewModel = hiltViewModel()
                        SettingsScreen(
                            viewModel = vm,
                            onBack = { navController.popBackStack() },
                            onOpenGallery = if (BuildConfig.DEBUG) {
                                { navController.navigate(Routes.GALLERY) }
                            } else null,
                            onOpenVocabulary = { navController.navigate(Routes.VOCABULARY) },
                            onOpenDiagnostics = { navController.navigate(Routes.DIAGNOSTICS) },
                            onExportBackup = { backupExportLauncher.launch("pagewise-backup.json") },
                            onRestoreBackup = { backupRestoreLauncher.launch(arrayOf("application/json", "*/*")) },
                        )
                    }

                    composable(Routes.VOCABULARY) {
                        val vm: VocabularyViewModel = hiltViewModel()
                        VocabularyScreen(viewModel = vm, onBack = { navController.popBackStack() })
                    }

                    composable(Routes.DIAGNOSTICS) {
                        val vm: DiagnosticsViewModel = hiltViewModel()
                        DiagnosticsScreen(viewModel = vm, onBack = { navController.popBackStack() })
                    }

                    composable(Routes.GALLERY) {
                        DesignGalleryScreen(onBack = { navController.popBackStack() })
                    }
                }
            }
        }
    }

    private fun extractEpubUri(intent: Intent?): Uri? = when (intent?.action) {
        Intent.ACTION_VIEW -> intent.data
        Intent.ACTION_SEND -> {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        else -> null
    }
}
