package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.AggregatedCommentEntity
import com.example.i18n.LocalAppStrings
import com.example.ui.theme.SentimentNegative
import com.example.ui.theme.SentimentNegativeBg
import com.example.ui.theme.SentimentPositive
import com.example.ui.theme.SentimentPositiveBg
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

private fun parseReleaseYear(raw: String): Int? {
    val match = Regex("(19|20)\\d{2}").find(raw) ?: return null
    return match.value.toIntOrNull()?.takeIf { it in 1950..2030 }
}

/**
 * Game #1: Hangi Yıl? (Release Year Duel)
 */
@Composable
internal fun ReleaseYearDuelSection(
    candidatePool: List<GameMediaCandidate>,
    bestStreak: Int,
    onRecordStreak: (Int) -> Unit,
    onOpenMediaByTitle: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    var roundIndex by rememberSaveable { mutableIntStateOf(0) }
    var pickedSide by rememberSaveable { mutableStateOf<Int?>(null) }
    var streak by rememberSaveable { mutableIntStateOf(0) }

    val datedPool = remember(candidatePool) {
        candidatePool
            .mapNotNull { c ->
                val y = parseReleaseYear(c.year) ?: return@mapNotNull null
                if (c.posterUrl.isBlank()) return@mapNotNull null
                c to y
            }
            .distinctBy { it.first.title.trim().lowercase() }
            .sortedBy { it.first.title.trim().lowercase() }
    }

    val currentDuel = remember(datedPool, roundIndex) {
        if (datedPool.size < 2) null
        else {
            val rng = Random(roundIndex * 131 + datedPool.size * 17 + 19)
            val shuffled = datedPool.shuffled(rng)
            val left = shuffled.first()
            val right = shuffled.drop(1).firstOrNull { abs(it.second - left.second) >= 1 } ?: shuffled[1]
            val askOlder = rng.nextBoolean()
            Triple(left, right, askOlder)
        }
    }

    if (currentDuel == null) return
    val (leftPair, rightPair, askOlder) = currentDuel
    val (left, leftYear) = leftPair
    val (right, rightYear) = rightPair
    val isAnswered = pickedSide != null
    val leftWins = if (askOlder) leftYear <= rightYear else leftYear >= rightYear
    val rightWins = if (askOlder) rightYear <= leftYear else rightYear >= leftYear
    val isCorrect = when (pickedSide) {
        0 -> leftWins
        1 -> rightWins
        else -> false
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GameStatPill(
                icon = Icons.Outlined.LocalFireDepartment,
                label = strings.gameStreakLabel,
                value = "$streak",
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f)
            )
            GameStatPill(
                icon = Icons.Outlined.EmojiEvents,
                label = strings.gameBestStreakLabel,
                value = "${maxOf(bestStreak, streak)}",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (askOlder) strings.yearDuelPromptOlder else strings.yearDuelPromptNewer,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    textAlign = TextAlign.Center
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            YearDuelPosterCard(
                candidate = left,
                year = leftYear,
                isAnswered = isAnswered,
                isWinner = leftWins,
                isPicked = pickedSide == 0,
                onClick = {
                    if (!isAnswered) {
                        pickedSide = 0
                        val next = if (leftWins) streak + 1 else 0
                        streak = next
                        if (leftWins) onRecordStreak(next)
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("year_duel_left")
            )

            YearDuelPosterCard(
                candidate = right,
                year = rightYear,
                isAnswered = isAnswered,
                isWinner = rightWins,
                isPicked = pickedSide == 1,
                onClick = {
                    if (!isAnswered) {
                        pickedSide = 1
                        val next = if (rightWins) streak + 1 else 0
                        streak = next
                        if (rightWins) onRecordStreak(next)
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("year_duel_right")
            )
        }

        if (isAnswered) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isCorrect) SentimentPositiveBg else SentimentNegativeBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isCorrect) strings.yearDuelCorrect else strings.yearDuelWrong,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isCorrect) SentimentPositive else SentimentNegative,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onOpenMediaByTitle(if (leftWins) left.title else right.title) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text(strings.gameInspectMedia, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                        .weight(1f)
                        .height(48.dp)
                        .testTag("year_duel_next_btn")
                ) {
                    Text(strings.hlNextDuel, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun YearDuelPosterCard(
    candidate: GameMediaCandidate,
    year: Int,
    isAnswered: Boolean,
    isWinner: Boolean,
    isPicked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = when {
        !isAnswered -> MaterialTheme.colorScheme.outlineVariant
        isWinner -> SentimentPositive
        isPicked -> SentimentNegative
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(if (isAnswered && (isWinner || isPicked)) 2.dp else 1.dp, borderColor),
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(enabled = !isAnswered, onClick = onClick)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                AsyncImage(
                    model = candidate.posterUrl,
                    contentDescription = candidate.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(72.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))
                            )
                        )
                )
                if (isAnswered) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isWinner) SentimentPositive else MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = "$year",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = if (isWinner) Color.White else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Text(
                    text = candidate.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                )
            }
        }
    }
}

