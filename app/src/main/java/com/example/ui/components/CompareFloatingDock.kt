package com.example.ui.components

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.MediaItemEntity
import com.example.i18n.LocalAppStrings

@Composable
fun MediaAddActionMenu(
    expanded: Boolean,
    isTracked: Boolean,
    isInCompare: Boolean,
    compareCount: Int,
    onDismiss: () -> Unit,
    onToggleLibrary: () -> Unit,
    onToggleCompare: () -> Unit,
    allowRemoveFromLibrary: Boolean = false
) {
    val strings = LocalAppStrings.current
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("media_add_action_menu")
    ) {
        DropdownMenuItem(
            leadingIcon = {
                Icon(
                    imageVector = if (isTracked) Icons.Outlined.BookmarkAdded else Icons.Outlined.BookmarkAdd,
                    contentDescription = null,
                    tint = if (isTracked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Text(
                    text = when {
                        isTracked && allowRemoveFromLibrary -> strings.addMenuRemoveLibrary
                        isTracked -> strings.addMenuSavedLibrary
                        else -> strings.addMenuSaveLibrary
                    },
                    fontWeight = FontWeight.Medium
                )
            },
            enabled = !isTracked || allowRemoveFromLibrary,
            onClick = {
                onDismiss()
                onToggleLibrary()
            },
            modifier = Modifier.testTag("add_menu_save_library")
        )

        val compareFull = !isInCompare && compareCount >= 5
        DropdownMenuItem(
            leadingIcon = {
                Icon(
                    imageVector = if (isInCompare) Icons.Outlined.Check else Icons.Outlined.CompareArrows,
                    contentDescription = null,
                    tint = if (isInCompare) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                val countSuffix = if (compareCount > 0) " ($compareCount/5)" else ""
                Text(
                    text = if (isInCompare) {
                        strings.addMenuInCompare
                    } else if (compareFull) {
                        strings.compareMaxReached
                    } else {
                        "${strings.addMenuAddCompare}$countSuffix"
                    },
                    fontWeight = FontWeight.Medium
                )
            },
            enabled = !compareFull,
            onClick = {
                onDismiss()
                onToggleCompare()
            },
            modifier = Modifier.testTag("add_menu_toggle_compare")
        )
    }
}

@Composable
fun CompareFloatingDock(
    queue: List<MediaItemEntity>,
    onOpenCompareSheet: () -> Unit,
    onClearQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (queue.isEmpty()) return
    val strings = LocalAppStrings.current
    val canCompare = queue.size >= 2

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
        shadowElevation = 6.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("compare_floating_dock")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
                queue.take(5).forEach { media ->
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.surfaceContainerHigh),
                        modifier = Modifier.size(width = 28.dp, height = 40.dp)
                    ) {
                        if (media.posterUrl.isNotBlank()) {
                            AsyncImage(
                                model = media.posterUrl,
                                contentDescription = media.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Movie,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${strings.compareDockTitle} (${queue.size}/5)",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (canCompare) {
                        queue.joinToString(" • ") { it.title }
                    } else {
                        strings.compareDockNeedMore
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Button(
                onClick = onOpenCompareSheet,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(40.dp)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("compare_dock_open_btn")
            ) {
                Icon(
                    imageVector = Icons.Outlined.CompareArrows,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = strings.compareDockAction,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1
                )
            }

            IconButton(
                onClick = onClearQueue,
                modifier = Modifier.testTag("compare_dock_clear_btn")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = strings.compareReset,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
