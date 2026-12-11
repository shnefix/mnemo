package app.mnemo

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import app.mnemo.data.catalog.DeckCatalog
import app.mnemo.data.io.AutoBackup
import app.mnemo.di.AppGraph
import app.mnemo.domain.graph.DeckGraph
import app.mnemo.domain.sync.CloudSync
import app.mnemo.platform.Prefs
import app.mnemo.platform.Speech
import app.mnemo.ui.browse.BrowseScreen
import app.mnemo.ui.decks.DeckListScreen
import app.mnemo.ui.decks.DeckScreen
import app.mnemo.ui.decks.DeckSettingsScreen
import app.mnemo.ui.editor.NoteEditorScreen
import app.mnemo.ui.nav.AdaptiveScaffold
import app.mnemo.ui.nav.NavSection
import app.mnemo.ui.nav.Route
import app.mnemo.ui.nav.WindowSizeProvider
import app.mnemo.ui.notetypes.NoteTypesScreen
import app.mnemo.ui.onboarding.OnboardingScreen
import app.mnemo.ui.review.ReviewScreen
import app.mnemo.ui.settings.SettingsScreen
import app.mnemo.ui.stats.StatsScreen
import app.mnemo.ui.theme.MnemoTheme
import app.mnemo.ui.theme.ThemeState
import app.mnemo.ui.today.TodayScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** How long launch housekeeping waits, so the first screen gets the database to itself. */
private const val HOUSEKEEPING_DELAY_MS = 1_500L

val LocalAppGraph = staticCompositionLocalOf<AppGraph> { error("AppGraph not provided") }

