package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.HideSource
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.PlaylistAddCheck
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.cloud.SiteCommentReader
import com.example.data.local.AggregatedCommentEntity
import com.example.data.local.SourceGroups
import com.example.i18n.LocalAppStrings
import com.example.i18n.TurkishStrings
import com.example.ui.theme.SentimentNegative
import com.example.ui.theme.SentimentNegativeBg
import com.example.ui.theme.SentimentNegativeLight
import com.example.ui.theme.SentimentNegativeLightBg
import com.example.ui.theme.SentimentNeutral
import com.example.ui.theme.SentimentNeutralBg
import com.example.ui.theme.SentimentNeutralLight
import com.example.ui.theme.SentimentNeutralLightBg
import com.example.ui.theme.SentimentPositive
import com.example.ui.theme.SentimentPositiveBg
import com.example.ui.theme.SentimentPositiveLight
import com.example.ui.theme.SentimentPositiveLightBg
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    onOpenMediaTitle: ((String) -> Unit)? = null,
    onQuickAddLibrary: ((String) -> Unit)? = null,
    onHideMediaTitle: ((String) -> Unit)? = null,
    onToggleFavorite: ((AggregatedCommentEntity) -> Unit)? = null,
    onTranslateComment: ((AggregatedCommentEntity) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current

    var locallyRevealed by rememberSaveable(comment.id) { mutableStateOf(false) }
    var spoilerRevealed by rememberSaveable(comment.id, comment.hasSpoiler) { mutableStateOf(!comment.hasSpoiler) }
    var bodyExpanded by rememberSaveable(comment.id) { mutableStateOf(false) }
    var showShareMenu by remember(comment.id) { mutableStateOf(false) }
    var showOverflowMenu by remember(comment.id) { mutableStateOf(false) }
    var showTranslation by remember(comment.id, comment.translatedContentTr.isNotBlank()) {
        mutableStateOf(comment.translatedContentTr.isNotBlank())
    }

    val showMediaTitle = !hideMediaTitleInitially || forceRevealMediaTitle || locallyRevealed
    val canOfferTranslate = remember(comment.content) { !looksTurkishQuick(comment.content) }

    // Automatically translate non-Turkish comments to Turkish; user can then toggle "Orijinali Göster"
    LaunchedEffect(comment.id, autoTranslateToTurkish, canOfferTranslate, comment.translatedContentTr) {
        if (autoTranslateToTurkish &&
            canOfferTranslate &&
            comment.translatedContentTr.isBlank() &&
            !isTranslating &&
            onTranslateComment != null
        ) {
            onTranslateComment(comment)
        }
    }

    val displayedText = if (showTranslation && comment.translatedContentTr.isNotBlank()) {
        comment.translatedContentTr
    } else {
        comment.content
    }
    var hasBodyOverflow by remember(comment.id, displayedText) { mutableStateOf(false) }

    val isLightTheme = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val (sentimentColor, sentimentBg, sentimentText) = when (comment.sentimentLabel) {
        "POSITIVE" -> Triple(
            if (isLightTheme) SentimentPositiveLight else SentimentPositive,
            if (isLightTheme) SentimentPositiveLightBg else SentimentPositiveBg,
            strings.positive
        )
        "NEGATIVE" -> Triple(
            if (isLightTheme) SentimentNegativeLight else SentimentNegative,
            if (isLightTheme) SentimentNegativeLightBg else SentimentNegativeBg,
            strings.negative
        )
        "NEUTRAL" -> Triple(
            if (isLightTheme) SentimentNeutralLight else SentimentNeutral,
            if (isLightTheme) SentimentNeutralLightBg else SentimentNeutralBg,
            strings.neutral
        )
        else -> Triple(
            MaterialTheme.colorScheme.onSurfaceVariant,
            MaterialTheme.colorScheme.surfaceContainerHigh,
            ""
        )
    }

    val isCommunity = comment.sourceGroup == SourceGroups.COMMUNITY
    val platformBadgeBg = if (isCommunity) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f)
    } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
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
        SimpleDateFormat("dd MMM HH:mm", Locale.getDefault())
            .format(Date(parsedMeta.timestampMs))
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("comment_card_${comment.id}"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
                        if (sentimentText.isNotBlank()) sentimentColor.copy(alpha = 0.88f)
                        else Color.Transparent
                    )
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = platformBadgeBg
                        ) {
                            Text(
                                text = comment.sourceName,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = platformBadgeFg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        if (comment.episodeLabel.isNotBlank() &&
                            !comment.episodeLabel.equals("Genel", ignoreCase = true)
                        ) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Text(
                                    text = comment.episodeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    if (sentimentText.isNotBlank()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = sentimentBg.copy(alpha = 0.65f)
                        ) {
                            Text(
                                text = if (comment.moodTag.isNotBlank()) {
                                    "$sentimentText • ${comment.moodTag}"
                                } else {
                                    sentimentText
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = sentimentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

            Spacer(modifier = Modifier.height(2.dp))

            // Author (left) + Unified Media Title / Reveal Pill (top-right, same placement & size across Featured, For You, and Random)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "@${comment.author}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )

                if (comment.mediaTitle.isNotBlank()) {
                    if (!showMediaTitle) {
                        Surface(
                            onClick = { locallyRevealed = true },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .widthIn(max = 190.dp)
                                .testTag("reveal_media_btn_${comment.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Visibility,
                                    contentDescription = strings.revealMediaButton,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = strings.revealMediaButton,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else {
                        Surface(
                            onClick = { onOpenMediaTitle?.invoke(comment.mediaTitle) },
                            enabled = onOpenMediaTitle != null,
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .widthIn(max = 190.dp)
                                .testTag("open_revealed_media_${comment.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Movie,
                                    contentDescription = comment.mediaTitle,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = comment.mediaTitle,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Comment Body with Spoiler Blur-to-Reveal Gate
            if (comment.hasSpoiler && !spoilerRevealed) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                ) {
                    Text(
                        text = displayedText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .blur(12.dp)
                            .padding(vertical = 6.dp)
                    )
                    Surface(
                        onClick = { spoilerRevealed = true },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, Color(0xFFFBBF24).copy(alpha = 0.45f)),
                        modifier = Modifier
                            .matchParentSize()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("spoiler_reveal_btn_${comment.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.VisibilityOff,
                                contentDescription = strings.spoilerTapToReveal,
                                tint = Color(0xFFFBBF24),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = strings.spoilerTapToReveal,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = Color(0xFFFBBF24)
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = displayedText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = if (bodyExpanded) Int.MAX_VALUE else 5,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { layoutResult ->
                        if (!bodyExpanded && layoutResult.hasVisualOverflow) {
                            hasBodyOverflow = true
                        }
                    }
                )
                val showTranslateAction = canOfferTranslate && onTranslateComment != null
                val showReadMoreAction = hasBodyOverflow || bodyExpanded
                if (showTranslateAction || showReadMoreAction) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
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

            Spacer(modifier = Modifier.height(4.dp))

            // Footer: Timestamp + Favorite + Share + Open Source
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = formattedTime,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    parsedMeta.rawRatingLabel?.let { ratingLabel ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.StarOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = ratingLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.secondary,
                                maxLines = 1
                            )
                        }
                    }
                    if (parsedMeta.likesCount > 0L) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.ThumbUp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = parsedMeta.likesCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                    if (parsedMeta.repliesCount > 0L) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.ChatBubbleOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = parsedMeta.repliesCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                    if (parsedMeta.isRewatch) {
                        Icon(
                            imageVector = Icons.Outlined.Repeat,
                            contentDescription = strings.cloudRewatchBadge,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                    } else if (parsedMeta.isVerifiedWatch) {
                        Icon(
                            imageVector = Icons.Outlined.Verified,
                            contentDescription = strings.cloudVerifiedBadge,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onToggleFavorite != null) {
                        IconButton(
                            onClick = { onToggleFavorite(comment) },
                            modifier = Modifier.testTag("favorite_comment_btn_${comment.id}")
                        ) {
                            Icon(
                                imageVector = if (comment.isFavorite) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                contentDescription = if (comment.isFavorite) strings.removeQuoteCd else strings.saveQuoteCd,
                                tint = if (comment.isFavorite) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { showShareMenu = true },
                            modifier = Modifier.testTag("share_comment_btn_${comment.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = strings.shareQuoteCd,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showShareMenu,
                            onDismissRequest = { showShareMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(strings.shareAsImageOption) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Image,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                },
                                onClick = {
                                    showShareMenu = false
                                    QuoteCardShareHelper.shareCommentAsImage(
                                        context = context,
                                        comment = comment,
                                        displayedText = displayedText,
                                        includeMediaTitle = showMediaTitle,
                                        sentimentLabelText = sentimentText,
                                        chooserTitle = strings.shareAsImageOption
                                    )
                                },
                                modifier = Modifier.testTag("share_quote_image_option_${comment.id}")
                            )
                            DropdownMenuItem(
                                text = { Text(strings.shareAsTextOption) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.TextFields,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    showShareMenu = false
                                    QuoteCardShareHelper.shareCommentAsText(
                                        context = context,
                                        comment = comment,
                                        displayedText = displayedText,
                                        includeMediaTitle = showMediaTitle,
                                        chooserTitle = strings.shareAsTextOption
                                    )
                                },
                                modifier = Modifier.testTag("share_quote_text_option_${comment.id}")
                            )
                        }
                    }

                    val hasAddLibrary = showMediaTitle && comment.mediaTitle.isNotBlank() && onQuickAddLibrary != null
                    val hasHideTitle = showMediaTitle && comment.mediaTitle.isNotBlank() && onHideMediaTitle != null
                    val hasOpenUrl = comment.commentUrl.isNotBlank()
                    if (hasAddLibrary || hasHideTitle || hasOpenUrl) {
                        Box {
                            IconButton(
                                onClick = { showOverflowMenu = true },
                                modifier = Modifier.testTag("comment_more_btn_${comment.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.MoreVert,
                                    contentDescription = strings.moreActionsCd,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false }
                            ) {
                                if (hasAddLibrary) {
                                    DropdownMenuItem(
                                        text = { Text(if (isMediaTracked) strings.discoverAdded else strings.quickAddLibraryCd) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (isMediaTracked) Icons.Outlined.PlaylistAddCheck else Icons.Outlined.PlaylistAdd,
                                                contentDescription = null,
                                                tint = if (isMediaTracked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        },
                                        onClick = {
                                            showOverflowMenu = false
                                            onQuickAddLibrary?.invoke(comment.mediaTitle)
                                        },
                                        modifier = Modifier.testTag("quick_add_library_btn_${comment.id}")
                                    )
                                }
                                if (hasOpenUrl) {
                                    DropdownMenuItem(
                                        text = { Text(strings.openInSource) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        },
                                        onClick = {
                                            showOverflowMenu = false
                                            runCatching {
                                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(comment.commentUrl))
                                                context.startActivity(intent)
                                            }
                                        },
                                        modifier = Modifier.testTag("open_comment_source_${comment.id}")
                                    )
                                }
                                if (hasHideTitle) {
                                    DropdownMenuItem(
                                        text = { Text(strings.hideTitleCd) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Outlined.HideSource,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        },
                                        onClick = {
                                            showOverflowMenu = false
                                            onHideMediaTitle?.invoke(comment.mediaTitle)
                                        },
                                        modifier = Modifier.testTag("hide_title_btn_${comment.id}")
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
}
