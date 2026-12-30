package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddLink
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.AggregatedCommentEntity
import com.example.data.local.MediaItemEntity
import com.example.data.local.SentimentSnapshotEntity
import com.example.data.local.SourceGroups
import com.example.data.network.AiringTodayItem
import com.example.data.network.CloudflareChallengeTask
import com.example.data.network.SourceScanReport
import com.example.i18n.LocalAppStrings
import com.example.ui.components.CinemaEmptyStateCard
import com.example.ui.components.CloudflarePendingStrip
import com.example.ui.components.CommentCard
import com.example.ui.components.EditorialCycleTitle
import com.example.ui.components.EditorialHeaderHintPill
import com.example.ui.components.EditorialIconActionButton
import com.example.ui.components.EditorialPullToRefreshBox
import com.example.ui.components.EditorialSectionHeader
import com.example.ui.components.EditorialSegmentItem
import com.example.ui.components.EditorialSegmentedBar
import com.example.ui.components.EditorialStickyHeaderBar
import com.example.ui.components.EditorialTabBackdrop
import com.example.ui.components.LiveScanProgressCard
import com.example.ui.theme.SentimentNegative
import com.example.ui.theme.SentimentNeutral
import com.example.ui.theme.SentimentPositive
import com.example.ui.theme.StatusCloudflare
import com.example.ui.viewmodel.AiAnalysisUiState
import com.example.ui.viewmodel.ScanProgress
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