@Composable
fun App(
    graph: AppGraph,
    themeState: ThemeState? = null,
    reviewRequests: Int = 0,
) {
    CompositionLocalProvider(LocalAppGraph provides graph) {
        MnemoTheme(themeState = themeState) {
            // First launch: ask what the user is learning before showing the app.
            var onboarded by remember { mutableStateOf(Prefs.get(Prefs.ONBOARDED) == "1") }
            var checked by remember { mutableStateOf(onboarded) }
            LaunchedEffect(Unit) {
                if (!onboarded && graph.decks.count() > 0L) {
                    Prefs.set(Prefs.ONBOARDED, "1")
                    onboarded = true
                }
                checked = true
            }
            // Launch housekeeping waits until the first screen has loaded and then runs off the
            // main thread, so it never competes with what you are looking at.
            LaunchedEffect(onboarded) {
                if (!onboarded) return@LaunchedEffect
                delay(HOUSEKEEPING_DELAY_MS)
                withContext(Dispatchers.Default) {
                    // Every deck on the knowledge graph, plus the topics of downloaded decks.
                    app.mnemo.platform.runCatchingCancellable { DeckGraph.sync(graph) }.onFailure {
                        app.mnemo.platform.ErrorLog
                            .record("DeckGraph.sync", it)
                    }
                    app.mnemo.platform.runCatchingCancellable { DeckCatalog.onLaunch(graph) }.onFailure {
                        app.mnemo.platform.ErrorLog
                            .record("DeckCatalog.onLaunch", it)
                    }
                    // Same decks and progress as the other phones on this account.
                    app.mnemo.platform.runCatchingCancellable { CloudSync.sync(graph) }.onFailure {
                        app.mnemo.platform.ErrorLog
                            .record("CloudSync.sync", it)
                    }
                    // Daily safety net; never fails the launch.
                    app.mnemo.platform.runCatchingCancellable { AutoBackup.runIfDue(graph) }.onFailure {
                        app.mnemo.platform.ErrorLog
                            .record("AutoBackup.runIfDue", it)
                    }
                    app.mnemo.platform.runCatchingCancellable { graph.notes.pruneTombstones() }.onFailure {
                        app.mnemo.platform.ErrorLog.record(
                            "graph.notes.pruneTombstones",
                            it,
                        )
                    }
                    app.mnemo.platform.runCatchingCancellable { graph.decks.pruneTombstones() }.onFailure {
                        app.mnemo.platform.ErrorLog
                            .record("graph.decks.pruneTombstones", it)
                    }
                    app.mnemo.platform.runCatchingCancellable { graph.reviewLogs.pruneTombstones(graph.clock.now()) }.onFailure {
                        app.mnemo.platform.ErrorLog
                            .record("graph.reviewLogs.pruneTombstones", it)
                    }
                }
                runCatching { Speech.warmUp() }
            }
            // A newer version on GitHub: offer it once per launch (unless that version was skipped).
            LaunchedEffect(Unit) {
                if (app.mnemo.platform.Updater.supported) {
                    delay(HOUSEKEEPING_DELAY_MS)
                    app.mnemo.platform.Updater
                        .check()
                        ?.let {
                            app.mnemo.ui.update.UpdateCenter
                                .show(it, manual = false)
                        }
                }
            }
            app.mnemo.ui.update
                .UpdateSheetHost()
            if (!checked) return@MnemoTheme
            if (!onboarded) {
                OnboardingScreen(onDone = { onboarded = true })
                return@MnemoTheme
            }
            WindowSizeProvider {
                val nav = rememberNavController()
                val backStack by nav.currentBackStackEntryAsState()
                val routeName = backStack?.destination?.route.orEmpty()
                val currentSection =
                    NavSection.entries.firstOrNull { section ->
                        routeName.substringBefore('/').substringBefore('?').endsWith(section.route::class.simpleName ?: "~")
                    }
                        // A deck's page and its settings belong to the Decks tab.
                        ?: NavSection.Decks.takeIf { routeName.contains("Route.Deck") }
                val isFocus = routeName.contains("Route.Review") || routeName.contains("Route.Editor") || routeName.contains("Route.Quiz")

                fun goHome() {
                    nav.navigate(Route.Today) {
                        popUpTo(Route.Today) { inclusive = true }
                        launchSingleTop = true
                    }
                }

                // The home-screen widget's "Start review" (each tap bumps the counter).
                LaunchedEffect(reviewRequests) {
                    if (reviewRequests > 0) nav.navigate(Route.Review()) { launchSingleTop = true }
                }

                AdaptiveScaffold(
                    current = currentSection,
                    showChrome = !isFocus,
                    onNavigate = { section ->
                        // Tapping the tab you're in (say Decks while on a deck's page) goes back to that tab's top.
                        if (section == currentSection && nav.popBackStack(section.route, inclusive = false)) return@AdaptiveScaffold
                        nav.navigate(section.route) {
                            popUpTo(Route.Today) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onCreate = { nav.navigate(Route.Editor()) },
                    onSettings = { nav.navigate(Route.Settings) },
                ) { padding ->
                    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
                        NavHost(
                            navController = nav,
                            startDestination = Route.Today,
                            modifier = Modifier.padding(padding),
                            // The default 700ms crossfade made every screen switch feel sluggish.
                            enterTransition = { fadeIn(tween(120)) },
                            exitTransition = { fadeOut(tween(90)) },
                            popEnterTransition = { fadeIn(tween(120)) },
                            popExitTransition = { fadeOut(tween(90)) },
                        ) {
                            composable<Route.Today> {
                                TodayScreen(
                                    onReview = { nav.navigate(Route.Review(it)) },
                                    onReviewLayer = { nav.navigate(Route.Review(layer = it)) },
                                    onReviewMode = { id, layer -> nav.navigate(Route.Review(layer = layer, studyMode = id)) },
                                    onAddCards = { nav.navigate(Route.Editor()) },
                                    onDecks = { nav.navigate(Route.Decks) { launchSingleTop = true } },
                                    onWeakSpots = { nav.navigate(Route.Review(weak = true)) },
                                    onQuiz = { nav.navigate(Route.Quiz) },
                                )
                            }
                            composable<Route.Quiz> {
                                app.mnemo.ui.quiz
                                    .QuizScreen(onExit = { if (!nav.popBackStack()) goHome() })
                            }
                            composable<Route.Decks> {
                                DeckListScreen(
                                    onReview = { nav.navigate(Route.Review(it)) },
                                    onAddCards = { nav.navigate(Route.Editor(deckId = it)) },
                                    onSettings = { nav.navigate(Route.DeckSettings(it)) },
                                    onBrowse = { nav.navigate(Route.Browse()) },
                                    onOpen = { nav.navigate(Route.Deck(it)) },
                                    onAppSettings = { nav.navigate(Route.Settings) },
                                )
                            }
                            composable<Route.Deck> { entry ->
                                val route = entry.toRoute<Route.Deck>()
                                DeckScreen(
                                    deckId = route.deckId,
                                    onBack = { if (!nav.popBackStack()) goHome() },
                                    onReview = { id, layer -> nav.navigate(Route.Review(id, layer = layer)) },
                                    onAddCards = { nav.navigate(Route.Editor(deckId = it)) },
                                    onBrowse = { nav.navigate(Route.Browse(it)) },
                                    onSettings = { nav.navigate(Route.DeckSettings(it)) },
                                    onOpen = { nav.navigate(Route.Deck(it)) },
                                    onCustomStudy = { id, spec -> nav.navigate(Route.Review(id, custom = spec)) },
                                )
                            }
                            composable<Route.Browse> { entry ->
                                val browseRoute = entry.toRoute<Route.Browse>()
                                BrowseScreen(
                                    onEdit = { nav.navigate(Route.Editor(noteId = it)) },
                                    onAdd = { nav.navigate(Route.Editor()) },
                                    initialQuery = browseRoute.query,
                                )
                            }
                            composable<Route.Stats> { StatsScreen(onEdit = { nav.navigate(Route.Editor(noteId = it)) }) }
                            composable<Route.Settings> { SettingsScreen(onNoteTypes = { nav.navigate(Route.NoteTypes) }) }
                            composable<Route.NoteTypes> { NoteTypesScreen(onBack = { if (!nav.popBackStack()) goHome() }) }
                            composable<Route.Review> { entry ->
                                val route = entry.toRoute<Route.Review>()
                                ReviewScreen(
                                    deckId = route.deckId,
                                    weak = route.weak,
                                    layer = route.layer,
                                    custom = route.custom,
                                    studyMode = route.studyMode,
                                    onExit = { if (!nav.popBackStack()) goHome() },
                                    onEdit = { nav.navigate(Route.Editor(noteId = it)) },
                                    onSearch = { nav.navigate(Route.Browse()) },
                                )
                            }
                            composable<Route.Editor> { entry ->
                                val route = entry.toRoute<Route.Editor>()
                                NoteEditorScreen(
                                    noteId = route.noteId,
                                    deckId = route.deckId,
                                    onClose = { if (!nav.popBackStack()) goHome() },
                                )
                            }
                            composable<Route.DeckSettings> { entry ->
                                val route = entry.toRoute<Route.DeckSettings>()
                                DeckSettingsScreen(deckId = route.deckId, onBack = { if (!nav.popBackStack()) goHome() })
                            }
                        }
                        // "Undo" after deleting a deck, resetting cards or deleting a mode, on any screen.
                        app.mnemo.ui.components
                            .UndoHost(Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(padding))
                    }
                }
            }
        }
    }
}
