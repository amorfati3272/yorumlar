package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AggregatedCommentEntity
import com.example.data.local.MediaItemEntity
import com.example.data.network.DiscoverCatalog
import com.example.i18n.LocalAppStrings
import com.example.ui.components.EditorialCycleTitle
import com.example.ui.components.EditorialStickyHeaderBar
import com.example.ui.components.EditorialTabBackdrop
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class CinemaGameMode {
    DAILY_FIVE,
    GUESS_TITLE,
    HIGHER_LOWER,
    YEAR_DUEL,
    CLUE_LADDER,
    RATING_GUESSER
}

@Composable
fun CommentGameScreen(
    comments: List<AggregatedCommentEntity>,
    discoverCatalog: DiscoverCatalog,
    mediaLibrary: List<MediaItemEntity>,
    bestStreak: Int,
    totalCorrect: Int,
    higherLowerBestStreak: Int,
    yearDuelBestStreak: Int = 0,
    clueLadderBestScore: Int = 0,
    ratingGuesserBestScore: Int = 0,
    dailyChallengeDate: String,
    dailyChallengeResultsCsv: String,
    autoTranslateToTurkish: Boolean,
    isFetchingMore: Boolean,
    translatingCommentIds: Set<String>,
    onRecordAnswer: (isCorrect: Boolean, currentStreak: Int) -> Unit,
    onRecordHigherLowerStreak: (Int) -> Unit,
    onRecordYearDuelStreak: (Int) -> Unit = {},
    onRecordClueLadderScore: (Int) -> Unit = {},
    onRecordRatingGuesserScore: (Int) -> Unit = {},
    onSaveDailyChallenge: (dateKey: String, resultsCsv: String) -> Unit,
    onFetchMoreQuestions: () -> Unit,
    onTranslateComment: (AggregatedCommentEntity) -> Unit,
    onOpenMediaByTitle: (String) -> Unit,
    headerTitleOnRight: Boolean = true,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    var activeMode by rememberSaveable { mutableStateOf<CinemaGameMode?>(null) }

    BackHandler(enabled = activeMode != null) {
        activeMode = null
    }

    val todayKey = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val todayDailyResults = remember(dailyChallengeDate, dailyChallengeResultsCsv, todayKey) {
        if (dailyChallengeDate == todayKey && dailyChallengeResultsCsv.isNotBlank()) {
            dailyChallengeResultsCsv.split(",").mapNotNull { token ->
                when (token.trim()) {
                    "1", "true" -> true
                    "0", "false" -> false
                    else -> null
                }
            }.take(5)
        } else {
            emptyList()
        }
    }

    val candidatePool = remember(discoverCatalog, mediaLibrary, comments) {
        val map = LinkedHashMap<String, GameMediaCandidate>()
        fun putCandidate(c: GameMediaCandidate) {
            val key = c.title.trim().lowercase()
            if (key.isBlank()) return
            val prev = map[key]
            map[key] = if (prev == null) c else prev.copy(
                originalTitle = prev.originalTitle.ifBlank { c.originalTitle },
                posterUrl = prev.posterUrl.ifBlank { c.posterUrl },
                year = prev.year.ifBlank { c.year },
                genresCsv = prev.genresCsv.ifBlank { c.genresCsv },
                rating = prev.rating ?: c.rating
            )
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
            if (c.mediaTitle.isNotBlank()) putCandidate(GameMediaCandidate(c.mediaTitle))
        }
        fallbackRatedPool.forEach { putCandidate(it) }
        map.values.toList()
    }

    val candidateLookup = remember(candidatePool) {
        candidatePool.associateBy { it.title.trim().lowercase() }
    }

    val selectedMode = activeMode
    val listState = rememberLazyListState()
    val showHubStickyHeader by remember(selectedMode) {
        derivedStateOf { selectedMode == null && listState.firstVisibleItemIndex > 0 }
    }
    val isTr = strings.navDiscover == "Keşfet"
    val (gameMod, gameMain) = if (headerTitleOnRight) {
        if (isTr) "Sinema" to "Oyunları" else "Cinema" to "Games"
    } else {
        if (isTr) "Oyunları" to "Sinema" else "Games" to "Cinema"
    }

    LaunchedEffect(selectedMode) {
        listState.scrollToItem(0)
    }

    EditorialTabBackdrop(modifier = modifier) {
        Box(
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxSize()
        ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("game_screen_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (selectedMode == null) {
                item(key = "hub_header") {
                    EditorialCycleTitle(
                        modifierText = gameMod,
                        mainTitle = gameMain,
                        alignRight = headerTitleOnRight,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Featured Full-Width Daily 5 Hero Tile
                item(key = "hub_daily_five_tile") {
                    GameHubDailyHeroTile(
                        title = strings.gameModeDaily5,
                        description = strings.gameHubDailyDesc,
                        todayLabel = strings.gameHubTodayProgress,
                        playLabel = strings.gameHubPlayAction,
                        todayResults = todayDailyResults,
                        onClick = { activeMode = CinemaGameMode.DAILY_FIVE },
                        modifier = Modifier.testTag("game_hub_tile_DAILY_FIVE")
                    )
                }

                // Row 1: Guess Title + Higher / Lower
                item(key = "hub_row_classic") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        GameHubBigTile(
                            title = strings.gameModeGuess,
                            description = strings.gameHubGuessDesc,
                            statLabel = "${strings.gameBestStreakLabel}: $bestStreak",
                            secondaryStat = "${strings.gameScoreLabel}: $totalCorrect",
                            playLabel = strings.gameHubPlayAction,
                            icon = Icons.Outlined.FormatQuote,
                            accentColor = MaterialTheme.colorScheme.primary,
                            containerTint = MaterialTheme.colorScheme.primaryContainer,
                            onClick = { activeMode = CinemaGameMode.GUESS_TITLE },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("game_hub_tile_GUESS_TITLE")
                        )

                        GameHubBigTile(
                            title = strings.gameModeHigherLower,
                            description = strings.gameHubHigherLowerDesc,
                            statLabel = "${strings.gameBestStreakLabel}: $higherLowerBestStreak",
                            secondaryStat = "IMDb",
                            playLabel = strings.gameHubPlayAction,
                            icon = Icons.Outlined.CompareArrows,
                            accentColor = MaterialTheme.colorScheme.secondary,
                            containerTint = MaterialTheme.colorScheme.secondaryContainer,
                            onClick = { activeMode = CinemaGameMode.HIGHER_LOWER },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("game_hub_tile_HIGHER_LOWER")
                        )
                    }
                }

                // Row 2: Release Year Duel (#1) + Clue Ladder (#3)
                item(key = "hub_row_new_1") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        GameHubBigTile(
                            title = strings.gameModeYearDuel,
                            description = strings.gameHubYearDuelDesc,
                            statLabel = "${strings.gameBestStreakLabel}: $yearDuelBestStreak",
                            secondaryStat = "1990–2026",
                            playLabel = strings.gameHubPlayAction,
                            icon = Icons.Outlined.History,
                            accentColor = MaterialTheme.colorScheme.tertiary,
                            containerTint = MaterialTheme.colorScheme.tertiaryContainer,
                            onClick = { activeMode = CinemaGameMode.YEAR_DUEL },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("game_hub_tile_YEAR_DUEL")
                        )

                        GameHubBigTile(
                            title = strings.gameModeClueLadder,
                            description = strings.gameHubClueLadderDesc,
                            statLabel = "${strings.ratingGuesserBestLabel}: $clueLadderBestScore",
                            secondaryStat = "3→1 ${strings.cluePointsLabel}",
                            playLabel = strings.gameHubPlayAction,
                            icon = Icons.Outlined.Lightbulb,
                            accentColor = MaterialTheme.colorScheme.primary,
                            containerTint = MaterialTheme.colorScheme.primaryContainer,
                            onClick = { activeMode = CinemaGameMode.CLUE_LADDER },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag("game_hub_tile_CLUE_LADDER")
                        )
                    }
                }

                // Row 3: IMDb Rating Guesser (#6) full-width big tile
                item(key = "hub_row_rating_guesser") {
                    GameHubBigTile(
                        title = strings.gameModeRatingGuesser,
                        description = strings.gameHubRatingGuesserDesc,
                        statLabel = "${strings.ratingGuesserBestLabel}: $ratingGuesserBestScore ${strings.cluePointsLabel}",
                        secondaryStat = "1.0 – 10.0",
                        playLabel = strings.gameHubPlayAction,
                        icon = Icons.Outlined.Star,
                        accentColor = MaterialTheme.colorScheme.secondary,
                        containerTint = MaterialTheme.colorScheme.secondaryContainer,
                        onClick = { activeMode = CinemaGameMode.RATING_GUESSER },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("game_hub_tile_RATING_GUESSER")
                    )
                }
            } else {
                item(key = "active_game_back_header") {
                    val (modeTitle, modeIcon) = when (selectedMode) {
                        CinemaGameMode.GUESS_TITLE -> strings.gameModeGuess to Icons.Outlined.FormatQuote
                        CinemaGameMode.HIGHER_LOWER -> strings.gameModeHigherLower to Icons.Outlined.CompareArrows
                        CinemaGameMode.DAILY_FIVE -> strings.gameModeDaily5 to Icons.Outlined.CalendarToday
                        CinemaGameMode.YEAR_DUEL -> strings.gameModeYearDuel to Icons.Outlined.History
                        CinemaGameMode.CLUE_LADDER -> strings.gameModeClueLadder to Icons.Outlined.Lightbulb
                        CinemaGameMode.RATING_GUESSER -> strings.gameModeRatingGuesser to Icons.Outlined.Star
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            onClick = { activeMode = null },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("game_back_to_hub_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = strings.gameHubBackLabel,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = strings.gameHubBackLabel,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = modeIcon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = modeTitle,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                item(key = "active_game_content_${selectedMode.name}") {
                    when (selectedMode) {
                        CinemaGameMode.HIGHER_LOWER -> HigherLowerDuelSection(
                            candidatePool = candidatePool,
                            bestStreak = higherLowerBestStreak,
                            onRecordStreak = onRecordHigherLowerStreak,
                            onOpenMediaByTitle = onOpenMediaByTitle
                        )
                        CinemaGameMode.DAILY_FIVE -> DailyFiveChallengeSection(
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
                        CinemaGameMode.GUESS_TITLE -> GuessTitleGameSection(
                            comments = comments,
                            candidatePool = candidatePool,
                            candidateLookup = candidateLookup,
                            bestStreak = bestStreak,
                            totalCorrect = totalCorrect,
                            autoTranslateToTurkish = autoTranslateToTurkish,
                            isFetchingMore = isFetchingMore,
                            translatingCommentIds = translatingCommentIds,
                            onRecordAnswer = onRecordAnswer,
                            onFetchMoreQuestions = onFetchMoreQuestions,
                            onTranslateComment = onTranslateComment,
                            onOpenMediaByTitle = onOpenMediaByTitle
                        )
                        CinemaGameMode.YEAR_DUEL -> ReleaseYearDuelSection(
                            candidatePool = candidatePool,
                            bestStreak = yearDuelBestStreak,
                            onRecordStreak = onRecordYearDuelStreak,
                            onOpenMediaByTitle = onOpenMediaByTitle
                        )
                        CinemaGameMode.CLUE_LADDER -> ClueLadderGameSection(
                            comments = comments,
                            candidatePool = candidatePool,
                            bestScore = clueLadderBestScore,
                            onRecordScore = onRecordClueLadderScore,
                            onOpenMediaByTitle = onOpenMediaByTitle
                        )
                        CinemaGameMode.RATING_GUESSER -> RatingGuesserGameSection(
                            comments = comments,
                            candidatePool = candidatePool,
                            bestScore = ratingGuesserBestScore,
                            onRecordScore = onRecordRatingGuesserScore,
                            onOpenMediaByTitle = onOpenMediaByTitle
                        )
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = showHubStickyHeader,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            EditorialStickyHeaderBar(
                modifierText = gameMod,
                mainTitle = gameMain,
                alignRight = headerTitleOnRight,
                cycleKey = "game_hub",
                onTitleClick = {},
                switchContentDescription = "",
                actions = {}
            )
        }
        }
    }
}
