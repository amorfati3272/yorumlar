package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.DiscoverProvider
import com.example.data.local.MediaItemEntity
import com.example.data.network.AiringTodayItem
import com.example.data.network.DiscoverRow
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppStrings
import com.example.ui.components.MediaAddActionMenu
import com.example.ui.components.PosterAsyncImage

// Scope selector now lives directly beside the Keşfet masthead title as an animated tap-to-cycle label.


@Composable
internal fun DiscoverCatalogRail(
    row: DiscoverRow,
    language: AppLanguage,
    trackedIds: Set<String>,
    compareQueueIds: Set<String>,
    compareQueueCount: Int,
    commentCountByTitle: Map<String, Int> = emptyMap(),
    onAddToLibrary: (MediaItemEntity) -> Unit,
    onToggleCompare: (MediaItemEntity) -> Unit,
    onOpenMedia: (MediaItemEntity) -> Unit,
    ranked: Boolean = false
) {
    val title = if (language == AppLanguage.TR) row.titleTr else row.titleEn
    val icon = if (row.provider == DiscoverProvider.CINEMETA || ranked) {
        Icons.Outlined.LocalFireDepartment
    } else {
        Icons.Outlined.AutoAwesome
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        DiscoverRowHeader(
            icon = icon,
            title = title,
            provider = row.provider,
            count = row.items.size,
            accentIsAmber = ranked
        )
        Spacer(modifier = Modifier.height(12.dp))
        val distinctItems = remember(row.items) { row.items.distinctBy { it.id } }
        if (ranked) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                itemsIndexed(distinctItems.take(10), key = { _, it -> "${row.id}_rank_${it.id}" }) { index, media ->
                    val commentCount = commentCountByTitle[media.title.trim().lowercase()]
                        ?: commentCountByTitle[media.originalTitle.trim().lowercase()]
                        ?: 0
                    RankedPosterTile(
                        rank = index + 1,
                        item = media,
                        isTracked = media.id in trackedIds,
                        isInCompare = media.id in compareQueueIds,
                        compareQueueCount = compareQueueCount,
                        commentCount = commentCount,
                        onAdd = { onAddToLibrary(media) },
                        onToggleCompare = { onToggleCompare(media) },
                        onOpen = { onOpenMedia(media) }
                    )
                }
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(distinctItems, key = { "${row.id}_${it.id}" }) { media ->
                    val commentCount = commentCountByTitle[media.title.trim().lowercase()]
                        ?: commentCountByTitle[media.originalTitle.trim().lowercase()]
                        ?: 0
                    DiscoverPosterTile(
                        item = media,
                        isTracked = media.id in trackedIds,
                        isInCompare = media.id in compareQueueIds,
                        compareQueueCount = compareQueueCount,
                        commentCount = commentCount,
                        onAdd = { onAddToLibrary(media) },
                        onToggleCompare = { onToggleCompare(media) },
                        onOpen = { onOpenMedia(media) }
                    )
                }
            }
        }
    }
}

@Composable
internal fun DiscoverRowHeader(
    icon: ImageVector,
    title: String,
    provider: DiscoverProvider,
    count: Int,
    accentIsAmber: Boolean = false
) {
    val accent = when {
        accentIsAmber || provider == DiscoverProvider.CINEMETA -> MaterialTheme.colorScheme.secondary
        provider == DiscoverProvider.TRAKT -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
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
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(20.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(accent)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp
                ),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "$count",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
        )
    }
}

