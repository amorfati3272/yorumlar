package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.MoreVert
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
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
import com.example.ui.components.MediaAddActionMenu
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
    compareQueueIds: Set<String> = emptySet(),
    compareQueueCount: Int = 0,
    onToggleCompare: (MediaItemEntity) -> Unit = {},
    onOpenMediaByTitle: (String) -> Unit = {},
    onToggleFavorite: (AggregatedCommentEntity) -> Unit = {},
    onTranslateComment: (AggregatedCommentEntity) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    var query by rememberSaveable { mutableStateOf("") }
    var showSearchBar by rememberSaveable { mutableStateOf(false) }
    var selectedMedia by remember { mutableStateOf<MediaItemEntity?>(null) }
    var activeTab by rememberSaveable { mutableStateOf("MEDIA") }
    val searchFocusRequester = remember { FocusRequester() }
    val isSearchVisible = showSearchBar || query.isNotBlank()
    val savedComments = remember(allComments) { allComments.filter { it.isFavorite } }

    LaunchedEffect(showSearchBar, activeTab) {
        if (showSearchBar && activeTab == "MEDIA") {
            delay(80L)
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.libraryTitle,
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = strings.metadataSourcesLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = {
                        if (activeTab != "MEDIA") {
                            activeTab = "MEDIA"
                            showSearchBar = true
                        } else if (isSearchVisible) {
                            query = ""
                            onSearchMetadata("")
                            showSearchBar = false
                        } else {
                            showSearchBar = true
                        }
                    },
                    modifier = Modifier.testTag("library_search_toggle_btn")
                ) {
                    Icon(
                        imageVector = if (isSearchVisible && activeTab == "MEDIA") Icons.Outlined.Clear else Icons.Outlined.Search,
                        contentDescription = if (isSearchVisible && activeTab == "MEDIA") strings.cancel else strings.searchMetadataHint,
                        tint = if (isSearchVisible && activeTab == "MEDIA") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }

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
                        items(savedComments.distinctBy { it.id }, key = { it.id }) { comment ->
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

            AnimatedVisibility(
                visible = isSearchVisible,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column {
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
                            trailingIcon = {
                                if (query.isNotBlank()) {
                                    IconButton(
                                        onClick = {
                                            query = ""
                                            onSearchMetadata("")
                                        },
                                        modifier = Modifier.testTag("library_search_clear_btn")
                                    ) {
                                        Icon(Icons.Outlined.Clear, contentDescription = strings.cancel)
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { onSearchMetadata(query) }),
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(searchFocusRequester)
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
                }
            }

            // Search results strip from IMDb / TVMaze / iTunes / OMDb
            if (searchResults.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(230.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(searchResults.distinctBy { it.id }, key = { it.id }) { item ->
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
                    columns = GridCells.Adaptive(minSize = 112.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("library_media_grid")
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
                    items(trackedMedia.distinctBy { it.id }, key = { it.id }) { item ->
                        PosterMediaCard(
                            item = item,
                            isInCompare = item.id in compareQueueIds,
                            compareQueueCount = compareQueueCount,
                            onClick = { onOpenMedia(item) },
                            onToggleCompare = { onToggleCompare(item) },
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
                        items(episodes.reversed().distinctBy { it.id }, key = { it.id }) { ep ->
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


