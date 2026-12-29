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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.i18n.LocalAppStrings
import com.example.ui.theme.SentimentNegative
import com.example.ui.theme.SentimentNegativeBg
import com.example.ui.theme.SentimentPositive
import com.example.ui.theme.SentimentPositiveBg
import kotlin.math.abs
import kotlin.random.Random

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

        Text(
            text = strings.hlPrompt,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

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
