package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.ai.configureAppCheck
import com.example.data.local.ThemeMode
import com.example.i18n.LocalAppStrings
import com.example.i18n.stringsFor
import com.example.ui.components.CloudflareChallengeSheet
import com.example.ui.components.CustomLinkSheet
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.SourcesScreen
import com.example.ui.screens.TrendsScreen
import com.example.ui.theme.YorumlarTheme
import com.example.ui.viewmodel.YorumlarViewModel
import com.example.worker.NotificationHelper

const val ROUTE_DASHBOARD = "dashboard"
const val ROUTE_LIBRARY = "library"
const val ROUTE_SOURCES = "sources"
const val ROUTE_TRENDS = "trends"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI or ViewModels
        configureAppCheck(this, intent)
        NotificationHelper.ensureChannel(this)

        enableEdgeToEdge()
        setContent {
            YorumlarApp()
        }
    }
}

private data class NavDestinationItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun YorumlarApp(
    viewModel: YorumlarViewModel = viewModel()
) {
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val targets by viewModel.targets.collectAsStateWithLifecycle()
    val mediaLibrary by viewModel.mediaLibrary.collectAsStateWithLifecycle()
    val comments by viewModel.allComments.collectAsStateWithLifecycle()
    val snapshots by viewModel.sentimentSnapshots.collectAsStateWithLifecycle()
    val latestSnapshot by viewModel.latestSnapshot.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val episodeQuery by viewModel.episodeQuery.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val isCheckingDomains by viewModel.isCheckingDomains.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val activeCfTask by viewModel.activeCloudflareTask.collectAsStateWithLifecycle()
    val metadataResults by viewModel.metadataSearchResults.collectAsStateWithLifecycle()
    val isSearchingMetadata by viewModel.isSearchingMetadata.collectAsStateWithLifecycle()
    val selectedMediaEpisodes by viewModel.selectedMediaEpisodes.collectAsStateWithLifecycle()

    val isDark = when (preferences.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val localizedStrings = remember(preferences.language) {
        stringsFor(preferences.language)
    }

    var showCustomLinkSheet by remember { mutableStateOf(false) }

    CompositionLocalProvider(LocalAppStrings provides localizedStrings) {
        YorumlarTheme(darkTheme = isDark) {
            val strings = LocalAppStrings.current
            val navController = rememberNavController()
            val navBackStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_DASHBOARD

            val navItems = listOf(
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
                    route = ROUTE_SOURCES,
                    label = strings.navSources,
                    selectedIcon = Icons.Filled.Hub,
                    unselectedIcon = Icons.Outlined.Hub,
                    testTag = "nav_sources"
                ),
                NavDestinationItem(
                    route = ROUTE_TRENDS,
                    label = strings.navTrends,
                    selectedIcon = Icons.Filled.ShowChart,
                    unselectedIcon = Icons.Outlined.ShowChart,
                    testTag = "nav_trends"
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

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp

                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    bottomBar = {
                        if (!useRail) {
                            NavigationBar {
                                navItems.forEach { item ->
                                    val selected = currentRoute == item.route
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateTo(item.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                contentDescription = item.label
                                            )
                                        },
                                        label = { Text(item.label) },
                                        modifier = Modifier.testTag(item.testTag)
                                    )
                                }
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
                            NavigationRail {
                                navItems.forEach { item ->
                                    val selected = currentRoute == item.route
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { navigateTo(item.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                contentDescription = item.label
                                            )
                                        },
                                        label = { Text(item.label) },
                                        modifier = Modifier.testTag(item.testTag)
                                    )
                                }
                            }
                        }

                        NavHost(
                            navController = navController,
                            startDestination = ROUTE_DASHBOARD,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            composable(ROUTE_DASHBOARD) {
                                DashboardScreen(
                                    searchQuery = searchQuery,
                                    episodeQuery = episodeQuery,
                                    comments = comments,
                                    latestSnapshot = latestSnapshot,
                                    aiState = aiState,
                                    isScanning = isScanning,
                                    statusMessage = statusMessage,
                                    currentLanguage = preferences.language,
                                    onSearchQueryChange = viewModel::updateSearchQuery,
                                    onEpisodeQueryChange = viewModel::updateEpisodeQuery,
                                    onScanClick = { viewModel.scanComments() },
                                    onCustomLinkClick = { showCustomLinkSheet = true },
                                    onAnalyzeClick = viewModel::analyzePendingOrVisibleComments,
                                    onLanguageToggle = viewModel::setLanguage
                                )
                            }

                            composable(ROUTE_LIBRARY) {
                                LibraryScreen(
                                    trackedMedia = mediaLibrary,
                                    searchResults = metadataResults,
                                    isSearching = isSearchingMetadata,
                                    episodes = selectedMediaEpisodes,
                                    onSearchMetadata = viewModel::searchMetadata,
                                    onSaveMedia = viewModel::saveToLibrary,
                                    onRemoveMedia = viewModel::removeFromLibrary,
                                    onLoadEpisodes = viewModel::loadEpisodesForMedia,
                                    onScanCommentsForMedia = { title, episode, imdbId ->
                                        viewModel.scanComments(title, episode, imdbId)
                                        navigateTo(ROUTE_DASHBOARD)
                                    }
                                )
                            }

                            composable(ROUTE_SOURCES) {
                                SourcesScreen(
                                    targets = targets,
                                    isCheckingDomains = isCheckingDomains,
                                    onToggleTarget = viewModel::toggleTargetEnabled,
                                    onCheckAllDomains = viewModel::checkAllDomains,
                                    onSolveCloudflare = viewModel::openCloudflareForTarget,
                                    onAddCustomTarget = viewModel::addCustomTarget,
                                    onDeleteTarget = viewModel::deleteTarget
                                )
                            }

                            composable(ROUTE_TRENDS) {
                                TrendsScreen(
                                    comments = comments,
                                    snapshots = snapshots,
                                    targets = targets,
                                    preferences = preferences,
                                    onSetNotificationsEnabled = viewModel::setNotificationsEnabled,
                                    onSetCheckIntervalHours = viewModel::setCheckIntervalHours,
                                    onSetLanguage = viewModel::setLanguage,
                                    onSetThemeMode = viewModel::setThemeMode,
                                    onSaveApiKeys = viewModel::saveApiKeys,
                                    onSendTestNotification = viewModel::sendTestNotification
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

            activeCfTask?.let { task ->
                CloudflareChallengeSheet(
                    task = task,
                    onCleared = viewModel::onCloudflareChallengeCleared,
                    onDismiss = viewModel::dismissCloudflareSheet
                )
            }
        }
    }
}
