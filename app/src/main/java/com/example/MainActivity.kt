package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.ai.configureAppCheck
import com.example.data.cloud.attemptAutoSignIn
import com.example.data.cloud.onGoogleSignInClicked
import com.example.data.cloud.signOutFromGoogle
import com.example.data.local.ThemeMode
import com.example.data.network.CloudflareCookieStore
import com.example.data.network.SiteConfigRegistry
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppStrings
import com.example.i18n.stringsFor
import com.example.ui.components.AdaptiveSideNavRail
import com.example.ui.components.CloudflareChallengeSheet
import com.example.ui.components.CompareFloatingDock
import com.example.ui.components.CustomLinkSheet
import com.example.ui.components.FloatingBottomNavPill
import com.example.ui.components.MultiCompareBottomSheet
import com.example.ui.components.NavDestinationItem
import com.example.ui.screens.CommentGameScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.EpisodeDetailScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.SeasonDetailScreen
import com.example.ui.screens.SeriesOverviewScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.YorumlarTheme
import com.example.ui.viewmodel.YorumlarViewModel
import com.example.worker.NotificationHelper

const val ROUTE_DASHBOARD = "dashboard"
const val ROUTE_DISCOVER = "discover"
const val ROUTE_LIBRARY = "library"
const val ROUTE_GAME = "game"
const val ROUTE_SETTINGS = "settings"
const val ROUTE_SERIES_OVERVIEW = "series_overview"
const val ROUTE_SEASON_DETAIL = "season_detail"
const val ROUTE_EPISODE_DETAIL = "episode_detail"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI or ViewModels
        configureAppCheck(this, intent)
        CloudflareCookieStore.init(applicationContext)
        SiteConfigRegistry.init(applicationContext)
        NotificationHelper.ensureChannel(this)

        enableEdgeToEdge()
        setContent {
            YorumlarApp()
        }
    }
}

