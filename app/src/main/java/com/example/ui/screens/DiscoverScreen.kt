package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.DiscoverProvider
import com.example.data.local.MediaItemEntity
import com.example.data.network.AiringTodayItem
import com.example.data.network.DiscoverCatalog
import com.example.data.network.DiscoverRow
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppStrings
import com.example.ui.components.CinemaEmptyStateCard
import com.example.ui.components.CinemaWaveIndicator
import com.example.ui.components.DecisionAssistantCard
import com.example.ui.components.DiscoverLoadingSkeleton
import com.example.ui.components.EditorialChip
import com.example.ui.components.EditorialCycleTitle
import com.example.ui.components.EditorialHeaderHintPill
import com.example.ui.components.EditorialIconActionButton
import com.example.ui.components.EditorialPullToRefreshBox
import com.example.ui.components.EditorialStickyHeaderBar
import com.example.ui.components.EditorialTabBackdrop
import com.example.ui.viewmodel.MoodRecUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal data class DiscoverGenreFilter(
    val key: String,
    val labelTr: String,
    val labelEn: String,
    val matchTokens: List<String>
)

internal val discoverGenreFilters = listOf(
    DiscoverGenreFilter("Drama", "Dram", "Drama", listOf("drama", "dram")),
    DiscoverGenreFilter("Action", "Aksiyon", "Action", listOf("action", "aksiyon")),
    DiscoverGenreFilter("Sci-Fi", "Bilim Kurgu", "Sci-Fi", listOf("sci", "bilim", "science")),
    DiscoverGenreFilter("Thriller", "Gerilim", "Thriller", listOf("thriller", "gerilim")),
    DiscoverGenreFilter("Crime", "Suç", "Crime", listOf("crime", "suç", "suc")),
    DiscoverGenreFilter("Comedy", "Komedi", "Comedy", listOf("comedy", "komedi")),
    DiscoverGenreFilter("Horror", "Korku", "Horror", listOf("horror", "korku")),
    DiscoverGenreFilter("Romance", "Romantik", "Romance", listOf("romance", "romantik")),
    DiscoverGenreFilter("Fantasy", "Fantastik", "Fantasy", listOf("fantasy", "fantastik")),
    DiscoverGenreFilter("Mystery", "Gizem", "Mystery", listOf("mystery", "gizem")),
    DiscoverGenreFilter("Animation", "Animasyon", "Animation", listOf("animation", "animasyon", "anime")),
    DiscoverGenreFilter("Adventure", "Macera", "Adventure", listOf("adventure", "macera")),
    DiscoverGenreFilter("Documentary", "Belgesel", "Documentary", listOf("documentary", "belgesel")),
    DiscoverGenreFilter("History", "Tarih", "History", listOf("history", "tarih", "biography", "biyografi"))
)

private val EXTRA_GENRE_TR_LABELS = mapOf(
    "family" to "Aile",
    "war" to "Savaş",
    "western" to "Western",
    "music" to "Müzik",
    "musical" to "Müzikal",
    "sport" to "Spor",
    "biography" to "Biyografi",
    "reality" to "Reality",
    "talk-show" to "Talk Show",
    "news" to "Haber",
    "short" to "Kısa Film"
)

internal fun resolveDiscoverGenreKey(rawGenre: String): String {
    val clean = rawGenre.trim()
    if (clean.isBlank()) return "ALL"
    val lower = clean.lowercase()
    val exact = discoverGenreFilters.find {
        it.key.equals(clean, ignoreCase = true) ||
            it.labelTr.equals(clean, ignoreCase = true) ||
            it.labelEn.equals(clean, ignoreCase = true)
    }
    if (exact != null) return exact.key
    val tokenMatch = discoverGenreFilters.find { filter ->
        filter.matchTokens.any { token -> lower.contains(token) }
    }
    return tokenMatch?.key ?: clean
}

