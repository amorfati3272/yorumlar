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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ai.MoodRecommendation
import com.example.data.local.MediaItemEntity
import com.example.i18n.LocalAppStrings
import com.example.ui.viewmodel.MoodRecUiState

private data class MoodChipOption(
    val key: String,
    val label: String,
    val promptContext: String
)

private fun MoodRecommendation.toMediaItemEntity(matched: MediaItemEntity?): MediaItemEntity {
    if (matched != null) return matched
    val cleanId = imdbId?.takeIf { it.isNotBlank() }
        ?: "mood_${mediaType.lowercase()}_${title.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_")}"
    return MediaItemEntity(
        id = cleanId,
        title = title,
        originalTitle = title,
        mediaType = if (mediaType.equals("MOVIE", ignoreCase = true)) "MOVIE" else "TV",
        year = year,
        posterUrl = posterUrl,
        imdbId = imdbId,
        rating = rating,
        genresCsv = genresCsv,
        summary = summary.ifBlank { reason }
    )
}

@Composable
fun MoodRecommenderCard(
    moodState: MoodRecUiState,
    knownMedia: List<MediaItemEntity>,
    onSelectMood: (
        moodKey: String,
        moodPromptLabel: String,
        formatFilter: String,
        lengthFilter: String,
        excludeLibrary: Boolean,
        customQuery: String
    ) -> Unit,
    onOpenMediaByTitle: (String) -> Unit,
    trackedIds: Set<String> = emptySet(),
    compareQueueIds: Set<String> = emptySet(),
    onAddToLibrary: (MediaItemEntity) -> Unit = {},
    onToggleCompare: (MediaItemEntity) -> Unit = {},
    embedded: Boolean = false,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val isTr = strings.navDiscover == "Keşfet"

    var selectedFormat by rememberSaveable { mutableStateOf("ALL") } // ALL, TV, MOVIE
    var selectedLength by rememberSaveable { mutableStateOf("ANY") } // ANY, SHORT, MINI, LONG
    var excludeLibrary by rememberSaveable { mutableStateOf(false) }
    var customQuery by rememberSaveable { mutableStateOf("") }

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

    val mediaByTitle = remember(knownMedia) {
        val map = HashMap<String, MediaItemEntity>()
        knownMedia.forEach { m ->
            val k1 = m.title.trim().lowercase()
            val k2 = m.originalTitle.trim().lowercase()
            if (k1.isNotBlank() && (k1 !in map || map[k1]?.posterUrl.isNullOrBlank())) map[k1] = m
            if (k2.isNotBlank() && (k2 !in map || map[k2]?.posterUrl.isNullOrBlank())) map[k2] = m
        }
        map
    }

    val triggerMood: (String, String, String) -> Unit = { key, label, custom ->
        onSelectMood(key, label, selectedFormat, selectedLength, excludeLibrary, custom)
    }

    Surface(
        shape = RoundedCornerShape(if (embedded) 14.dp else 22.dp),
        color = if (embedded) Color.Transparent else MaterialTheme.colorScheme.surfaceContainer,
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
                            val refreshLabel = when {
                                activeMood != null -> activeMood.promptContext
                                moodState.moodKey == "SURPRISE" -> "Surprise eclectic acclaimed hidden gems and crowd favorites matching user taste"
                                else -> customQuery.ifBlank { "Curated viewer favorites" }
                            }
                            TextButton(
                                onClick = { triggerMood(moodState.moodKey, refreshLabel, customQuery) },
                                modifier = Modifier.testTag("mood_refresh_picks_btn")
                            ) {
                                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.moodTryAgain, maxLines = 1)
                            }
                        }
                    }
                }

                // Format, Length & "Not in Library" Filters
                LazyRow(
                    contentPadding = PaddingValues(horizontal = if (embedded) 2.dp else 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mood_filters_row")
                ) {
                    val formatOptions = listOf(
                        "ALL" to (if (isTr) "Tümü" else "All"),
                        "TV" to (if (isTr) "Dizi" else "Series"),
                        "MOVIE" to (if (isTr) "Film" else "Movies")
                    )
                    items(formatOptions) { (key, label) ->
                        val selected = selectedFormat == key
                        FilterChip(
                            selected = selected,
                            onClick = { selectedFormat = key },
                            label = { Text(label, maxLines = 1) },
                            shape = RoundedCornerShape(50),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            modifier = Modifier.testTag("mood_format_$key")
                        )
                    }

                    val lengthOptions = listOf(
                        "SHORT" to (if (isTr) "< 2 sa Film" else "< 2h Watch"),
                        "MINI" to (if (isTr) "Mini Dizi" else "Mini-Series"),
                        "LONG" to (if (isTr) "Uzun Soluklu" else "Long Binge")
                    )
                    items(lengthOptions) { (key, label) ->
                        val selected = selectedLength == key
                        FilterChip(
                            selected = selected,
                            onClick = { selectedLength = if (selected) "ANY" else key },
                            label = { Text(label, maxLines = 1) },
                            shape = RoundedCornerShape(50),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            modifier = Modifier.testTag("mood_length_$key")
                        )
                    }

                    item {
                        FilterChip(
                            selected = excludeLibrary,
                            onClick = { excludeLibrary = !excludeLibrary },
                            label = {
                                Text(
                                    text = if (isTr) "Kütüphanede Olmayanlar" else "Not in Library",
                                    maxLines = 1
                                )
                            },
                            shape = RoundedCornerShape(50),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            modifier = Modifier.testTag("mood_exclude_library_chip")
                        )
                    }
                }

                // Custom Craving Prompt Input
                OutlinedTextField(
                    value = customQuery,
                    onValueChange = { customQuery = it },
                    placeholder = {
                        Text(
                            text = if (isTr) "İstediğin havayı yaz… (ör. korkusuz gizem)" else "Describe your vibe… (e.g. twisty mystery)",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall
                        )
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val q = customQuery.trim()
                                if (q.isNotBlank()) {
                                    triggerMood("CUSTOM", q, q)
                                }
                            },
                            enabled = customQuery.isNotBlank() && moodState !is MoodRecUiState.Loading,
                            modifier = Modifier.testTag("mood_custom_submit_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Send,
                                contentDescription = if (isTr) "Öneri iste" else "Get picks",
                                tint = if (customQuery.isNotBlank()) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f),
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            val q = customQuery.trim()
                            if (q.isNotBlank()) triggerMood("CUSTOM", q, q)
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (embedded) 2.dp else 14.dp)
                        .testTag("mood_custom_query_input")
                )

                // Mood Selection + 1-Tap Surprise Me Chips
                LazyRow(
                    contentPadding = PaddingValues(horizontal = if (embedded) 2.dp else 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item {
                        val isSurprise = activeMoodKey == "SURPRISE"
                        FilterChip(
                            selected = isSurprise,
                            onClick = {
                                triggerMood(
                                    "SURPRISE",
                                    "Surprise eclectic hidden gem or critically acclaimed crowd-pleaser blending viewer favorites",
                                    customQuery
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Casino,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = if (isTr) "Beni Şaşırt" else "Surprise Me",
                                    maxLines = 1,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier.testTag("mood_surprise_btn")
                        )
                    }
                    items(moods, key = { it.key }) { mood ->
                        val selected = activeMoodKey == mood.key
                        FilterChip(
                            selected = selected,
                            onClick = { triggerMood(mood.key, mood.promptContext, customQuery) },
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
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = if (embedded) 2.dp else 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = strings.moodLoading,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            repeat(3) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        ShimmerBox(
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.size(width = 50.dp, height = 74.dp)
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(7.dp)
                                        ) {
                                            ShimmerBox(
                                                shape = RoundedCornerShape(6.dp),
                                                modifier = Modifier.fillMaxWidth(0.55f).height(14.dp)
                                            )
                                            ShimmerBox(
                                                shape = RoundedCornerShape(6.dp),
                                                modifier = Modifier.fillMaxWidth(0.9f).height(11.dp)
                                            )
                                            ShimmerBox(
                                                shape = RoundedCornerShape(6.dp),
                                                modifier = Modifier.fillMaxWidth(0.7f).height(10.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    is MoodRecUiState.Error -> {
                        Text(
                            text = moodState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = if (embedded) 2.dp else 14.dp)
                        )
                    }

                    is MoodRecUiState.Success -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = if (embedded) 2.dp else 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            moodState.items.forEachIndexed { idx, rec ->
                                val matchedMedia = mediaByTitle[rec.title.trim().lowercase()]
                                val mediaItem = rec.toMediaItemEntity(matchedMedia)
                                val isTracked = mediaItem.id in trackedIds || matchedMedia?.id in trackedIds
                                val isInCompare = mediaItem.id in compareQueueIds || matchedMedia?.id in compareQueueIds
                                MoodPickRow(
                                    rec = rec,
                                    resolvedPoster = rec.posterUrl.ifBlank { matchedMedia?.posterUrl.orEmpty() },
                                    resolvedYear = rec.year.ifBlank { matchedMedia?.year.orEmpty() },
                                    resolvedRating = rec.rating ?: matchedMedia?.rating,
                                    isTracked = isTracked,
                                    isInCompare = isInCompare,
                                    onOpen = { onOpenMediaByTitle(rec.title) },
                                    onAddToLibrary = { onAddToLibrary(mediaItem) },
                                    onToggleCompare = { onToggleCompare(mediaItem) },
                                    modifier = Modifier.testTag("mood_pick_$idx"),
                                    addTestTag = "mood_pick_add_$idx",
                                    compareTestTag = "mood_pick_compare_$idx"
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
    resolvedPoster: String,
    resolvedYear: String,
    resolvedRating: Double?,
    isTracked: Boolean,
    isInCompare: Boolean,
    onOpen: () -> Unit,
    onAddToLibrary: () -> Unit,
    onToggleCompare: () -> Unit,
    addTestTag: String,
    compareTestTag: String,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onOpen)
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
                modifier = Modifier.size(width = 50.dp, height = 74.dp)
            ) {
                PosterAsyncImage(
                    url = resolvedPoster,
                    contentDescription = rec.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = rec.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    resolvedRating?.let { rating ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Star,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(11.dp)
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Text(
                                    text = "%.1f".format(rating),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                }
                val metaText = listOfNotNull(
                    rec.mediaType,
                    resolvedYear.takeIf { it.isNotBlank() }
                ).joinToString(" • ")
                if (metaText.isNotBlank()) {
                    Text(
                        text = metaText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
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

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                IconButton(
                    onClick = onAddToLibrary,
                    modifier = Modifier.testTag(addTestTag)
                ) {
                    Icon(
                        imageVector = if (isTracked) Icons.Outlined.Check else Icons.Outlined.Add,
                        contentDescription = if (isTracked) strings.discoverAdded else strings.addMedia,
                        tint = if (isTracked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onToggleCompare,
                    modifier = Modifier.testTag(compareTestTag)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CompareArrows,
                        contentDescription = strings.compareActionButton,
                        tint = if (isInCompare) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