private data class PulseTitleItem(
    val title: String,
    val count: Int,
    val posterUrl: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    searchQuery: String,
    comments: List<AggregatedCommentEntity>,
    mediaLibrary: List<MediaItemEntity>,
    catalogMedia: List<MediaItemEntity>,
    airingToday: List<AiringTodayItem>,
    hiddenMediaTitles: Set<String>,
    latestSnapshot: SentimentSnapshotEntity?,
    aiState: AiAnalysisUiState,
    isScanning: Boolean,
    scanProgress: ScanProgress? = null,
    isFetchingRandom: Boolean,
    isRefreshingDigest: Boolean,
    translatingCommentIds: Set<String>,
    statusMessage: String?,
    lastScanReports: List<SourceScanReport>,
    pendingCloudflareTasks: List<CloudflareChallengeTask>,
    onSearchQueryChange: (String) -> Unit,
    onDiscoverRandomComments: (visibleIds: List<String>) -> Unit,
    onRefreshForYou: () -> Unit,
    onOpenSeriesByTitle: (String) -> Unit,
    onOpenAiringEpisode: (AiringTodayItem) -> Unit,
    onQuickAddLibrary: (String) -> Unit,
    onHideMediaTitle: (String) -> Unit,
    onClearHiddenTitles: () -> Unit,
    onToggleFavorite: (AggregatedCommentEntity) -> Unit,
    onTranslateComment: (AggregatedCommentEntity) -> Unit,
    onCustomLinkClick: () -> Unit,
    onAnalyzeClick: (List<AggregatedCommentEntity>) -> Unit,
    onSolveCloudflareTask: (CloudflareChallengeTask) -> Unit,
    headerTitleOnRight: Boolean = true,
    hasSeenHeaderCycleHint: Boolean = true,
    onDismissHeaderCycleHint: () -> Unit = {},
    isRepairingDomains: Boolean = false,
    onRepairFailingDomains: ((List<String>) -> Unit)? = null,
    onVerifyAllCloudflareTasks: ((List<CloudflareChallengeTask>) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    var feedMode by rememberSaveable { mutableStateOf("HIGHLIGHTS") } // HIGHLIGHTS (Featured), FOR_YOU, DISCOVER (Random)
    var selectedSort by rememberSaveable { mutableStateOf("NEWEST") } // NEWEST, DETAILED, SENTIMENT
    var showSearchBar by rememberSaveable { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    val isSearchVisible = showSearchBar || searchQuery.isNotBlank()
    var selectedGroup by remember { mutableStateOf("ALL") } // ALL, FAVORITES, STREAMING, COMMUNITY, CUSTOM
    var selectedSentiment by remember { mutableStateOf("ALL") }
    var selectedPlatform by remember { mutableStateOf("ALL") }
    var showAllTitles by remember { mutableStateOf(false) }
    var showSeenHistory by remember { mutableStateOf(false) }
    var shuffleSeed by remember { mutableStateOf(1) }

    LaunchedEffect(showSearchBar) {
        if (showSearchBar) {
            delay(80L)
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    val trackedTitlesLower = remember(mediaLibrary) {
        mediaLibrary
            .flatMap { listOf(it.title, it.originalTitle) }
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() }
            .toSet()
    }

    val posterLookup = remember(mediaLibrary, catalogMedia) {
        val map = LinkedHashMap<String, String>()
        (mediaLibrary + catalogMedia).forEach { m ->
            if (m.posterUrl.isNotBlank()) {
                val t1 = m.title.trim().lowercase()
                val t2 = m.originalTitle.trim().lowercase()
                if (t1.isNotBlank() && t1 !in map) map[t1] = m.posterUrl
                if (t2.isNotBlank() && t2 !in map) map[t2] = m.posterUrl
            }
        }
        map
    }

    // Comments excluding user-hidden titles (unless user explicitly focused a title)
    val visibleComments = remember(comments, hiddenMediaTitles, searchQuery) {
        if (hiddenMediaTitles.isEmpty() || searchQuery.isNotBlank()) {
            comments
        } else {
            comments.filterNot { it.mediaTitle.trim().lowercase() in hiddenMediaTitles }
        }
    }

    // Today's Pulse: top discussed shows/movies from comments
    val pulseTitles = remember(visibleComments, posterLookup) {
        visibleComments
            .filter { it.mediaTitle.isNotBlank() }
            .groupBy { it.mediaTitle.trim() }
            .map { (title, list) ->
                PulseTitleItem(
                    title = title,
                    count = list.size,
                    posterUrl = posterLookup[title.lowercase()].orEmpty()
                )
            }
            .sortedByDescending { it.count }
            .take(8)
    }

    val streamingCommentCount = remember(visibleComments) {
        visibleComments.count { it.sourceGroup == SourceGroups.STREAMING }
    }
    val communityCommentCount = remember(visibleComments) {
        visibleComments.count { it.sourceGroup == SourceGroups.COMMUNITY }
    }
    val favoriteCommentCount = remember(visibleComments) {
        visibleComments.count { it.isFavorite }
    }
    val seenCommentCount = remember(visibleComments) {
        visibleComments.count { it.isSeenInFeed }
    }

    val availablePlatforms = remember(visibleComments, selectedGroup) {
        visibleComments
            .filter {
                when (selectedGroup) {
                    "ALL" -> true
                    "FAVORITES" -> it.isFavorite
                    else -> it.sourceGroup == selectedGroup
                }
            }
            .map { it.sourceName }
            .distinct()
            .sorted()
    }

    LaunchedEffect(availablePlatforms) {
        if (selectedPlatform != "ALL" && selectedPlatform !in availablePlatforms) {
            selectedPlatform = "ALL"
        }
    }

    val filteredComments = remember(
        visibleComments,
        searchQuery,
        feedMode,
        selectedSort,
        trackedTitlesLower,
        selectedGroup,
        selectedSentiment,
        selectedPlatform,
        showSeenHistory,
        shuffleSeed
    ) {
        val modeFiltered = if (searchQuery.isNotBlank()) {
            visibleComments
        } else {
            when (feedMode) {
                "FOR_YOU" -> visibleComments.filter { c ->
                    val mt = c.mediaTitle.trim().lowercase()
                    mt in trackedTitlesLower || trackedTitlesLower.any { t -> mt.contains(t) || t.contains(mt) }
                }
                "HIGHLIGHTS" -> {
                    val rich = visibleComments.filter { c ->
                        c.content.length >= 130 ||
                            c.sentimentLabel == "POSITIVE" ||
                            c.sentimentLabel == "NEGATIVE"
                    }
                    (if (rich.isNotEmpty()) rich else visibleComments)
                        .sortedByDescending { c ->
                            val lenScore = c.content.length.coerceAtMost(500)
                            val sentimentBoost = if (c.sentimentLabel == "POSITIVE" || c.sentimentLabel == "NEGATIVE") 160 else 0
                            val favBoost = if (c.isFavorite) 120 else 0
                            lenScore + sentimentBoost + favBoost
                        }
                }
                else -> visibleComments
            }
        }

        val base = modeFiltered.filter { c ->
            val matchesGroup = when (selectedGroup) {
                "ALL" -> true
                "FAVORITES" -> c.isFavorite
                else -> c.sourceGroup == selectedGroup
            }
            val matchesSentiment = selectedSentiment == "ALL" || c.sentimentLabel == selectedSentiment
            val matchesPlatform = selectedPlatform == "ALL" || c.sourceName == selectedPlatform
            val matchesQuery = searchQuery.isBlank() ||
                c.mediaTitle.contains(searchQuery, ignoreCase = true) ||
                c.content.contains(searchQuery, ignoreCase = true) ||
                (c.translatedContentTr?.contains(searchQuery, ignoreCase = true) == true)
            matchesGroup && matchesSentiment && matchesPlatform && matchesQuery
        }

        val preSorted = if (searchQuery.isBlank() && feedMode == "DISCOVER" && selectedGroup != "FAVORITES" && selectedSort == "NEWEST") {
            val rotated = if (!showSeenHistory) {
                val unseen = base.filterNot { it.isSeenInFeed }
                if (unseen.isNotEmpty()) unseen else base
            } else base

            if (rotated.size > 1) {
                val rng = Random(shuffleSeed)
                val buckets = rotated
                    .sortedBy { it.id }
                    .groupBy { it.mediaTitle.lowercase() }
                    .toSortedMap()
                    .values
                    .map { it.shuffled(rng).toMutableList() }
                    .shuffled(rng)
                    .toMutableList()
                val mixed = ArrayList<AggregatedCommentEntity>(rotated.size)
                while (buckets.isNotEmpty()) {
                    val iter = buckets.iterator()
                    while (iter.hasNext()) {
                        val bucket = iter.next()
                        if (bucket.isNotEmpty()) mixed.add(bucket.removeAt(0))
                        if (bucket.isEmpty()) iter.remove()
                    }
                }
                mixed
            } else rotated
        } else {
            base
        }

        when (selectedSort) {
            "DETAILED" -> preSorted.sortedByDescending { it.content.length }
            "SENTIMENT" -> preSorted.sortedByDescending { it.sentimentScore }
            else -> if (feedMode == "DISCOVER" && searchQuery.isBlank() && selectedGroup != "FAVORITES") {
                preSorted
            } else {
                preSorted.sortedByDescending { it.commentTimestamp }
            }
        }
    }

    val posCount = filteredComments.count { it.sentimentLabel == "POSITIVE" }
    val neuCount = filteredComments.count { it.sentimentLabel == "NEUTRAL" }
    val negCount = filteredComments.count { it.sentimentLabel == "NEGATIVE" }
    val analyzedTotal = (posCount + neuCount + negCount).coerceAtLeast(1)

    val isTr = strings.navDiscover == "Keşfet"
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val showStickyHeader by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 }
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val isRefreshingNow = isFetchingRandom || isRefreshingDigest
    var awaitingPullFeedback by remember { mutableStateOf(false) }
    var countBeforePull by remember { mutableStateOf(0) }
    var wasRefreshing by remember { mutableStateOf(false) }

    LaunchedEffect(isRefreshingNow, comments.size) {
        if (wasRefreshing && !isRefreshingNow && awaitingPullFeedback) {
            awaitingPullFeedback = false
            val added = (comments.size - countBeforePull).coerceAtLeast(0)
            val msg = if (added > 0) {
                if (isTr) "+$added yeni yorum yüklendi" else "+$added new comments loaded"
            } else {
                if (isTr) "Yeni yorum bulunamadı" else "No new comments found"
            }
            snackbarHostState.showSnackbar(msg)
        }
        wasRefreshing = isRefreshingNow
    }

    val modeModifier = when (feedMode) {
        "FOR_YOU" -> if (isTr) "Sana Özel" else if (headerTitleOnRight) "Tracked" else "For You"
        "DISCOVER" -> if (isTr) "Rastgele" else "Random"
        else -> if (isTr) "Öne Çıkan" else "Featured"
    }
    val modeCycleIndex = when (feedMode) {
        "FOR_YOU" -> 1
        "DISCOVER" -> 2
        else -> 0
    }
    val onCycleFeedMode: () -> Unit = {
        onDismissHeaderCycleHint()
        feedMode = when (feedMode) {
            "HIGHLIGHTS" -> "FOR_YOU"
            "FOR_YOU" -> "DISCOVER"
            else -> "HIGHLIGHTS"
        }
        if (searchQuery.isNotBlank()) onSearchQueryChange("")
    }
    val actionButtons: @Composable () -> Unit = {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EditorialIconActionButton(
                icon = if (isSearchVisible) Icons.Outlined.Clear else Icons.Outlined.Search,
                contentDescription = if (isSearchVisible) strings.cancel else (if (isTr) "Yorumlarda ara" else "Search comments"),
                isActive = isSearchVisible,
                onClick = {
                    if (isSearchVisible) {
                        onSearchQueryChange("")
                        showSearchBar = false
                    } else {
                        showSearchBar = true
                    }
                },
                modifier = Modifier.testTag("dashboard_search_toggle_btn")
            )
            EditorialIconActionButton(
                icon = Icons.Outlined.AddLink,
                contentDescription = strings.customLink,
                onClick = onCustomLinkClick,
                modifier = Modifier.testTag("dashboard_custom_link_button")
            )
            if (searchQuery.isBlank() && feedMode == "DISCOVER" && visibleComments.isNotEmpty()) {
                EditorialIconActionButton(
                    icon = if (showAllTitles) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    contentDescription = if (showAllTitles) strings.hideAllTitles else strings.showAllTitles,
                    isActive = showAllTitles,
                    onClick = { showAllTitles = !showAllTitles },
                    modifier = Modifier.testTag("dashboard_toggle_titles_btn")
                )
            }
        }
    }

    EditorialTabBackdrop(modifier = modifier) {
        EditorialPullToRefreshBox(
            isRefreshing = isRefreshingNow,
            onRefresh = {
                if (!isFetchingRandom && !isScanning && !isRefreshingDigest) {
                    countBeforePull = comments.size
                    awaitingPullFeedback = true
                    if (feedMode == "FOR_YOU") {
                        onRefreshForYou()
                    } else {
                        val visibleToMarkSeen = if (searchQuery.isBlank() && selectedGroup != "FAVORITES") {
                            filteredComments.map { it.id }
                        } else emptyList()
                        showSeenHistory = false
                        shuffleSeed++
                        onDiscoverRandomComments(visibleToMarkSeen)
                    }
                }
            },
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxSize()
        ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("dashboard_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Editorial Masthead (right-aligned by default, configurable in Settings)
            item {
                val titleBlock: @Composable (Modifier) -> Unit = { titleModifier ->
                    EditorialCycleTitle(
                        modifierText = modeModifier,
                        mainTitle = if (isTr) "Yorumlar" else "Comments",
                        alignRight = headerTitleOnRight,
                        cycleCount = 3,
                        activeCycleIndex = modeCycleIndex,
                        cycleKey = feedMode,
                        switchContentDescription = if (isTr) "Akış modunu değiştir" else "Switch feed mode",
                        onClick = onCycleFeedMode,
                        titleTestTag = "dashboard_mode_cycle_btn",
                        modifier = titleModifier
                    )
                }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (headerTitleOnRight) {
                            actionButtons()
                            titleBlock(Modifier.weight(1f).padding(start = 8.dp))
                        } else {
                            titleBlock(Modifier.weight(1f).padding(end = 8.dp))
                            actionButtons()
                        }
                    }
                    EditorialHeaderHintPill(
                        visible = !hasSeenHeaderCycleHint,
                        text = if (isTr) "Modları değiştirmek için başlığa dokun" else "Tap the header to switch view",
                        alignRight = headerTitleOnRight,
                        onDismiss = onDismissHeaderCycleHint
                    )
                }
            }

            // Collapsible Comments Search Input
            item(key = "dashboard_search_bar") {
                AnimatedVisibility(
                    visible = isSearchVisible,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = {
                            Text(
                                text = if (isTr) "Dizi, film veya yorum içinde ara…" else "Search show, movie, or comment…",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(
                                    onClick = { onSearchQueryChange("") },
                                    modifier = Modifier.testTag("dashboard_search_clear_btn")
                                ) {
                                    Icon(Icons.Outlined.Clear, contentDescription = strings.cancel)
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(searchFocusRequester)
                            .testTag("dashboard_search_input")
                    )
                }
            }

            // "Günün Nabzı" Pulse Strip with Explore-style accent header
            if (airingToday.isNotEmpty() || pulseTitles.isNotEmpty()) {
                item(key = "feed_pulse_strip") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        EditorialSectionHeader(
                            title = strings.feedPulseTitle,
                            accentColor = MaterialTheme.colorScheme.secondary,
                            trailingText = "${(airingToday.take(4).size + pulseTitles.size)}"
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(airingToday.distinctBy { it.id }.take(4), key = { "pulse_air_${it.id}" }) { ep ->
                                Surface(
                                    onClick = { onOpenAiringEpisode(ep) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("pulse_airing_${ep.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Schedule,
                                            contentDescription = strings.feedPulseAiringTag,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "${ep.showTitle} • ${ep.episodeCode}",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.widthIn(max = 176.dp)
                                        )
                                    }
                                }
                            }
                            items(pulseTitles.distinctBy { it.title }, key = { "pulse_title_${it.title}" }) { item ->
                                val isFocused = searchQuery.equals(item.title, ignoreCase = true)
                                Surface(
                                    onClick = {
                                        onSearchQueryChange(if (isFocused) "" else item.title)
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isFocused) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainer
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (isFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("pulse_title_${item.title}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 6.dp, end = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (item.posterUrl.isNotBlank()) {
                                            AsyncImage(
                                                model = item.posterUrl,
                                                contentDescription = item.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(CircleShape)
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Movie,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                            color = if (isFocused) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.widthIn(max = 168.dp)
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                                        ) {
                                            Text(
                                                text = "${item.count}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Active Focused Title Banner (shown when focused via Pulse or Discover scan)
            if (searchQuery.isNotBlank()) {
                item(key = "focused_title_banner") {
                    FocusedTitleBanner(
                        searchQuery = searchQuery,
                        hasFilteredComments = filteredComments.isNotEmpty(),
                        aiState = aiState,
                        onClearSearch = { onSearchQueryChange("") },
                        onOpenSeriesByTitle = onOpenSeriesByTitle,
                        onAnalyzeClick = { onAnalyzeClick(filteredComments) }
                    )
                }
            }

            // Live Scan Progress Bar
            if (isScanning && scanProgress != null) {
                item(key = "dashboard_live_scan_progress") {
                    LiveScanProgressCard(
                        completedSources = scanProgress.completed,
                        totalSources = scanProgress.total,
                        foundComments = scanProgress.foundComments,
                        title = scanProgress.title
                    )
                }
            }

            // Status / Scan feedback banner + Compact Collapsible Cloudflare Strip + Repair Diagnostics
            if (!statusMessage.isNullOrBlank() || pendingCloudflareTasks.isNotEmpty() || lastScanReports.isNotEmpty()) {
                item {
                    DashboardScanFeedbackStrip(
                        statusMessage = statusMessage,
                        pendingCloudflareTasks = pendingCloudflareTasks,
                        lastScanReports = lastScanReports,
                        onSolveCloudflareTask = onSolveCloudflareTask,
                        isRepairingDomains = isRepairingDomains,
                        onRepairFailingDomains = onRepairFailingDomains,
                        onVerifyAllCloudflareTasks = onVerifyAllCloudflareTasks
                    )
                }
            }

            // Source Group Tabs + Seen History + Hidden Titles Restore Chip
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val groupTabs = listOf(
                        "ALL" to strings.groupAll,
                        "FAVORITES" to "${strings.favoritesFilter} ($favoriteCommentCount)",
                        SourceGroups.STREAMING to "${strings.groupStreaming} ($streamingCommentCount)",
                        SourceGroups.COMMUNITY to "${strings.groupCommunity} ($communityCommentCount)",
                        SourceGroups.CUSTOM to strings.groupCustom
                    )
                    items(groupTabs) { (key, label) ->
                        val isSelected = selectedGroup == key
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedGroup = key
                                selectedPlatform = "ALL"
                            },
                            leadingIcon = if (key == "FAVORITES") {
                                {
                                    Icon(
                                        imageVector = Icons.Outlined.BookmarkBorder,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null,
                            label = {
                                Text(
                                    text = label,
                                    maxLines = 1,
                                    softWrap = false,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                )
                            },
                            shape = RoundedCornerShape(50),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                                selectedBorderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
                            ),
                            modifier = Modifier.testTag("dashboard_group_tab_$key")
                        )
                    }
                    if (seenCommentCount > 0 && searchQuery.isBlank() && feedMode == "DISCOVER" && selectedGroup != "FAVORITES") {
                        item {
                            FilterChip(
                                selected = showSeenHistory,
                                onClick = { showSeenHistory = !showSeenHistory },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.History,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(if (showSeenHistory) strings.feedShowAllHistory else strings.feedUnseenOnly)
                                },
                                shape = RoundedCornerShape(50),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = showSeenHistory,
                                    borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                                    selectedBorderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
                                ),
                                modifier = Modifier.testTag("dashboard_seen_history_toggle")
                            )
                        }
                    }
                    if (hiddenMediaTitles.isNotEmpty()) {
                        item {
                            AssistChip(
                                onClick = onClearHiddenTitles,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Restore,
                                        contentDescription = strings.restoreHiddenTitles,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text("${hiddenMediaTitles.size} ${strings.hiddenTitlesChipFormat} • ${strings.restoreHiddenTitles}")
                                },
                                modifier = Modifier.testTag("dashboard_restore_hidden_chip")
                            )
                        }
                    }
                }
            }

            // AI Sentiment Loading / Error / Consensus Hero Card (when focused on a title)
            item {
                val matchingSnapshot = remember(latestSnapshot, searchQuery) {
                    val snap = latestSnapshot ?: return@remember null
                    if (searchQuery.isBlank()) null
                    else if (snap.mediaTitle.contains(searchQuery.trim(), ignoreCase = true) ||
                        searchQuery.trim().contains(snap.mediaTitle, ignoreCase = true)
                    ) snap else null
                }
                val showFeedAiCard = aiState is AiAnalysisUiState.Loading ||
                    aiState is AiAnalysisUiState.Error ||
                    (searchQuery.isNotBlank() && (aiState is AiAnalysisUiState.Success || matchingSnapshot != null))
                AnimatedVisibility(visible = showFeedAiCard) {
                    FeedAiConsensusCard(
                        aiState = aiState,
                        matchingSnapshot = matchingSnapshot,
                        posCount = posCount,
                        neuCount = neuCount,
                        negCount = negCount,
                        analyzedTotal = analyzedTotal
                    )
                }
            }

            // Sentiment, Sort & Platform filter chips
            if (visibleComments.isNotEmpty()) {
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val sortChips = listOf(
                            "NEWEST" to (if (isTr) "En Yeni" else "Newest"),
                            "DETAILED" to (if (isTr) "En Detaylı" else "Most Detailed"),
                            "SENTIMENT" to (if (isTr) "En Olumlu" else "Top Sentiment")
                        )
                        items(sortChips) { (key, label) ->
                            val isSelected = selectedSort == key
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedSort = key },
                                label = { Text(label, maxLines = 1, softWrap = false) },
                                shape = RoundedCornerShape(50),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSelected,
                                    borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                                    selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                                ),
                                modifier = Modifier.testTag("dashboard_sort_$key")
                            )
                        }
                        val sentimentChips = listOf(
                            "ALL" to strings.allSentiments,
                            "POSITIVE" to strings.positive,
                            "NEUTRAL" to strings.neutral,
                            "NEGATIVE" to strings.negative
                        )
                        items(sentimentChips) { (key, label) ->
                            val isSelected = selectedSentiment == key
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedSentiment = key },
                                label = { Text(label, maxLines = 1, softWrap = false) },
                                shape = RoundedCornerShape(50),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSelected,
                                    borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                                    selectedBorderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
                                )
                            )
                        }
                        item {
                            val isAllPlatform = selectedPlatform == "ALL"
                            FilterChip(
                                selected = isAllPlatform,
                                onClick = { selectedPlatform = "ALL" },
                                label = { Text(strings.allPlatforms, maxLines = 1, softWrap = false) },
                                shape = RoundedCornerShape(50),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isAllPlatform,
                                    borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                                    selectedBorderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
                                )
                            )
                        }
                        items(availablePlatforms) { platform ->
                            val isSelected = selectedPlatform == platform
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedPlatform = if (isSelected) "ALL" else platform
                                },
                                label = { Text(platform, maxLines = 1, softWrap = false) },
                                shape = RoundedCornerShape(50),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSelected,
                                    borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                                    selectedBorderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
                                )
                            )
                        }
                    }
                }
            }

            // Empty State or Comment List
            if (filteredComments.isEmpty()) {
                item {
                    val isForYouEmpty = feedMode == "FOR_YOU" && searchQuery.isBlank()
                    val canFetchForYou = isForYouEmpty && mediaLibrary.isNotEmpty()
                    CinemaEmptyStateCard(
                        icon = if (feedMode == "FOR_YOU") Icons.Outlined.Movie else Icons.Outlined.Forum,
                        title = if (isForYouEmpty) strings.feedForYouEmptyTitle else strings.noCommentsTitle,
                        subtitle = if (isForYouEmpty) strings.feedForYouEmptyDesc else strings.noCommentsDesc,
                        actionLabel = if (canFetchForYou) strings.feedForYouScanAction else null,
                        actionIcon = if (canFetchForYou) Icons.Outlined.Refresh else null,
                        onAction = if (canFetchForYou && !isRefreshingDigest) onRefreshForYou else null,
                        actionTestTag = if (canFetchForYou) "feed_for_you_fetch_btn" else null
                    )
                }
            } else {
                items(filteredComments.distinctBy { it.id }, key = { it.id }) { comment ->
                    val isTracked = comment.mediaTitle.trim().lowercase() in trackedTitlesLower
                    CommentCard(
                        comment = comment,
                        hideMediaTitleInitially = searchQuery.isBlank() && feedMode == "DISCOVER",
                        forceRevealMediaTitle = showAllTitles,
                        isTranslating = comment.id in translatingCommentIds,
                        isMediaTracked = isTracked,
                        onOpenMediaTitle = onOpenSeriesByTitle,
                        onQuickAddLibrary = onQuickAddLibrary,
                        onHideMediaTitle = onHideMediaTitle,
                        onToggleFavorite = onToggleFavorite,
                        onTranslateComment = onTranslateComment
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = showStickyHeader,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            EditorialStickyHeaderBar(
                modifierText = modeModifier,
                mainTitle = if (isTr) "Yorumlar" else "Comments",
                alignRight = headerTitleOnRight,
                cycleKey = feedMode,
                onTitleClick = onCycleFeedMode,
                switchContentDescription = if (isTr) "Akış modunu değiştir" else "Switch feed mode",
                titleTestTag = "dashboard_sticky_mode_btn",
                stickyFooter = {
                    LazyRow(
                        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val groupTabs = listOf(
                            "ALL" to strings.groupAll,
                            "FAVORITES" to "${strings.favoritesFilter} ($favoriteCommentCount)",
                            SourceGroups.STREAMING to "${strings.groupStreaming} ($streamingCommentCount)",
                            SourceGroups.COMMUNITY to "${strings.groupCommunity} ($communityCommentCount)",
                            SourceGroups.CUSTOM to strings.groupCustom
                        )
                        items(groupTabs, key = { "sticky_grp_${it.first}" }) { (key, label) ->
                            val isSelected = selectedGroup == key
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedGroup = key
                                    selectedPlatform = "ALL"
                                },
                                label = {
                                    Text(
                                        text = label,
                                        maxLines = 1,
                                        softWrap = false,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                    )
                                },
                                shape = RoundedCornerShape(50),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSelected,
                                    borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                                    selectedBorderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
                                ),
                                modifier = Modifier.testTag("dashboard_sticky_group_$key")
                            )
                        }
                        if (visibleComments.isNotEmpty()) {
                            val sortChips = listOf(
                                "NEWEST" to (if (isTr) "En Yeni" else "Newest"),
                                "DETAILED" to (if (isTr) "En Detaylı" else "Most Detailed"),
                                "SENTIMENT" to (if (isTr) "En Olumlu" else "Top Sentiment")
                            )
                            items(sortChips, key = { "sticky_sort_${it.first}" }) { (key, label) ->
                                val isSelected = selectedSort == key
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { selectedSort = key },
                                    label = { Text(label, maxLines = 1, softWrap = false) },
                                    shape = RoundedCornerShape(50),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSelected,
                                        borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                                        selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                                    ),
                                    modifier = Modifier.testTag("dashboard_sticky_sort_$key")
                                )
                            }
                            val sentimentChips = listOf(
                                "POSITIVE" to strings.positive,
                                "NEUTRAL" to strings.neutral,
                                "NEGATIVE" to strings.negative
                            )
                            items(sentimentChips, key = { "sticky_sent_${it.first}" }) { (key, label) ->
                                val isSelected = selectedSentiment == key
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        selectedSentiment = if (isSelected) "ALL" else key
                                    },
                                    label = { Text(label, maxLines = 1, softWrap = false) },
                                    shape = RoundedCornerShape(50),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSelected,
                                        borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                                        selectedBorderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
                                    ),
                                    modifier = Modifier.testTag("dashboard_sticky_sentiment_$key")
                                )
                            }
                        }
                    }
                },
                actions = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EditorialIconActionButton(
                            icon = if (isSearchVisible) Icons.Outlined.Clear else Icons.Outlined.Search,
                            contentDescription = if (isSearchVisible) strings.cancel else (if (isTr) "Yorumlarda ara" else "Search comments"),
                            isActive = isSearchVisible,
                            onClick = {
                                if (isSearchVisible) {
                                    onSearchQueryChange("")
                                    showSearchBar = false
                                } else {
                                    showSearchBar = true
                                    coroutineScope.launch { listState.animateScrollToItem(0) }
                                }
                            }
                        )
                        EditorialIconActionButton(
                            icon = Icons.Outlined.AddLink,
                            contentDescription = strings.customLink,
                            onClick = onCustomLinkClick
                        )
                        if (searchQuery.isBlank() && feedMode == "DISCOVER" && visibleComments.isNotEmpty()) {
                            EditorialIconActionButton(
                                icon = if (showAllTitles) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (showAllTitles) strings.hideAllTitles else strings.showAllTitles,
                                isActive = showAllTitles,
                                onClick = { showAllTitles = !showAllTitles }
                            )
                        }
                    }
                }
            )
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        )
        }
    }
}
