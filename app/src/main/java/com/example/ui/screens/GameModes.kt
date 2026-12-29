package com.example.ui.screens

import android.content.Intent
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.AggregatedCommentEntity
import com.example.i18n.LocalAppStrings
import com.example.ui.components.looksTurkishQuick
import com.example.ui.theme.SentimentNegative
import com.example.ui.theme.SentimentNegativeBg
import com.example.ui.theme.SentimentPositive
import com.example.ui.theme.SentimentPositiveBg
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.random.Random

internal data class GameMediaCandidate(
    val title: String,
    val originalTitle: String = "",
    val posterUrl: String = "",
    val year: String = "",
    val mediaType: String = "TV",
    val genresCsv: String = "",
    val rating: Double? = null
)

internal val fallbackRatedPool = listOf(
    GameMediaCandidate("Breaking Bad", posterUrl = "https://images.metahub.space/poster/medium/tt0903747/img", year = "2008", mediaType = "TV", genresCsv = "Suç, Dram", rating = 9.5),
    GameMediaCandidate("Chernobyl", posterUrl = "https://images.metahub.space/poster/medium/tt7366338/img", year = "2019", mediaType = "TV", genresCsv = "Tarih, Dram", rating = 9.3),
    GameMediaCandidate("The Sopranos", posterUrl = "https://images.metahub.space/poster/medium/tt0141842/img", year = "1999", mediaType = "TV", genresCsv = "Suç, Dram", rating = 9.2),
    GameMediaCandidate("Better Call Saul", posterUrl = "https://images.metahub.space/poster/medium/tt3032476/img", year = "2015", mediaType = "TV", genresCsv = "Suç, Dram", rating = 9.0),
    GameMediaCandidate("Şahsiyet", posterUrl = "https://images.metahub.space/poster/medium/tt7920978/img", year = "2018", mediaType = "TV", genresCsv = "Suç, Dram", rating = 9.0),
    GameMediaCandidate("Gibi", posterUrl = "https://images.metahub.space/poster/medium/tt13675832/img", year = "2021", mediaType = "TV", genresCsv = "Komedi", rating = 9.0),
    GameMediaCandidate("True Detective", posterUrl = "https://images.metahub.space/poster/medium/tt2356777/img", year = "2014", mediaType = "TV", genresCsv = "Suç, Gizem", rating = 8.9),
    GameMediaCandidate("Succession", posterUrl = "https://images.metahub.space/poster/medium/tt7660850/img", year = "2018", mediaType = "TV", genresCsv = "Dram", rating = 8.8),
    GameMediaCandidate("Inception", posterUrl = "https://images.metahub.space/poster/medium/tt1375666/img", year = "2010", mediaType = "MOVIE", genresCsv = "Bilim Kurgu, Aksiyon", rating = 8.8),
    GameMediaCandidate("Interstellar", posterUrl = "https://images.metahub.space/poster/medium/tt0816692/img", year = "2014", mediaType = "MOVIE", genresCsv = "Bilim Kurgu, Dram", rating = 8.7),
    GameMediaCandidate("Dark", posterUrl = "https://images.metahub.space/poster/medium/tt5753856/img", year = "2017", mediaType = "TV", genresCsv = "Bilim Kurgu, Gizem", rating = 8.7),
    GameMediaCandidate("The Last of Us", posterUrl = "https://images.metahub.space/poster/medium/tt3581920/img", year = "2023", mediaType = "TV", genresCsv = "Dram, Aksiyon", rating = 8.7),
    GameMediaCandidate("Severance", posterUrl = "https://images.metahub.space/poster/medium/tt11280740/img", year = "2022", mediaType = "TV", genresCsv = "Bilim Kurgu, Gerilim", rating = 8.7),
    GameMediaCandidate("Shogun", posterUrl = "https://images.metahub.space/poster/medium/tt2788316/img", year = "2024", mediaType = "TV", genresCsv = "Tarih, Dram", rating = 8.6),
    GameMediaCandidate("The Bear", posterUrl = "https://images.metahub.space/poster/medium/tt14452776/img", year = "2022", mediaType = "TV", genresCsv = "Dram, Komedi", rating = 8.6),
    GameMediaCandidate("Black Mirror", posterUrl = "https://images.metahub.space/poster/medium/tt2085059/img", year = "2011", mediaType = "TV", genresCsv = "Bilim Kurgu, Gerilim", rating = 8.7),
    GameMediaCandidate("Parasite", posterUrl = "https://images.metahub.space/poster/medium/tt6751668/img", year = "2019", mediaType = "MOVIE", genresCsv = "Gerilim, Dram", rating = 8.5),
    GameMediaCandidate("Whiplash", posterUrl = "https://images.metahub.space/poster/medium/tt2582802/img", year = "2014", mediaType = "MOVIE", genresCsv = "Müzik, Dram", rating = 8.5),
    GameMediaCandidate("The Prestige", posterUrl = "https://images.metahub.space/poster/medium/tt0482571/img", year = "2006", mediaType = "MOVIE", genresCsv = "Gizem, Dram", rating = 8.5),
    GameMediaCandidate("Dune: Part Two", posterUrl = "https://images.metahub.space/poster/medium/tt15239678/img", year = "2024", mediaType = "MOVIE", genresCsv = "Bilim Kurgu, Macera", rating = 8.5),
    GameMediaCandidate("Oppenheimer", posterUrl = "https://images.metahub.space/poster/medium/tt15398776/img", year = "2023", mediaType = "MOVIE", genresCsv = "Biyografi, Dram", rating = 8.3),
    GameMediaCandidate("Shutter Island", posterUrl = "https://images.metahub.space/poster/medium/tt1130884/img", year = "2010", mediaType = "MOVIE", genresCsv = "Gizem, Gerilim", rating = 8.2),
    GameMediaCandidate("Prens", posterUrl = "https://images.metahub.space/poster/medium/tt16409644/img", year = "2023", mediaType = "TV", genresCsv = "Komedi, Tarih", rating = 8.3),
    GameMediaCandidate("Kış Uykusu", posterUrl = "https://images.metahub.space/poster/medium/tt2758880/img", year = "2014", mediaType = "MOVIE", genresCsv = "Dram", rating = 8.0),
    GameMediaCandidate("Fallout", posterUrl = "https://images.metahub.space/poster/medium/tt12637874/img", year = "2024", mediaType = "TV", genresCsv = "Bilim Kurgu, Aksiyon", rating = 8.3),
    GameMediaCandidate("Silo", posterUrl = "https://images.metahub.space/poster/medium/tt14688458/img", year = "2023", mediaType = "TV", genresCsv = "Bilim Kurgu, Dram", rating = 8.1),
    GameMediaCandidate("The White Lotus", posterUrl = "https://images.metahub.space/poster/medium/tt13406094/img", year = "2021", mediaType = "TV", genresCsv = "Komedi, Dram", rating = 8.0)
)

