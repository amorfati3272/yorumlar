package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.AggregatedCommentEntity
import com.example.data.local.MediaItemEntity
import com.example.data.network.DiscoverCatalog
import com.example.i18n.LocalAppStrings
import com.example.ui.components.looksTurkishQuick
import com.example.ui.theme.SentimentNegative
import com.example.ui.theme.SentimentNegativeBg
import com.example.ui.theme.SentimentPositive
import com.example.ui.theme.SentimentPositiveBg
import kotlin.random.Random

private enum class CinemaGameMode {
    GUESS_TITLE,
    HIGHER_LOWER,
    DAILY_FIVE
}

@Composable
fun CommentGameScreen(
    comments: List<AggregatedCommentEntity>,
    discoverCatalog: DiscoverCatalog,
    mediaLibrary: List<MediaItemEntity>,
    bestStreak: Int,
    totalCorrect: Int,
    higherLowerBestStreak: Int,
    dailyChallengeDate: String,
    dailyChallengeResultsCsv: String,
    autoTranslateToTurkish: Boolean,
    isFetchingMore: Boolean,
    translatingCommentIds: Set<String>,
    onRecordAnswer: (isCorrect: Boolean, currentStreak: Int) -> Unit,
    onRecordHigherLowerStreak: (Int) -> Unit,
    onSaveDailyChallenge: (dateKey: String, resultsCsv: String) -> Unit,
    onFetchMoreQuestions: () -> Unit,
    onTranslateComment: (AggregatedCommentEntity) -> Unit,
    onOpenMediaByTitle: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    var activeMode by rememberSaveable { mutableStateOf(CinemaGameMode.GUESS_TITLE) }

    var sessionSeed by rememberSaveable { mutableIntStateOf(1) }
    var questionIndex by rememberSaveable { mutableIntStateOf(0) }
    var selectedChoiceTitle by rememberSaveable { mutableStateOf<String?>(null) }
    var showHint by rememberSaveable { mutableStateOf(false) }
    var sessionStreak by rememberSaveable { mutableIntStateOf(0) }
    var sessionCorrect by rememberSaveable { mutableIntStateOf(0) }
    var showTranslatedQuote by rememberSaveable { mutableStateOf(true) }

    // Build unified media metadata pool (posters, years, genres, real IMDb ratings)
    val candidatePool = remember(discoverCatalog, mediaLibrary, comments) {
        val map = LinkedHashMap<String, GameMediaCandidate>()
        fun putCandidate(c: GameMediaCandidate) {
            val key = c.title.trim().lowercase()
            if (key.isBlank()) return
            val prev = map[key]
            if (prev == null) {
                map[key] = c
            } else {
                map[key] = prev.copy(
                    originalTitle = prev.originalTitle.ifBlank { c.originalTitle },
                    posterUrl = prev.posterUrl.ifBlank { c.posterUrl },
                    year = prev.year.ifBlank { c.year },
                    genresCsv = prev.genresCsv.ifBlank { c.genresCsv },
                    rating = prev.rating ?: c.rating
                )
            }
        }
        mediaLibrary.forEach { m ->
            putCandidate(GameMediaCandidate(m.title, m.originalTitle, m.posterUrl, m.year, m.mediaType, m.genresCsv, m.rating))
        }
        discoverCatalog.rows.flatMap { it.items }.forEach { m ->
            putCandidate(GameMediaCandidate(m.title, m.originalTitle, m.posterUrl, m.year, m.mediaType, m.genresCsv, m.rating))
        }
        discoverCatalog.airingToday.forEach { a ->
            putCandidate(GameMediaCandidate(a.showTitle, posterUrl = a.posterUrl, mediaType = "TV"))
        }
        comments.forEach { c ->
            if (c.mediaTitle.isNotBlank()) {
                putCandidate(GameMediaCandidate(c.mediaTitle))
            }
        }
        fallbackRatedPool.forEach { putCandidate(it) }
        map.values.toList()
    }

    val candidateLookup = remember(candidatePool) {
        candidatePool.associateBy { it.title.trim().lowercase() }
    }

    val playableQuestions = remember(comments, sessionSeed) {
        val eligible = comments
            .filter { c -> c.mediaTitle.isNotBlank() && c.content.trim().length >= 24 }
            .sortedBy { it.id }
        val rng = Random(sessionSeed * 31 + 7)
        val buckets = eligible
            .groupBy { it.mediaTitle.trim().lowercase() }
            .toSortedMap()
            .values
            .map { it.shuffled(rng).toMutableList() }
            .shuffled(rng)
            .toMutableList()
        val interleaved = ArrayList<AggregatedCommentEntity>(eligible.size)
        while (buckets.isNotEmpty()) {
            val iter = buckets.iterator()
            while (iter.hasNext()) {
                val b = iter.next()
                if (b.isNotEmpty()) interleaved.add(b.removeAt(0))
                if (b.isEmpty()) iter.remove()
            }
        }
        interleaved
    }

    val currentQuestion = playableQuestions.getOrNull(
        if (playableQuestions.isEmpty()) 0 else questionIndex % playableQuestions.size
    )

    val currentChoices = remember(currentQuestion?.id, candidatePool) {
        if (currentQuestion == null) {
            emptyList()
        } else {
            val correctKey = currentQuestion.mediaTitle.trim().lowercase()
            val correctCandidate = candidateLookup[correctKey]
                ?: GameMediaCandidate(title = currentQuestion.mediaTitle.trim())
            val rng = Random(currentQuestion.id.hashCode() xor sessionSeed)
            val otherCandidates = candidatePool.filter {
                !it.title.trim().equals(correctCandidate.title.trim(), ignoreCase = true) &&
                    !it.originalTitle.trim().equals(correctCandidate.title.trim(), ignoreCase = true)
            }
            val sameType = otherCandidates.filter { it.mediaType == correctCandidate.mediaType }.shuffled(rng)
            val anyType = otherCandidates.shuffled(rng)
            val distractors = (sameType + anyType)
                .distinctBy { it.title.trim().lowercase() }
                .take(2)
            (listOf(correctCandidate) + distractors).shuffled(rng)
        }
    }

    val correctCandidate = remember(currentQuestion?.id, candidateLookup) {
        currentQuestion?.let { q ->
            candidateLookup[q.mediaTitle.trim().lowercase()] ?: GameMediaCandidate(title = q.mediaTitle.trim())
        }
    }

    val isAnswered = selectedChoiceTitle != null
    val isCurrentCorrect = isAnswered &&
        correctCandidate != null &&
        selectedChoiceTitle.equals(correctCandidate.title, ignoreCase = true)

    val modeTabs = listOf(
        Triple(CinemaGameMode.GUESS_TITLE, strings.gameModeGuess, Icons.Outlined.SportsEsports),
        Triple(CinemaGameMode.HIGHER_LOWER, strings.gameModeHigherLower, Icons.Outlined.CompareArrows),
        Triple(CinemaGameMode.DAILY_FIVE, strings.gameModeDaily5, Icons.Outlined.CalendarToday)
    )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Header
            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SportsEsports,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(26.dp)
                        )
                        Text(
                            text = strings.gameTitle,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = strings.gameSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 3-Mode Game Hub Selector
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(modeTabs, key = { it.first.name }) { (mode, label, icon) ->
                        val selected = activeMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = { activeMode = mode },
                            leadingIcon = {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = label,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                containerColor = MaterialTheme.colorScheme.surfaceContainer
                            ),
                            modifier = Modifier.testTag("game_mode_tab_${mode.name}")
                        )
                    }
                }
            }

            when (activeMode) {
                CinemaGameMode.HIGHER_LOWER -> {
                    item(key = "higher_lower_mode") {
                        HigherLowerDuelSection(
                            candidatePool = candidatePool,
                            bestStreak = higherLowerBestStreak,
                            onRecordStreak = onRecordHigherLowerStreak,
                            onOpenMediaByTitle = onOpenMediaByTitle
                        )
                    }
                }

                CinemaGameMode.DAILY_FIVE -> {
                    item(key = "daily_five_mode") {
                        DailyFiveChallengeSection(
                            comments = comments,
                            candidatePool = candidatePool,
                            candidateLookup = candidateLookup,
                            savedDate = dailyChallengeDate,
                            savedResultsCsv = dailyChallengeResultsCsv,
                            isFetchingMore = isFetchingMore,
                            translatingCommentIds = translatingCommentIds,
                            autoTranslateToTurkish = autoTranslateToTurkish,
                            onSaveDailyResult = onSaveDailyChallenge,
                            onFetchMoreQuestions = onFetchMoreQuestions,
                            onTranslateComment = onTranslateComment,
                            onOpenMediaByTitle = onOpenMediaByTitle
                        )
                    }
                }

                CinemaGameMode.GUESS_TITLE -> {
                    // Compact 3-Stat Strip
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            GameStatPill(
                                icon = Icons.Outlined.CheckCircle,
                                label = strings.gameScoreLabel,
                                value = "$sessionCorrect ($totalCorrect)",
                                tint = SentimentPositive,
                                modifier = Modifier.weight(1f)
                            )
                            GameStatPill(
                                icon = Icons.Outlined.LocalFireDepartment,
                                label = strings.gameStreakLabel,
                                value = "$sessionStreak",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.weight(1f)
                            )
                            GameStatPill(
                                icon = Icons.Outlined.EmojiEvents,
                                label = strings.gameBestStreakLabel,
                                value = "${maxOf(bestStreak, sessionStreak)}",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (currentQuestion == null || correctCandidate == null || currentChoices.size < 3) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp, vertical = 36.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.SportsEsports,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(48.dp)
                                    )
                                    Text(
                                        text = strings.gameEmptyTitle,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = strings.gameEmptyDesc,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    Button(
                                        onClick = onFetchMoreQuestions,
                                        enabled = !isFetchingMore,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("game_empty_fetch_btn")
                                    ) {
                                        if (isFetchingMore) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp,
                                                color = MaterialTheme.colorScheme.onPrimary
                                            )
                                        } else {
                                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(strings.gameLoadMoreQuestions)
                                    }
                                }
                            }
                        }
                    } else {
                        item(key = "quote_${currentQuestion.id}") {
                            val hasTranslation = currentQuestion.translatedContentTr.isNotBlank()
                            val isTranslating = currentQuestion.id in translatingCommentIds
                            val canOfferTranslate = remember(currentQuestion.content) {
                                !looksTurkishQuick(currentQuestion.content)
                            }

                            LaunchedEffect(currentQuestion.id, autoTranslateToTurkish, canOfferTranslate, currentQuestion.translatedContentTr) {
                                if (autoTranslateToTurkish && canOfferTranslate && currentQuestion.translatedContentTr.isBlank() && !isTranslating) {
                                    onTranslateComment(currentQuestion)
                                }
                            }

                            val rawQuote = if (hasTranslation && showTranslatedQuote) {
                                currentQuestion.translatedContentTr
                            } else {
                                currentQuestion.content
                            }
                            val displayQuote = if (isAnswered) {
                                rawQuote
                            } else {
                                redactTitleInQuote(rawQuote, correctCandidate.title, correctCandidate.originalTitle)
                            }

                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(
                                    1.dp,
                                    when {
                                        !isAnswered -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
                                        isCurrentCorrect -> SentimentPositive.copy(alpha = 0.7f)
                                        else -> SentimentNegative.copy(alpha = 0.7f)
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("game_quote_card")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            Brush.linearGradient(
                                                colors = listOf(
                                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.22f),
                                                    MaterialTheme.colorScheme.surfaceContainer
                                                )
                                            )
                                        )
                                        .padding(18.dp)
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.secondaryContainer
                                            ) {
                                                Text(
                                                    text = currentQuestion.sourceName,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                                )
                                            }
                                            Text(
                                                text = "@${currentQuestion.author}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.FormatQuote,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary.copy(alpha = 0.8f),
                                                modifier = Modifier.size(26.dp)
                                            )
                                            Text(
                                                text = displayQuote,
                                                style = MaterialTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }

                                        AnimatedVisibility(visible = showHint) {
                                            val hintParts = listOfNotNull(
                                                if (correctCandidate.mediaType.equals("MOVIE", true)) strings.discoverFilterMovies else strings.discoverFilterShows,
                                                correctCandidate.year.takeIf { it.isNotBlank() },
                                                correctCandidate.genresCsv.takeIf { it.isNotBlank() }
                                            ).joinToString(" • ")
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Lightbulb,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.secondary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Text(
                                                        text = hintParts,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                                    )
                                                }
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (!isAnswered && !showHint) {
                                                Surface(
                                                    onClick = { showHint = true },
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                    modifier = Modifier
                                                        .defaultMinSize(minHeight = 48.dp)
                                                        .testTag("game_hint_btn")
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Outlined.Lightbulb,
                                                            contentDescription = strings.gameHintButton,
                                                            tint = MaterialTheme.colorScheme.secondary,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                        Text(
                                                            text = strings.gameHintButton,
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        )
                                                    }
                                                }
                                            }

                                            if (canOfferTranslate) {
                                                Surface(
                                                    onClick = {
                                                        if (hasTranslation) {
                                                            showTranslatedQuote = !showTranslatedQuote
                                                        } else if (!isTranslating) {
                                                            showTranslatedQuote = true
                                                            onTranslateComment(currentQuestion)
                                                        }
                                                    },
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                    modifier = Modifier
                                                        .defaultMinSize(minHeight = 48.dp)
                                                        .testTag("game_translate_btn")
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        if (isTranslating) {
                                                            CircularProgressIndicator(
                                                                modifier = Modifier.size(14.dp),
                                                                strokeWidth = 2.dp
                                                            )
                                                            Text(
                                                                text = strings.translatingComment,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.primary
                                                            )
                                                        } else {
                                                            Icon(
                                                                imageVector = Icons.Outlined.Translate,
                                                                contentDescription = strings.translateToTurkish,
                                                                tint = MaterialTheme.colorScheme.primary,
                                                                modifier = Modifier.size(16.dp)
                                                            )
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
                                }
                            }
                        }

                        // 3 Choices
                        currentChoices.forEachIndexed { idx, option ->
                            item(key = "choice_${currentQuestion.id}_${option.title}") {
                                val isCorrectOption = option.title.equals(correctCandidate.title, ignoreCase = true)
                                val isSelectedOption = selectedChoiceTitle.equals(option.title, ignoreCase = true)

                                val borderColor = when {
                                    !isAnswered -> MaterialTheme.colorScheme.outlineVariant
                                    isCorrectOption -> SentimentPositive
                                    isSelectedOption -> SentimentNegative
                                    else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                }
                                val cardBg = when {
                                    !isAnswered -> MaterialTheme.colorScheme.surfaceContainer
                                    isCorrectOption -> SentimentPositiveBg.copy(alpha = 0.7f)
                                    isSelectedOption -> SentimentNegativeBg.copy(alpha = 0.7f)
                                    else -> MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.55f)
                                }

                                Surface(
                                    onClick = {
                                        if (!isAnswered) {
                                            selectedChoiceTitle = option.title
                                            val correct = option.title.equals(correctCandidate.title, ignoreCase = true)
                                            val nextStreak = if (correct) sessionStreak + 1 else 0
                                            sessionStreak = nextStreak
                                            if (correct) sessionCorrect++
                                            onRecordAnswer(correct, nextStreak)
                                        }
                                    },
                                    enabled = !isAnswered,
                                    shape = RoundedCornerShape(16.dp),
                                    color = cardBg,
                                    border = BorderStroke(if (isAnswered && (isCorrectOption || isSelectedOption)) 2.dp else 1.dp, borderColor),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 68.dp)
                                        .testTag("game_choice_$idx")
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
                                            modifier = Modifier.size(width = 42.dp, height = 58.dp)
                                        ) {
                                            if (option.posterUrl.isNotBlank()) {
                                                AsyncImage(
                                                    model = option.posterUrl,
                                                    contentDescription = option.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = if (option.mediaType.equals("MOVIE", true)) Icons.Outlined.Movie else Icons.Outlined.Tv,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }
                                        }

                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                text = option.title,
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val meta = listOfNotNull(
                                                if (option.mediaType.equals("MOVIE", true)) strings.discoverFilterMovies else strings.discoverFilterShows,
                                                option.year.takeIf { it.isNotBlank() }
                                            ).joinToString(" • ")
                                            Text(
                                                text = meta,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        if (isAnswered && isCorrectOption) {
                                            Icon(
                                                imageVector = Icons.Outlined.CheckCircle,
                                                contentDescription = strings.gameCorrectFeedback,
                                                tint = SentimentPositive,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        } else if (isAnswered && isSelectedOption) {
                                            Icon(
                                                imageVector = Icons.Outlined.Close,
                                                contentDescription = strings.gameWrongFeedback,
                                                tint = SentimentNegative,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (isAnswered) {
                            item(key = "feedback_${currentQuestion.id}") {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (isCurrentCorrect) SentimentPositiveBg else SentimentNegativeBg,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = if (isCurrentCorrect) {
                                                strings.gameCorrectFeedback
                                            } else {
                                                "${strings.gameWrongFeedback} ${correctCandidate.title}"
                                            },
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (isCurrentCorrect) SentimentPositive else SentimentNegative,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                                        )
                                    }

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
                                                .testTag("game_inspect_media_btn")
                                        ) {
                                            Icon(Icons.Outlined.Movie, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(strings.gameInspectMedia, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }

                                        Button(
                                            onClick = {
                                                selectedChoiceTitle = null
                                                showHint = false
                                                showTranslatedQuote = true
                                                questionIndex++
                                                if (questionIndex >= playableQuestions.size) {
                                                    sessionSeed++
                                                    questionIndex = 0
                                                }
                                            },
                                            shape = RoundedCornerShape(14.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.secondary,
                                                contentColor = MaterialTheme.colorScheme.onSecondary
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("game_next_question_btn")
                                        ) {
                                            Text(
                                                text = strings.gameNextQuestion,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            FilledTonalButton(
                                onClick = {
                                    selectedChoiceTitle = null
                                    showHint = false
                                    showTranslatedQuote = true
                                    sessionSeed++
                                    questionIndex = 0
                                    onFetchMoreQuestions()
                                },
                                enabled = !isFetchingMore,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("game_fetch_more_btn")
                            ) {
                                if (isFetchingMore) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(strings.gameLoadMoreQuestions)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GameStatPill(
    icon: ImageVector,
    label: String,
    value: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}
