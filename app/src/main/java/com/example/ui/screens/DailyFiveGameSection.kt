package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import kotlin.random.Random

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