@Composable
fun YorumlarApp(
    viewModel: YorumlarViewModel = viewModel()
) {
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val targets by viewModel.targets.collectAsStateWithLifecycle()
    val mediaLibrary by viewModel.mediaLibrary.collectAsStateWithLifecycle()
    val comments by viewModel.allComments.collectAsStateWithLifecycle()
    val latestSnapshot by viewModel.latestSnapshot.collectAsStateWithLifecycle()
    val discoverCatalog by viewModel.discoverCatalog.collectAsStateWithLifecycle()
    val isLoadingDiscover by viewModel.isLoadingDiscover.collectAsStateWithLifecycle()
    val selectedDiscoverGenre by viewModel.selectedDiscoverGenre.collectAsStateWithLifecycle()
    val discoverGenreJumpNonce by viewModel.discoverGenreJumpNonce.collectAsStateWithLifecycle()
    val genreCatalogItems by viewModel.genreCatalogItems.collectAsStateWithLifecycle()
    val isLoadingGenre by viewModel.isLoadingGenre.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val episodeQuery by viewModel.episodeQuery.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val scanProgress by viewModel.scanProgress.collectAsStateWithLifecycle()
    val isFetchingRandom by viewModel.isFetchingRandom.collectAsStateWithLifecycle()
    val isRefreshingDigest by viewModel.isRefreshingDigest.collectAsStateWithLifecycle()
    val translatingCommentIds by viewModel.translatingCommentIds.collectAsStateWithLifecycle()
    val isCheckingDomains by viewModel.isCheckingDomains.collectAsStateWithLifecycle()
    val discoveryState by viewModel.discoveryState.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val moodRecState by viewModel.moodRecState.collectAsStateWithLifecycle()
    val compareState by viewModel.compareState.collectAsStateWithLifecycle()
    val compareQueue by viewModel.compareQueue.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val lastScanReports by viewModel.lastScanReports.collectAsStateWithLifecycle()
    val pendingCfTasks by viewModel.pendingCloudflareTasks.collectAsStateWithLifecycle()
    val activeCfTask by viewModel.activeCloudflareTask.collectAsStateWithLifecycle()
    val verificationQueue by viewModel.verificationQueue.collectAsStateWithLifecycle()
    val metadataResults by viewModel.metadataSearchResults.collectAsStateWithLifecycle()
    val isSearchingMetadata by viewModel.isSearchingMetadata.collectAsStateWithLifecycle()
    val selectedMediaEpisodes by viewModel.selectedMediaEpisodes.collectAsStateWithLifecycle()
    val activeSeriesDetail by viewModel.activeSeriesDetail.collectAsStateWithLifecycle()
    val isLoadingSeriesDetail by viewModel.isLoadingSeriesDetail.collectAsStateWithLifecycle()
    val selectedSeasonNumber by viewModel.selectedSeasonNumber.collectAsStateWithLifecycle()
    val selectedEpisode by viewModel.selectedEpisode.collectAsStateWithLifecycle()
    val similarTitles by viewModel.similarTitles.collectAsStateWithLifecycle()
    val isLoadingSimilar by viewModel.isLoadingSimilar.collectAsStateWithLifecycle()
    val selectedPerson by viewModel.selectedPerson.collectAsStateWithLifecycle()
    val personFilmography by viewModel.personFilmography.collectAsStateWithLifecycle()
    val isLoadingPersonFilmography by viewModel.isLoadingPersonFilmography.collectAsStateWithLifecycle()
    val hasPreviousSeriesDetail by viewModel.hasPreviousSeriesDetail.collectAsStateWithLifecycle()
    val cloudSyncState by viewModel.cloudSyncState.collectAsStateWithLifecycle()
    val siteRegistryState by viewModel.siteRegistryState.collectAsStateWithLifecycle()

    val appUiContext = LocalContext.current
    val authScope = rememberCoroutineScope()
    val credentialManager = remember(appUiContext) { CredentialManager.create(appUiContext) }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = appUiContext,
            credentialManager = credentialManager,
            scope = authScope,
            onAuthSuccess = viewModel::onCloudAuthSuccess
        )
    }

    val trackedIds = remember(mediaLibrary) { mediaLibrary.map { it.id }.toSet() }
    val compareQueueIds = remember(compareQueue) { compareQueue.map { it.id }.toSet() }
    val commentCountByTitle = remember(comments) {
        comments
            .filter { it.mediaTitle.isNotBlank() }
            .groupingBy { it.mediaTitle.trim().lowercase() }
            .eachCount()
    }

    val isDark = when (preferences.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val localizedStrings = remember(preferences.language) {
        stringsFor(preferences.language)
    }

    var showCustomLinkSheet by remember { mutableStateOf(false) }
    var showCompareSheet by remember { mutableStateOf(false) }
    var settingsInitialSection by remember { mutableStateOf("GENERAL") }
    var settingsSectionNonce by remember { mutableStateOf(0) }

    CompositionLocalProvider(LocalAppStrings provides localizedStrings) {
        YorumlarTheme(darkTheme = isDark) {
            val strings = LocalAppStrings.current
            val navController = rememberNavController()
            val navBackStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_DISCOVER

            val navItems = listOf(
                NavDestinationItem(
                    route = ROUTE_DISCOVER,
                    label = strings.navDiscover,
                    selectedIcon = Icons.Filled.Explore,
                    unselectedIcon = Icons.Outlined.Explore,
                    testTag = "nav_discover"
                ),
                NavDestinationItem(
                    route = ROUTE_DASHBOARD,
                    label = strings.navDashboard,
                    selectedIcon = Icons.Filled.Forum,
                    unselectedIcon = Icons.Outlined.Forum,
                    testTag = "nav_dashboard"
                ),
                NavDestinationItem(
                    route = ROUTE_LIBRARY,
                    label = strings.navLibrary,
                    selectedIcon = Icons.Filled.Movie,
                    unselectedIcon = Icons.Outlined.Movie,
                    testTag = "nav_library"
                ),
                NavDestinationItem(
                    route = ROUTE_GAME,
                    label = strings.navGame,
                    selectedIcon = Icons.Filled.SportsEsports,
                    unselectedIcon = Icons.Outlined.SportsEsports,
                    testTag = "nav_game"
                ),
                NavDestinationItem(
                    route = ROUTE_SETTINGS,
                    label = strings.navSettings,
                    selectedIcon = Icons.Filled.Settings,
                    unselectedIcon = Icons.Outlined.Settings,
                    testTag = "nav_settings"
                )
            )

            fun navigateTo(route: String) {
                navController.navigate(route) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }

            val isDetailRoute = currentRoute == ROUTE_SERIES_OVERVIEW ||
                currentRoute == ROUTE_SEASON_DETAIL ||
                currentRoute == ROUTE_EPISODE_DETAIL

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp
                val canExpandRail = maxWidth >= 840.dp
                var railExpanded by rememberSaveable(canExpandRail) { mutableStateOf(canExpandRail) }

                val handleNavClick: (String) -> Unit = { route ->
                    if (route == ROUTE_SETTINGS && currentRoute != ROUTE_SETTINGS) {
                        settingsInitialSection = "GENERAL"
                        settingsSectionNonce++
                    }
                    navigateTo(route)
                }

                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    bottomBar = {
                        Column {
                            if (compareQueue.isNotEmpty()) {
                                CompareFloatingDock(
                                    queue = compareQueue,
                                    onOpenCompareSheet = { showCompareSheet = true },
                                    onClearQueue = viewModel::clearCompareQueue
                                )
                            }
                            if (!useRail && !isDetailRoute) {
                                FloatingBottomNavPill(
                                    items = navItems,
                                    currentRoute = currentRoute,
                                    onNavigate = handleNavClick
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useRail) {
                            AdaptiveSideNavRail(
                                appName = strings.appName,
                                items = navItems,
                                currentRoute = currentRoute,
                                expanded = canExpandRail && railExpanded,
                                showExpandToggle = canExpandRail,
                                onToggleExpanded = { railExpanded = !railExpanded },
                                onNavigate = handleNavClick
                            )
                        }

                        val detailRoutes = setOf(
                            ROUTE_SERIES_OVERVIEW,
                            ROUTE_SEASON_DETAIL,
                            ROUTE_EPISODE_DETAIL
                        )
                        NavHost(
                            navController = navController,
                            startDestination = ROUTE_DISCOVER,
                            enterTransition = {
                                if (targetState.destination.route in detailRoutes) {
                                    fadeIn(tween(220)) + slideInHorizontally(tween(240)) { it / 10 }
                                } else {
                                    fadeIn(tween(180))
                                }
                            },
                            exitTransition = {
                                if (targetState.destination.route in detailRoutes) {
                                    fadeOut(tween(180)) + slideOutHorizontally(tween(220)) { -it / 14 }
                                } else {
                                    fadeOut(tween(160))
                                }
                            },
                            popEnterTransition = {
                                if (initialState.destination.route in detailRoutes) {
                                    fadeIn(tween(200)) + slideInHorizontally(tween(220)) { -it / 12 }
                                } else {
                                    fadeIn(tween(180))
                                }
                            },
                            popExitTransition = {
                                if (initialState.destination.route in detailRoutes) {
                                    fadeOut(tween(180)) + slideOutHorizontally(tween(220)) { it / 10 }
                                } else {
                                    fadeOut(tween(160))
                                }
                            },
                            modifier = Modifier.weight(1f).fillMaxSize()
                        ) {
                            composable(ROUTE_DASHBOARD) {
                                val catalogItems = remember(discoverCatalog) {
                                    discoverCatalog.rows.flatMap { it.items }
                                }
                                DashboardScreen(
                                    searchQuery = searchQuery,
                                    comments = comments,
                                    mediaLibrary = mediaLibrary,
                                    catalogMedia = catalogItems,
                                    airingToday = discoverCatalog.airingToday,
                                    hiddenMediaTitles = preferences.hiddenMediaTitles,
                                    latestSnapshot = latestSnapshot,
                                    aiState = aiState,
                                    isScanning = isScanning,
                                    scanProgress = scanProgress,
                                    isFetchingRandom = isFetchingRandom,
                                    isRefreshingDigest = isRefreshingDigest,
                                    translatingCommentIds = translatingCommentIds,
                                    statusMessage = statusMessage,
                                    lastScanReports = lastScanReports,
                                    pendingCloudflareTasks = pendingCfTasks,
                                    onSearchQueryChange = viewModel::updateSearchQuery,
                                    onDiscoverRandomComments = { visibleIds ->
                                        viewModel.discoverRandomFeedComments(
                                            isAutoSeed = false,
                                            markVisibleSeenIds = visibleIds
                                        )
                                    },
                                    onRefreshForYou = viewModel::scanWeeklyLibraryDigest,
                                    onOpenSeriesByTitle = { title ->
                                        viewModel.openSeriesByTitle(title)
                                        navController.navigate(ROUTE_SERIES_OVERVIEW)
                                    },
                                    onOpenAiringEpisode = { airing ->
                                        viewModel.openAiringTodayEpisode(airing)
                                        navController.navigate(ROUTE_EPISODE_DETAIL)
                                    },
                                    onQuickAddLibrary = viewModel::quickAddMediaByTitle,
                                    onHideMediaTitle = viewModel::hideMediaTitle,
                                    onClearHiddenTitles = viewModel::clearHiddenMediaTitles,
                                    onToggleFavorite = viewModel::toggleFavoriteComment,
                                    onTranslateComment = viewModel::translateCommentToTurkish,
                                    onCustomLinkClick = { showCustomLinkSheet = true },
                                    onAnalyzeClick = viewModel::analyzePendingOrVisibleComments,
                                    onSolveCloudflareTask = viewModel::openCloudflareTask,
                                    headerTitleOnRight = preferences.headerTitleOnRight,
                                    hasSeenHeaderCycleHint = preferences.hasSeenHeaderCycleHint,
                                    onDismissHeaderCycleHint = viewModel::markHeaderCycleHintSeen,
                                    isRepairingDomains = isCheckingDomains,
                                    onRepairFailingDomains = viewModel::repairFailingDomains,
                                    onVerifyAllCloudflareTasks = viewModel::startVerificationTasksForPending,
                                    onAutoTranslateBatch = viewModel::autoTranslateBatchToTurkish
                                )
                            }

                            composable(ROUTE_DISCOVER) {
                                DiscoverScreen(
                                    catalog = discoverCatalog,
                                    language = preferences.language,
                                    isLoading = isLoadingDiscover,
                                    trackedIds = trackedIds,
                                    compareQueueIds = compareQueueIds,
                                    compareQueueCount = compareQueue.size,
                                    mediaLibrary = mediaLibrary,
                                    moodRecState = moodRecState,
                                    searchResults = metadataResults,
                                    isSearching = isSearchingMetadata,
                                    onSearchMetadata = viewModel::searchMetadata,
                                    onRefresh = viewModel::refreshDiscover,
                                    onSelectMood = viewModel::recommendByMood,
                                    onAddToLibrary = viewModel::saveToLibrary,
                                    onToggleCompare = viewModel::toggleCompareQueue,
                                    onOpenMedia = { media ->
                                        viewModel.openSeries(media)
                                        navController.navigate(ROUTE_SERIES_OVERVIEW)
                                    },
                                    onOpenMediaByTitle = { title ->
                                        viewModel.openSeriesByTitle(title)
                                        navController.navigate(ROUTE_SERIES_OVERVIEW)
                                    },
                                    onOpenAiringEpisode = { airing ->
                                        viewModel.openAiringTodayEpisode(airing)
                                        navController.navigate(ROUTE_EPISODE_DETAIL)
                                    },
                                    onScanComments = { title, episode, imdbId ->
                                        viewModel.scanComments(title, episode, imdbId)
                                        navigateTo(ROUTE_DASHBOARD)
                                    },
                                    commentCountByTitle = commentCountByTitle,
                                    headerTitleOnRight = preferences.headerTitleOnRight,
                                    hasSeenHeaderCycleHint = preferences.hasSeenHeaderCycleHint,
                                    onDismissHeaderCycleHint = viewModel::markHeaderCycleHintSeen,
                                    selectedGenreKey = selectedDiscoverGenre,
                                    genreJumpNonce = discoverGenreJumpNonce,
                                    genreCatalogItems = genreCatalogItems,
                                    isLoadingGenre = isLoadingGenre,
                                    onSelectGenre = viewModel::loadDiscoverGenre
                                )
                            }

                            composable(ROUTE_LIBRARY) {
                                LibraryScreen(
                                    trackedMedia = mediaLibrary,
                                    allComments = comments,
                                    airingToday = discoverCatalog.airingToday,
                                    isRefreshingDigest = isRefreshingDigest,
                                    searchResults = metadataResults,
                                    isSearching = isSearchingMetadata,
                                    episodes = selectedMediaEpisodes,
                                    onSearchMetadata = viewModel::searchMetadata,
                                    onSaveMedia = viewModel::saveToLibrary,
                                    onRemoveMedia = viewModel::removeFromLibrary,
                                    onLoadEpisodes = viewModel::loadEpisodesForMedia,
                                    onOpenMedia = { media ->
                                        viewModel.openSeries(media)
                                        navController.navigate(ROUTE_SERIES_OVERVIEW)
                                    },
                                    onRefreshWeeklyDigest = viewModel::scanWeeklyLibraryDigest,
                                    onScanCommentsForMedia = { title, episode, imdbId ->
                                        viewModel.scanComments(title, episode, imdbId)
                                        navigateTo(ROUTE_DASHBOARD)
                                    },
                                    preferences = preferences,
                                    translatingCommentIds = translatingCommentIds,
                                    compareQueueIds = compareQueueIds,
                                    compareQueueCount = compareQueue.size,
                                    onToggleCompare = viewModel::toggleCompareQueue,
                                    onOpenMediaByTitle = { title ->
                                        viewModel.openSeriesByTitle(title)
                                        navController.navigate(ROUTE_SERIES_OVERVIEW)
                                    },
                                    onToggleFavorite = viewModel::toggleFavoriteComment,
                                    onTranslateComment = viewModel::translateCommentToTurkish,
                                    headerTitleOnRight = preferences.headerTitleOnRight,
                                    onRefreshSavedComments = {
                                        viewModel.syncSharedCommentsNow()
                                        viewModel.scanWeeklyLibraryDigest()
                                    },
                                    isSyncingSavedComments = cloudSyncState.isSyncing,
                                    onAutoTranslateBatch = viewModel::autoTranslateBatchToTurkish
                                )
                            }

                            composable(ROUTE_SERIES_OVERVIEW) {
                                val currentDetail = activeSeriesDetail
                                val isInLibrary = currentDetail?.media?.id?.let { it in trackedIds } ?: false
                                val isInCompare = currentDetail?.media?.id?.let { it in compareQueueIds } ?: false
                                SeriesOverviewScreen(
                                    detail = currentDetail,
                                    isLoadingDetail = isLoadingSeriesDetail,
                                    isTracked = isInLibrary,
                                    isInCompare = isInCompare,
                                    compareQueueCount = compareQueue.size,
                                    allComments = comments,
                                    isScanning = isScanning,
                                    scanProgress = scanProgress,
                                    translatingCommentIds = translatingCommentIds,
                                    statusMessage = statusMessage,
                                    aiState = aiState,
                                    pendingCloudflareTasks = pendingCfTasks,
                                    lastScanReports = lastScanReports,
                                    isRepairingDomains = isCheckingDomains,
                                    onBack = {
                                        if (!viewModel.popSeriesDetail()) {
                                            navController.popBackStack()
                                        }
                                    },
                                    onToggleLibrary = { media ->
                                        if (media.id in trackedIds) {
                                            viewModel.removeFromLibrary(media.id)
                                        } else {
                                            viewModel.saveToLibrary(media)
                                        }
                                    },
                                    onToggleCompare = viewModel::toggleCompareQueue,
                                    onSelectSeason = { seasonNum ->
                                        viewModel.selectSeason(seasonNum)
                                        navController.navigate(ROUTE_SEASON_DETAIL)
                                    },
                                    onScanSeriesComments = { title, imdbId ->
                                        viewModel.scanComments(title, "", imdbId, currentDetail?.media?.mediaType)
                                    },
                                    onAnalyzeComments = viewModel::analyzePendingOrVisibleComments,
                                    onToggleFavorite = viewModel::toggleFavoriteComment,
                                    onTranslateComment = viewModel::translateCommentToTurkish,
                                    onSolveCloudflareTask = viewModel::openCloudflareTask,
                                    onRepairFailingDomains = viewModel::repairFailingDomains,
                                    onVerifyAllCloudflareTasks = viewModel::startVerificationTasksForPending,
                                    onGenreClick = { genreKey ->
                                        viewModel.openDiscoverWithGenre(genreKey)
                                        navigateTo(ROUTE_DISCOVER)
                                    },
                                    trackedIds = trackedIds,
                                    similarTitles = similarTitles,
                                    isLoadingSimilar = isLoadingSimilar,
                                    selectedPerson = selectedPerson,
                                    personFilmography = personFilmography,
                                    isLoadingPersonFilmography = isLoadingPersonFilmography,
                                    hasPreviousDetail = hasPreviousSeriesDetail,
                                    onPersonClick = viewModel::explorePerson,
                                    onDismissPersonSheet = viewModel::dismissPersonSheet,
                                    onOpenRelatedMedia = viewModel::openRelatedSeries,
                                    onAutoTranslateBatch = viewModel::autoTranslateBatchToTurkish
                                )
                            }

                            composable(ROUTE_SEASON_DETAIL) {
                                SeasonDetailScreen(
                                    detail = activeSeriesDetail,
                                    seasonNumber = selectedSeasonNumber,
                                    allComments = comments,
                                    isScanning = isScanning,
                                    onBack = { navController.popBackStack() },
                                    onSwitchSeason = viewModel::selectSeason,
                                    onSelectEpisode = { episode ->
                                        viewModel.selectEpisode(episode)
                                        navController.navigate(ROUTE_EPISODE_DETAIL)
                                    },
                                    onScanSeasonComments = { title, seasonCode, imdbId ->
                                        viewModel.scanComments(title, seasonCode, imdbId, "TV")
                                        navigateTo(ROUTE_DASHBOARD)
                                    }
                                )
                            }

                            composable(ROUTE_EPISODE_DETAIL) {
                                EpisodeDetailScreen(
                                    detail = activeSeriesDetail,
                                    episode = selectedEpisode,
                                    allComments = comments,
                                    isScanning = isScanning,
                                    scanProgress = scanProgress,
                                    translatingCommentIds = translatingCommentIds,
                                    statusMessage = statusMessage,
                                    aiState = aiState,
                                    pendingCloudflareTasks = pendingCfTasks,
                                    lastScanReports = lastScanReports,
                                    isRepairingDomains = isCheckingDomains,
                                    onBack = { navController.popBackStack() },
                                    onSelectEpisode = viewModel::selectEpisode,
                                    onScanEpisodeComments = { title, epCode, imdbId ->
                                        viewModel.scanComments(title, epCode, imdbId, "TV")
                                    },
                                    onAnalyzeComments = viewModel::analyzePendingOrVisibleComments,
                                    onToggleFavorite = viewModel::toggleFavoriteComment,
                                    onTranslateComment = viewModel::translateCommentToTurkish,
                                    onSolveCloudflareTask = viewModel::openCloudflareTask,
                                    onRepairFailingDomains = viewModel::repairFailingDomains,
                                    onVerifyAllCloudflareTasks = viewModel::startVerificationTasksForPending,
                                    onAutoTranslateBatch = viewModel::autoTranslateBatchToTurkish
                                )
                            }

                            composable(ROUTE_GAME) {
                                CommentGameScreen(
                                    comments = comments,
                                    discoverCatalog = discoverCatalog,
                                    mediaLibrary = mediaLibrary,
                                    bestStreak = preferences.gameBestStreak,
                                    totalCorrect = preferences.gameTotalCorrect,
                                    higherLowerBestStreak = preferences.higherLowerBestStreak,
                                    yearDuelBestStreak = preferences.yearDuelBestStreak,
                                    clueLadderBestScore = preferences.clueLadderBestScore,
                                    ratingGuesserBestScore = preferences.ratingGuesserBestScore,
                                    dailyChallengeDate = preferences.dailyChallengeDate,
                                    dailyChallengeResultsCsv = preferences.dailyChallengeResultsCsv,
                                    autoTranslateToTurkish = preferences.language == AppLanguage.TR,
                                    isFetchingMore = isFetchingRandom,
                                    translatingCommentIds = translatingCommentIds,
                                    onRecordAnswer = viewModel::recordGameAnswer,
                                    onRecordHigherLowerStreak = viewModel::recordHigherLowerStreak,
                                    onRecordYearDuelStreak = viewModel::recordYearDuelStreak,
                                    onRecordClueLadderScore = viewModel::recordClueLadderScore,
                                    onRecordRatingGuesserScore = viewModel::recordRatingGuesserScore,
                                    onSaveDailyChallenge = viewModel::saveDailyChallenge,
                                    onFetchMoreQuestions = {
                                        viewModel.discoverRandomFeedComments(isAutoSeed = false)
                                    },
                                    onTranslateComment = viewModel::translateCommentToTurkish,
                                    onOpenMediaByTitle = { title ->
                                        viewModel.openSeriesByTitle(title)
                                        navController.navigate(ROUTE_SERIES_OVERVIEW)
                                    },
                                    headerTitleOnRight = preferences.headerTitleOnRight
                                )
                            }

                            composable(ROUTE_SETTINGS) {
                                SettingsScreen(
                                    targets = targets,
                                    commentCount = comments.size,
                                    isCheckingDomains = isCheckingDomains,
                                    preferences = preferences,
                                    initialSection = settingsInitialSection,
                                    initialSectionNonce = settingsSectionNonce,
                                    onToggleTarget = viewModel::toggleTargetEnabled,
                                    onSetAllTargetsEnabled = viewModel::setAllTargetsEnabled,
                                    onCheckAllDomains = viewModel::checkAllDomains,
                                    onSolveCloudflare = viewModel::openCloudflareForTarget,
                                    onStartVerificationTasks = viewModel::startVerificationTasks,
                                    onAddCustomTarget = viewModel::addCustomTarget,
                                    onUpdateTargetDomain = viewModel::updateTargetDomain,
                                    onDeleteTarget = viewModel::deleteTarget,
                                    onToggleDiscoverCatalog = viewModel::toggleDiscoverCatalog,
                                    onSetDiscoverCatalogs = viewModel::setDiscoverCatalogs,
                                    onSetNotificationsEnabled = viewModel::setNotificationsEnabled,
                                    onSetCheckIntervalHours = viewModel::setCheckIntervalHours,
                                    onSetLanguage = viewModel::setLanguage,
                                    onSetThemeMode = viewModel::setThemeMode,
                                    onSetHeaderTitleOnRight = viewModel::setHeaderTitleOnRight,
                                    onSaveApiKeys = viewModel::saveApiKeys,
                                    onSendTestNotification = viewModel::sendTestNotification,
                                    onClearFeed = viewModel::clearFeed,
                                    cloudSyncState = cloudSyncState,
                                    onSignInWithGoogle = {
                                        onGoogleSignInClicked(
                                            context = appUiContext,
                                            credentialManager = credentialManager,
                                            scope = authScope,
                                            onAuthSuccess = viewModel::onCloudAuthSuccess,
                                            onAuthError = viewModel::onCloudAuthError
                                        )
                                    },
                                    onSignOutFromGoogle = {
                                        signOutFromGoogle(
                                            credentialManager = credentialManager,
                                            scope = authScope,
                                            beforeSignOut = viewModel::onCloudSignedOut,
                                            onSignOutComplete = viewModel::onCloudSignedOut
                                        )
                                    },
                                    onSetCloudAutoSyncEnabled = viewModel::setCloudAutoSyncEnabled,
                                    onSyncSharedCommentsNow = viewModel::syncSharedCommentsNow,
                                    discoveryState = discoveryState,
                                    onDiscoverNewSites = viewModel::discoverNewSites,
                                    onAddDiscoveredSite = viewModel::addDiscoveredSite,
                                    onDismissDiscoveredSite = viewModel::dismissDiscoveredSite,
                                    siteRegistryState = siteRegistryState,
                                    onSyncSiteConfigsFromGitHub = viewModel::syncSiteConfigsFromGitHub,
                                    onSyncSiteConfigsFromFirestore = viewModel::syncSiteConfigsFromFirestore
                                )
                            }
                        }
                    }
                }
            }

            if (showCustomLinkSheet) {
                CustomLinkSheet(
                    initialTitle = searchQuery,
                    initialEpisode = episodeQuery,
                    onSubmit = { url, title, ep, save ->
                        viewModel.scrapeCustomLink(url, title, ep, save)
                    },
                    onDismiss = { showCustomLinkSheet = false }
                )
            }

            if (showCompareSheet) {
                val availableMedia = remember(mediaLibrary, discoverCatalog) {
                    mediaLibrary + discoverCatalog.rows.flatMap { it.items }
                }
                MultiCompareBottomSheet(
                    queue = compareQueue,
                    availableMedia = availableMedia,
                    allComments = comments,
                    compareState = compareState,
                    onAddTitle = viewModel::addToCompareQueue,
                    onRemoveTitle = viewModel::removeFromCompareQueue,
                    onCompare = viewModel::compareQueuedTitles,
                    onClearAll = viewModel::clearCompareQueue,
                    onOpenMedia = { media ->
                        viewModel.openSeries(media)
                        navController.navigate(ROUTE_SERIES_OVERVIEW)
                    },
                    onDismiss = { showCompareSheet = false }
                )
            }

            activeCfTask?.let { task ->
                CloudflareChallengeSheet(
                    task = task,
                    onCleared = viewModel::onCloudflareChallengeCleared,
                    onDismiss = viewModel::dismissCloudflareSheet,
                    queuePosition = if (verificationQueue.isActive) verificationQueue.displayPosition else null,
                    queueTotal = if (verificationQueue.isActive) verificationQueue.totalCount else null,
                    onSkip = if (verificationQueue.isActive) viewModel::skipCurrentVerificationTask else null,
                    onMarkDoneManually = viewModel::markCurrentVerificationTaskDone
                )
            }
        }
    }
}
