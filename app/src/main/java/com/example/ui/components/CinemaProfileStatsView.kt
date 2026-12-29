package com.example.ui.components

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AggregatedCommentEntity
import com.example.data.local.MediaItemEntity
import com.example.data.local.UserPreferences
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppStrings
import com.example.ui.theme.SentimentPositive

private data class CinemaBadge(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val current: Int,
    val target: Int
) {
    val unlocked: Boolean get() = current >= target
}

@Composable
fun CinemaProfileStatsView(
    trackedMedia: List<MediaItemEntity>,
    allComments: List<AggregatedCommentEntity>,
    preferences: UserPreferences,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val isTr = preferences.language == AppLanguage.TR
    val savedCount = remember(allComments) { allComments.count { it.isFavorite } }
    val bestStreak = remember(preferences) {
        maxOf(preferences.gameBestStreak, preferences.higherLowerBestStreak)
    }

    val topGenres = remember(trackedMedia) {
        trackedMedia
            .flatMap { it.genresCsv.split(",") }
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(5)
    }
    val distinctGenreCount = remember(trackedMedia) {
        trackedMedia
            .flatMap { it.genresCsv.split(",") }
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() }
            .toSet()
            .size
    }

    val topSources = remember(allComments) {
        allComments
            .map { it.sourceName.trim() }
            .filter { it.isNotBlank() }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(5)
    }

    val badges = remember(trackedMedia.size, savedCount, distinctGenreCount, allComments.size, preferences, isTr) {
        listOf(
            CinemaBadge(
                id = "collector",
                title = if (isTr) "Koleksiyoncu" else "Collector",
                subtitle = if (isTr) "5+ yapım takip et" else "Track 5+ titles",
                icon = Icons.Outlined.Movie,
                current = trackedMedia.size,
                target = 5
            ),
            CinemaBadge(
                id = "quote_hunter",
                title = if (isTr) "Alıntı Avcısı" else "Quote Hunter",
                subtitle = if (isTr) "3+ yorum kaydet" else "Save 3+ reviews",
                icon = Icons.Outlined.Bookmark,
                current = savedCount,
                target = 3
            ),
            CinemaBadge(
                id = "genre_explorer",
                title = if (isTr) "Tür Gezgini" else "Genre Explorer",
                subtitle = if (isTr) "4+ farklı tür" else "4+ distinct genres",
                icon = Icons.Outlined.Category,
                current = distinctGenreCount,
                target = 4
            ),
            CinemaBadge(
                id = "review_scout",
                title = if (isTr) "Yorum Kaşifi" else "Review Scout",
                subtitle = if (isTr) "25+ yorum topla" else "Gather 25+ reviews",
                icon = Icons.Outlined.Explore,
                current = allComments.size,
                target = 25
            ),
            CinemaBadge(
                id = "guess_streak",
                title = if (isTr) "Tahmin Ustası" else "Guess Master",
                subtitle = if (isTr) "Hangi Yapım 3+ seri" else "3+ Guess streak",
                icon = Icons.Outlined.LocalFireDepartment,
                current = preferences.gameBestStreak,
                target = 3
            ),
            CinemaBadge(
                id = "rating_guru",
                title = if (isTr) "Puan Gurmesi" else "Rating Guru",
                subtitle = if (isTr) "Yüksek/Düşük 3+ seri" else "3+ Higher/Lower",
                icon = Icons.Outlined.Star,
                current = preferences.higherLowerBestStreak,
                target = 3
            )
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("library_stats_view"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 20.dp)
    ) {
        // 2x2 KPI Counters
        item(key = "stats_kpis") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProfileKpiCard(
                        icon = Icons.Outlined.Movie,
                        value = "${trackedMedia.size}",
                        label = strings.statsTrackedLabel,
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    ProfileKpiCard(
                        icon = Icons.Outlined.Bookmark,
                        value = "$savedCount",
                        label = strings.statsSavedLabel,
                        accent = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProfileKpiCard(
                        icon = Icons.Outlined.Forum,
                        value = "${allComments.size}",
                        label = strings.statsReviewsLabel,
                        accent = SentimentPositive,
                        modifier = Modifier.weight(1f)
                    )
                    ProfileKpiCard(
                        icon = Icons.Outlined.EmojiEvents,
                        value = "$bestStreak",
                        label = "${strings.statsGameBestLabel} (${preferences.gameTotalCorrect}✓)",
                        accent = Color(0xFFFFC25C),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Favorite Genres Card
        item(key = "stats_genres") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Category,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = strings.statsFavoriteGenresTitle,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                    if (topGenres.isEmpty()) {
                        Text(
                            text = strings.statsEmptyGenres,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val maxCount = topGenres.first().value.coerceAtLeast(1)
                        topGenres.forEach { (genre, count) ->
                            HorizontalStatBarRow(
                                label = genre,
                                count = count,
                                fraction = count.toFloat() / maxCount.toFloat(),
                                barColor = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }
        }

        // Top Read Sources Card
        item(key = "stats_sources") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Public,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = strings.statsTopSourcesTitle,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                    if (topSources.isEmpty()) {
                        Text(
                            text = strings.statsEmptySources,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val maxCount = topSources.first().value.coerceAtLeast(1)
                        topSources.forEach { (source, count) ->
                            HorizontalStatBarRow(
                                label = source,
                                count = count,
                                fraction = count.toFloat() / maxCount.toFloat(),
                                barColor = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        // Unlockable Cinema Badges Card
        item(key = "stats_badges") {
            val unlockedCount = badges.count { it.unlocked }
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.EmojiEvents,
                                contentDescription = null,
                                tint = Color(0xFFFFC25C),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = strings.statsBadgesTitle,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                        Text(
                            text = "$unlockedCount / ${badges.size}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }

                    badges.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEach { badge ->
                                CinemaBadgeTile(
                                    badge = badge,
                                    unlockedText = strings.statsUnlockedLabel,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileKpiCard(
    icon: ImageVector,
    value: String,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.32f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = accent.copy(alpha = 0.16f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier
                        .padding(8.dp)
                        .size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun HorizontalStatBarRow(
    label: String,
    count: Int,
    fraction: Float,
    barColor: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "$count",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = barColor
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0.08f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(4.dp))
                    .background(barColor)
            )
        }
    }
}

@Composable
private fun CinemaBadgeTile(
    badge: CinemaBadge,
    unlockedText: String,
    modifier: Modifier = Modifier
) {
    val activeAccent = Color(0xFFFFC25C)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (badge.unlocked) activeAccent.copy(alpha = 0.12f)
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            width = 1.dp,
            color = if (badge.unlocked) activeAccent.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier.testTag("cinema_badge_${badge.id}")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = badge.icon,
                    contentDescription = null,
                    tint = if (badge.unlocked) activeAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (badge.unlocked) unlockedText else "${badge.current.coerceAtMost(badge.target)}/${badge.target}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (badge.unlocked) activeAccent else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = badge.title,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = if (badge.unlocked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = badge.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
