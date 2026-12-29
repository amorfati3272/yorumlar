package com.example.ui.components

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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import com.example.i18n.LocalAppStrings
import com.example.ui.theme.SentimentPositive
import com.example.ui.viewmodel.CompareUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompareTitlesCard(
    availableMedia: List<MediaItemEntity>,
    allComments: List<AggregatedCommentEntity>,
    compareState: CompareUiState,
    onCompare: (MediaItemEntity, MediaItemEntity) -> Unit,
    onClear: () -> Unit,
    onOpenMedia: (MediaItemEntity) -> Unit,
    initiallyExpanded: Boolean = false,
    embedded: Boolean = false,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val distinctMedia = remember(availableMedia) {
        val seen = LinkedHashMap<String, MediaItemEntity>()
        availableMedia.forEach { item ->
            val key = item.imdbId?.lowercase()?.takeIf { it.isNotBlank() }
                ?: "${item.title.trim().lowercase()}_${item.mediaType.lowercase()}"
            if (key !in seen && item.title.isNotBlank()) {
                seen[key] = item
            }
        }
        seen.values.toList()
    }

    var expanded by rememberSaveable(initiallyExpanded) { mutableStateOf(initiallyExpanded || embedded) }
    var selectedAId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedBId by rememberSaveable { mutableStateOf<String?>(null) }
    var pickerSlot by remember { mutableStateOf<Int?>(null) } // 1 or 2

    LaunchedEffect(compareState) {
        if (compareState !is CompareUiState.Idle) {
            expanded = true
        }
    }

    val selectedA = remember(selectedAId, distinctMedia) {
        distinctMedia.find { it.id == selectedAId }
    }
    val selectedB = remember(selectedBId, distinctMedia) {
        distinctMedia.find { it.id == selectedBId }
    }

    val isExpanded = if (embedded) true else expanded

    fun sentimentRatioFor(media: MediaItemEntity?): Pair<Int, Int>? {
        if (media == null) return null
        val candidates = listOf(media.title, media.originalTitle)
            .map { it.trim() }
            .filter { it.isNotBlank() }
        val matched = allComments.filter { c ->
            candidates.any { t ->
                c.mediaTitle.equals(t, ignoreCase = true) ||
                    c.mediaTitle.contains(t, ignoreCase = true) ||
                    t.contains(c.mediaTitle, ignoreCase = true)
            }
        }
        if (matched.isEmpty()) return null
        val posPct = ((matched.count { it.sentimentLabel == "POSITIVE" } * 100.0) / matched.size).toInt()
        return posPct to matched.size
    }

    val outerShape = if (embedded) RoundedCornerShape(14.dp) else RoundedCornerShape(22.dp)
    val outerColor = if (embedded) Color.Transparent else MaterialTheme.colorScheme.surfaceContainer
    val outerBorder = if (embedded) null else BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.32f))

    Surface(
        shape = outerShape,
        color = outerColor,
        border = outerBorder,
        modifier = modifier
            .fillMaxWidth()
            .testTag("compare_titles_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (embedded) Modifier
                    else Modifier.background(
                        Brush.linearGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f),
                                MaterialTheme.colorScheme.surfaceContainer
                            )
                        )
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(if (embedded) 2.dp else 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!embedded) {
                    // Header Row (tappable to expand/collapse)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { expanded = !expanded }
                            .testTag("compare_titles_toggle"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CompareArrows,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .padding(7.dp)
                                        .size(18.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = strings.compareTitle,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = strings.compareSubtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Icon(
                            imageVector = if (isExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = strings.compareTitle,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                AnimatedVisibility(visible = isExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Two Picker Slots with VS Badge
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CompareSlotCard(
                                item = selectedA,
                                placeholder = strings.comparePickFirst,
                                onClick = { pickerSlot = 1 },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("compare_slot_a")
                            )

                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    text = "VS",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                )
                            }

                            CompareSlotCard(
                                item = selectedB,
                                placeholder = strings.comparePickSecond,
                                onClick = { pickerSlot = 2 },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("compare_slot_b")
                            )
                        }

                        // Instant Metrics Strip when both are selected
                        if (selectedA != null && selectedB != null) {
                            val sentA = remember(selectedA, allComments) { sentimentRatioFor(selectedA) }
                            val sentB = remember(selectedB, allComments) { sentimentRatioFor(selectedB) }

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    // IMDb comparison row
                                    val ratingA = selectedA.rating
                                    val ratingB = selectedB.rating
                                    if (ratingA != null || ratingB != null) {
                                        CompareMetricBarRow(
                                            label = strings.compareRatingLabel,
                                            leftText = ratingA?.let { "★ %.1f".format(it) } ?: "—",
                                            rightText = ratingB?.let { "★ %.1f".format(it) } ?: "—",
                                            leftValue = (ratingA ?: 0.0).toFloat(),
                                            rightValue = (ratingB ?: 0.0).toFloat()
                                        )
                                    }

                                    // Sentiment comparison row if either has scanned reviews
                                    if (sentA != null || sentB != null) {
                                        CompareMetricBarRow(
                                            label = strings.compareSentimentLabel,
                                            leftText = sentA?.let { "${it.first}% (${it.second})" } ?: "—",
                                            rightText = sentB?.let { "${it.first}% (${it.second})" } ?: "—",
                                            leftValue = (sentA?.first ?: 0).toFloat(),
                                            rightValue = (sentB?.first ?: 0).toFloat()
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = { onCompare(selectedA, selectedB) },
                                    enabled = compareState !is CompareUiState.Loading && selectedA.id != selectedB.id,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("compare_titles_submit_btn")
                                ) {
                                    if (compareState is CompareUiState.Loading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(strings.compareLoading, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    } else {
                                        Icon(
                                            imageVector = Icons.Outlined.AutoAwesome,
                                            contentDescription = null,
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(strings.compareActionButton, maxLines = 1)
                                    }
                                }

                                IconButton(
                                    onClick = {
                                        selectedAId = null
                                        selectedBId = null
                                        onClear()
                                    },
                                    modifier = Modifier.testTag("compare_titles_reset_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Refresh,
                                        contentDescription = strings.compareReset
                                    )
                                }
                            }
                        }

                        // Comparison Result / Error
                        when (compareState) {
                            is CompareUiState.Error -> {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "${strings.aiErrorPrefix}${compareState.message}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }

                            is CompareUiState.Success -> {
                                val res = compareState.result
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("compare_verdict_card")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.AutoAwesome,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = strings.compareVerdictTitle,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                        }
                                        Text(
                                            text = res.summaryVerdict,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            CompareSideSummaryColumn(
                                                title = res.titleA,
                                                bestFor = res.bestForA,
                                                strengths = res.strengthsA,
                                                accent = MaterialTheme.colorScheme.primary,
                                                onClick = { selectedA?.let(onOpenMedia) },
                                                modifier = Modifier.weight(1f)
                                            )
                                            CompareSideSummaryColumn(
                                                title = res.titleB,
                                                bestFor = res.bestForB,
                                                strengths = res.strengthsB,
                                                accent = MaterialTheme.colorScheme.secondary,
                                                onClick = { selectedB?.let(onOpenMedia) },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }

                            else -> Unit
                        }
                    }
                }
            }
        }
    }

    // Searchable Title Picker ModalBottomSheet
    if (pickerSlot != null) {
        var sheetQuery by remember { mutableStateOf("") }
        val filteredChoices = remember(distinctMedia, sheetQuery, pickerSlot, selectedAId, selectedBId) {
            val otherId = if (pickerSlot == 1) selectedBId else selectedAId
            val q = sheetQuery.trim()
            distinctMedia.filter { item ->
                item.id != otherId && (
                    q.isBlank() ||
                        item.title.contains(q, ignoreCase = true) ||
                        item.originalTitle.contains(q, ignoreCase = true)
                    )
            }
        }
        ModalBottomSheet(
            onDismissRequest = { pickerSlot = null },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = strings.comparePickerTitle,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                OutlinedTextField(
                    value = sheetQuery,
                    onValueChange = { sheetQuery = it },
                    placeholder = { Text(strings.compareSearchPlaceholder) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (sheetQuery.isNotBlank()) {
                            IconButton(onClick = { sheetQuery = "" }) {
                                Icon(Icons.Outlined.Clear, contentDescription = strings.cancel)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("compare_picker_search")
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 12.dp)
                ) {
                    items(filteredChoices, key = { it.id }) { item ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    if (pickerSlot == 1) {
                                        selectedAId = item.id
                                    } else {
                                        selectedBId = item.id
                                    }
                                    onClear()
                                    pickerSlot = null
                                }
                                .testTag("compare_pick_${item.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (item.posterUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = item.posterUrl,
                                        contentDescription = item.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(width = 40.dp, height = 58.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(width = 40.dp, height = 58.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Outlined.Movie, contentDescription = null, modifier = Modifier.size(18.dp))
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = listOfNotNull(
                                        item.mediaType,
                                        item.year.takeIf { it.isNotBlank() },
                                        item.rating?.let { "★ %.1f".format(it) }
                                    ).joinToString(" • ")
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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

@Composable
private fun CompareSlotCard(
    item: MediaItemEntity?,
    placeholder: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            width = 1.dp,
            color = if (item != null) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .height(92.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        if (item == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = placeholder,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (item.posterUrl.isNotBlank()) {
                    AsyncImage(
                        model = item.posterUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxHeight()
                            .aspectRatio(2f / 3f)
                            .clip(RoundedCornerShape(8.dp))
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    item.rating?.let { r ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Star,
                                contentDescription = null,
                                tint = Color(0xFFFFC25C),
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "%.1f".format(r),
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

@Composable
private fun CompareMetricBarRow(
    label: String,
    leftText: String,
    rightText: String,
    leftValue: Float,
    rightValue: Float
) {
    val total = (leftValue + rightValue).coerceAtLeast(0.01f)
    val leftFraction = (leftValue / total).coerceIn(0.15f, 0.85f)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = leftText,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = rightText,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.secondary
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(leftFraction)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.primary)
            )
            Box(
                modifier = Modifier
                    .weight(1f - leftFraction)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.secondary)
            )
        }
    }
}

@Composable
private fun CompareSideSummaryColumn(
    title: String,
    bestFor: String,
    strengths: List<String>,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (bestFor.isNotBlank()) {
                Text(
                    text = "${strings.compareBestForPrefix} $bestFor",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            strengths.forEach { s ->
                Text(
                    text = "• $s",
                    style = MaterialTheme.typography.labelSmall,
                    color = SentimentPositive
                )
            }
        }
    }
}
