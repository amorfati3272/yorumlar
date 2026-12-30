package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.outlined.CompareArrows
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
import com.example.ui.components.EditorialCycleTitle
import com.example.ui.components.EditorialIconActionButton
import com.example.ui.components.EditorialPullToRefreshBox
import com.example.ui.components.EditorialSegmentItem
import com.example.ui.components.EditorialSegmentedBar
import com.example.ui.components.EditorialStickyHeaderBar
import com.example.ui.components.EditorialTabBackdrop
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
    headerTitleOnRight: Boolean = true,
    onRefreshSavedComments: () -> Unit = onRefreshWeeklyDigest,
    isSyncingSavedComments: Boolean = false,
    onAutoTranslateBatch: ((List<AggregatedCommentEntity>) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    var query by rememberSaveable { mutableStateOf("") }
    var showSearchBar by rememberSaveable { mutableStateOf(false) }
    var selectedMedia by remember { mutableStateOf<MediaItemEntity?>(null) }
    var activeTab by rememberSaveable { mutableStateOf("MEDIA") }
    var compareSelectMode by rememberSaveable { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    val isSearchVisible = showSearchBar || query.isNotBlank()
    val savedComments = remember(allComments) { allComments.filter { it.isFavorite } }
    val isTrLocale = strings.navDiscover == "Keşfet"
    val savedBatchKey = remember(savedComments) {
        savedComments.take(16).joinToString(",") { it.id }
    }
    LaunchedEffect(savedBatchKey, isTrLocale, activeTab) {
        if (isTrLocale && activeTab == "SAVED" && savedComments.isNotEmpty()) {
            onAutoTranslateBatch?.invoke(savedComments)
        }
    }
    val mediaGridState = rememberLazyGridState()
    val savedListState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val showStickyHeader by remember {
        derivedStateOf {
            when (activeTab) {
                "MEDIA" -> mediaGridState.firstVisibleItemIndex > 0
                "SAVED_COMMENTS" -> savedListState.firstVisibleItemIndex > 0
                else -> false
            }
        }
    }

    BackHandler(enabled = compareSelectMode && activeTab == "MEDIA") {
        compareSelectMode = false
    }

    LaunchedEffect(showSearchBar, activeTab) {
        if (showSearchBar && activeTab == "MEDIA") {
            delay(80L)
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    EditorialTabBackdrop(modifier = modifier) {
        val isTr = strings.navDiscover == "Keşfet"
        val (libModifier, libMain) = when (activeTab) {
            "SAVED_COMMENTS" -> if (headerTitleOnRight) {
                if (isTr) "Favori" to "Yorumlar" else "Favorite" to "Comments"
            } else {
                if (isTr) "Favoriler" to "Kütüphane" else "Favorites" to "Library"
            }
            "STATS" -> if (headerTitleOnRight) {
                if (isTr) "İzleme" to "Özeti" else "Watch" to "Stats"
            } else {
                if (isTr) "Özet" to "Kütüphane" else "Stats" to "Library"
            }
            else -> if (headerTitleOnRight) {
                if (isTr) "Kayıtlı" to "Yapımlar" else "Saved" to "Titles"
            } else {
                if (isTr) "Yapımlar" to "Kütüphane" else "Titles" to "Library"
            }
        }
        val libCycleIndex = when (activeTab) {
            "SAVED_COMMENTS" -> 1
            "STATS" -> 2
            else -> 0
        }
        val onCycleLibrarySection: () -> Unit = {
            activeTab = when (activeTab) {
                "MEDIA" -> "SAVED_COMMENTS"
                "SAVED_COMMENTS" -> "STATS"
                else -> "MEDIA"
            }
        }
        val searchButton: @Composable () -> Unit = {
            EditorialIconActionButton(
                icon = if (isSearchVisible && activeTab == "MEDIA") Icons.Outlined.Clear else Icons.Outlined.Search,
                contentDescription = if (isSearchVisible && activeTab == "MEDIA") strings.cancel else strings.searchMetadataHint,
                isActive = isSearchVisible && activeTab == "MEDIA",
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
            )
        }
        val libraryRefreshing = when (activeTab) {
            "SAVED_COMMENTS" -> isRefreshingDigest || isSyncingSavedComments
            else -> isRefreshingDigest
        }
        val onLibraryPullRefresh: () -> Unit = {
            when (activeTab) {
                "SAVED_COMMENTS" -> onRefreshSavedComments()
                else -> onRefreshWeeklyDigest()
            }
        }
        EditorialPullToRefreshBox(
            isRefreshing = libraryRefreshing,
            onRefresh = onLibraryPullRefresh,
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxSize()
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp)
        ) {
            // Editorial Masthead (right-aligned by default, configurable in Settings)
            val titleBlock: @Composable (Modifier) -> Unit = { titleModifier ->
                EditorialCycleTitle(
                    modifierText = libModifier,
                    mainTitle = libMain,
                    alignRight = headerTitleOnRight,
                    cycleCount = 3,
                    activeCycleIndex = libCycleIndex,
                    cycleKey = activeTab,
                    switchContentDescription = if (isTr) "Bölüm değiştir" else "Switch section",
                    onClick = onCycleLibrarySection,
                    titleTestTag = "library_title_cycle_btn",
                    modifier = titleModifier
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (headerTitleOnRight) {
                    searchButton()
                    titleBlock(Modifier.weight(1f).padding(start = 10.dp))
                } else {
                    titleBlock(Modifier.weight(1f).padding(end = 10.dp))
                    searchButton()
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (activeTab == "STATS") {
                CinemaProfileStatsView(
                    trackedMedia = trackedMedia,
                    allComments = allComments,
                    preferences = preferences,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (activeTab == "SAVED_COMMENTS") {
                    if (savedComments.isEmpty()) {
                        LazyColumn(
                            state = savedListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 16.dp)
                        ) {
                            item {
                                CinemaEmptyStateCard(
                                    icon = Icons.Outlined.BookmarkBorder,
                                    title = strings.savedCommentsEmptyTitle,
                                    subtitle = strings.savedCommentsEmptyDesc,
                                    modifier = Modifier.testTag("library_saved_comments_empty")
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            state = savedListState,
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

            AnimatedVisibility(
                visible = compareSelectMode && trackedMedia.isNotEmpty(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .testTag("library_compare_select_bar")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CompareArrows,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (isTr) {
                                    "Karşılaştırma Seçimi ($compareQueueCount/5)"
                                } else {
                                    "Compare Selection ($compareQueueCount/5)"
                                },
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(
                            onClick = { compareSelectMode = false },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("library_compare_select_done_btn")
                        ) {
                            Text(
                                text = if (isTr) "Bitti" else "Done",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            if (trackedMedia.isEmpty()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    item {
                        CinemaEmptyStateCard(
                            icon = Icons.Outlined.Movie,
                            title = strings.libraryTitle,
                            subtitle = strings.librarySubtitle
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    state = mediaGridState,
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
                        val isInCompare = item.id in compareQueueIds
                        PosterMediaCard(
                            item = item,
                            isInCompare = isInCompare,
                            compareQueueCount = compareQueueCount,
                            isMultiSelectMode = compareSelectMode,
                            onClick = {
                                if (compareSelectMode) {
                                    onToggleCompare(item)
                                } else {
                                    onOpenMedia(item)
                                }
                            },
                            onLongClick = {
                                compareSelectMode = true
                                if (!isInCompare) {
                                    onToggleCompare(item)
                                }
                            },
                            onToggleCompare = { onToggleCompare(item) },
                            onDelete = { onRemoveMedia(item.id) }
                        )
                    }
                }
            }
            }
        }
        AnimatedVisibility(
            visible = showStickyHeader,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            EditorialStickyHeaderBar(
                modifierText = libModifier,
                mainTitle = libMain,
                alignRight = headerTitleOnRight,
                cycleKey = activeTab,
                onTitleClick = onCycleLibrarySection,
                switchContentDescription = if (isTr) "Bölüm değiştir" else "Switch section",
                titleTestTag = "library_sticky_title_btn",
                actions = {
                    EditorialIconActionButton(
                        icon = if (isSearchVisible && activeTab == "MEDIA") Icons.Outlined.Clear else Icons.Outlined.Search,
                        contentDescription = if (isSearchVisible && activeTab == "MEDIA") strings.cancel else strings.searchMetadataHint,
                        isActive = isSearchVisible && activeTab == "MEDIA",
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
                                coroutineScope.launch { mediaGridState.animateScrollToItem(0) }
                            }
                        }
                    )
                }
            )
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


