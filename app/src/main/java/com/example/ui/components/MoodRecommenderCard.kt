package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.ai.MoodRecommendation
import com.example.data.local.MediaItemEntity
import com.example.i18n.LocalAppStrings
import com.example.ui.viewmodel.MoodRecUiState

private data class MoodChipOption(
    val key: String,
    val label: String,
    val promptContext: String
)

@Composable
fun MoodRecommenderCard(
    moodState: MoodRecUiState,
    knownMedia: List<MediaItemEntity>,
    onSelectMood: (moodKey: String, moodPromptLabel: String) -> Unit,
    onOpenMediaByTitle: (String) -> Unit,
    embedded: Boolean = false,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current

    val moods = listOf(
        MoodChipOption("COMEDY", strings.moodLightComedy, "Lighthearted feel-good comedy, funny, uplifting, easy watch (Kafamı dağıtacak eğlenceli komedi)"),
        MoodChipOption("TWIST", strings.moodPlotTwist, "Shocking plot twist, suspenseful thriller or mystery that keeps viewers guessing (Sonunda şok eden ters köşe gerilim/gizem)"),
        MoodChipOption("DRAMA", strings.moodDeepDrama, "Deep emotional drama, character-driven masterpiece with powerful performances (Derin ve duygusal dram)"),
        MoodChipOption("ACTION", strings.moodFastAction, "Fast-paced thrilling action, crime, high adrenaline (Tempolu aksiyon ve suç)"),
        MoodChipOption("SCIFI", strings.moodMindBending, "Mind-bending sci-fi, psychological puzzle, thought-provoking concepts (Beyin yakan bilim kurgu)"),
        MoodChipOption("TURKISH", strings.moodTurkishClassics, "Acclaimed Turkish TV series or Turkish cinema classics loved by Turkish audiences (Yerli efsane Türk dizileri ve filmleri)")
    )

    val activeMoodKey = when (moodState) {
        is MoodRecUiState.Loading -> moodState.moodKey
        is MoodRecUiState.Success -> moodState.moodKey
        is MoodRecUiState.Error -> moodState.moodKey
        MoodRecUiState.Idle -> null
    }

    val posterLookup = remember(knownMedia) {
        val map = HashMap<String, String>()
        knownMedia.forEach { m ->
            if (m.posterUrl.isNotBlank()) {
                map[m.title.trim().lowercase()] = m.posterUrl
                if (m.originalTitle.isNotBlank()) {
                    map[m.originalTitle.trim().lowercase()] = m.posterUrl
                }
            }
        }
        map
    }

    Surface(
        shape = RoundedCornerShape(if (embedded) 14.dp else 22.dp),
        color = if (embedded) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.surfaceContainer,
        border = if (embedded) null else BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("discover_mood_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (embedded) Modifier.padding(vertical = 2.dp)
                    else Modifier
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                                    MaterialTheme.colorScheme.surfaceContainer
                                )
                            )
                        )
                        .padding(vertical = 14.dp)
                )
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!embedded || moodState is MoodRecUiState.Success) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = if (embedded) 2.dp else 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            if (!embedded) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = strings.moodTitle,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            Text(
                                text = strings.moodSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2
                            )
                        }

                        if (moodState is MoodRecUiState.Success) {
                            val activeMood = moods.find { it.key == moodState.moodKey }
                            if (activeMood != null) {
                                TextButton(
                                    onClick = { onSelectMood(activeMood.key, activeMood.promptContext) },
                                    modifier = Modifier.testTag("mood_refresh_picks_btn")
                                ) {
                                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(strings.moodTryAgain, maxLines = 1)
                                }
                            }
                        }
                    }
                }

                // Mood Selection Chips
                LazyRow(
                    contentPadding = PaddingValues(horizontal = if (embedded) 2.dp else 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(moods, key = { it.key }) { mood ->
                        val selected = activeMoodKey == mood.key
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectMood(mood.key, mood.promptContext) },
                            label = {
                                Text(
                                    text = mood.label,
                                    maxLines = 1,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ),
                            modifier = Modifier.testTag("mood_chip_${mood.key}")
                        )
                    }
                }

                when (moodState) {
                    is MoodRecUiState.Loading -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(
                                text = strings.moodLoading,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    is MoodRecUiState.Error -> {
                        Text(
                            text = moodState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 14.dp)
                        )
                    }

                    is MoodRecUiState.Success -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            moodState.items.forEachIndexed { idx, rec ->
                                MoodPickRow(
                                    rec = rec,
                                    posterUrl = posterLookup[rec.title.trim().lowercase()].orEmpty(),
                                    onClick = { onOpenMediaByTitle(rec.title) },
                                    modifier = Modifier.testTag("mood_pick_$idx")
                                )
                            }
                        }
                    }

                    MoodRecUiState.Idle -> {}
                }
            }
        }
    }
}

@Composable
private fun MoodPickRow(
    rec: MoodRecommendation,
    posterUrl: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.size(width = 46.dp, height = 66.dp)
            ) {
                if (posterUrl.isNotBlank()) {
                    AsyncImage(
                        model = posterUrl,
                        contentDescription = rec.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (rec.mediaType.equals("MOVIE", true)) Icons.Outlined.Movie else Icons.Outlined.Tv,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = rec.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = rec.reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (rec.viewerQuoteHighlight.isNotBlank()) {
                    Text(
                        text = "\"${rec.viewerQuoteHighlight}\"",
                        style = MaterialTheme.typography.labelSmall.copy(fontStyle = FontStyle.Italic),
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