internal fun redactTitleInQuote(text: String, title: String, originalTitle: String = ""): String {
    var result = text
    val phrases = buildList {
        if (title.trim().length >= 3) add(title.trim())
        if (originalTitle.trim().length >= 3 && !originalTitle.equals(title, ignoreCase = true)) {
            add(originalTitle.trim())
        }
        title.split(Regex("[\\s:–\\-]+"))
            .map { it.trim() }
            .filter { it.length >= 5 }
            .forEach { add(it) }
    }.distinctBy { it.lowercase() }.sortedByDescending { it.length }

    for (phrase in phrases) {
        val pattern = Regex("(?iu)(?<![\\p{L}\\p{N}])${Regex.escape(phrase)}(?![\\p{L}\\p{N}])")
        result = result.replace(pattern, "██████")
    }
    return result
}

@Composable
internal fun HigherLowerDuelSection(
    candidatePool: List<GameMediaCandidate>,
    bestStreak: Int,
    onRecordStreak: (Int) -> Unit,
    onOpenMediaByTitle: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    var roundIndex by rememberSaveable { mutableIntStateOf(0) }
    var pickedSide by rememberSaveable { mutableStateOf<Int?>(null) } // 0 = left, 1 = right
    var streak by rememberSaveable { mutableIntStateOf(0) }

    // Filter to rated titles that have poster images so the duel is purely visual with real posters
    val ratedPool = remember(candidatePool) {
        candidatePool
            .filter { it.rating != null && it.rating > 0.0 && it.posterUrl.isNotBlank() }
            .distinctBy { it.title.trim().lowercase() }
            .sortedBy { it.title.trim().lowercase() }
    }

    val currentPair = remember(ratedPool, roundIndex) {
        if (ratedPool.size < 2) {
            null
        } else {
            val rng = Random(roundIndex * 97 + ratedPool.size * 13 + 41)
            val shuffled = ratedPool.shuffled(rng)
            val first = shuffled.first()
            val second = shuffled.drop(1).firstOrNull {
                abs((it.rating ?: 0.0) - (first.rating ?: 0.0)) >= 0.2
            } ?: shuffled[1]
            first to second
        }
    }

    if (currentPair == null) return
    val (left, right) = currentPair
    val leftRating = left.rating ?: 0.0
    val rightRating = right.rating ?: 0.0
    val isAnswered = pickedSide != null
    val isCorrect = when (pickedSide) {
        0 -> leftRating >= rightRating
        1 -> rightRating >= leftRating
        else -> false
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Streak & Best Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LocalFireDepartment,
                        contentDescription = strings.gameStreakLabel,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = strings.gameStreakLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "$streak",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.EmojiEvents,
                        contentDescription = strings.gameBestStreakLabel,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = strings.gameBestStreakLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${maxOf(bestStreak, streak)}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }

        // Prompt Banner
        Text(
            text = strings.hlPrompt,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        // Pure Poster Duel Cards with centered VS badge
        Box(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PosterDuelCard(
                    candidate = left,
                    isRevealed = isAnswered,
                    isWinner = isAnswered && leftRating >= rightRating,
                    isPickedWrong = isAnswered && pickedSide == 0 && leftRating < rightRating,
                    onClick = {
                        if (!isAnswered) {
                            pickedSide = 0
                            if (leftRating >= rightRating) {
                                streak++
                                onRecordStreak(streak)
                            } else {
                                streak = 0
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("hl_poster_left")
                )

                PosterDuelCard(
                    candidate = right,
                    isRevealed = isAnswered,
                    isWinner = isAnswered && rightRating >= leftRating,
                    isPickedWrong = isAnswered && pickedSide == 1 && rightRating < leftRating,
                    onClick = {
                        if (!isAnswered) {
                            pickedSide = 1
                            if (rightRating >= leftRating) {
                                streak++
                                onRecordStreak(streak)
                            } else {
                                streak = 0
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("hl_poster_right")
                )
            }

            // Floating VS Badge
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondary,
                border = BorderStroke(3.dp, MaterialTheme.colorScheme.background),
                modifier = Modifier
                    .size(44.dp)
                    .align(Alignment.Center)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "VS",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSecondary
                    )
                }
            }
        }

        // Result + Inspect + Next Duel
        if (isAnswered) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isCorrect) SentimentPositiveBg else SentimentNegativeBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isCorrect) strings.hlCorrectFeedback else strings.hlWrongFeedback,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isCorrect) SentimentPositive else SentimentNegative,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onOpenMediaByTitle(left.title) },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text(left.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = { onOpenMediaByTitle(right.title) },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text(right.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            Button(
                onClick = {
                    pickedSide = null
                    roundIndex++
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("hl_next_duel_btn")
            ) {
                Text(strings.hlNextDuel, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun PosterDuelCard(
    candidate: GameMediaCandidate,
    isRevealed: Boolean,
    isWinner: Boolean,
    isPickedWrong: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = when {
        !isRevealed -> MaterialTheme.colorScheme.outlineVariant
        isWinner -> SentimentPositive
        isPickedWrong -> SentimentNegative
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(if (isRevealed && (isWinner || isPickedWrong)) 2.5.dp else 1.dp, borderColor),
        modifier = modifier
            .aspectRatio(2f / 3.1f)
            .clip(RoundedCornerShape(20.dp))
            .clickable(enabled = !isRevealed, onClick = onClick)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = candidate.posterUrl,
                contentDescription = candidate.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = if (isRevealed) 0.45f else 0.15f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.88f)
                            )
                        )
                    )
            )

            // Revealed IMDb Rating Badge at Top
            if (isRevealed && candidate.rating != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isWinner) SentimentPositive else Color.Black.copy(alpha = 0.82f),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Star,
                            contentDescription = null,
                            tint = if (isWinner) Color.White else Color(0xFFFFC25C),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "%.1f".format(candidate.rating),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = Color.White
                        )
                    }
                }
            }

            // Bottom Title + Year overlay
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomStart)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = candidate.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (candidate.year.isNotBlank()) {
                    Text(
                        text = candidate.year,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }
            }
        }
    }
}

