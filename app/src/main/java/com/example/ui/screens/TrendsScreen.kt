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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.AggregatedCommentEntity
import com.example.data.local.ScrapingTargetEntity
import com.example.data.local.SentimentSnapshotEntity
import com.example.data.local.SourceGroups
import com.example.i18n.LocalAppStrings
import com.example.ui.components.SentimentTrendChart
import com.example.ui.theme.SentimentNegative
import com.example.ui.theme.SentimentNeutral
import com.example.ui.theme.SentimentPositive
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TrendsScreen(
    comments: List<AggregatedCommentEntity>,
    snapshots: List<SentimentSnapshotEntity>,
    targets: List<ScrapingTargetEntity>,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current

    val analyzed = comments.filter { it.sentimentLabel != "UNANALYZED" }
    val posPercent = if (analyzed.isNotEmpty()) {
        (analyzed.count { it.sentimentLabel == "POSITIVE" } * 100) / analyzed.size
    } else 0
    val activeSourcesCount = targets.count { it.isEnabled && it.status != "OFFLINE" }

    val streamingComments = analyzed.filter { it.sourceGroup == SourceGroups.STREAMING }
    val communityComments = analyzed.filter { it.sourceGroup == SourceGroups.COMMUNITY }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = strings.trendsTitle,
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = strings.trendsSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // KPI Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiCard(
                        value = analyzed.size.toString(),
                        label = strings.totalAnalyzed,
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        value = "$posPercent%",
                        label = strings.positiveRatio,
                        accent = SentimentPositive,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        value = "$activeSourcesCount/${targets.size}",
                        label = strings.domainHealth,
                        accent = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Sentiment Trend Line Chart
            item {
                SentimentTrendChart(snapshots = snapshots)
            }

            // Category Comparison: Streaming Sites vs Community & Review Platforms (Letterboxd, Trakt, IMDb...)
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = strings.trendsComparisonTitle,
                            style = MaterialTheme.typography.titleMedium
                        )
                        GroupSentimentBar(
                            label = strings.groupStreaming,
                            groupComments = streamingComments
                        )
                        GroupSentimentBar(
                            label = "${strings.groupCommunity} (Letterboxd, Trakt, IMDb…)",
                            groupComments = communityComments
                        )
                    }
                }
            }

            // Recent AI Consensus Summaries
            item {
                Text(
                    text = strings.trendsHistoryTitle,
                    style = MaterialTheme.typography.titleMedium
                )
            }

            if (snapshots.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = strings.trendsHistoryEmpty,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                }
            } else {
                items(snapshots.reversed().take(10), key = { it.id }) { snap ->
                    val fmt = SimpleDateFormat("dd MMM HH:mm", Locale.getDefault())
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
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
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "${snap.mediaTitle} • ${snap.episodeLabel}",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                }
                                Text(
                                    text = fmt.format(Date(snap.timestamp)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (snap.consensusSummary.isNotBlank()) {
                                Text(
                                    text = snap.consensusSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = "+${snap.positiveCount}  •  ~${snap.neutralCount}  •  -${snap.negativeCount} (${snap.totalComments})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupSentimentBar(
    label: String,
    groupComments: List<AggregatedCommentEntity>
) {
    val total = groupComments.size
    val pos = groupComments.count { it.sentimentLabel == "POSITIVE" }
    val neu = groupComments.count { it.sentimentLabel == "NEUTRAL" }
    val neg = groupComments.count { it.sentimentLabel == "NEGATIVE" }
    val denom = total.coerceAtLeast(1)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "$total",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            if (pos > 0) {
                Box(
                    modifier = Modifier
                        .weight(pos.toFloat() / denom)
                        .fillMaxHeight()
                        .background(SentimentPositive)
                )
            }
            if (neu > 0) {
                Box(
                    modifier = Modifier
                        .weight(neu.toFloat() / denom)
                        .fillMaxHeight()
                        .background(SentimentNeutral)
                )
            }
            if (neg > 0) {
                Box(
                    modifier = Modifier
                        .weight(neg.toFloat() / denom)
                        .fillMaxHeight()
                        .background(SentimentNegative)
                )
            }
        }
    }
}

@Composable
private fun KpiCard(
    value: String,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
