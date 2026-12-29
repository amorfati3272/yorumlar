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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.delay
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.AggregatedCommentEntity
import com.example.data.local.DiscoverProvider
import com.example.data.local.MediaItemEntity
import com.example.data.network.AiringTodayItem
import com.example.data.network.DiscoverCatalog
import com.example.data.network.DiscoverRow
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppStrings
import com.example.ui.components.CinemaEmptyStateCard
import com.example.ui.components.DecisionAssistantCard
import com.example.ui.components.DiscoverLoadingSkeleton
import com.example.ui.components.PosterAsyncImage
import com.example.ui.viewmodel.CompareUiState
import com.example.ui.viewmodel.MoodRecUiState

@Composable
fun DiscoverScreen(
    catalog: DiscoverCatalog,
    language: AppLanguage,
    isLoading: Boolean,
    trackedIds: Set<String>,
    mediaLibrary: List<MediaItemEntity>,
    allComments: List<AggregatedCommentEntity>,
    moodRecState: MoodRecUiState,
    compareState: CompareUiState,
    searchResults: List<MediaItemEntity>,
    isSearching: Boolean,
    onSearchMetadata: (String) -> Unit,
    onRefresh: () -> Unit,
    onOpenCatalogSettings: () -> Unit,
    onSelectMood: (moodKey: String, moodPromptLabel: String) -> Unit,
    onCompareTitles: (MediaItemEntity, MediaItemEntity) -> Unit,
    onClearComparison: () -> Unit,
    onAddToLibrary: (MediaItemEntity) -> Unit,
    onOpenMedia: (MediaItemEntity) -> Unit,
    onOpenMediaByTitle: (String) -> Unit,
    onOpenAiringEpisode: (AiringTodayItem) -> Unit,
    onScanComments: (title: String, episode: String, imdbId: String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    var selectedFilter by remember { mutableStateOf("ALL") }
    var searchQuery by rememberSaveable { mutableStateOf("") }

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

    val filterOptions = listOf(
        "ALL" to strings.discoverFilterAll,
        "CINEMETA" to "Cinemeta",
        "NUVIO" to "Nuvio",
        "TV" to strings.discoverFilterShows,
        "MOVIE" to strings.discoverFilterMovies,
        "Drama" to strings.discoverFilterDrama,
        "Sci-Fi" to strings.discoverFilterSciFi,
        "Crime" to strings.discoverFilterCrime,
        "Comedy" to strings.discoverFilterComedy
    )

    val filteredRows = remember(catalog.rows, selectedFilter) {
        catalog.rows.mapNotNull { row ->
            if (selectedFilter == "CINEMETA" && row.provider != DiscoverProvider.CINEMETA) {
                return@mapNotNull null
            }
            if (selectedFilter == "NUVIO" && row.provider != DiscoverProvider.NUVIO) {
                return@mapNotNull null
            }
            val matchingItems = when (selectedFilter) {
                "ALL", "CINEMETA", "NUVIO" -> row.items
                "TV" -> row.items.filter { it.mediaType.equals("TV", ignoreCase = true) }
                "MOVIE" -> row.items.filter { it.mediaType.equals("MOVIE", ignoreCase = true) }
                "Drama" -> row.items.filter {
                    it.genresCsv.contains("Drama", ignoreCase = true) ||
                        it.genresCsv.contains("Dram", ignoreCase = true)
                }
                "Sci-Fi" -> row.items.filter {
                    it.genresCsv.contains("Sci", ignoreCase = true) ||
                        it.genresCsv.contains("Bilim", ignoreCase = true) ||
                        it.genresCsv.contains("Fantasy", ignoreCase = true) ||
                        it.genresCsv.contains("Fantastik", ignoreCase = true)
                }
                "Crime" -> row.items.filter {
                    it.genresCsv.contains("Crime", ignoreCase = true) ||
                        it.genresCsv.contains("Suç", ignoreCase = true) ||
                        it.genresCsv.contains("Thriller", ignoreCase = true) ||
                        it.genresCsv.contains("Gerilim", ignoreCase = true)
                }
                "Comedy" -> row.items.filter {
                    it.genresCsv.contains("Comedy", ignoreCase = true) ||
                        it.genresCsv.contains("Komedi", ignoreCase = true)
                }
                else -> row.items
            }
            if (matchingItems.isNotEmpty()) row.copy(items = matchingItems) else null
        }
    }

    val showAiringToday = catalog.airingToday.isNotEmpty() &&
        (selectedFilter == "ALL" || selectedFilter == "NUVIO" || selectedFilter == "TV")

    val featuredItems = remember(filteredRows, catalog) {
        val sourceRows = filteredRows.ifEmpty { catalog.rows }
        val picked = LinkedHashMap<String, MediaItemEntity>()
        // Interleave top items across active rows so "Öne Çıkanlar" showcases diverse highlights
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

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.discoverTitle,
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = strings.discoverSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onOpenCatalogSettings,
                            modifier = Modifier.testTag("discover_catalogs_settings_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = strings.customizeCatalogs
                            )
                        }
                        IconButton(
                            onClick = onRefresh,
                            enabled = !isLoading,
                            modifier = Modifier.testTag("discover_refresh_button")
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = strings.discoverRefresh
                                )
                            }
                        }
                    }
                }
            }

            // Unified Search Bar (Catalog + IMDb / TVMaze / iTunes / OMDb)
            item(key = "discover_unified_search") {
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
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                if (searchQuery.isNotBlank()) onSearchMetadata(searchQuery.trim())
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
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
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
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
                            shape = RoundedCornerShape(18.dp),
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
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Movie,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(34.dp)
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
                    items(combinedSearchResults, key = { "search_${it.id}_${it.title}" }) { item ->
                        DiscoverSearchResultCard(
                            item = item,
                            isTracked = item.id in trackedIds ||
                                mediaLibrary.any { it.title.equals(item.title, ignoreCase = true) },
                            onOpen = { onOpenMedia(item) },
                            onAddToLibrary = { onAddToLibrary(item) },
                            onScanComments = { onScanComments(item.title, "", item.imdbId) },
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            } else {

            // Provider + Category filter chips (properly padded so left edge never clips)
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(filterOptions) { (key, label) ->
                        val isSelected = selectedFilter == key
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedFilter = key },
                            label = {
                                Text(
                                    text = label,
                                    maxLines = 1,
                                    softWrap = false,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                containerColor = MaterialTheme.colorScheme.surfaceContainer
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = MaterialTheme.colorScheme.outlineVariant,
                                selectedBorderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
                            ),
                            modifier = Modifier.testTag("discover_filter_$key")
                        )
                    }
                }
            }

            // Unified Collapsible 2-Tab Watch Assistant ("Karar Asistanı": Ne İzlesem? | Hangisini İzlesem?)
            item(key = "discover_decision_assistant") {
                val knownMedia = remember(catalog.rows, mediaLibrary) {
                    mediaLibrary + catalog.rows.flatMap { it.items }
                }
                DecisionAssistantCard(
                    knownMedia = knownMedia,
                    allComments = allComments,
                    moodState = moodRecState,
                    compareState = compareState,
                    onSelectMood = onSelectMood,
                    onCompareTitles = onCompareTitles,
                    onClearComparison = onClearComparison,
                    onOpenMedia = onOpenMedia,
                    onOpenMediaByTitle = onOpenMediaByTitle,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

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
            } else {
                // Featured Highlights Carousel ("ÖNE ÇIKANLAR")
                if (featuredItems.isNotEmpty()) {
                    item(key = "featured_carousel_${featuredItems.first().id}_${featuredItems.size}") {
                        val pagerState = rememberPagerState(pageCount = { featuredItems.size })
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            HorizontalPager(
                                state = pagerState,
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                pageSpacing = 12.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("discover_featured_pager")
                            ) { page ->
                                val hero = featuredItems[page]
                                FeaturedHeroCard(
                                    item = hero,
                                    isTracked = hero.id in trackedIds,
                                    onOpenDetail = { onOpenMedia(hero) },
                                    onAddToLibrary = { onAddToLibrary(hero) },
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
                                        Box(
                                            modifier = Modifier
                                                .padding(horizontal = 3.dp)
                                                .height(6.dp)
                                                .width(if (active) 20.dp else 6.dp)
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

                // Airing Today Episodes Carousel (Nuvio)
                if (showAiringToday) {
                    item(key = "row_airing_today") {
                        Column {
                            DiscoverRowHeader(
                                icon = Icons.Outlined.Schedule,
                                title = strings.discoverAiringToday,
                                provider = DiscoverProvider.NUVIO,
                                count = catalog.airingToday.size
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(catalog.airingToday, key = { it.id }) { ep ->
                                    AiringTodayCard(
                                        item = ep,
                                        onClick = { onOpenAiringEpisode(ep) }
                                    )
                                }
                            }
                        }
                    }
                }

                // Dynamic Cinemeta & Nuvio Catalog Rails
                items(filteredRows, key = { it.id }) { row ->
                    DiscoverCatalogRail(
                        row = row,
                        language = language,
                        trackedIds = trackedIds,
                        onAddToLibrary = onAddToLibrary,
                        onOpenMedia = onOpenMedia
                    )
                }
            }
            }
        }
    }
}

@Composable
private fun DiscoverCatalogRail(
    row: DiscoverRow,
    language: AppLanguage,
    trackedIds: Set<String>,
    onAddToLibrary: (MediaItemEntity) -> Unit,
    onOpenMedia: (MediaItemEntity) -> Unit
) {
    val title = if (language == AppLanguage.TR) row.titleTr else row.titleEn
    val icon = if (row.provider == DiscoverProvider.CINEMETA) {
        Icons.Outlined.LocalFireDepartment
    } else {
        Icons.Outlined.AutoAwesome
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        DiscoverRowHeader(
            icon = icon,
            title = title,
            provider = row.provider,
            count = row.items.size
        )
        Spacer(modifier = Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(row.items, key = { "${row.id}_${it.id}" }) { media ->
                DiscoverPosterTile(
                    item = media,
                    isTracked = media.id in trackedIds,
                    onAdd = { onAddToLibrary(media) },
                    onOpen = { onOpenMedia(media) }
                )
            }
        }
    }
}

@Composable
private fun DiscoverRowHeader(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    provider: DiscoverProvider,
    count: Int
) {
    val accent = if (provider == DiscoverProvider.CINEMETA) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.primary
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(7.dp),
                color = accent.copy(alpha = 0.14f)
            ) {
                Text(
                    text = provider.label,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = accent,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "$count",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun FeaturedHeroCard(
    item: MediaItemEntity,
    isTracked: Boolean,
    onOpenDetail: () -> Unit,
    onAddToLibrary: () -> Unit,
    onScanComments: () -> Unit
) {
    val strings = LocalAppStrings.current
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .height(258.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onOpenDetail)
            .testTag("discover_hero_card")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            PosterAsyncImage(
                url = item.posterUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.22f),
                            0.42f to Color.Black.copy(alpha = 0.48f),
                            0.75f to Color.Black.copy(alpha = 0.84f),
                            1.0f to Color.Black.copy(alpha = 0.96f)
                        )
                    )
            )

            // Top badges
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp)
                    .align(Alignment.TopStart),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondary
                ) {
                    Text(
                        text = strings.discoverFeaturedBadge,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSecondary,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }

                item.rating?.let { rating ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Black.copy(alpha = 0.7f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Outlined.Star,
                                contentDescription = null,
                                tint = Color(0xFFFFC25C),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "%.1f".format(rating),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // Bottom title + summary + actions
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomStart)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = listOf(item.year, item.genresCsv).filter { it.isNotBlank() }.joinToString(" • "),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.summary.isNotBlank()) {
                    Text(
                        text = item.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.88f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onScanComments,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("discover_hero_scan_btn")
                    ) {
                        Icon(
                            Icons.Outlined.Forum,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.scanComments)
                    }

                    FilledTonalButton(
                        onClick = onAddToLibrary,
                        enabled = !isTracked,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("discover_hero_add_btn")
                    ) {
                        Icon(
                            imageVector = if (isTracked) Icons.Outlined.Check else Icons.Outlined.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isTracked) strings.discoverAdded else strings.addMedia)
                    }
                }
            }
        }
    }
}