/**
 * Game #3: Kademeli İpucu (Progressive Clues — 3 pts / 2 pts / 1 pt)
 */
@Composable
internal fun ClueLadderGameSection(
    comments: List<AggregatedCommentEntity>,
    candidatePool: List<GameMediaCandidate>,
    bestScore: Int,
    onRecordScore: (Int) -> Unit,
    onOpenMediaByTitle: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    var roundIndex by rememberSaveable { mutableIntStateOf(0) }
    var revealedStage by rememberSaveable { mutableIntStateOf(1) } // 1..3
    var pickedTitle by rememberSaveable { mutableStateOf<String?>(null) }
    var sessionScore by rememberSaveable { mutableIntStateOf(0) }

    val quoteLookup = remember(comments) {
        comments
            .filter { it.mediaTitle.isNotBlank() && it.content.trim().length >= 24 }
            .groupBy { it.mediaTitle.trim().lowercase() }
            .mapValues { (_, list) -> list.maxByOrNull { it.content.length } }
    }

    val eligiblePool = remember(candidatePool) {
        candidatePool
            .filter { it.posterUrl.isNotBlank() && (it.genresCsv.isNotBlank() || it.year.isNotBlank()) }
            .distinctBy { it.title.trim().lowercase() }
            .sortedBy { it.title.trim().lowercase() }
    }

    val currentRound = remember(eligiblePool, roundIndex) {
        if (eligiblePool.size < 3) null
        else {
            val rng = Random(roundIndex * 73 + eligiblePool.size * 29 + 11)
            val shuffled = eligiblePool.shuffled(rng)
            val target = shuffled.first()
            val distractors = shuffled.drop(1).take(2)
            target to (listOf(target) + distractors).shuffled(rng)
        }
    }

    if (currentRound == null) return
    val (target, choices) = currentRound
    val isAnswered = pickedTitle != null
    val isCorrect = isAnswered && pickedTitle.equals(target.title, ignoreCase = true)
    val potentialPoints = (4 - revealedStage).coerceIn(1, 3)

    val matchedComment = quoteLookup[target.title.trim().lowercase()]
    val clueQuote = remember(target.title, matchedComment?.id, isAnswered) {
        val raw = matchedComment?.translatedContentTr?.ifBlank { matchedComment.content }
            ?: matchedComment?.content
            ?: buildString {
                append(if (target.mediaType.equals("MOVIE", true)) strings.discoverFilterMovies else strings.discoverFilterShows)
                target.rating?.let { append(" • IMDb ${String.format(Locale.US, "%.1f", it)}") }
                if (target.genresCsv.isNotBlank()) append(" • ${target.genresCsv}")
            }
        if (isAnswered) raw else redactTitleInQuote(raw, target.title, target.originalTitle)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GameStatPill(
                icon = Icons.Outlined.Lightbulb,
                label = strings.cluePointsPotential,
                value = "+$potentialPoints ${strings.cluePointsLabel}",
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f)
            )
            GameStatPill(
                icon = Icons.Outlined.CheckCircle,
                label = strings.cluePointsLabel,
                value = "$sessionScore",
                tint = SentimentPositive,
                modifier = Modifier.weight(1f)
            )
            GameStatPill(
                icon = Icons.Outlined.EmojiEvents,
                label = strings.ratingGuesserBestLabel,
                value = "${maxOf(bestScore, sessionScore)}",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
        }

        // Clue 1: Genre + Year + Type (Always unlocked)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = strings.clueStepMetaLabel,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                val metaSummary = listOfNotNull(
                    if (target.mediaType.equals("MOVIE", true)) strings.discoverFilterMovies else strings.discoverFilterShows,
                    target.year.takeIf { it.isNotBlank() },
                    target.genresCsv.takeIf { it.isNotBlank() }
                ).joinToString(" • ")
                Text(
                    text = metaSummary,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Clue 2: Review Quote (Unlocked at stage >= 2)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = if (revealedStage >= 2 || isAnswered) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (revealedStage >= 2 || isAnswered) Icons.Outlined.FormatQuote else Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = strings.clueStepQuoteLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                if (revealedStage >= 2 || isAnswered) {
                    Text(
                        text = clueQuote,
                        style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Clue 3: Poster (Unlocked at stage >= 3)
        AnimatedVisibility(visible = revealedStage >= 3 || isAnswered) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AsyncImage(
                        model = target.posterUrl,
                        contentDescription = strings.clueStepPosterLabel,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = 66.dp, height = 96.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = strings.clueStepPosterLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        target.rating?.let { r ->
                            Text(
                                text = "IMDb ${String.format(Locale.US, "%.1f", r)}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }
        }

        if (!isAnswered && revealedStage < 3) {
            OutlinedButton(
                onClick = { revealedStage = (revealedStage + 1).coerceAtMost(3) },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("clue_reveal_next_btn")
            ) {
                Icon(Icons.Outlined.Lightbulb, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("${strings.clueRevealNextBtn} (${revealedStage + 1}/3)")
            }
        }

        // 3 Choices
        choices.forEachIndexed { idx, option ->
            val isCorrectOption = option.title.equals(target.title, ignoreCase = true)
            val isSelectedOption = pickedTitle.equals(option.title, ignoreCase = true)
            val borderColor = when {
                !isAnswered -> MaterialTheme.colorScheme.outlineVariant
                isCorrectOption -> SentimentPositive
                isSelectedOption -> SentimentNegative
                else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
            }
            val bgColor = when {
                !isAnswered -> MaterialTheme.colorScheme.surfaceContainer
                isCorrectOption -> SentimentPositiveBg.copy(alpha = 0.7f)
                isSelectedOption -> SentimentNegativeBg.copy(alpha = 0.7f)
                else -> MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.6f)
            }
            Surface(
                onClick = {
                    if (!isAnswered) {
                        pickedTitle = option.title
                        if (isCorrectOption) {
                            val updated = sessionScore + potentialPoints
                            sessionScore = updated
                            onRecordScore(updated)
                        }
                    }
                },
                enabled = !isAnswered,
                shape = RoundedCornerShape(14.dp),
                color = bgColor,
                border = BorderStroke(if (isAnswered && (isCorrectOption || isSelectedOption)) 2.dp else 1.dp, borderColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 56.dp)
                    .testTag("clue_choice_$idx")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (option.mediaType.equals("MOVIE", true)) Icons.Outlined.Movie else Icons.Outlined.Tv,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = option.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isAnswered && isCorrectOption) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = SentimentPositive, modifier = Modifier.size(22.dp))
                    } else if (isAnswered && isSelectedOption) {
                        Icon(Icons.Outlined.Close, contentDescription = null, tint = SentimentNegative, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }

        if (isAnswered) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isCorrect) SentimentPositiveBg else SentimentNegativeBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isCorrect) {
                        "${strings.gameCorrectFeedback} (+$potentialPoints ${strings.cluePointsLabel})"
                    } else {
                        "${strings.gameWrongFeedback} ${target.title}"
                    },
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isCorrect) SentimentPositive else SentimentNegative,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onOpenMediaByTitle(target.title) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text(strings.gameInspectMedia, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = {
                        pickedTitle = null
                        revealedStage = 1
                        roundIndex++
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("clue_next_btn")
                ) {
                    Text(strings.gameNextQuestion, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/**
 * Game #6: Puan Tahmini / IMDb Ölçer (IMDb Rating Guesser with Slider)
 */
@Composable
internal fun RatingGuesserGameSection(
    comments: List<AggregatedCommentEntity>,
    candidatePool: List<GameMediaCandidate>,
    bestScore: Int,
    onRecordScore: (Int) -> Unit,
    onOpenMediaByTitle: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    var roundIndex by rememberSaveable { mutableIntStateOf(0) }
    var sliderValue by rememberSaveable { mutableFloatStateOf(7.5f) }
    var submittedGuess by rememberSaveable { mutableStateOf<Float?>(null) }
    var sessionScore by rememberSaveable { mutableIntStateOf(0) }

    val ratedPool = remember(candidatePool) {
        candidatePool
            .filter { it.rating != null && it.rating in 1.0..10.0 && it.posterUrl.isNotBlank() }
            .distinctBy { it.title.trim().lowercase() }
            .sortedBy { it.title.trim().lowercase() }
    }

    val quoteLookup = remember(comments) {
        comments
            .filter { it.mediaTitle.isNotBlank() && it.content.trim().length >= 20 }
            .groupBy { it.mediaTitle.trim().lowercase() }
            .mapValues { (_, list) -> list.firstOrNull() }
    }

    val currentTarget = remember(ratedPool, roundIndex) {
        if (ratedPool.isEmpty()) null
        else {
            val rng = Random(roundIndex * 109 + ratedPool.size * 23 + 5)
            ratedPool.shuffled(rng).first()
        }
    }

    if (currentTarget == null) return
    val actualRating = currentTarget.rating ?: 7.5
    val isSubmitted = submittedGuess != null
    val guessed = ((submittedGuess ?: sliderValue) * 10f).roundToInt() / 10.0
    val diff = abs(actualRating - guessed)
    val earnedPoints = if (isSubmitted) (100 - (diff * 45.0).roundToInt()).coerceIn(0, 100) else 0

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GameStatPill(
                icon = Icons.Outlined.Star,
                label = strings.cluePointsLabel,
                value = "$sessionScore",
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f)
            )
            GameStatPill(
                icon = Icons.Outlined.EmojiEvents,
                label = strings.ratingGuesserBestLabel,
                value = "${maxOf(bestScore, sessionScore)}",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
        }

        // Poster + Meta Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = currentTarget.posterUrl,
                    contentDescription = currentTarget.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 82.dp, height = 122.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = currentTarget.title,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = listOfNotNull(
                        if (currentTarget.mediaType.equals("MOVIE", true)) strings.discoverFilterMovies else strings.discoverFilterShows,
                        currentTarget.year.takeIf { it.isNotBlank() },
                        currentTarget.genresCsv.takeIf { it.isNotBlank() }
                    ).joinToString(" • ")
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val snippet = quoteLookup[currentTarget.title.trim().lowercase()]?.let { c ->
                        c.translatedContentTr.ifBlank { c.content }
                    }
                    if (!snippet.isNullOrBlank()) {
                        Text(
                            text = "“$snippet”",
                            style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Slider Card
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = strings.ratingGuesserPrompt,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = String.format(Locale.US, "%.1f / 10", guessed),
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.secondary
                )
                Slider(
                    value = sliderValue,
                    onValueChange = { if (!isSubmitted) sliderValue = (it * 10f).roundToInt() / 10f },
                    valueRange = 1.0f..10.0f,
                    steps = 89,
                    enabled = !isSubmitted,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.secondary,
                        activeTrackColor = MaterialTheme.colorScheme.secondary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rating_guesser_slider")
                )
                if (!isSubmitted) {
                    Button(
                        onClick = {
                            submittedGuess = sliderValue
                            val pts = (100 - (abs(actualRating - guessed) * 45.0).roundToInt()).coerceIn(0, 100)
                            val updated = sessionScore + pts
                            sessionScore = updated
                            onRecordScore(updated)
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("rating_guesser_submit_btn")
                    ) {
                        Text(strings.ratingGuesserSubmit, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (isSubmitted) {
            val greatGuess = diff <= 0.5
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (greatGuess) SentimentPositiveBg else MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, if (greatGuess) SentimentPositive else MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "${strings.ratingGuesserActualLabel}: ${String.format(Locale.US, "%.1f", actualRating)}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (greatGuess) SentimentPositive else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${strings.ratingGuesserDiffLabel}: ±${String.format(Locale.US, "%.1f", diff)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondary
                    ) {
                        Text(
                            text = "+$earnedPoints ${strings.cluePointsLabel}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.onSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onOpenMediaByTitle(currentTarget.title) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text(strings.gameInspectMedia, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = {
                        submittedGuess = null
                        sliderValue = 7.5f
                        roundIndex++
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("rating_guesser_next_btn")
                ) {
                    Text(strings.ratingGuesserNextTitle, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
