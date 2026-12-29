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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.AggregatedCommentEntity
import com.example.data.local.MediaItemEntity
import com.example.data.local.UserPreferences
import com.example.data.network.AiringTodayItem
import com.example.data.network.EpisodeInfo
import com.example.i18n.LocalAppStrings
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.style.TextAlign
import com.example.ui.components.CinemaEmptyStateCard
import com.example.ui.components.CinemaProfileStatsView
import com.example.ui.components.CommentCard
import com.example.ui.components.PosterAsyncImage
import com.example.ui.theme.SentimentNegative
import com.example.ui.theme.SentimentNeutral
import com.example.ui.theme.SentimentPositive

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    trackedMedia: List<MediaItemEntity>,
    allComments: List<AggregatedCommentEntity>,
    airingToday: List<AiringTodayItem>,
    isRefreshingDigest: Boolean,
    searchResults: List<MediaItemEntity>,
    isSearching: Boolean,
    episodes: List<EpisodeInfo>,
    onSearchMetadata: (String) -> Unit,
    onSaveMedia: (MediaItemEntity) -> Unit,
    onRemoveMedia: (String) -> Unit,
    onLoadEpisodes: (MediaItemEntity) -> Unit,
    onOpenMedia: (MediaItemEntity) -> Unit,
    onRefreshWeeklyDigest: () -> Unit,
    onScanCommentsForMedia: (title: String, episode: String, imdbId: String?) -> Unit,
    preferences: UserPreferences = UserPreferences(),
    translatingCommentIds: Set<String> = emptySet(),
    onOpenMediaByTitle: (String) -> Unit = {},
    onToggleFavorite: (AggregatedCommentEntity) -> Unit = {},
    onTranslateComment: (AggregatedCommentEntity) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    var query by remember { mutableStateOf("") }
    var selectedMedia by remember { mutableStateOf<MediaItemEntity?>(null) }
    var activeTab by rememberSaveable { mutableStateOf("MEDIA") }
    val savedComments = remember(allComments) { allComments.filter { it.isFavorite } }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Text(
                text = strings.libraryTitle,
                style = MaterialTheme.typography.headlineMedium
            )
            Text(
                text = strings.metadataSourcesLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Library Tab Switcher: Dizi & Filmler / Kayıtlı Yorumlar
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val isMediaTab = activeTab == "MEDIA"
                    Surface(
                        onClick = { activeTab = "MEDIA" },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isMediaTab) MaterialTheme.colorScheme.primary else Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("library_tab_media")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 6.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Movie,
                                contentDescription = null,
                                tint = if (isMediaTab) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${strings.libraryTabMedia} (${trackedMedia.size})",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isMediaTab) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    val isSavedTab = activeTab == "SAVED_COMMENTS"
                    Surface(
                        onClick = { activeTab = "SAVED_COMMENTS" },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSavedTab) MaterialTheme.colorScheme.primary else Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("library_tab_saved_comments")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 6.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isSavedTab) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                contentDescription = null,
                                tint = if (isSavedTab) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${strings.libraryTabSavedComments} (${savedComments.size})",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isSavedTab) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    val isStatsTab = activeTab == "STATS"
                    Surface(
                        onClick = { activeTab = "STATS" },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isStatsTab) MaterialTheme.colorScheme.primary else Color.Transparent,
                        modifier = Modifier
                            .weight(0.85f)
                            .height(48.dp)
                            .testTag("library_tab_stats")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 6.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.BarChart,
                                contentDescription = null,
                                tint = if (isStatsTab) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = strings.libraryTabStats,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isStatsTab) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (activeTab == "STATS") {
                CinemaProfileStatsView(
                    trackedMedia = trackedMedia,
                    allComments = allComments,
                    preferences = preferences
                )
            } else if (activeTab == "SAVED_COMMENTS") {
                if (savedComments.isEmpty()) {
                    CinemaEmptyStateCard(
                        icon = Icons.Outlined.BookmarkBorder,
                        title = strings.savedCommentsEmptyTitle,
                        subtitle = strings.savedCommentsEmptyDesc,
                        modifier = Modifier.testTag("library_saved_comments_empty")
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("library_saved_comments_list")
                    ) {
                        items(savedComments, key = { it.id }) { comment ->
                            CommentCard(
                                comment = comment,
                                hideMediaTitleInitially = false,
                                isTranslating = comment.id in translatingCommentIds,
                                onOpenMediaTitle = onOpenMediaByTitle,
                                onToggleFavorite = onToggleFavorite,
                                onTranslateComment = onTranslateComment
                            )
                        }
                    }
                }
            } else {

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(strings.searchMetadataHint) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearchMetadata(query) }),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("library_metadata_search_input")
                )
                Button(
                    onClick = { onSearchMetadata(query) },
                    enabled = query.isNotBlank() && !isSearching,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("library_metadata_search_btn")
                ) {
                    if (isSearching) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(Icons.Outlined.Search, contentDescription = strings.addMedia)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Search results strip from IMDb / TVMaze / iTunes / OMDb
            if (searchResults.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(230.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(searchResults, key = { it.id }) { item ->
                        MetadataSearchResultRow(
                            item = item,
                            onAdd = {
                                onSaveMedia(item)
                                query = ""
                                onSearchMetadata("")
                            },
                            onOpen = {
                                onSaveMedia(item)
                                onOpenMedia(item)
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (trackedMedia.isEmpty()) {
                CinemaEmptyStateCard(
                    icon = Icons.Outlined.Movie,
                    title = strings.libraryTitle,
                    subtitle = strings.librarySubtitle
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 158.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        WeeklyWatchDigestCard(
                            trackedMedia = trackedMedia,
                            allComments = allComments,
                            airingToday = airingToday,
                            isRefreshing = isRefreshingDigest,
                            onRefresh = onRefreshWeeklyDigest
                        )
                    }
                    items(trackedMedia, key = { it.id }) { item ->
                        PosterMediaCard(
                            item = item,
                            onClick = { onOpenMedia(item) },
                            onDelete = { onRemoveMedia(item.id) }
                        )
                    }
                }
            }
            }
        }
    }

    // Detail & Episode Picker Bottom Sheet
    selectedMedia?.let { media ->
        ModalBottomSheet(
            onDismissRequest = { selectedMedia = null },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    if (media.posterUrl.isNotBlank()) {
                        AsyncImage(
                            model = media.posterUrl,
                            contentDescription = media.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(86.dp)
                                .aspectRatio(2f / 3f)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(text = media.title, style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "${media.mediaType} • ${media.year} • ${media.genresCsv}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val externalBadges = buildList {
                            media.imdbId?.let { add("IMDb: $it") }
                            media.tvdbId?.let { add("TVDB: $it") }
                            media.traktSlug?.let { add("Trakt: $it") }
                        }.joinToString(" • ")
                        if (externalBadges.isNotBlank()) {
                            Text(
                                text = externalBadges,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (media.summary.isNotBlank()) {
                            Text(
                                text = media.summary,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        onScanCommentsForMedia(media.title, media.lastEpisodeLabel.orEmpty(), media.imdbId)
                        selectedMedia = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("${strings.trackEpisodes} (${media.lastEpisodeLabel ?: strings.allEpisodes})")
                }

                if (episodes.isNotEmpty()) {
                    Text(
                        text = strings.episodesLabel,
                        style = MaterialTheme.typography.titleSmall
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(episodes.reversed(), key = { it.id }) { ep ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onScanCommentsForMedia(media.title, ep.code, media.imdbId)
                                        selectedMedia = null
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${ep.code} — ${ep.name}",
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = FontWeight.Medium
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (ep.airdate.isNotBlank()) {
                                            Text(
                                                text = ep.airdate,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Text(
                                        text = strings.viewComments,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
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
private fun MetadataSearchResultRow(
    item: MediaItemEntity,
    onAdd: () -> Unit,
    onOpen: () -> Unit
) {
    val strings = LocalAppStrings.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onOpen)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (item.posterUrl.isNotBlank()) {
                AsyncImage(
                    model = item.posterUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 48.dp, height = 68.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(width = 48.dp, height = 68.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.Movie, contentDescription = null)
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.mediaType} • ${item.year} ${item.imdbId?.let { "• $it" } ?: ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            FilledTonalButton(onClick = onOpen) {
                Text(strings.openSeriesPage, maxLines = 1)
            }
            IconButton(onClick = onAdd) {
                Icon(Icons.Outlined.Add, contentDescription = strings.addMedia)
            }
        }
    }
}

@Composable
private fun PosterMediaCard(
    item: MediaItemEntity,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("media_card_${item.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                PosterAsyncImage(
                    url = item.posterUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                // Gradient overlay at bottom
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                            )
                        )
                )

                // Rating pill
                item.rating?.let { rating ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Black.copy(alpha = 0.72f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Star,
                                contentDescription = null,
                                tint = Color(0xFFFFC25C),
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "%.1f".format(rating),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.align(Alignment.TopEnd)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Remove",
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.mediaType}${if (item.year.isNotBlank()) " • ${item.year}" else ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun WeeklyWatchDigestCard(
    trackedMedia: List<MediaItemEntity>,
    allComments: List<AggregatedCommentEntity>,
    airingToday: List<AiringTodayItem>,
    isRefreshing: Boolean,
    onRefresh: () -> Unit
) {
    val strings = LocalAppStrings.current
    val trackedTitles = remember(trackedMedia) {
        trackedMedia.flatMap { listOf(it.title, it.originalTitle) }
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() }
            .toSet()
    }
    val trackedImdbIds = remember(trackedMedia) {
        trackedMedia.mapNotNull { it.imdbId?.lowercase() }.toSet()
    }

    val trackedAiringToday = remember(airingToday, trackedTitles, trackedImdbIds) {
        airingToday.filter { ep ->
            (ep.imdbId != null && ep.imdbId.lowercase() in trackedImdbIds) ||
                ep.showTitle.trim().lowercase() in trackedTitles
        }
    }

    val trackedComments = remember(allComments, trackedTitles) {
        allComments.filter { c ->
            val mt = c.mediaTitle.trim().lowercase()
            mt in trackedTitles || trackedTitles.any { t -> mt.contains(t) || t.contains(mt) }
        }
    }

    val posCount = trackedComments.count { it.sentimentLabel == "POSITIVE" }
    val neuCount = trackedComments.count { it.sentimentLabel == "NEUTRAL" }
    val negCount = trackedComments.count { it.sentimentLabel == "NEGATIVE" }
    val totalSentiment = (posCount + neuCount + negCount).coerceAtLeast(1)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("library_weekly_digest_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.28f),
                            MaterialTheme.colorScheme.surfaceContainer
                        )
                    )
                )
                .padding(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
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
                                text = strings.weeklyDigestTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "${trackedMedia.size} ${strings.trackedBadge} • ${trackedComments.size} ${strings.commentsFound}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    FilledTonalButton(
                        onClick = onRefresh,
                        enabled = !isRefreshing,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("library_digest_refresh_btn")
                    ) {
                        if (isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = strings.weeklyDigestScanNow,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.weeklyDigestScanNow, maxLines = 1)
                    }
                }

                if (trackedAiringToday.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(trackedAiringToday, key = { it.id }) { ep ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CalendarToday,
                                        contentDescription = strings.weeklyDigestAiringToday,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "${ep.showTitle} • ${ep.episodeCode}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                if (trackedComments.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = strings.weeklyDigestSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${posCount}+ • ${neuCount}~ • ${negCount}-",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        ) {
                            if (posCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .weight(posCount.toFloat() / totalSentiment)
                                        .fillMaxHeight()
                                        .background(SentimentPositive)
                                )
                            }
                            if (neuCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .weight(neuCount.toFloat() / totalSentiment)
                                        .fillMaxHeight()
                                        .background(SentimentNeutral)
                                )
                            }
                            if (negCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .weight(negCount.toFloat() / totalSentiment)
                                        .fillMaxHeight()
                                        .background(SentimentNegative)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