@Composable
private fun AiringTodayCard(
    item: AiringTodayItem,
    onClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .width(220.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("airing_today_${item.id}")
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PosterAsyncImage(
                url = item.posterUrl,
                contentDescription = item.showTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(width = 54.dp, height = 78.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = item.episodeCode,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = item.showTitle,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.episodeTitle.ifBlank { item.networkName },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = strings.viewComments,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun DiscoverPosterTile(
    item: MediaItemEntity,
    isTracked: Boolean,
    onAdd: () -> Unit,
    onOpen: () -> Unit
) {
    val strings = LocalAppStrings.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .width(146.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onOpen)
            .testTag("discover_tile_${item.id}")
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
                item.rating?.let { r ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Black.copy(alpha = 0.72f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Outlined.Star,
                                contentDescription = null,
                                tint = Color(0xFFFFC25C),
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = "%.1f".format(r),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onAdd,
                    enabled = !isTracked,
                    modifier = Modifier.align(Alignment.TopEnd)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isTracked) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.65f)
                    ) {
                        Icon(
                            imageVector = if (isTracked) Icons.Outlined.Check else Icons.Outlined.Add,
                            contentDescription = if (isTracked) strings.discoverAdded else strings.addMedia,
                            tint = Color.White,
                            modifier = Modifier
                                .padding(5.dp)
                                .size(16.dp)
                        )
                    }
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
                    text = "${item.year.ifBlank { item.mediaType }} • ${strings.viewComments}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun DiscoverSearchResultCard(
    item: MediaItemEntity,
    isTracked: Boolean,
    onOpen: () -> Unit,
    onAddToLibrary: () -> Unit,
    onScanComments: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onOpen)
            .testTag("discover_search_result_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (item.posterUrl.isNotBlank()) {
                AsyncImage(
                    model = item.posterUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 52.dp, height = 74.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(width = 52.dp, height = 74.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Movie,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = buildList {
                            add(item.mediaType)
                            if (item.year.isNotBlank()) add(item.year)
                        }.joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    item.rating?.let { r ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Star,
                                contentDescription = null,
                                tint = Color(0xFFFFC25C),
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = "%.1f".format(r),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
                if (item.genresCsv.isNotBlank()) {
                    Text(
                        text = item.genresCsv,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = onScanComments,
                modifier = Modifier.testTag("discover_search_scan_${item.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Forum,
                    contentDescription = strings.scanComments,
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            IconButton(
                onClick = onAddToLibrary,
                enabled = !isTracked,
                modifier = Modifier.testTag("discover_search_add_${item.id}")
            ) {
                Icon(
                    imageVector = if (isTracked) Icons.Outlined.Check else Icons.Outlined.Add,
                    contentDescription = if (isTracked) strings.discoverAdded else strings.addMedia,
                    tint = if (isTracked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

