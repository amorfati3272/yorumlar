package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.ui.graphics.Brush
import com.example.data.local.AggregatedCommentEntity
import com.example.data.network.SeasonInfo
import com.example.i18n.LocalAppStrings
import com.example.ui.components.CinemaWaveIndicator
import com.example.ui.theme.SentimentNegative
import com.example.ui.theme.SentimentNeutral
import com.example.ui.theme.SentimentPositive
import com.example.ui.viewmodel.AiAnalysisUiState

@Composable
internal fun SeriesTabPill(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (selected) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun SeasonCardRow(
    season: SeasonInfo,
    fallbackPoster: String,
    commentCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val image = season.imageUrl.ifBlank { fallbackPoster }
    val yearSpan = remember(season.premiereDate, season.endDate) {
        val start = season.premiereDate.take(4)
        val end = season.endDate.take(4)
        when {
            start.isBlank() -> ""
            end.isBlank() || start == end -> start
            else -> "$start–$end"
        }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("season_card_${season.number}")
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.size(width = 62.dp, height = 88.dp)
            ) {
                if (image.isNotBlank()) {
                    AsyncImage(
                        model = image,
                        contentDescription = "${strings.seasonLabel} ${season.number}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "S${season.number}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (season.name.isNotBlank()) {
                            "${strings.seasonLabel} ${season.number} • ${season.name}"
                        } else {
                            "${strings.seasonLabel} ${season.number}"
                        },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }

                val sub = listOfNotNull(
                    if (season.episodeCount > 0) "${season.episodeCount} ${strings.episodesCountFormat}" else null,
                    yearSpan.takeIf { it.isNotBlank() }
                ).joinToString(" • ")

                if (sub.isNotBlank()) {
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }

                if (season.summary.isNotBlank()) {
                    Text(
                        text = season.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (commentCount > 0) {
                    Text(
                        text = "$commentCount ${strings.commentsFound}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

internal data class SeriesTopicDef(
    val key: String,
    val labelTr: String,
    val labelEn: String,
    val keywords: List<String>
)

internal data class ExtractedTopic(
    val key: String,
    val label: String,
    val count: Int
)

internal val SERIES_TOPIC_DEFS = listOf(
    SeriesTopicDef(
        key = "final",
        labelTr = "#Final",
        labelEn = "#Ending",
        keywords = listOf("final", "ending", "sonu", "son sahne", "bitiş", "bitis", "cliffhanger", "twist", "ters köşe", "ters kose")
    ),
    SeriesTopicDef(
        key = "acting",
        labelTr = "#Oyunculuk",
        labelEn = "#Acting",
        keywords = listOf("oyunculuk", "oyuncu", "performans", "cast", "acting", "actor", "actress", "performance", "karakter", "character")
    ),
    SeriesTopicDef(
        key = "writing",
        labelTr = "#Senaryo",
        labelEn = "#Writing",
        keywords = listOf("senaryo", "yazım", "yazim", "diyalog", "hikaye", "kurgu", "writing", "script", "story", "plot", "dialogue")
    ),
    SeriesTopicDef(
        key = "pacing",
        labelTr = "#Tempo",
        labelEn = "#Pacing",
        keywords = listOf("tempo", "akıcı", "akici", "sürükleyici", "surukleyici", "sıkıcı", "sikici", "yavaş", "yavas", "pacing", "slow", "boring", "binge", "gripping")
    ),
    SeriesTopicDef(
        key = "visuals",
        labelTr = "#Atmosfer",
        labelEn = "#Visuals",
        keywords = listOf("atmosfer", "görüntü", "goruntu", "sinematografi", "çekim", "cekim", "efekt", "cgi", "cinematography", "visual", "atmosphere")
    ),
    SeriesTopicDef(
        key = "music",
        labelTr = "#Müzik",
        labelEn = "#Score",
        keywords = listOf("müzik", "muzik", "soundtrack", "şarkı", "sarki", "score", "music", "ost")
    ),
    SeriesTopicDef(
        key = "humor",
        labelTr = "#Mizah",
        labelEn = "#Humor",
        keywords = listOf("komik", "mizah", "güldür", "guldur", "espri", "kahkaha", "funny", "hilarious", "comedy", "humor")
    ),
    SeriesTopicDef(
        key = "emotion",
        labelTr = "#Duygu",
        labelEn = "#Emotion",
        keywords = listOf("duygusal", "ağla", "agla", "hüzün", "huzun", "dokunaklı", "emotional", "cried", "heartbreaking", "moving")
    )
)

internal fun extractSeriesTopics(
    comments: List<AggregatedCommentEntity>,
    isTurkish: Boolean
): List<ExtractedTopic> {
    if (comments.isEmpty()) return emptyList()
    return SERIES_TOPIC_DEFS.mapNotNull { def ->
        val count = comments.count { c ->
            val text = "${c.content} ${c.translatedContentTr}"
            def.keywords.any { kw -> text.contains(kw, ignoreCase = true) }
        }
        if (count > 0) {
            ExtractedTopic(
                key = def.key,
                label = if (isTurkish) def.labelTr else def.labelEn,
                count = count
            )
        } else {
            null
        }
    }.sortedByDescending { it.count }
}

@Composable
internal fun SeriesCommunityConsensusCard(
    comments: List<AggregatedCommentEntity>,
    topics: List<ExtractedTopic>,
    aiState: AiAnalysisUiState,
    isTurkish: Boolean,
    onAnalyzeClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (comments.isEmpty() && aiState !is AiAnalysisUiState.Loading && aiState !is AiAnalysisUiState.Error) return
    val strings = LocalAppStrings.current
    val posCount = remember(comments) { comments.count { it.sentimentLabel == "POSITIVE" } }
    val neuCount = remember(comments) { comments.count { it.sentimentLabel == "NEUTRAL" } }
    val negCount = remember(comments) { comments.count { it.sentimentLabel == "NEGATIVE" } }
    val total = (posCount + neuCount + negCount).coerceAtLeast(1)
    val posPct = ((posCount * 100f) / total).toInt()
    val negPct = ((negCount * 100f) / total).toInt()

    val quickVerdict = remember(comments.size, posPct, negPct, topics, isTurkish) {
        val verdict = when {
            posPct >= 60 -> if (isTurkish) "Topluluk genel olarak çok olumlu (%$posPct pozitif)" else "Crowd consensus is strongly positive ($posPct% positive)"
            negPct >= 45 -> if (isTurkish) "Eleştirel yorumlar ağır basıyor (%$negPct negatif)" else "Mixed-to-critical reception ($negPct% negative)"
            else -> if (isTurkish) "Dengeli / karışık izleyici tepkisi (%$posPct pozitif)" else "Balanced audience reception ($posPct% positive)"
        }
        val topTopicLabels = topics.take(3).joinToString(" ") { it.label }
        if (topTopicLabels.isNotBlank()) "$verdict • $topTopicLabels" else verdict
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("series_consensus_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.2f),
                            MaterialTheme.colorScheme.surfaceContainer
                        )
                    )
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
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
                if (comments.isNotEmpty() && total > 0) {
                    val pct = ((posCount * 100f) / total).toInt()
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = SentimentPositive.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "%$pct",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = SentimentPositive,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (comments.isNotEmpty()) {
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
                                    .weight(posCount.toFloat() / total)
                                    .fillMaxHeight()
                                    .background(SentimentPositive)
                            )
                        }
                        if (neuCount > 0) {
                            Box(
                                modifier = Modifier
                                    .weight(neuCount.toFloat() / total)
                                    .fillMaxHeight()
                                    .background(SentimentNeutral)
                            )
                        }
                        if (negCount > 0) {
                            Box(
                                modifier = Modifier
                                    .weight(negCount.toFloat() / total)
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

                Text(
                    text = quickVerdict,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            when (aiState) {
                is AiAnalysisUiState.Loading -> {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        com.example.ui.components.ShimmerBox(
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .fillMaxWidth(0.92f)
                                .height(10.dp)
                        )
                        com.example.ui.components.ShimmerBox(
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .fillMaxWidth(0.76f)
                                .height(10.dp)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            CinemaWaveIndicator(compact = true)
                            Text(
                                text = strings.analyzingSentiment,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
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

            if (comments.isNotEmpty() && aiState !is AiAnalysisUiState.Loading && aiState !is AiAnalysisUiState.Success) {
                FilledTonalButton(
                    onClick = onAnalyzeClick,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("series_consensus_tldr_btn")
                ) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isTurkish) "AI Özeti (TL;DR) Oluştur" else "Generate AI TL;DR",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }
    }
}

