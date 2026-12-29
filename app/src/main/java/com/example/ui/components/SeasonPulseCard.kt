package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AggregatedCommentEntity
import com.example.data.network.EpisodeInfo
import com.example.i18n.LocalAppStrings
import com.example.ui.theme.SentimentNegative
import com.example.ui.theme.SentimentNeutral
import com.example.ui.theme.SentimentPositive

private data class EpisodePulsePoint(
    val episode: EpisodeInfo,
    val normalizedScore: Float,
    val rating: Double?,
    val commentCount: Int,
    val avgSentiment: Double?
)

@Composable
fun SeasonPulseCard(
    episodes: List<EpisodeInfo>,
    seriesComments: List<AggregatedCommentEntity>,
    onSelectEpisode: (EpisodeInfo) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current

    val points = remember(episodes, seriesComments) {
        val commentsByCode = seriesComments.groupBy { it.episodeLabel.uppercase() }
        episodes.map { ep ->
            val epComments = commentsByCode[ep.code.uppercase()].orEmpty()
            val ratedScore = ep.rating?.let { r ->
                ((r - 4.5) / 5.5).coerceIn(0.14, 1.0)
            }
            val sentimentAvg = epComments
                .map { it.sentimentScore }
                .takeIf { it.isNotEmpty() }
                ?.average()
            val sentimentNorm = sentimentAvg?.let { s ->
                ((s + 1.0) / 2.0).coerceIn(0.16, 1.0)
            }
            val combined = when {
                ratedScore != null && sentimentNorm != null -> (ratedScore * 0.68 + sentimentNorm * 0.32)
                ratedScore != null -> ratedScore
                sentimentNorm != null -> sentimentNorm
                else -> 0.48
            }
            EpisodePulsePoint(
                episode = ep,
                normalizedScore = combined.toFloat(),
                rating = ep.rating,
                commentCount = epComments.size,
                avgSentiment = sentimentAvg
            )
        }
    }

    val hasSignal = remember(points) {
        points.size >= 2 && points.any { it.rating != null || it.commentCount > 0 }
    }
    if (!hasSignal) return

    val peakPoint = remember(points) {
        points.maxByOrNull { it.rating ?: (it.normalizedScore.toDouble() * 10.0) }
    }
    val dipPoint = remember(points) {
        points.minByOrNull { it.rating ?: (it.normalizedScore.toDouble() * 10.0) }
    }
    val avgRating = remember(points) {
        points.mapNotNull { it.rating }.takeIf { it.isNotEmpty() }?.average()
    }

    val lineColor = MaterialTheme.colorScheme.secondary
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainer

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = surfaceColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.32f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("season_pulse_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoGraph,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = strings.seasonPulseTitle,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = strings.seasonPulseSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (avgRating != null) {
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Star,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "${strings.seasonPulseAvgLabel} %.1f".format(avgRating),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            // Custom Canvas Bar + Sparkline Pulse Chart
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .testTag("season_pulse_canvas")
            ) {
                val count = points.size
                if (count < 2) return@Canvas

                val topPad = 12.dp.toPx()
                val bottomPad = 8.dp.toPx()
                val usableHeight = (size.height - topPad - bottomPad).coerceAtLeast(16f)
                val stepX = size.width / count.toFloat()
                val barWidth = (stepX * 0.46f).coerceIn(4.dp.toPx(), 22.dp.toPx())

                // Subtle horizontal guide lines
                listOf(0.25f, 0.55f, 0.85f).forEach { frac ->
                    val y = topPad + usableHeight * (1f - frac)
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                val centers = mutableListOf<Offset>()
                points.forEachIndexed { idx, pt ->
                    val cx = stepX * idx + stepX / 2f
                    val barH = (usableHeight * pt.normalizedScore).coerceAtLeast(6.dp.toPx())
                    val topY = topPad + (usableHeight - barH)
                    centers.add(Offset(cx, topY))

                    val barTint = when {
                        pt.normalizedScore >= 0.72f -> SentimentPositive
                        pt.normalizedScore <= 0.42f -> SentimentNegative
                        else -> SentimentNeutral
                    }
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(barTint.copy(alpha = 0.62f), barTint.copy(alpha = 0.14f)),
                            startY = topY,
                            endY = topPad + usableHeight
                        ),
                        topLeft = Offset(cx - barWidth / 2f, topY),
                        size = Size(barWidth, barH),
                        cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                    )
                }

                // Connecting trend line
                val path = Path().apply {
                    moveTo(centers.first().x, centers.first().y)
                    for (i in 1 until centers.size) {
                        val prev = centers[i - 1]
                        val cur = centers[i]
                        val midX = (prev.x + cur.x) / 2f
                        cubicTo(midX, prev.y, midX, cur.y, cur.x, cur.y)
                    }
                }
                drawPath(
                    path = path,
                    color = lineColor,
                    style = Stroke(
                        width = 2.4.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )

                // Nodes + peak glow
                val peakIdx = peakPoint?.let { p -> points.indexOfFirst { it.episode.id == p.episode.id } } ?: -1
                centers.forEachIndexed { idx, center ->
                    val isPeak = idx == peakIdx
                    if (isPeak) {
                        drawCircle(
                            color = lineColor.copy(alpha = 0.28f),
                            radius = 9.dp.toPx(),
                            center = center
                        )
                    }
                    drawCircle(
                        color = if (isPeak) lineColor else Color.White,
                        radius = if (isPeak) 4.5.dp.toPx() else 2.8.dp.toPx(),
                        center = center
                    )
                    if (!isPeak) {
                        drawCircle(
                            color = lineColor,
                            radius = 2.8.dp.toPx(),
                            center = center,
                            style = Stroke(width = 1.4.dp.toPx())
                        )
                    }
                }
            }

            // Episode x-axis ticks (compactly sampled so labels never overlap)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val maxTicks = 8
                val step = ((points.size - 1).coerceAtLeast(1) / (maxTicks - 1).coerceAtLeast(1)).coerceAtLeast(1)
                val indices = buildList {
                    var i = 0
                    while (i < points.size) {
                        add(i)
                        i += step
                    }
                    if (lastOrNull() != points.lastIndex) add(points.lastIndex)
                }
                indices.forEach { idx ->
                    val ep = points[idx].episode
                    Text(
                        text = "E${ep.number}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Peak & Dip callout chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                peakPoint?.let { peak ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SentimentPositive.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, SentimentPositive.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectEpisode(peak.episode) }
                            .testTag("season_pulse_peak_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${strings.seasonPulsePeakLabel} • ${peak.episode.code}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = SentimentPositive,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = peak.episode.name.ifBlank { peak.episode.code },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            peak.rating?.let { r ->
                                Text(
                                    text = "★ %.1f".format(r),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                }

                if (dipPoint != null && peakPoint != null && dipPoint.episode.id != peakPoint.episode.id) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectEpisode(dipPoint.episode) }
                            .testTag("season_pulse_dip_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "${strings.seasonPulseDipLabel} • ${dipPoint.episode.code}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                                dipPoint.rating?.let { r ->
                                    Text(
                                        text = "★ %.1f".format(r),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