internal fun localizeGenreLabel(rawGenre: String, isTr: Boolean): String {
    val clean = rawGenre.trim()
    if (clean.isBlank()) return ""
    val lower = clean.lowercase()
    val preset = discoverGenreFilters.find {
        it.key.equals(clean, ignoreCase = true) ||
            it.labelTr.equals(clean, ignoreCase = true) ||
            it.labelEn.equals(clean, ignoreCase = true) ||
            it.matchTokens.any { token -> lower == token || (token.length >= 4 && lower.contains(token)) }
    }
    if (preset != null) return if (isTr) preset.labelTr else preset.labelEn
    if (isTr) {
        EXTRA_GENRE_TR_LABELS[lower]?.let { return it }
    }
    return clean
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen(
    catalog: DiscoverCatalog,
    language: AppLanguage,
    isLoading: Boolean,
    trackedIds: Set<String>,
    compareQueueIds: Set<String>,
    compareQueueCount: Int,
    mediaLibrary: List<MediaItemEntity>,
    moodRecState: MoodRecUiState,
    searchResults: List<MediaItemEntity>,
    isSearching: Boolean,
    onSearchMetadata: (String) -> Unit,
    onRefresh: () -> Unit,
    onSelectMood: (
        moodKey: String,
        moodPromptLabel: String,
        formatFilter: String,
        lengthFilter: String,
        excludeLibrary: Boolean,
        customQuery: String
    ) -> Unit,
    onAddToLibrary: (MediaItemEntity) -> Unit,
    onToggleCompare: (MediaItemEntity) -> Unit,
    onOpenMedia: (MediaItemEntity) -> Unit,
    onOpenMediaByTitle: (String) -> Unit,
    onOpenAiringEpisode: (AiringTodayItem) -> Unit,
    onScanComments: (title: String, episode: String, imdbId: String?) -> Unit,
    commentCountByTitle: Map<String, Int> = emptyMap(),
    headerTitleOnRight: Boolean = true,
    hasSeenHeaderCycleHint: Boolean = true,
    onDismissHeaderCycleHint: () -> Unit = {},
    selectedGenreKey: String = "ALL",
    genreJumpNonce: Int = 0,
    genreCatalogItems: List<MediaItemEntity> = emptyList(),
    isLoadingGenre: Boolean = false,
    onSelectGenre: (genreKey: String, mediaScope: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val isTr = language == AppLanguage.TR
    var selectedScope by rememberSaveable { mutableStateOf("ALL") } // ALL -> MOVIE -> TV -> ALL
    var selectedGenre by rememberSaveable { mutableStateOf(selectedGenreKey) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showSearchBar by rememberSaveable { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    val isSearchVisible = showSearchBar || searchQuery.isNotBlank()

    LaunchedEffect(selectedGenreKey) {
        if (selectedGenre != selectedGenreKey) {
            selectedGenre = selectedGenreKey
        }
    }

    LaunchedEffect(showSearchBar) {
        if (showSearchBar) {
            delay(80L)
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(searchQuery) {
        val trimmed = searchQuery.trim()
        if (trimmed.isEmpty()) {
            onSearchMetadata("")
        } else if (trimmed.length >= 2) {
            delay(420L)
            onSearchMetadata(trimmed)
        }
    }

    val combinedSearchResults = remember(searchQuery, catalog.rows, mediaLibrary, searchResults) {
        val q = searchQuery.trim()
        if (q.isBlank()) {
            emptyList()
        } else {
            val localMatches = (mediaLibrary + catalog.rows.flatMap { it.items })
                .filter {
                    it.title.contains(q, ignoreCase = true) ||
                        it.originalTitle.contains(q, ignoreCase = true)
                }
            val merged = LinkedHashMap<String, MediaItemEntity>()
            (searchResults + localMatches).forEach { item ->
                val dedupKey = item.imdbId?.lowercase()?.takeIf { it.isNotBlank() }
                    ?: "${item.title.trim().lowercase()}_${item.mediaType.lowercase()}"
                if (dedupKey !in merged) {
                    merged[dedupKey] = item
                }
            }
            merged.values.toList()
        }
    }

    LaunchedEffect(selectedGenre, selectedScope) {
        onSelectGenre(selectedGenre, selectedScope)
    }

    val activeGenreFilter = remember(selectedGenre) {
        if (selectedGenre.isBlank() || selectedGenre.equals("ALL", ignoreCase = true)) {
            null
        } else {
            discoverGenreFilters.find { it.key.equals(selectedGenre, ignoreCase = true) }
                ?: DiscoverGenreFilter(
                    key = selectedGenre,
                    labelTr = localizeGenreLabel(selectedGenre, isTr = true),
                    labelEn = localizeGenreLabel(selectedGenre, isTr = false),
                    matchTokens = listOf(selectedGenre.lowercase())
                )
        }
    }

    val filteredRows = remember(catalog.rows, selectedScope, activeGenreFilter, genreCatalogItems) {
        val baseRows = catalog.rows.mapNotNull { row ->
            val matchingItems = row.items.filter { item ->
                val scopeOk = when (selectedScope) {
                    "TV" -> item.mediaType.equals("TV", ignoreCase = true)
                    "MOVIE" -> item.mediaType.equals("MOVIE", ignoreCase = true)
                    else -> true
                }
                val genreOk = if (activeGenreFilter == null) {
                    true
                } else {
                    val lower = item.genresCsv.lowercase()
                    activeGenreFilter.matchTokens.any { token -> lower.contains(token) }
                }
                scopeOk && genreOk
            }
            if (matchingItems.isNotEmpty()) row.copy(items = matchingItems) else null
        }

        if (activeGenreFilter != null && genreCatalogItems.isNotEmpty()) {
            val liveRow = DiscoverRow(
                id = "genre_live_${activeGenreFilter.key}",
                provider = DiscoverProvider.CINEMETA,
                titleTr = "${activeGenreFilter.labelTr} Seçkisi",
                titleEn = "${activeGenreFilter.labelEn} Spotlight",
                items = genreCatalogItems
            )
            listOf(liveRow) + baseRows
        } else {
            baseRows
        }
    }

    val showAiringToday = catalog.airingToday.isNotEmpty() &&
        (selectedScope == "ALL" || selectedScope == "TV") &&
        selectedGenre == "ALL"

    val featuredItems = remember(filteredRows, catalog) {
        val sourceRows = filteredRows.ifEmpty { catalog.rows }
        val picked = LinkedHashMap<String, MediaItemEntity>()
        for (idx in 0 until 4) {
            for (row in sourceRows) {
                val candidate = row.items.getOrNull(idx) ?: continue
                if (candidate.posterUrl.isNotBlank() && candidate.id !in picked) {
                    picked[candidate.id] = candidate
                }
                if (picked.size >= 6) break
            }
            if (picked.size >= 6) break
        }
        picked.values.toList()
    }
    val heroItem = featuredItems.firstOrNull()

    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    var lastHandledJumpNonce by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(genreJumpNonce) {
        if (genreJumpNonce > 0 && genreJumpNonce != lastHandledJumpNonce) {
            lastHandledJumpNonce = genreJumpNonce
            selectedScope = "ALL"
            searchQuery = ""
            showSearchBar = false
            onSearchMetadata("")
            listState.animateScrollToItem(0)
        }
    }
    val showStickyHeader by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 }
    }
    val scopeModifier = when (selectedScope) {
        "MOVIE" -> if (isTr) {
            if (headerTitleOnRight) "Filmleri" else "Filmler"
        } else "Movies"
        "TV" -> if (isTr) {
            if (headerTitleOnRight) "Dizileri" else "Diziler"
        } else if (headerTitleOnRight) "TV Shows" else "TV"
        else -> if (isTr) {
            if (headerTitleOnRight) "Tümünü" else "Tümü"
        } else "All"
    }
    val scopeCycleIndex = when (selectedScope) {
        "MOVIE" -> 1
        "TV" -> 2
        else -> 0
    }
    val onCycleScope: () -> Unit = {
        onDismissHeaderCycleHint()
        selectedScope = when (selectedScope) {
            "ALL" -> "MOVIE"
            "MOVIE" -> "TV"
            else -> "ALL"
        }
    }
    val searchButton: @Composable () -> Unit = {
        EditorialIconActionButton(
            icon = if (isSearchVisible) Icons.Outlined.Clear else Icons.Outlined.Search,
            contentDescription = if (isSearchVisible) strings.cancel else strings.discoverSearchHint,
            isActive = isSearchVisible,
            onClick = {
                if (isSearchVisible) {
                    searchQuery = ""
                    onSearchMetadata("")
                    showSearchBar = false
                } else {
                    showSearchBar = true
                }
            },
            modifier = Modifier.testTag("discover_search_toggle_btn")
        )
    }

    EditorialTabBackdrop(modifier = modifier) {
        EditorialPullToRefreshBox(
            isRefreshing = isLoading,
            onRefresh = onRefresh,
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxSize()
        ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("discover_list"),
            contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Editorial Masthead (right-aligned by default, configurable in Settings)
            item(key = "discover_masthead") {
                val titleBlock: @Composable (Modifier) -> Unit = { titleModifier ->
                    EditorialCycleTitle(
                        modifierText = scopeModifier,
                        mainTitle = strings.discoverTitle,
                        alignRight = headerTitleOnRight,
                        cycleCount = 3,
                        activeCycleIndex = scopeCycleIndex,
                        cycleKey = selectedScope,
                        switchContentDescription = if (isTr) "Kategori değiştir" else "Switch category",
                        onClick = onCycleScope,
                        titleTestTag = "discover_scope_cycle_btn",
                        modifier = titleModifier
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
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
                    EditorialHeaderHintPill(
                        visible = !hasSeenHeaderCycleHint,
                        text = if (isTr) "Kategorileri değiştirmek için başlığa dokun" else "Tap the header to switch view",
                        alignRight = headerTitleOnRight,
                        onDismiss = onDismissHeaderCycleHint
                    )
                }
            }

            // Collapsible Unified Search Bar
            item(key = "discover_unified_search") {
                AnimatedVisibility(
                    visible = isSearchVisible,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = {
                                Text(
                                    text = strings.discoverSearchHint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Outlined.Search, contentDescription = null)
                            },
                            trailingIcon = {
                                if (searchQuery.isNotBlank()) {
                                    IconButton(
                                        onClick = {
                                            searchQuery = ""
                                            onSearchMetadata("")
                                        },
                                        modifier = Modifier.testTag("discover_search_clear_btn")
                                    ) {
                                        Icon(Icons.Outlined.Clear, contentDescription = strings.cancel)
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    if (searchQuery.isNotBlank()) onSearchMetadata(searchQuery.trim())
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(searchFocusRequester)
                                .testTag("discover_search_input")
                        )
                        Button(
                            onClick = {
                                if (searchQuery.isNotBlank()) onSearchMetadata(searchQuery.trim())
                            },
                            enabled = searchQuery.isNotBlank() && !isSearching,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("discover_search_submit_btn")
                        ) {
                            if (isSearching) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(Icons.Outlined.Search, contentDescription = strings.discoverSearchHint)
                            }
                        }
                    }
                }
            }

            if (searchQuery.isNotBlank()) {
                item(key = "discover_search_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${strings.discoverSearchResultsTitle} (${combinedSearchResults.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        if (isSearching) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                        }
                    }
                }

                if (combinedSearchResults.isEmpty() && !isSearching) {
                    item(key = "discover_search_empty") {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Movie,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = strings.discoverSearchEmpty,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FilledTonalButton(
                                    onClick = { onScanComments(searchQuery.trim(), "", null) },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("discover_direct_scan_query_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Forum,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("\"${searchQuery.trim()}\" • ${strings.scanComments}")
                                }
                            }
                        }
                    }
                } else {
                    items(
                        combinedSearchResults.distinctBy { "search_${it.id}_${it.title}" },
                        key = { "search_${it.id}_${it.title}" }
                    ) { item ->
                        DiscoverSearchResultCard(
                            item = item,
                            isTracked = item.id in trackedIds ||
                                mediaLibrary.any { it.title.equals(item.title, ignoreCase = true) },
                            isInCompare = item.id in compareQueueIds,
                            compareQueueCount = compareQueueCount,
                            onOpen = { onOpenMedia(item) },
                            onAddToLibrary = { onAddToLibrary(item) },
                            onToggleCompare = { onToggleCompare(item) },
                            onScanComments = { onScanComments(item.title, "", item.imdbId) },
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            } else {
                if (isLoading && heroItem == null) {
                    item(key = "discover_shimmer_loading") {
                        DiscoverLoadingSkeleton()
                    }
                } else if (heroItem == null && catalog.airingToday.isEmpty()) {
                    item {
                        CinemaEmptyStateCard(
                            icon = Icons.Outlined.Movie,
                            title = strings.discoverEmpty,
                            subtitle = strings.discoverSubtitle,
                            actionLabel = strings.discoverRefresh,
                            actionIcon = Icons.Outlined.Refresh,
                            onAction = onRefresh,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                } else if (featuredItems.isNotEmpty()) {
                    // Featured Spotlight Carousel directly above the fold
                    item(key = "featured_carousel_${featuredItems.first().id}_${featuredItems.size}") {
                        val pagerState = rememberPagerState(pageCount = { featuredItems.size })
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            HorizontalPager(
                                state = pagerState,
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                pageSpacing = 12.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("discover_featured_pager")
                            ) { page ->
                                val hero = featuredItems.getOrNull(page) ?: return@HorizontalPager
                                val heroCommentCount = commentCountByTitle[hero.title.trim().lowercase()]
                                    ?: commentCountByTitle[hero.originalTitle.trim().lowercase()]
                                    ?: 0
                                FeaturedHeroCard(
                                    item = hero,
                                    isTracked = hero.id in trackedIds,
                                    isInCompare = hero.id in compareQueueIds,
                                    compareQueueCount = compareQueueCount,
                                    commentCount = heroCommentCount,
                                    onOpenDetail = { onOpenMedia(hero) },
                                    onAddToLibrary = { onAddToLibrary(hero) },
                                    onToggleCompare = { onToggleCompare(hero) },
                                    onScanComments = {
                                        onScanComments(hero.title, hero.lastEpisodeLabel.orEmpty(), hero.imdbId)
                                    }
                                )
                            }

                            if (featuredItems.size > 1) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    repeat(featuredItems.size) { index ->
                                        val active = pagerState.currentPage == index
                                        val dotWidth by animateDpAsState(
                                            targetValue = if (active) 24.dp else 7.dp,
                                            animationSpec = spring(),
                                            label = "pager_dot_w"
                                        )
                                        Box(
                                            modifier = Modifier
                                                .padding(horizontal = 3.dp)
                                                .height(6.dp)
                                                .width(dotWidth)
                                                .clip(CircleShape)
                                                .background(
                                                    if (active) MaterialTheme.colorScheme.secondary
                                                    else MaterialTheme.colorScheme.outlineVariant
                                                )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Genre Filter Pills (provider toggles live in Settings)
                item(key = "discover_secondary_filters") {
                    DiscoverGenreFilterRow(
                        isTr = isTr,
                        selectedGenre = selectedGenre,
                        onSelectGenre = { selectedGenre = it },
                        tagPrefix = "discover_filter_"
                    )
                }

                if (selectedGenre != "ALL" && isLoadingGenre) {
                    item(key = "discover_genre_loading") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .testTag("discover_genre_loading_wave"),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CinemaWaveIndicator(compact = true)
                            Text(
                                text = if (isTr) "Tür kataloğu yükleniyor…" else "Loading genre picks…",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Mood Recommender Card ("Ne İzlesem?") positioned neatly beneath the spotlight
                item(key = "discover_decision_assistant") {
                    val knownMedia = remember(catalog.rows, mediaLibrary) {
                        mediaLibrary + catalog.rows.flatMap { it.items }
                    }
                    DecisionAssistantCard(
                        knownMedia = knownMedia,
                        moodState = moodRecState,
                        onSelectMood = onSelectMood,
                        onOpenMediaByTitle = onOpenMediaByTitle,
                        trackedIds = trackedIds,
                        compareQueueIds = compareQueueIds,
                        onAddToLibrary = onAddToLibrary,
                        onToggleCompare = onToggleCompare,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                if (!(isLoading && heroItem == null) && !(heroItem == null && catalog.airingToday.isEmpty())) {

                    // Airing Today Episodes Carousel (ticket-style premiere cards)
                    if (showAiringToday) {
                        item(key = "row_airing_today") {
                            Column {
                                DiscoverRowHeader(
                                    icon = Icons.Outlined.Schedule,
                                    title = strings.discoverAiringToday,
                                    provider = DiscoverProvider.TVMAZE,
                                    count = catalog.airingToday.size,
                                    accentIsAmber = true
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    items(catalog.airingToday.distinctBy { it.id }, key = { it.id }) { ep ->
                                        AiringTodayCard(
                                            item = ep,
                                            onClick = { onOpenAiringEpisode(ep) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // First rail as Ranked Top 10 showcase; remaining rails as clean floating poster shelves
                    itemsIndexed(
                        items = filteredRows.distinctBy { it.id },
                        key = { _, row -> row.id }
                    ) { index, row ->
                        DiscoverCatalogRail(
                            row = row,
                            language = language,
                            trackedIds = trackedIds,
                            compareQueueIds = compareQueueIds,
                            compareQueueCount = compareQueueCount,
                            commentCountByTitle = commentCountByTitle,
                            onAddToLibrary = onAddToLibrary,
                            onToggleCompare = onToggleCompare,
                            onOpenMedia = onOpenMedia,
                            ranked = index == 0
                        )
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
                modifierText = scopeModifier,
                mainTitle = strings.discoverTitle,
                alignRight = headerTitleOnRight,
                cycleKey = selectedScope,
                onTitleClick = onCycleScope,
                switchContentDescription = if (isTr) "Kategori değiştir" else "Switch category",
                titleTestTag = "discover_sticky_scope_btn",
                stickyFooter = if (searchQuery.isBlank()) {
                    {
                        DiscoverGenreFilterRow(
                            isTr = isTr,
                            selectedGenre = selectedGenre,
                            onSelectGenre = { selectedGenre = it },
                            tagPrefix = "discover_sticky_filter_",
                            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 6.dp)
                        )
                    }
                } else null,
                actions = {
                    EditorialIconActionButton(
                        icon = if (isSearchVisible) Icons.Outlined.Clear else Icons.Outlined.Search,
                        contentDescription = if (isSearchVisible) strings.cancel else strings.discoverSearchHint,
                        isActive = isSearchVisible,
                        onClick = {
                            if (isSearchVisible) {
                                searchQuery = ""
                                onSearchMetadata("")
                                showSearchBar = false
                            } else {
                                showSearchBar = true
                                coroutineScope.launch { listState.animateScrollToItem(0) }
                            }
                        }
                    )
                }
            )
        }
        }
    }
}

@Composable
private fun DiscoverGenreFilterRow(
    isTr: Boolean,
    selectedGenre: String,
    onSelectGenre: (String) -> Unit,
    tagPrefix: String,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp)
) {
    val genres = remember(selectedGenre) {
        val hasPreset = selectedGenre.isBlank() ||
            selectedGenre.equals("ALL", ignoreCase = true) ||
            discoverGenreFilters.any { it.key.equals(selectedGenre, ignoreCase = true) }
        if (hasPreset) {
            discoverGenreFilters
        } else {
            listOf(
                DiscoverGenreFilter(
                    key = selectedGenre,
                    labelTr = localizeGenreLabel(selectedGenre, isTr = true),
                    labelEn = localizeGenreLabel(selectedGenre, isTr = false),
                    matchTokens = listOf(selectedGenre.lowercase())
                )
            ) + discoverGenreFilters
        }
    }
    val rowState = rememberLazyListState()
    LaunchedEffect(selectedGenre, genres) {
        val idx = genres.indexOfFirst { it.key.equals(selectedGenre, ignoreCase = true) }
        if (idx >= 0) {
            rowState.animateScrollToItem(idx)
        }
    }
    LazyRow(
        state = rowState,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        items(genres, key = { it.key }) { genre ->
            val isSelected = selectedGenre.equals(genre.key, ignoreCase = true)
            EditorialChip(
                label = if (isTr) genre.labelTr else genre.labelEn,
                selected = isSelected,
                onClick = {
                    onSelectGenre(if (isSelected) "ALL" else genre.key)
                },
                compact = tagPrefix.contains("sticky"),
                modifier = Modifier.testTag("${tagPrefix}${genre.key}")
            )
        }
    }
}
