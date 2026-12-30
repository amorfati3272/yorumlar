package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.NavigateBefore
import androidx.compose.material.icons.automirrored.outlined.NavigateNext
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import com.example.data.local.SourceGroups
import com.example.data.network.CloudflareChallengeTask
import com.example.data.network.EpisodeInfo
import com.example.data.network.SeriesDetailData
import com.example.data.network.SourceScanReport
import com.example.i18n.LocalAppStrings
import com.example.ui.components.CloudflarePendingStrip
import com.example.ui.components.CommentCard
import com.example.ui.components.EditorialChip
import com.example.ui.components.EditorialChipTone
import com.example.ui.components.LiveScanProgressCard
import com.example.ui.components.PosterAsyncImage
import com.example.ui.theme.SentimentNegative
import com.example.ui.theme.SentimentNeutral
import com.example.ui.theme.SentimentPositive
import com.example.ui.theme.StatusCloudflare
import com.example.ui.viewmodel.AiAnalysisUiState
import com.example.ui.viewmodel.ScanProgress

@Composable
fun EpisodeDetailScreen(
    detail: SeriesDetailData?,
    episode: EpisodeInfo?,
    allComments: List<AggregatedCommentEntity>,
    isScanning: Boolean,
    scanProgress: ScanProgress? = null,
    translatingCommentIds: Set<String>,
    statusMessage: String?,
    aiState: AiAnalysisUiState,
    pendingCloudflareTasks: List<CloudflareChallengeTask>,
    lastScanReports: List<SourceScanReport> = emptyList(),
    isRepairingDomains: Boolean = false,
    onBack: () -> Unit,
    onSelectEpisode: (EpisodeInfo) -> Unit,
    onScanEpisodeComments: (title: String, episodeCode: String, imdbId: String?) -> Unit,
    onAnalyzeComments: (List<AggregatedCommentEntity>) -> Unit,
    onToggleFavorite: (AggregatedCommentEntity) -> Unit,
    onTranslateComment: (AggregatedCommentEntity) -> Unit,
    onSolveCloudflareTask: (CloudflareChallengeTask) -> Unit,
    onRepairFailingDomains: ((List<String>) -> Unit)? = null,
    onVerifyAllCloudflareTasks: ((List<CloudflareChallengeTask>) -> Unit)? = null,
    onAutoTranslateBatch: ((List<AggregatedCommentEntity>) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    if (detail == null || episode == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val media = detail.media
    val isTr = strings.navDiscover == "Keşfet"
    var selectedGroup by remember { mutableStateOf("ALL") }
    var compactComments by rememberSaveable { mutableStateOf(true) }
    var autoBlurSpoilers by rememberSaveable { mutableStateOf(true) }

    val orderedEpisodes = remember(detail.episodes) {
        detail.episodes.sortedWith(compareBy<EpisodeInfo> { it.season }.thenBy { it.number })
    }
    val currentIndex = remember(orderedEpisodes, episode.season, episode.number) {
        orderedEpisodes.indexOfFirst { it.season == episode.season && it.number == episode.number }
    }
    val prevEpisode = if (currentIndex > 0) orderedEpisodes[currentIndex - 1] else null
    val nextEpisode = if (currentIndex >= 0 && currentIndex < orderedEpisodes.lastIndex) orderedEpisodes[currentIndex + 1] else null

    val episodeComments = remember(allComments, media.title, media.originalTitle, episode.code) {
        val candidateTitles = listOf(media.title, media.originalTitle)
            .map { it.trim() }
            .filter { it.isNotBlank() }
        allComments.filter { c ->
            val titleMatch = candidateTitles.any { t ->
                c.mediaTitle.equals(t, ignoreCase = true) ||
                    c.mediaTitle.contains(t, ignoreCase = true) ||
                    t.contains(c.mediaTitle, ignoreCase = true)
            }
            val epMatch = c.episodeKey.equals(episode.code, ignoreCase = true) ||
                c.episodeLabel.equals(episode.code, ignoreCase = true) ||
                c.episodeLabel.contains(episode.code, ignoreCase = true)
            titleMatch && epMatch
        }
    }

    val filteredComments = remember(episodeComments, selectedGroup) {
        episodeComments.filter { selectedGroup == "ALL" || it.sourceGroup == selectedGroup }
    }

    val batchTranslateKey = remember(filteredComments) {
        filteredComments.take(16).joinToString(",") { it.id }
    }
    LaunchedEffect(batchTranslateKey, isTr) {
        if (isTr && filteredComments.isNotEmpty()) {
            onAutoTranslateBatch?.invoke(filteredComments)
        }
    }

    val posCount = filteredComments.count { it.sentimentLabel == "POSITIVE" }
    val neuCount = filteredComments.count { it.sentimentLabel == "NEUTRAL" }
    val negCount = filteredComments.count { it.sentimentLabel == "NEGATIVE" }
    val analyzedTotal = (posCount + neuCount + negCount).coerceAtLeast(1)

    val heroImage = episode.imageUrl.ifBlank { media.posterUrl }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 800.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 16:9 Episode Hero Banner
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    PosterAsyncImage(
                        url = heroImage,
                        contentDescription = episode.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color.Black.copy(alpha = 0.62f),
                                    0.34f to Color.Black.copy(alpha = 0.32f),
                                    0.62f to MaterialTheme.colorScheme.background.copy(alpha = 0.92f),
                                    0.90f to MaterialTheme.colorScheme.background
                                )
                            )
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "${media.title} • ${strings.seasonLabel} ${episode.season} ${strings.episodeShortLabel} ${episode.number}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = episode.name.ifBlank { episode.code },
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            episode.rating?.let { r ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Outlined.Star,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = "%.1f".format(r),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                            if (episode.runtime != null) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Outlined.Schedule,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = "${episode.runtime} ${strings.minutesShort}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (episode.airdate.isNotBlank()) {
                                Text(
                                    text = episode.airdate,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Previous / Next Episode Navigation Bar
            if (prevEpisode != null || nextEpisode != null) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { prevEpisode?.let(onSelectEpisode) },
                            enabled = prevEpisode != null,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("episode_prev_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.NavigateBefore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = prevEpisode?.code ?: strings.previousEpisode,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = { nextEpisode?.let(onSelectEpisode) },
                            enabled = nextEpisode != null,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("episode_next_btn")
                        ) {
                            Text(
                                text = nextEpisode?.code ?: strings.nextEpisode,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(Icons.AutoMirrored.Outlined.NavigateNext, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // Episode Synopsis
            if (episode.summary.isNotBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Text(
                            text = episode.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            // Scan This Episode + Gemini Analyze Controls
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onScanEpisodeComments(media.title, episode.code, media.imdbId) },
                        enabled = !isScanning,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary,
                            disabledContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            disabledContentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("episode_scan_comments_btn")
                    ) {
                        if (isScanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(17.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.scanningStatus, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        } else {
                            Icon(Icons.Outlined.Forum, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${strings.scanEpisodeComments} (${episode.code})",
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
                                .testTag("episode_analyze_ai_btn")
                        ) {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = strings.analyzeSentiment, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // Non-blocking Status Banner + Manual Cloudflare Verify Chips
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
                item(key = "episode_live_scan_progress") {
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
                item(key = "episode_cf_strip") {
                    CloudflarePendingStrip(
                        tasks = pendingCloudflareTasks,
                        onSolveTask = onSolveCloudflareTask,
                        modifier = Modifier.padding(horizontal = 16.dp),
                        onVerifyAll = onVerifyAllCloudflareTasks
                    )
                }
            }

            if (lastScanReports.isNotEmpty()) {
                item(key = "episode_scan_diagnostics") {
                    com.example.ui.components.ScanDiagnosticsStrip(
                        reports = lastScanReports,
                        isTurkish = strings.navDiscover == "Keşfet",
                        isRepairingDomains = isRepairingDomains,
                        onRepairFailingDomains = onRepairFailingDomains,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }

            // Episode Sentiment Bar + AI Consensus Summary
            if (filteredComments.isNotEmpty() || aiState is AiAnalysisUiState.Loading || aiState is AiAnalysisUiState.Error) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = strings.aiConsensusTitle,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                                ) {
                                    Text(
                                        text = "${posCount}+ • ${neuCount}~ • ${negCount}-",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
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
                                is AiAnalysisUiState.Success -> {
                                    if (aiState.summary.isNotBlank()) {
                                        Text(
                                            text = aiState.summary,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                                is AiAnalysisUiState.Error -> {
                                    Text(
                                        text = "${strings.aiErrorPrefix}${aiState.message}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                                else -> {}
                            }
                        }
                    }
                }
            }

            // Source Group Filter Pills
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val tabs = listOf(
                        "ALL" to "${strings.groupAll} (${episodeComments.size})",
                        SourceGroups.STREAMING to strings.groupStreaming,
                        SourceGroups.COMMUNITY to strings.groupCommunity,
                        SourceGroups.CUSTOM to strings.groupCustom
                    )
                    items(tabs) { (key, label) ->
                        EditorialChip(
                            label = label,
                            selected = selectedGroup == key,
                            onClick = { selectedGroup = key }
                        )
                    }
                    item(key = "episode_spoiler_shield") {
                        EditorialChip(
                            label = if (isTr) "Spoiler Kalkanı" else "Spoiler Shield",
                            selected = autoBlurSpoilers,
                            onClick = { autoBlurSpoilers = !autoBlurSpoilers },
                            leadingIcon = Icons.Outlined.VisibilityOff,
                            tone = EditorialChipTone.SECONDARY,
                            compact = true,
                            modifier = Modifier.testTag("episode_spoiler_shield_chip")
                        )
                    }
                    item(key = "episode_compact_toggle") {
                        EditorialChip(
                            label = if (isTr) "Kompakt" else "Compact",
                            selected = compactComments,
                            onClick = { compactComments = !compactComments },
                            tone = EditorialChipTone.TERTIARY,
                            compact = true,
                            modifier = Modifier.testTag("episode_compact_toggle_chip")
                        )
                    }
                }
            }

            if (filteredComments.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Forum,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = strings.episodeCommentsEmpty,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(filteredComments, key = { it.id }) { comment ->
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        CommentCard(
                            comment = comment,
                            isTranslating = comment.id in translatingCommentIds,
                            autoBlurSpoilers = autoBlurSpoilers,
                            compact = compactComments,
                            onToggleFavorite = onToggleFavorite,
                            onTranslateComment = onTranslateComment
                        )
                    }
                }
            }
        }

        // Pinned Top Navigation Row (stays visible while scrolling)
        Row(
            modifier = Modifier
                .widthIn(max = 800.dp)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("episode_back_button")
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.65f)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = strings.backLabel,
                        tint = Color.White,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.secondary
            ) {
                Text(
                    text = episode.code,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSecondary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}
