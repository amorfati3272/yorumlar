package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.unit.dp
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
import com.example.ui.components.LiveScanProgressCard
import com.example.ui.theme.SentimentNegative
import com.example.ui.theme.SentimentNeutral
import com.example.ui.theme.SentimentPositive
import com.example.ui.theme.StatusCloudflare
import com.example.ui.viewmodel.AiAnalysisUiState
import com.example.ui.viewmodel.ScanProgress
import kotlin.random.Random

private data class PulseTitleItem(
    val title: String,
    val count: Int,
    val posterUrl: String
)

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
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    var feedMode by rememberSaveable { mutableStateOf("DISCOVER") } // DISCOVER, FOR_YOU, HIGHLIGHTS
    var selectedGroup by remember { mutableStateOf("ALL") } // ALL, FAVORITES, STREAMING, COMMUNITY, CUSTOM
    var selectedSentiment by remember { mutableStateOf("ALL") }
    var selectedPlatform by remember { mutableStateOf("ALL") }
    var showAllTitles by remember { mutableStateOf(false) }
    var showSeenHistory by remember { mutableStateOf(false) }
    var shuffleSeed by remember { mutableStateOf(1) }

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

        if (searchQuery.isBlank() && feedMode == "DISCOVER" && selectedGroup != "FAVORITES") {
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
    }

    val posCount = filteredComments.count { it.sentimentLabel == "POSITIVE" }
    val neuCount = filteredComments.count { it.sentimentLabel == "NEUTRAL" }
    val negCount = filteredComments.count { it.sentimentLabel == "NEGATIVE" }
    val analyzedTotal = (posCount + neuCount + negCount).coerceAtLeast(1)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Brand Header + Compact Custom Link + Reveal Titles + Refresh Button
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.appName,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = if (isFetchingRandom || isScanning || isRefreshingDigest) {
                                strings.fetchingRandomFeed
                            } else {
                                "${filteredComments.size} ${strings.commentsFound}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onCustomLinkClick,
                            modifier = Modifier.testTag("dashboard_custom_link_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AddLink,
                                contentDescription = strings.customLink,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (searchQuery.isBlank() && feedMode == "DISCOVER" && visibleComments.isNotEmpty()) {
                            IconButton(
                                onClick = { showAllTitles = !showAllTitles },
                                modifier = Modifier.testTag("dashboard_toggle_titles_btn")
                            ) {
                                Icon(
                                    imageVector = if (showAllTitles) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = if (showAllTitles) strings.hideAllTitles else strings.showAllTitles,
                                    tint = if (showAllTitles) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        FilledTonalButton(
                            onClick = {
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
                            },
                            enabled = !isFetchingRandom && !isScanning && !isRefreshingDigest,
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("dashboard_random_feed_btn")
                        ) {
                            if (isFetchingRandom || isRefreshingDigest) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = if (feedMode == "FOR_YOU") Icons.Outlined.Refresh else Icons.Outlined.Shuffle,
                                    contentDescription = strings.randomFeedButton,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (feedMode == "FOR_YOU") strings.discoverRefresh else strings.randomFeedButton,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // #2 Feed Modes Segmented Selector: Rastgele Keşif | Sana Özel | Öne Çıkanlar
            item(key = "feed_mode_bar") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val modes = listOf(
                            Triple("DISCOVER", strings.feedModeDiscover, Icons.Outlined.Shuffle),
                            Triple("FOR_YOU", strings.feedModeForYou, Icons.Outlined.Movie),
                            Triple("HIGHLIGHTS", strings.feedModeHighlights, Icons.Outlined.AutoAwesome)
                        )
                        modes.forEach { (key, label, icon) ->
                            val selected = feedMode == key && searchQuery.isBlank()
                            Surface(
                                onClick = {
                                    feedMode = key
                                    if (searchQuery.isNotBlank()) onSearchQueryChange("")
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("feed_mode_$key")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 6.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // #3 "Günün Nabzı" Pulse Strip (Airing Today + Most Discussed Titles)
            if (airingToday.isNotEmpty() || pulseTitles.isNotEmpty()) {
                item(key = "feed_pulse_strip") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.LocalFireDepartment,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = strings.feedPulseTitle,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(airingToday.take(4), key = { "pulse_air_${it.id}" }) { ep ->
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
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            items(pulseTitles, key = { "pulse_title_${it.title}" }) { item ->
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
                                            maxLines = 1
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
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = strings.feedFocusedTitleBanner,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = searchQuery,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onSearchQueryChange("") },
                                    modifier = Modifier.testTag("dashboard_search_clear_btn")
                                ) {
                                    Icon(Icons.Outlined.Clear, contentDescription = strings.cancel)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = { onOpenSeriesByTitle(searchQuery) },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("dashboard_open_series_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Tv,
                                        contentDescription = strings.openSeriesPage,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.openSeriesPage, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (filteredComments.isNotEmpty()) {
                                    OutlinedButton(
                                        onClick = { onAnalyzeClick(filteredComments) },
                                        enabled = aiState !is AiAnalysisUiState.Loading,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("dashboard_analyze_ai_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.AutoAwesome,
                                            contentDescription = strings.analyzeSentiment,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            if (aiState is AiAnalysisUiState.Loading) "..." else strings.analyzeSentiment,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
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

            // Status / Scan feedback banner + Compact Collapsible Cloudflare Strip
            if (!statusMessage.isNullOrBlank() || pendingCloudflareTasks.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!statusMessage.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            ) {
                                Text(
                                    text = statusMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                )
                            }
                        }

                        if (pendingCloudflareTasks.isNotEmpty()) {
                            CloudflarePendingStrip(
                                tasks = pendingCloudflareTasks,
                                onSolveTask = onSolveCloudflareTask
                            )
                        }

                        val hitReports = lastScanReports.filter { it.commentCount > 0 }
                        if (hitReports.isNotEmpty()) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(hitReports, key = { it.targetId }) { rep ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                                    ) {
                                        Text(
                                            text = "${rep.sourceName}: +${rep.commentCount}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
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
                        FilterChip(
                            selected = selectedGroup == key,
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
                            label = { Text(label) },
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
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                                            MaterialTheme.colorScheme.surfaceContainer
                                        )
                                    )
                                )
                                .padding(16.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Outlined.AutoAwesome,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = strings.aiConsensusTitle,
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                    }
                                    Text(
                                        text = "${posCount}+  •  ${neuCount}~  •  ${negCount}-",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                ) {
                                    if (posCount > 0) {
                                        Box(
                                            modifier = Modifier
                                                .weight(posCount.toFloat() / analyzedTotal)
                                                .fillMaxHeight()
                                                .background(SentimentPositive)
                                        )
                                    }
                                    if (neuCount > 0) {
                                        Box(
                                            modifier = Modifier
                                                .weight(neuCount.toFloat() / analyzedTotal)
                                                .fillMaxHeight()
                                                .background(SentimentNeutral)
                                        )
                                    }
                                    if (negCount > 0) {
                                        Box(
                                            modifier = Modifier
                                                .weight(negCount.toFloat() / analyzedTotal)
                                                .fillMaxHeight()
                                                .background(SentimentNegative)
                                        )
                                    }
                                }

                                when (aiState) {
                                    is AiAnalysisUiState.Loading -> {
                                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                        Text(
                                            text = strings.analyzingSentiment,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    is AiAnalysisUiState.Error -> {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Outlined.ErrorOutline,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "${strings.aiErrorPrefix}${aiState.message}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                    is AiAnalysisUiState.Success -> {
                                        if (aiState.summary.isNotBlank()) {
                                            Text(
                                                text = aiState.summary,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                    AiAnalysisUiState.Idle -> {
                                        matchingSnapshot?.consensusSummary?.takeIf { it.isNotBlank() }?.let {
                                            Text(
                                                text = it,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Sentiment & Platform filter chips
            if (visibleComments.isNotEmpty()) {
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val sentimentChips = listOf(
                            "ALL" to strings.allSentiments,
                            "POSITIVE" to strings.positive,
                            "NEUTRAL" to strings.neutral,
                            "NEGATIVE" to strings.negative
                        )
                        items(sentimentChips) { (key, label) ->
                            FilterChip(
                                selected = selectedSentiment == key,
                                onClick = { selectedSentiment = key },
                                label = { Text(label) }
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedPlatform == "ALL",
                                onClick = { selectedPlatform = "ALL" },
                                label = { Text(strings.allPlatforms) }
                            )
                        }
                        items(availablePlatforms) { platform ->
                            FilterChip(
                                selected = selectedPlatform == platform,
                                onClick = {
                                    selectedPlatform = if (selectedPlatform == platform) "ALL" else platform
                                },
                                label = { Text(platform) }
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
                items(filteredComments, key = { it.id }) { comment ->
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
    }
}
