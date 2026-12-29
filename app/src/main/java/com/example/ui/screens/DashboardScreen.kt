package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddLink
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.local.AggregatedCommentEntity
import com.example.data.local.SentimentSnapshotEntity
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppStrings
import com.example.ui.components.CommentCard
import com.example.ui.theme.SentimentNegative
import com.example.ui.theme.SentimentNeutral
import com.example.ui.theme.SentimentPositive
import com.example.ui.viewmodel.AiAnalysisUiState

@Composable
fun DashboardScreen(
    searchQuery: String,
    episodeQuery: String,
    comments: List<AggregatedCommentEntity>,
    latestSnapshot: SentimentSnapshotEntity?,
    aiState: AiAnalysisUiState,
    isScanning: Boolean,
    statusMessage: String?,
    currentLanguage: AppLanguage,
    onSearchQueryChange: (String) -> Unit,
    onEpisodeQueryChange: (String) -> Unit,
    onScanClick: () -> Unit,
    onCustomLinkClick: () -> Unit,
    onAnalyzeClick: (List<AggregatedCommentEntity>) -> Unit,
    onLanguageToggle: (AppLanguage) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    var selectedSentiment by remember { mutableStateOf("ALL") }
    var selectedPlatform by remember { mutableStateOf("ALL") }

    val availablePlatforms = remember(comments) {
        comments.map { it.sourceName }.distinct().sorted()
    }

    val filteredComments = remember(comments, searchQuery, selectedSentiment, selectedPlatform) {
        comments.filter { c ->
            val matchesSentiment = selectedSentiment == "ALL" || c.sentimentLabel == selectedSentiment
            val matchesPlatform = selectedPlatform == "ALL" || c.sourceName == selectedPlatform
            val matchesQuery = searchQuery.isBlank() ||
                c.mediaTitle.contains(searchQuery, ignoreCase = true) ||
                c.content.contains(searchQuery, ignoreCase = true)
            matchesSentiment && matchesPlatform && matchesQuery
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
            // Top Brand Header + TR/EN quick switch
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = strings.appName,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "${comments.size} ${strings.commentsFound}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = currentLanguage == AppLanguage.TR,
                            onClick = { onLanguageToggle(AppLanguage.TR) },
                            label = { Text("TR") },
                            modifier = Modifier.testTag("lang_chip_tr")
                        )
                        FilterChip(
                            selected = currentLanguage == AppLanguage.EN,
                            onClick = { onLanguageToggle(AppLanguage.EN) },
                            label = { Text("EN") },
                            modifier = Modifier.testTag("lang_chip_en")
                        )
                    }
                }
            }

            // Search + Episode + Custom Link card
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            placeholder = { Text(strings.searchPlaceholder) },
                            leadingIcon = {
                                Icon(Icons.Outlined.Search, contentDescription = null)
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { onScanClick() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dashboard_search_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = episodeQuery,
                                onValueChange = onEpisodeQueryChange,
                                placeholder = { Text(strings.episodeHint) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("dashboard_episode_input")
                            )

                            FilledTonalButton(
                                onClick = onCustomLinkClick,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .height(54.dp)
                                    .testTag("dashboard_custom_link_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AddLink,
                                    contentDescription = strings.customLink,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.customLink)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onScanClick,
                                enabled = !isScanning && searchQuery.isNotBlank(),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("dashboard_scan_button")
                            ) {
                                if (isScanning) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(strings.scanningStatus)
                                } else {
                                    Text(strings.scanComments)
                                }
                            }

                            if (filteredComments.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { onAnalyzeClick(filteredComments) },
                                    enabled = aiState !is AiAnalysisUiState.Loading,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("dashboard_analyze_ai_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AutoAwesome,
                                        contentDescription = strings.analyzeSentiment,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        if (aiState is AiAnalysisUiState.Loading) {
                                            "..."
                                        } else {
                                            strings.analyzeSentiment
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Status / Scan feedback banner
            if (!statusMessage.isNullOrBlank()) {
                item {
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
            }

            // AI Sentiment Loading / Error / Consensus Hero Card
            item {
                AnimatedVisibility(
                    visible = aiState is AiAnalysisUiState.Loading ||
                        aiState is AiAnalysisUiState.Error ||
                        latestSnapshot != null ||
                        filteredComments.isNotEmpty()
                ) {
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

                                // Sentiment stacked proportion bar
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
                                        latestSnapshot?.consensusSummary?.takeIf { it.isNotBlank() }?.let {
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
            if (comments.isNotEmpty()) {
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
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 40.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Forum,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(46.dp)
                            )
                            Text(
                                text = strings.noCommentsTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = strings.noCommentsDesc,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(filteredComments, key = { it.id }) { comment ->
                    CommentCard(comment = comment)
                }
            }
        }
    }
}