@Composable
internal fun DailyFiveChallengeSection(
    comments: List<AggregatedCommentEntity>,
    candidatePool: List<GameMediaCandidate>,
    candidateLookup: Map<String, GameMediaCandidate>,
    savedDate: String,
    savedResultsCsv: String,
    isFetchingMore: Boolean,
    translatingCommentIds: Set<String>,
    autoTranslateToTurkish: Boolean,
    onSaveDailyResult: (dateKey: String, resultsCsv: String) -> Unit,
    onFetchMoreQuestions: () -> Unit,
    onTranslateComment: (AggregatedCommentEntity) -> Unit,
    onOpenMediaByTitle: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current

    val todayKey = remember {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }
    val todayDisplay = remember {
        SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(Date())
    }

    val savedTodayList = remember(savedDate, savedResultsCsv, todayKey) {
        if (savedDate == todayKey && savedResultsCsv.isNotBlank()) {
            savedResultsCsv.split(",").mapNotNull {
                when (it.trim()) {
                    "1" -> true
                    "0" -> false
                    else -> null
                }
            }
        } else {
            emptyList()
        }
    }

    val dailyQuestions = remember(comments, todayKey) {
        val eligible = comments
            .filter { it.mediaTitle.isNotBlank() && it.content.trim().length >= 24 }
            .sortedBy { it.id }
        val rng = Random(todayKey.hashCode())
        eligible
            .groupBy { it.mediaTitle.trim().lowercase() }
            .toSortedMap()
            .values
            .map { it.shuffled(rng).first() }
            .shuffled(rng)
            .take(5)
            .let { distinct5 ->
                if (distinct5.size >= 5) distinct5
                else (distinct5 + eligible.filterNot { e -> distinct5.any { it.id == e.id } }.shuffled(rng)).take(5)
            }
    }

    val results = remember(todayKey, savedTodayList) {
        mutableStateListOf<Boolean>().apply { addAll(savedTodayList) }
    }
    var selectedChoice by remember(results.size) { mutableStateOf<String?>(null) }
    var showTranslatedQuote by remember(results.size) { mutableStateOf(true) }

    val totalSteps = dailyQuestions.size.coerceAtMost(5)
    val isCompleted = totalSteps > 0 && results.size >= totalSteps

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Daily Header + 5 Wordle-style Progress Boxes
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                            imageVector = Icons.Outlined.CalendarToday,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = strings.dailyTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                    Text(
                        text = todayDisplay,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }

                // 5 Progress Tiles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (i in 0 until 5) {
                        val res = results.getOrNull(i)
                        val isCurrent = !isCompleted && i == results.size
                        val bg = when {
                            res == true -> SentimentPositive
                            res == false -> SentimentNegative
                            isCurrent -> MaterialTheme.colorScheme.secondaryContainer
                            else -> MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                        val border = if (isCurrent) MaterialTheme.colorScheme.secondary else Color.Transparent
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = bg,
                            border = BorderStroke(1.5.dp, border),
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${i + 1}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (res != null) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        if (dailyQuestions.size < 3) {
            // Need more comments to start Daily 5
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(strings.gameEmptyTitle, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                    Text(
                        strings.gameEmptyDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = onFetchMoreQuestions,
                        enabled = !isFetchingMore,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        if (isFetchingMore) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        } else {
                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.gameLoadMoreQuestions)
                    }
                }
            }
        } else if (isCompleted) {
            // Completed Daily 5 Scorecard + Native Emoji Share
            val correctCount = results.count { it }
            val emojiGrid = results.joinToString("") { if (it) "\uD83D\uDFE9" else "\uD83D\uDFE5" }
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("daily5_completed_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.EmojiEvents,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = strings.dailyCompletedTitle,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "$correctCount / $totalSteps",
                        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = emojiGrid,
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = strings.dailyCompletedDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = {
                            val shareText = "Yorumlar • ${strings.gameModeDaily5} ($todayDisplay)\n$emojiGrid  $correctCount/$totalSteps"
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(intent, strings.dailyShareResult))
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("daily5_share_btn")
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.dailyShareResult, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        } else {
            // Active Daily Question
            val qIndex = results.size
            val question = dailyQuestions[qIndex]
            val correctCandidate = candidateLookup[question.mediaTitle.trim().lowercase()]
                ?: GameMediaCandidate(title = question.mediaTitle.trim())
            val choices = remember(question.id, candidatePool) {
                val rng = Random(question.id.hashCode() xor todayKey.hashCode())
                val others = candidatePool.filter {
                    !it.title.trim().equals(correctCandidate.title.trim(), ignoreCase = true)
                }
                val sameType = others.filter { it.mediaType == correctCandidate.mediaType }.shuffled(rng)
                val distractors = (sameType + others.shuffled(rng))
                    .distinctBy { it.title.trim().lowercase() }
                    .take(2)
                (listOf(correctCandidate) + distractors).shuffled(rng)
            }

            val canTranslate = remember(question.content) { !looksTurkishQuick(question.content) }
            val hasTranslation = question.translatedContentTr.isNotBlank()
            val isTranslating = question.id in translatingCommentIds

            LaunchedEffect(question.id, autoTranslateToTurkish, canTranslate, question.translatedContentTr) {
                if (autoTranslateToTurkish && canTranslate && question.translatedContentTr.isBlank() && !isTranslating) {
                    onTranslateComment(question)
                }
            }

            val isAnswered = selectedChoice != null
            val isCurrentCorrect = isAnswered && selectedChoice.equals(correctCandidate.title, ignoreCase = true)
            val rawQuote = if (hasTranslation && showTranslatedQuote) question.translatedContentTr else question.content
            val quoteText = if (isAnswered) rawQuote else redactTitleInQuote(rawQuote, correctCandidate.title, correctCandidate.originalTitle)

            // Quote Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${strings.dailyQuestionProgress} ${qIndex + 1}/$totalSteps",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = question.sourceName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.FormatQuote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = quoteText,
                            style = MaterialTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (canTranslate) {
                        Surface(
                            onClick = {
                                if (hasTranslation) showTranslatedQuote = !showTranslatedQuote
                                else if (!isTranslating) onTranslateComment(question)
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (isTranslating) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                    Text(strings.translatingComment, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                } else {
                                    Icon(Icons.Outlined.Translate, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = when {
                                            !hasTranslation -> strings.translateToTurkish
                                            showTranslatedQuote -> strings.showOriginalText
                                            else -> strings.showTranslatedText
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3 Choices
            choices.forEachIndexed { idx, opt ->
                val isCorrectOpt = opt.title.equals(correctCandidate.title, ignoreCase = true)
                val isSelectedOpt = selectedChoice.equals(opt.title, ignoreCase = true)
                val border = when {
                    !isAnswered -> MaterialTheme.colorScheme.outlineVariant
                    isCorrectOpt -> SentimentPositive
                    isSelectedOpt -> SentimentNegative
                    else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                }
                val bg = when {
                    !isAnswered -> MaterialTheme.colorScheme.surfaceContainer
                    isCorrectOpt -> SentimentPositiveBg.copy(alpha = 0.7f)
                    isSelectedOpt -> SentimentNegativeBg.copy(alpha = 0.7f)
                    else -> MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.55f)
                }
                Surface(
                    onClick = {
                        if (!isAnswered) {
                            selectedChoice = opt.title
                        }
                    },
                    enabled = !isAnswered,
                    shape = RoundedCornerShape(16.dp),
                    color = bg,
                    border = BorderStroke(if (isAnswered && (isCorrectOpt || isSelectedOpt)) 2.dp else 1.dp, border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 64.dp)
                        .testTag("daily5_choice_$idx")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.size(width = 40.dp, height = 54.dp)
                        ) {
                            if (opt.posterUrl.isNotBlank()) {
                                AsyncImage(
                                    model = opt.posterUrl,
                                    contentDescription = opt.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (opt.mediaType.equals("MOVIE", true)) Icons.Outlined.Movie else Icons.Outlined.Tv,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = opt.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (isAnswered && isCorrectOpt) {
                            Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = SentimentPositive, modifier = Modifier.size(22.dp))
                        } else if (isAnswered && isSelectedOpt) {
                            Icon(Icons.Outlined.Close, contentDescription = null, tint = SentimentNegative, modifier = Modifier.size(22.dp))
                        }
                    }
                }
            }

            if (isAnswered) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onOpenMediaByTitle(correctCandidate.title) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text(strings.gameInspectMedia, maxLines = 1)
                    }
                    Button(
                        onClick = {
                            results.add(isCurrentCorrect)
                            val csv = results.joinToString(",") { if (it) "1" else "0" }
                            onSaveDailyResult(todayKey, csv)
                            selectedChoice = null
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("daily5_next_btn")
                    ) {
                        Text(strings.gameNextQuestion, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
