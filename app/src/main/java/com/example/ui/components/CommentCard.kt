package com.example.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.cloud.SiteCommentReader
import com.example.data.local.AggregatedCommentEntity
import com.example.data.local.SourceGroups
import com.example.i18n.LocalAppStrings
import com.example.i18n.TurkishStrings
import com.example.ui.theme.SentimentNegative
import com.example.ui.theme.SentimentNegativeLight
import com.example.ui.theme.SentimentNeutral
import com.example.ui.theme.SentimentNeutralLight
import com.example.ui.theme.SentimentPositive
import com.example.ui.theme.SentimentPositiveLight

internal fun looksTurkishQuick(text: String): Boolean =
    com.example.data.ai.SentimentAnalyzerService.isLikelyTurkish(text)

@Composable
fun CommentCard(
    comment: AggregatedCommentEntity,
    hideMediaTitleInitially: Boolean = false,
    forceRevealMediaTitle: Boolean = false,
    isTranslating: Boolean = false,
    isMediaTracked: Boolean = false,
    autoTranslateToTurkish: Boolean = LocalAppStrings.current == TurkishStrings,
    autoBlurSpoilers: Boolean = true,
    compact: Boolean = false,
    onOpenMediaTitle: ((String) -> Unit)? = null,
    onQuickAddLibrary: ((String) -> Unit)? = null,
    onHideMediaTitle: ((String) -> Unit)? = null,
    onToggleFavorite: ((AggregatedCommentEntity) -> Unit)? = null,
    onTranslateComment: ((AggregatedCommentEntity) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val haptic = LocalHapticFeedback.current

    val isAutoDetectedSpoiler = remember(
        comment.id,
        comment.hasSpoiler,
        comment.content,
        comment.translatedContentTr,
        autoBlurSpoilers
    ) {
        comment.hasSpoiler || (
            autoBlurSpoilers &&
                SpoilerDetector.isLikelySpoiler(comment.content, comment.translatedContentTr)
            )
    }

    var locallyRevealed by rememberSaveable(comment.id) { mutableStateOf(false) }
    var spoilerRevealed by rememberSaveable(comment.id, isAutoDetectedSpoiler) {
        mutableStateOf(!isAutoDetectedSpoiler)
    }
    var bodyExpanded by rememberSaveable(comment.id) { mutableStateOf(false) }
    var showTranslation by remember(comment.id, comment.translatedContentTr.isNotBlank()) {
        mutableStateOf(autoTranslateToTurkish && comment.translatedContentTr.isNotBlank())
    }

    val showMediaTitle = !hideMediaTitleInitially || forceRevealMediaTitle || locallyRevealed
    val canOfferTranslate = remember(comment.id, comment.languageCode, comment.content) {
        if (comment.languageCode.isNotBlank()) {
            !comment.languageCode.equals("tr", ignoreCase = true)
        } else {
            !looksTurkishQuick(comment.content)
        }
    }

    val displayedText = if (showTranslation && comment.translatedContentTr.isNotBlank()) {
        comment.translatedContentTr
    } else {
        comment.content
    }
    var hasBodyOverflow by remember(comment.id, displayedText) { mutableStateOf(false) }

    val isLightTheme = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val (sentimentColor, sentimentText) = when (comment.sentimentLabel) {
        "POSITIVE" -> (if (isLightTheme) SentimentPositiveLight else SentimentPositive) to strings.positive
        "NEGATIVE" -> (if (isLightTheme) SentimentNegativeLight else SentimentNegative) to strings.negative
        "NEUTRAL" -> (if (isLightTheme) SentimentNeutralLight else SentimentNeutral) to strings.neutral
        else -> MaterialTheme.colorScheme.onSurfaceVariant to ""
    }

    val isCommunity = comment.sourceGroup == SourceGroups.COMMUNITY
    val platformBadgeBg = if (isCommunity) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
    }
    val platformBadgeFg = if (isCommunity) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }

    val parsedMeta = remember(comment) {
        SiteCommentReader.readLocal(comment)
    }
    val formattedTime = remember(parsedMeta.timestampMs) {
        formatCommentTimestamp(parsedMeta.timestampMs)
    }

    val cardCorner = if (compact) 14.dp else 18.dp
    val innerPadH = if (compact) 12.dp else 14.dp
    val innerPadV = if (compact) 9.dp else 13.dp

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
            .testTag("comment_card_${comment.id}"),
        shape = RoundedCornerShape(cardCorner),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = if (compact) 0.dp else 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(
                        if (sentimentText.isNotBlank()) sentimentColor.copy(alpha = 0.85f)
                        else Color.Transparent
                    )
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = innerPadH, vertical = innerPadV)
            ) {
                CommentCardHeader(
                    comment = comment,
                    compact = compact,
                    showMediaTitle = showMediaTitle,
                    platformBadgeBg = platformBadgeBg,
                    platformBadgeFg = platformBadgeFg,
                    sentimentColor = sentimentColor,
                    sentimentText = sentimentText,
                    revealLabel = strings.revealMediaButton,
                    onRevealMedia = { locallyRevealed = true },
                    onOpenMediaTitle = onOpenMediaTitle
                )

                Spacer(modifier = Modifier.height(if (compact) 5.dp else 6.dp))

                if (isAutoDetectedSpoiler && !spoilerRevealed) {
                    CommentSpoilerGate(
                        commentId = comment.id,
                        displayedText = displayedText,
                        compact = compact,
                        revealLabel = strings.spoilerTapToReveal,
                        onReveal = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            spoilerRevealed = true
                        }
                    )
                } else {
                    val collapsedMaxLines = if (compact) 3 else 5
                    Text(
                        text = displayedText,
                        style = if (compact) {
                            MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 13.5.sp,
                                lineHeight = 19.sp
                            )
                        } else {
                            MaterialTheme.typography.bodyMedium
                        },
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = if (bodyExpanded) Int.MAX_VALUE else collapsedMaxLines,
                        overflow = TextOverflow.Ellipsis,
                        onTextLayout = { layoutResult ->
                            if (!bodyExpanded) {
                                hasBodyOverflow = layoutResult.hasVisualOverflow
                            }
                        },
                        modifier = if (hasBodyOverflow || bodyExpanded) {
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { bodyExpanded = !bodyExpanded }
                        } else {
                            Modifier.fillMaxWidth()
                        }
                    )
                    val showTranslateAction = canOfferTranslate && onTranslateComment != null
                    val showReadMoreAction = hasBodyOverflow || bodyExpanded
                    val showRehideSpoiler = isAutoDetectedSpoiler && spoilerRevealed
                    if (showTranslateAction || showReadMoreAction || showRehideSpoiler) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (showRehideSpoiler) {
                                Surface(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        spoilerRevealed = false
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color.Transparent,
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("spoiler_rehide_btn_${comment.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.VisibilityOff,
                                            contentDescription = strings.spoilerTapToReveal,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = if (strings == TurkishStrings) "Gizle" else "Hide",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.secondary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            if (showTranslateAction) {
                                val hasTranslation = comment.translatedContentTr.isNotBlank()
                                Surface(
                                    onClick = {
                                        if (hasTranslation) {
                                            showTranslation = !showTranslation
                                        } else if (!isTranslating) {
                                            onTranslateComment?.invoke(comment)
                                        }
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color.Transparent,
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("translate_comment_btn_${comment.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        if (isTranslating) {
                                            ShimmerBox(
                                                shape = RoundedCornerShape(50),
                                                modifier = Modifier.size(width = 18.dp, height = 10.dp)
                                            )
                                            Text(
                                                text = strings.translatingComment,
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Outlined.Translate,
                                                contentDescription = strings.translateToTurkish,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = when {
                                                    !hasTranslation -> strings.translateToTurkish
                                                    showTranslation -> strings.showOriginalText
                                                    else -> strings.showTranslatedText
                                                },
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.weight(1f))

                            if (showReadMoreAction) {
                                Surface(
                                    onClick = { bodyExpanded = !bodyExpanded },
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color.Transparent,
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("comment_read_more_${comment.id}")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 8.dp)
                                    ) {
                                        Text(
                                            text = if (bodyExpanded) strings.showLess else strings.readMore,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(if (compact) 1.dp else 4.dp))

                CommentCardFooter(
                    comment = comment,
                    parsedMeta = parsedMeta,
                    displayedText = displayedText,
                    formattedTime = formattedTime,
                    showMediaTitle = showMediaTitle,
                    isMediaTracked = isMediaTracked,
                    sentimentText = sentimentText,
                    strings = strings,
                    onQuickAddLibrary = onQuickAddLibrary,
                    onHideMediaTitle = onHideMediaTitle,
                    onToggleFavorite = onToggleFavorite
                )
            }
        }
    }
}