@Composable
internal fun FeaturedHeroCard(
    item: MediaItemEntity,
    isTracked: Boolean,
    isInCompare: Boolean,
    compareQueueCount: Int,
    commentCount: Int = 0,
    onOpenDetail: () -> Unit,
    onAddToLibrary: () -> Unit,
    onToggleCompare: () -> Unit,
    onScanComments: () -> Unit
) {
    val strings = LocalAppStrings.current
    var addMenuExpanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        modifier = Modifier
            .fillMaxWidth()
            .height(316.dp)
            .shadow(elevation = 10.dp, shape = RoundedCornerShape(26.dp), clip = false)
            .clip(RoundedCornerShape(26.dp))
            .clickable(onClick = onOpenDetail)
            .testTag("discover_hero_card")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Full-bleed art aligned near top so faces stay framed
            PosterAsyncImage(
                url = item.posterUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize()
            )

            // Rich multi-stop editorial scrim
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.30f),
                            0.30f to Color.Black.copy(alpha = 0.12f),
                            0.55f to Color.Black.copy(alpha = 0.56f),
                            0.82f to Color.Black.copy(alpha = 0.88f),
                            1.0f to Color.Black.copy(alpha = 0.97f)
                        )
                    )
            )
            // Subtle warm amber vignette at bottom-left
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f),
                                Color.Transparent
                            ),
                            radius = 520f
                        )
                    )
            )

            // Top badges row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp)
                    .align(Alignment.TopStart),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.secondary
                ) {
                    Text(
                        text = strings.discoverFeaturedBadge,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp
                        ),
                        color = MaterialTheme.colorScheme.onSecondary,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (commentCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color.Black.copy(alpha = 0.62f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Outlined.Forum,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "$commentCount",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                            }
                        }
                    }

                    item.rating?.let { rating ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color.Black.copy(alpha = 0.62f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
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
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }

            // Bottom editorial block
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val isTr = strings.navDiscover == "Keşfet"
                val metaParts = buildList {
                    add(
                        if (item.mediaType.equals("TV", ignoreCase = true)) {
                            if (isTr) "Dizi" else "Series"
                        } else {
                            if (isTr) "Film" else "Movie"
                        }
                    )
                    if (item.year.isNotBlank()) add(item.year)
                    val firstGenres = item.genresCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }.take(2)
                    addAll(firstGenres)
                }
                Text(
                    text = metaParts.joinToString("  •  ").uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.6.sp
                    ),
                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.96f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = item.title,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        lineHeight = 28.sp
                    ),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (item.summary.isNotBlank()) {
                    Text(
                        text = item.summary,
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 17.sp),
                        color = Color.White.copy(alpha = 0.84f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onScanComments,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("discover_hero_scan_btn")
                    ) {
                        Icon(
                            Icons.Outlined.Forum,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strings.scanComments,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }

                    Box {
                        Surface(
                            onClick = { addMenuExpanded = true },
                            shape = CircleShape,
                            color = when {
                                isInCompare -> MaterialTheme.colorScheme.secondary
                                isTracked -> MaterialTheme.colorScheme.primaryContainer
                                else -> Color.White.copy(alpha = 0.16f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (isTracked || isInCompare) Color.Transparent else Color.White.copy(alpha = 0.28f)
                            ),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("discover_hero_add_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isTracked || isInCompare) Icons.Outlined.Check else Icons.Outlined.Add,
                                    contentDescription = strings.addMedia,
                                    tint = when {
                                        isInCompare -> MaterialTheme.colorScheme.onSecondary
                                        isTracked -> MaterialTheme.colorScheme.onPrimaryContainer
                                        else -> Color.White
                                    },
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                        MediaAddActionMenu(
                            expanded = addMenuExpanded,
                            isTracked = isTracked,
                            isInCompare = isInCompare,
                            compareCount = compareQueueCount,
                            onDismiss = { addMenuExpanded = false },
                            onToggleLibrary = onAddToLibrary,
                            onToggleCompare = onToggleCompare
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun AiringTodayCard(
    item: AiringTodayItem,
    onClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)),
        modifier = Modifier
            .width(244.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("airing_today_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.08f),
                            Color.Transparent
                        )
                    )
                )
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PosterAsyncImage(
                url = item.posterUrl,
                contentDescription = item.showTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(width = 58.dp, height = 84.dp)
                    .clip(RoundedCornerShape(12.dp))
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                    if (item.networkName.isNotBlank()) {
                        Text(
                            text = item.networkName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Text(
                    text = item.showTitle,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.episodeTitle.ifBlank { strings.viewComments },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = strings.viewComments,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun RankedPosterTile(
    rank: Int,
    item: MediaItemEntity,
    isTracked: Boolean,
    isInCompare: Boolean,
    compareQueueCount: Int,
    commentCount: Int = 0,
    onAdd: () -> Unit,
    onToggleCompare: () -> Unit,
    onOpen: () -> Unit
) {
    Box(
        modifier = Modifier
            .width(156.dp)
            .clickable(onClick = onOpen)
    ) {
        Text(
            text = "$rank",
            style = MaterialTheme.typography.displayLarge.copy(
                fontSize = 86.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-4).sp
            ),
            color = if (rank <= 3) {
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.28f)
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
            },
            modifier = Modifier
                .align(Alignment.BottomStart)
                .offset(x = (-2).dp, y = (-26).dp)
        )

        Box(modifier = Modifier.align(Alignment.TopEnd)) {
            DiscoverPosterTile(
                item = item,
                isTracked = isTracked,
                isInCompare = isInCompare,
                compareQueueCount = compareQueueCount,
                commentCount = commentCount,
                onAdd = onAdd,
                onToggleCompare = onToggleCompare,
                onOpen = onOpen,
                tileWidth = 128.dp
            )
        }
    }
}

@Composable
internal fun DiscoverPosterTile(
    item: MediaItemEntity,
    isTracked: Boolean,
    isInCompare: Boolean,
    compareQueueCount: Int,
    commentCount: Int = 0,
    onAdd: () -> Unit,
    onToggleCompare: () -> Unit,
    onOpen: () -> Unit,
    tileWidth: androidx.compose.ui.unit.Dp = 130.dp
) {
    val strings = LocalAppStrings.current
    var menuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .width(tileWidth)
            .clickable(onClick = onOpen)
            .testTag("discover_tile_${item.id}"),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = if (isInCompare) {
                BorderStroke(2.dp, MaterialTheme.colorScheme.secondary)
            } else if (isTracked) {
                BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
            } else {
                BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            },
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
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
                        .fillMaxWidth()
                        .fillMaxHeight(0.32f)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.48f), Color.Transparent)
                            )
                        )
                )

                item.rating?.let { r ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Black.copy(alpha = 0.72f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(7.dp)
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
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                        }
                    }
                }

                Box(modifier = Modifier.align(Alignment.TopEnd)) {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag("discover_tile_add_${item.id}")
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = when {
                                isInCompare -> MaterialTheme.colorScheme.secondary
                                isTracked -> MaterialTheme.colorScheme.primary
                                else -> Color.Black.copy(alpha = 0.65f)
                            }
                        ) {
                            Icon(
                                imageVector = if (isTracked || isInCompare) Icons.Outlined.Check else Icons.Outlined.Add,
                                contentDescription = strings.addMedia,
                                tint = Color.White,
                                modifier = Modifier
                                    .padding(5.dp)
                                    .size(14.dp)
                            )
                        }
                    }
                    MediaAddActionMenu(
                        expanded = menuExpanded,
                        isTracked = isTracked,
                        isInCompare = isInCompare,
                        compareCount = compareQueueCount,
                        onDismiss = { menuExpanded = false },
                        onToggleLibrary = onAdd,
                        onToggleCompare = onToggleCompare
                    )
                }

                if (commentCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Black.copy(alpha = 0.74f),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(7.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Outlined.Forum,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(10.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "$commentCount",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = buildList {
                    if (item.year.isNotBlank()) add(item.year)
                    add(item.mediaType)
                }.joinToString(" • "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun DiscoverSearchResultCard(
    item: MediaItemEntity,
    isTracked: Boolean,
    isInCompare: Boolean,
    compareQueueCount: Int,
    onOpen: () -> Unit,
    onAddToLibrary: () -> Unit,
    onToggleCompare: () -> Unit,
    onScanComments: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    var menuExpanded by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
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
                        .size(width = 56.dp, height = 82.dp)
                        .clip(RoundedCornerShape(11.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(width = 56.dp, height = 82.dp)
                        .clip(RoundedCornerShape(11.dp))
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
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Star,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(11.dp)
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Text(
                                    text = "%.1f".format(r),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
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

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("discover_search_add_${item.id}")
                ) {
                    Icon(
                        imageVector = if (isTracked || isInCompare) Icons.Outlined.Check else Icons.Outlined.Add,
                        contentDescription = strings.addMedia,
                        tint = if (isInCompare) MaterialTheme.colorScheme.secondary else if (isTracked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
                MediaAddActionMenu(
                    expanded = menuExpanded,
                    isTracked = isTracked,
                    isInCompare = isInCompare,
                    compareCount = compareQueueCount,
                    onDismiss = { menuExpanded = false },
                    onToggleLibrary = onAddToLibrary,
                    onToggleCompare = onToggleCompare
                )
            }
        }
    }
}
