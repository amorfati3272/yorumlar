package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.SentimentSnapshotEntity
import com.example.data.network.CloudflareChallengeTask
import com.example.data.network.SourceScanReport
import com.example.i18n.LocalAppStrings
import com.example.ui.components.CloudflarePendingStrip
import com.example.ui.theme.SentimentNegative
import com.example.ui.theme.SentimentNeutral
import com.example.ui.theme.SentimentPositive
import com.example.ui.viewmodel.AiAnalysisUiState

@Composable
internal fun FocusedTitleBanner(
    searchQuery: String,
    hasFilteredComments: Boolean,
    aiState: AiAnalysisUiState,
    onClearSearch: () -> Unit,
    onOpenSeriesByTitle: (String) -> Unit,
    onAnalyzeClick: () -> Unit
) {
    val strings = LocalAppStrings.current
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
                    onClick = onClearSearch,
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
                if (hasFilteredComments) {
                    OutlinedButton(
                        onClick = onAnalyzeClick,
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

@Composable
internal fun DashboardScanFeedbackStrip(
    statusMessage: String?,
    pendingCloudflareTasks: List<CloudflareChallengeTask>,
    lastScanReports: List<SourceScanReport>,
    onSolveCloudflareTask: (CloudflareChallengeTask) -> Unit,
    isRepairingDomains: Boolean = false,
    onRepairFailingDomains: ((List<String>) -> Unit)? = null,
    onVerifyAllCloudflareTasks: ((List<CloudflareChallengeTask>) -> Unit)? = null
) {
    val isTr = LocalAppStrings.current.navDiscover == "Keşfet"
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
                onSolveTask = onSolveCloudflareTask,
                onVerifyAll = onVerifyAllCloudflareTasks
            )
        }

        if (lastScanReports.isNotEmpty()) {
            com.example.ui.components.ScanDiagnosticsStrip(
                reports = lastScanReports,
                isTurkish = isTr,
                isRepairingDomains = isRepairingDomains,
                onRepairFailingDomains = onRepairFailingDomains
            )
        }
    }
}

@Composable
internal fun FeedAiConsensusCard(
    aiState: AiAnalysisUiState,
    matchingSnapshot: SentimentSnapshotEntity?,
    posCount: Int,
    neuCount: Int,
    negCount: Int,
    analyzedTotal: Int
) {
    val strings = LocalAppStrings.current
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
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = strings.aiConsensusTitle,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    val positivePct = if (analyzedTotal > 0) ((posCount * 100f) / analyzedTotal).toInt() else 0
                    if (analyzedTotal > 0) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = SentimentPositive.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "%$positivePct",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = SentimentPositive,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SentimentLegendDot(color = SentimentPositive, label = "${posCount} ${strings.positive}")
                        SentimentLegendDot(color = SentimentNeutral, label = "${neuCount} ${strings.neutral}")
                        SentimentLegendDot(color = SentimentNegative, label = "${negCount} ${strings.negative}")
                    }
                }

                when (aiState) {
                    is AiAnalysisUiState.Loading -> {
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            com.example.ui.components.ShimmerBox(
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth(0.94f)
                                    .height(11.dp)
                            )
                            com.example.ui.components.ShimmerBox(
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth(0.80f)
                                    .height(11.dp)
                            )
                            com.example.ui.components.ShimmerBox(
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth(0.56f)
                                    .height(11.dp)
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = 2.dp)
                            ) {
                                com.example.ui.components.CinemaWaveIndicator(compact = true)
                                Text(
                                    text = strings.analyzingSentiment,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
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

@Composable
internal fun SentimentLegendDot(
    color: androidx.compose.ui.graphics.Color,
    label: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false
        )
    }
}
