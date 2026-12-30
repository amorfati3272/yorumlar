package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.cloud.ParsedSiteComment
import com.example.data.local.AggregatedCommentEntity
import com.example.i18n.AppStrings
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal fun formatCommentTimestamp(timestampMs: Long): String {
    if (timestampMs <= 0L) return ""
    val nowYear = Calendar.getInstance().get(Calendar.YEAR)
    val itemYear = Calendar.getInstance().apply { timeInMillis = timestampMs }.get(Calendar.YEAR)
    val pattern = if (itemYear == nowYear) "dd MMM HH:mm" else "dd MMM yyyy"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(timestampMs))
}

internal fun isGeneralEpisodeLabel(label: String): Boolean {
    val trimmed = label.trim()
    return trimmed.isBlank() ||
        trimmed.equals("Genel", ignoreCase = true) ||
        trimmed.equals("General", ignoreCase = true) ||
        trimmed.equals("all", ignoreCase = true)
}

@Composable
internal fun CommentMediaPill(
    commentId: String,
    mediaTitle: String,
    showMediaTitle: Boolean,
    compact: Boolean,
    revealLabel: String,
    onReveal: () -> Unit,
    onOpenMediaTitle: ((String) -> Unit)?
) {
    if (mediaTitle.isBlank()) return
    val maxWidth = if (compact) 150.dp else 190.dp
    val corner = if (compact) 8.dp else 10.dp
    val padH = if (compact) 7.dp else 9.dp
    val padV = if (compact) 3.dp else 5.dp
    val iconSize = if (compact) 12.dp else 14.dp
    val textStyle = if (compact) {
        MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
    } else {
        MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
    }

    if (!showMediaTitle) {
        Surface(
            onClick = onReveal,
            shape = RoundedCornerShape(corner),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
            modifier = Modifier
                .widthIn(max = maxWidth)
                .testTag("reveal_media_btn_$commentId")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = padH, vertical = padV),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Visibility,
                    contentDescription = revealLabel,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(iconSize)
                )
                Text(
                    text = revealLabel,
                    style = textStyle,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    } else {
        Surface(
            onClick = { onOpenMediaTitle?.invoke(mediaTitle) },
            enabled = onOpenMediaTitle != null,
            shape = RoundedCornerShape(corner),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.90f),
            modifier = Modifier
                .widthIn(max = maxWidth)
                .testTag("open_revealed_media_$commentId")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = padH, vertical = padV),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Movie,
                    contentDescription = mediaTitle,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(iconSize)
                )
                Text(
                    text = mediaTitle,
                    style = textStyle,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun CommentCardHeader(
    comment: AggregatedCommentEntity,
    compact: Boolean,
    showMediaTitle: Boolean,
    platformBadgeBg: Color,
    platformBadgeFg: Color,
    sentimentColor: Color,
    sentimentText: String,
    revealLabel: String,
    onRevealMedia: () -> Unit,
    onOpenMediaTitle: ((String) -> Unit)?
) {
    val hasEpisode = !isGeneralEpisodeLabel(comment.episodeLabel)

    if (compact) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 6.dp)
            ) {
                if (sentimentText.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(sentimentColor)
                    )
                }
                Text(
                    text = "@${comment.author}",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = platformBadgeBg
                ) {
                    Text(
                        text = comment.sourceName,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.sp
                        ),
                        color = platformBadgeFg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                if (hasEpisode) {
                    Text(
                        text = comment.episodeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            CommentMediaPill(
                commentId = comment.id,
                mediaTitle = comment.mediaTitle,
                showMediaTitle = showMediaTitle,
                compact = true,
                revealLabel = revealLabel,
                onReveal = onRevealMedia,
                onOpenMediaTitle = onOpenMediaTitle
            )
        }
    } else {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Subtle single-row source/episode/sentiment meta line (no redundant stacked pills)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = platformBadgeBg
                    ) {
                        Text(
                            text = comment.sourceName,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = platformBadgeFg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    if (hasEpisode) {
                        Text(
                            text = comment.episodeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (sentimentText.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(start = 8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(sentimentColor)
                        )
                        Text(
                            text = if (comment.moodTag.isNotBlank()) {
                                "$sentimentText · ${comment.moodTag}"
                            } else {
                                sentimentText
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = sentimentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "@${comment.author}",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )
                CommentMediaPill(
                    commentId = comment.id,
                    mediaTitle = comment.mediaTitle,
                    showMediaTitle = showMediaTitle,
                    compact = false,
                    revealLabel = revealLabel,
                    onReveal = onRevealMedia,
                    onOpenMediaTitle = onOpenMediaTitle
                )
            }
        }
    }
}

@Composable
internal fun CommentSpoilerGate(
    commentId: String,
    displayedText: String,
    compact: Boolean,
    revealLabel: String,
    onReveal: () -> Unit
) {
    val spoilerPreviewText = remember(displayedText) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            displayedText
        } else {
            SpoilerDetector.redactPreviewText(displayedText)
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
    ) {
        Text(
            text = spoilerPreviewText,
            style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f),
            maxLines = if (compact) 3 else 4,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .let { m ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        m.blur(12.dp)
                    } else {
                        m
                    }
                }
                .padding(horizontal = 8.dp, vertical = 10.dp)
        )
        Surface(
            onClick = onReveal,
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
            modifier = Modifier
                .matchParentSize()
                .defaultMinSize(minHeight = 48.dp)
                .testTag("spoiler_reveal_btn_$commentId")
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
                    contentDescription = revealLabel,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = revealLabel,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun CommentCardFooter(
    comment: AggregatedCommentEntity,
    parsedMeta: ParsedSiteComment,
    displayedText: String,
    formattedTime: String,
    showMediaTitle: Boolean,
    isMediaTracked: Boolean,
    sentimentText: String,
    strings: AppStrings,
    onQuickAddLibrary: ((String) -> Unit)?,
    onHideMediaTitle: ((String) -> Unit)?,
    onToggleFavorite: ((AggregatedCommentEntity) -> Unit)?
) {
    val context = LocalContext.current
    var showShareMenu by remember(comment.id) { mutableStateOf(false) }
    var showOverflowMenu by remember(comment.id) { mutableStateOf(false) }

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
            if (formattedTime.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = formattedTime,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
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
