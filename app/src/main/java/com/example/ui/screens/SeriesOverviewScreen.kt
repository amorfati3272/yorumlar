package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.local.AggregatedCommentEntity
import com.example.data.local.MediaItemEntity
import com.example.data.local.SourceGroups
import com.example.data.network.CloudflareChallengeTask
import com.example.data.network.SeasonInfo
import com.example.data.network.SeriesDetailData
import com.example.data.network.resolveMetahubBackdropUrl
import com.example.i18n.LocalAppStrings
import com.example.ui.components.CinemaEmptyStateCard
import com.example.ui.components.CloudflarePendingStrip
import com.example.ui.components.CommentCard
import com.example.ui.components.LiveScanProgressCard
import com.example.ui.components.MediaAddActionMenu
import com.example.ui.components.PosterAsyncImage
import com.example.ui.theme.StatusCloudflare
import com.example.ui.viewmodel.AiAnalysisUiState
import com.example.ui.viewmodel.ScanProgress

@Composable
fun SeriesOverviewScreen(
    detail: SeriesDetailData?,
    isLoadingDetail: Boolean,
    isTracked: Boolean,
    isInCompare: Boolean = false,
    compareQueueCount: Int = 0,
    allComments: List<AggregatedCommentEntity>,
    isScanning: Boolean,
    scanProgress: ScanProgress? = null,
    translatingCommentIds: Set<String>,
    statusMessage: String?,
    aiState: AiAnalysisUiState,
    pendingCloudflareTasks: List<CloudflareChallengeTask>,
    lastScanReports: List<com.example.data.network.SourceScanReport> = emptyList(),
    onBack: () -> Unit,
    onToggleLibrary: (MediaItemEntity) -> Unit,
    onToggleCompare: (MediaItemEntity) -> Unit = {},
    onSelectSeason: (Int) -> Unit,
    onScanSeriesComments: (title: String, imdbId: String?) -> Unit,
    onAnalyzeComments: (List<AggregatedCommentEntity>) -> Unit,
    onToggleFavorite: (AggregatedCommentEntity) -> Unit,
    onTranslateComment: (AggregatedCommentEntity) -> Unit,
    onSolveCloudflareTask: (CloudflareChallengeTask) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    if (detail == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val media = detail.media
    val isMovie = media.mediaType.equals("MOVIE", ignoreCase = true)
    var activeTab by rememberSaveable(media.id) { mutableStateOf(if (isMovie) "COMMENTS" else "SEASONS") }
    var selectedGroup by rememberSaveable { mutableStateOf("ALL") }
    var commentSearchQuery by rememberSaveable(media.id) { mutableStateOf("") }
    var selectedTopicKey by rememberSaveable(media.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(isMovie) {
        if (isMovie && activeTab == "SEASONS") {
            activeTab = "COMMENTS"
        }
    }

    val seriesComments = remember(allComments, media.title, media.originalTitle) {
        val candidateTitles = listOf(media.title, media.originalTitle)
            .map { it.trim() }
            .filter { it.isNotBlank() }
        allComments.filter { c ->
            candidateTitles.any { t ->
                c.mediaTitle.equals(t, ignoreCase = true) ||
                    c.mediaTitle.contains(t, ignoreCase = true) ||
                    t.contains(c.mediaTitle, ignoreCase = true)
            }
        }
    }

    val isTurkishUi = strings.groupAll == "Tümü"
    val extractedTopics = remember(seriesComments, isTurkishUi) {
        extractSeriesTopics(seriesComments, isTurkishUi)
    }

    val filteredComments = remember(seriesComments, selectedGroup, commentSearchQuery, selectedTopicKey) {
        val q = commentSearchQuery.trim()
        val topicDef = selectedTopicKey?.let { key -> SERIES_TOPIC_DEFS.find { it.key == key } }
        seriesComments.filter { c ->
            val groupOk = selectedGroup == "ALL" || c.sourceGroup == selectedGroup
            val haystack = "${c.content} ${c.translatedContentTr.orEmpty()} ${c.author}"
            val searchOk = q.isBlank() || haystack.contains(q, ignoreCase = true)
            val topicOk = topicDef == null || topicDef.keywords.any { kw -> haystack.contains(kw, ignoreCase = true) }
            groupOk && searchOk && topicOk
        }
    }

    val commentsCountBySeason = remember(seriesComments) {
        val regex = Regex("(?i)s0*(\\d{1,2})e\\d+")
        seriesComments.mapNotNull { c ->
            regex.find(c.episodeLabel)?.groupValues?.get(1)?.toIntOrNull()
        }.groupingBy { it }.eachCount()
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 800.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Cinematic Full-Bleed Hero Banner Background (TV Shows & Movies)
            item {
                val primaryHeroUrl = detail.backdropUrl
                    .ifBlank { resolveMetahubBackdropUrl(media.imdbId) }
                var heroBackdropFailed by remember(primaryHeroUrl) { mutableStateOf(false) }
                val useWidescreenBanner = primaryHeroUrl.isNotBlank() && !heroBackdropFailed

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(312.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    if (useWidescreenBanner) {
                        val context = LocalContext.current
                        val heroRequest = remember(primaryHeroUrl) {
                            ImageRequest.Builder(context)
                                .data(primaryHeroUrl)
                                .crossfade(300)
                                .build()
                        }
                        AsyncImage(
                            model = heroRequest,
                            contentDescription = media.title,
                            contentScale = ContentScale.Crop,
                            onError = { heroBackdropFailed = true },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (media.posterUrl.isNotBlank()) {
                        PosterAsyncImage(
                            url = media.posterUrl,
                            contentDescription = media.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .blur(14.dp)
                        )
                    }
                    // Subtle side & top/bottom cinematic scrim for crisp readability
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.58f),
                                        Color.Black.copy(alpha = 0.16f),
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.86f),
                                        MaterialTheme.colorScheme.background
                                    )
                                )
                            )
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.45f),
                                        Color.Transparent,
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.25f)
                                    )
                                )
                            )
                    )

                    // Top Navigation Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .align(Alignment.TopCenter),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("series_back_button")
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.55f)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = strings.backLabel,
                                    tint = Color.White,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                        }

                        var addMenuExpanded by remember { mutableStateOf(false) }
                        Box {
                            IconButton(
                                onClick = { addMenuExpanded = true },
                                modifier = Modifier.testTag("series_bookmark_button")
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isTracked || isInCompare) {
                                        MaterialTheme.colorScheme.secondary
                                    } else {
                                        Color.Black.copy(alpha = 0.55f)
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (isTracked) Icons.Outlined.BookmarkAdded else Icons.Outlined.BookmarkAdd,
                                        contentDescription = if (isTracked) strings.discoverAdded else strings.addMedia,
                                        tint = if (isTracked || isInCompare) MaterialTheme.colorScheme.onSecondary else Color.White,
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                            }
                            MediaAddActionMenu(
                                expanded = addMenuExpanded,
                                isTracked = isTracked,
                                isInCompare = isInCompare,
                                compareCount = compareQueueCount,
                                onDismiss = { addMenuExpanded = false },
                                onToggleLibrary = { onToggleLibrary(media) },
                                onToggleCompare = { onToggleCompare(media) },
                                allowRemoveFromLibrary = true
                            )
                        }
                    }

                    // Bottom Poster + Metadata Block
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .width(84.dp)
                                .aspectRatio(2f / 3f)
                        ) {
                            if (media.posterUrl.isNotBlank()) {
                                AsyncImage(
                                    model = media.posterUrl,
                                    contentDescription = media.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (isMovie) Icons.Outlined.Movie else Icons.Outlined.Tv,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = media.title,
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                media.rating?.let { r ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.Outlined.Star,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(
                                                text = "%.1f".format(r),
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        }
                                    }
                                }
                                val metaLine = listOfNotNull(
                                    media.year.takeIf { it.isNotBlank() },
                                    detail.networkName.takeIf { it.isNotBlank() },
                                    if (!isMovie && detail.seasons.isNotEmpty()) "${detail.seasons.size} ${strings.seasonsCountFormat}" else null
                                ).joinToString(" • ")
                                if (metaLine.isNotBlank()) {
                                    Text(
                                        text = metaLine,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (media.genresCsv.isNotBlank()) {
                                Text(
                                    text = media.genresCsv,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Synopsis Card
            if (media.summary.isNotBlank()) {
                item {
                    var expanded by remember { mutableStateOf(false) }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clickable { expanded = !expanded }
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.synopsisTitle,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (detail.status.isNotBlank()) {
                                    Text(
                                        text = detail.status,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                            Text(
                                text = media.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = if (expanded) 12 else 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Primary Action Bar: Scan General Series Comments
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            onScanSeriesComments(media.title, media.imdbId)
                            activeTab = "COMMENTS"
                        },
                        enabled = !isScanning,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("series_scan_general_btn")
                    ) {
                        if (isScanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(17.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onSecondary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.scanningStatus, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        } else {
                            Icon(Icons.Outlined.Forum, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isMovie) strings.scanComments else strings.scanSeriesComments,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (filteredComments.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { onAnalyzeComments(filteredComments) },
                            enabled = aiState !is AiAnalysisUiState.Loading,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("series_analyze_ai_btn")
                        ) {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = strings.analyzeSentiment, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // Segmented Tabs: Seasons | General Comments (for TV Shows)
            if (!isMovie) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            SeriesTabPill(
                                selected = activeTab == "SEASONS",
                                label = "${strings.seasonsTab} (${detail.seasons.size})",
                                onClick = { activeTab = "SEASONS" },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("series_tab_seasons")
                            )
                            SeriesTabPill(
                                selected = activeTab == "COMMENTS",
                                label = "${strings.generalCommentsTab} (${seriesComments.size})",
                                onClick = { activeTab = "COMMENTS" },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("series_tab_comments")
                            )
                        }
                    }
                }
            }

            if (activeTab == "SEASONS" && !isMovie) {
                if (isLoadingDetail && detail.seasons.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = strings.loadingSeriesDetails,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else if (detail.seasons.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                        ) {
                            Text(
                                text = strings.noSeasonsAvailable,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(24.dp)
                            )
                        }
                    }
                } else {
                    items(detail.seasons.distinctBy { it.id }, key = { it.id }) { season ->
                        SeasonCardRow(
                            season = season,
                            fallbackPoster = media.posterUrl,
                            commentCount = commentsCountBySeason[season.number] ?: 0,
                            onClick = { onSelectSeason(season.number) },
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            } else {
                // Non-blocking status + manual Cloudflare verify chips
                if (!statusMessage.isNullOrBlank()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                        ) {
                            Text(
                                text = statusMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                if (isScanning && scanProgress != null) {
                    item(key = "series_live_scan_progress") {
                        LiveScanProgressCard(
                            completedSources = scanProgress.completed,
                            totalSources = scanProgress.total,
                            foundComments = scanProgress.foundComments,
                            title = scanProgress.title,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                if (pendingCloudflareTasks.isNotEmpty()) {
                    item(key = "series_cf_strip") {
                        CloudflarePendingStrip(
                            tasks = pendingCloudflareTasks,
                            onSolveTask = onSolveCloudflareTask,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                if (lastScanReports.isNotEmpty()) {
                    item(key = "series_scan_diagnostics") {
                        com.example.ui.components.ScanDiagnosticsStrip(
                            reports = lastScanReports,
                            isTurkish = isTurkishUi,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                if (aiState is AiAnalysisUiState.Loading) {
                    item {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                        )
                    }
                } else if (aiState is AiAnalysisUiState.Success && aiState.summary.isNotBlank()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Outlined.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = strings.aiConsensusTitle,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                }
                                Text(
                                    text = aiState.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                } else if (aiState is AiAnalysisUiState.Error) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                        ) {
                            Text(
                                text = "${strings.aiErrorPrefix}${aiState.message}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                // In-comments search bar
                if (seriesComments.isNotEmpty()) {
                    item(key = "series_comment_search") {
                        OutlinedTextField(
                            value = commentSearchQuery,
                            onValueChange = { commentSearchQuery = it },
                            placeholder = {
                                Text(
                                    text = strings.seriesCommentSearchHint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Outlined.Search, contentDescription = null)
                            },
                            trailingIcon = {
                                if (commentSearchQuery.isNotBlank()) {
                                    IconButton(
                                        onClick = { commentSearchQuery = "" },
                                        modifier = Modifier.testTag("series_comment_search_clear")
                                    ) {
                                        Icon(Icons.Outlined.Clear, contentDescription = strings.cancel)
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .testTag("series_comment_search_input")
                        )
                    }
                }

                // Auto-extracted topic chips (#Final, #Oyunculuk, #Senaryo...)
                if (extractedTopics.isNotEmpty()) {
                    item(key = "series_topic_chips") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Tag,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = strings.seriesTopicsTitle,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                item(key = "topic_all") {
                                    FilterChip(
                                        selected = selectedTopicKey == null,
                                        onClick = { selectedTopicKey = null },
                                        label = { Text(strings.seriesTopicsAll, maxLines = 1) },
                                        modifier = Modifier.testTag("series_topic_chip_all")
                                    )
                                }
                                items(extractedTopics, key = { it.key }) { topic ->
                                    val isSelected = selectedTopicKey == topic.key
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            selectedTopicKey = if (isSelected) null else topic.key
                                        },
                                        label = { Text("${topic.label} (${topic.count})", maxLines = 1) },
                                        modifier = Modifier.testTag("series_topic_chip_${topic.key}")
                                    )
                                }
                            }
                        }
                    }
                }

                // Category filter pills
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val tabs = listOf(
                            "ALL" to strings.groupAll,
                            SourceGroups.STREAMING to strings.groupStreaming,
                            SourceGroups.COMMUNITY to strings.groupCommunity,
                            SourceGroups.CUSTOM to strings.groupCustom
                        )
                        items(tabs) { (key, label) ->
                            FilterChip(
                                selected = selectedGroup == key,
                                onClick = { selectedGroup = key },
                                label = { Text(label, maxLines = 1) }
                            )
                        }
                    }
                }

                if (filteredComments.isEmpty()) {
                    item {
                        CinemaEmptyStateCard(
                            icon = Icons.Outlined.Forum,
                            title = strings.noCommentsTitle,
                            subtitle = strings.noCommentsDesc,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                } else {
                    items(filteredComments.distinctBy { it.id }, key = { it.id }) { comment ->
                        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                            CommentCard(
                                comment = comment,
                                isTranslating = comment.id in translatingCommentIds,
                                onToggleFavorite = onToggleFavorite,
                                onTranslateComment = onTranslateComment
                            )
                        }
                    }
                }
            }
        }
    }
}

