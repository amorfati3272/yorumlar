package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ScrapingTargetEntity
import com.example.data.local.SourceGroups
import com.example.i18n.LocalAppStrings
import com.example.ui.theme.StatusActive
import com.example.ui.theme.StatusCloudflare
import com.example.ui.theme.StatusOffline
import com.example.ui.theme.StatusRedirected
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun ScrapingTargetEntity.requiresCloudflareVerification(): Boolean =
    (protectionType.equals("CLOUDFLARE", ignoreCase = true) ||
        status.equals("CLOUDFLARE", ignoreCase = true)) && !hasValidCfCookie

@Composable
fun SourceTargetCard(
    target: ScrapingTargetEntity,
    onToggle: (Boolean) -> Unit,
    onSolveCloudflare: () -> Unit,
    onEditDomain: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current

    val requiresVerify = target.requiresCloudflareVerification()
    val effectiveEnabled = target.isEnabled && !requiresVerify

    val (statusLabel, statusColor) = when (target.status) {
        "ACTIVE" -> strings.statusActive to StatusActive
        "REDIRECTED" -> strings.statusRedirected to StatusRedirected
        "CLOUDFLARE" -> strings.statusCloudflare to StatusCloudflare
        "OFFLINE" -> strings.statusOffline to StatusOffline
        else -> (if (target.protectionType == "CLOUDFLARE") strings.statusCloudflare else strings.statusActive) to
            (if (target.protectionType == "CLOUDFLARE") StatusCloudflare else MaterialTheme.colorScheme.onSurfaceVariant)
    }

    val isCommunity = target.sourceGroup == SourceGroups.COMMUNITY
    val isCustom = target.sourceGroup == SourceGroups.CUSTOM
    val groupShortLabel = when {
        isCommunity -> strings.groupCommunity
        isCustom -> strings.groupCustom
        else -> strings.groupStreaming
    }
    val groupAccent = when {
        isCommunity -> MaterialTheme.colorScheme.secondary
        isCustom -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }

    val primaryTag = remember(target.categoriesCsv) {
        target.categoriesCsv.split(",")
            .map { it.trim() }
            .firstOrNull { it.isNotBlank() }
    }

    val needsVerifyRow = target.protectionType == "CLOUDFLARE" || target.status == "CLOUDFLARE"
    val lastCheckedText = remember(target.lastCheckedAt) {
        if (target.lastCheckedAt > 0L) {
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(target.lastCheckedAt))
        } else ""
    }

    val targetUrl = remember(target.activeDomain) {
        val clean = target.activeDomain.trim()
        if (clean.startsWith("http://") || clean.startsWith("https://")) clean else "https://$clean"
    }

    Surface(
        onClick = {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)))
            }
        },
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = 1.dp,
            color = when {
                requiresVerify -> StatusCloudflare.copy(alpha = 0.35f)
                effectiveEnabled -> MaterialTheme.colorScheme.outlineVariant
                else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("source_card_${target.id}")
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            // Top Row: Status Dot + Name/Domain (with external link cue) + Delete + Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .alpha(if (effectiveEnabled || requiresVerify) 1f else 0.65f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = target.name,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (target.latencyMs > 0L) {
                                Text(
                                    text = "${target.latencyMs}${strings.latencyMs}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = target.activeDomain,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                contentDescription = strings.openWebsiteCd,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onEditDomain,
                        modifier = Modifier.testTag("source_edit_domain_${target.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = strings.editDomainTitle,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (onDelete != null) {
                        IconButton(onClick = onDelete) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = strings.delete,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    Switch(
                        checked = effectiveEnabled,
                        enabled = !requiresVerify,
                        onCheckedChange = onToggle,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onSecondary,
                            checkedTrackColor = MaterialTheme.colorScheme.secondary,
                            uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            uncheckedBorderColor = MaterialTheme.colorScheme.outline,
                            disabledUncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                            disabledUncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f),
                            disabledUncheckedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.testTag("source_switch_${target.id}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Compact Metadata Badges
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompactBadge(
                    text = groupShortLabel,
                    bg = groupAccent.copy(alpha = 0.14f),
                    fg = groupAccent
                )
                primaryTag?.let { tag ->
                    CompactBadge(
                        text = tag,
                        bg = MaterialTheme.colorScheme.surfaceContainerHigh,
                        fg = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                CompactBadge(
                    text = statusLabel,
                    bg = statusColor.copy(alpha = 0.15f),
                    fg = statusColor
                )
                if (target.hasValidCfCookie) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(StatusActive.copy(alpha = 0.14f))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = StatusActive,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = strings.clearedBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusActive,
                            maxLines = 1
                        )
                    }
                }
            }

            if (needsVerifyRow) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (requiresVerify) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = StatusCloudflare,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = strings.verifyRequiredToEnable,
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusCloudflare,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Text(
                                text = if (lastCheckedText.isNotBlank()) {
                                    "${strings.lastCheckedPrefix} $lastCheckedText"
                                } else {
                                    strings.clearedBadge
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    TextButton(
                        onClick = onSolveCloudflare,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.secondary
                        ),
                        modifier = Modifier.testTag("solve_cf_btn_${target.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = strings.solveCloudflare,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactBadge(text: String, bg: Color, fg: Color) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun AddCustomSourceDialog(
    onConfirm: (name: String, domain: String, path: String, sourceGroup: String) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    var name by remember { mutableStateOf("") }
    var domain by remember { mutableStateOf("") }
    var searchPath by remember { mutableStateOf("/?s={query}") }
    var selectedGroup by remember { mutableStateOf(SourceGroups.STREAMING) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.addCustomSource) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Site Adı / Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = domain,
                    onValueChange = { domain = it },
                    label = { Text("Domain (ör. yabancidizi.news)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = searchPath,
                    onValueChange = { searchPath = it },
                    label = { Text("Arama Yolu (/?s={query})") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedGroup == SourceGroups.STREAMING,
                        onClick = { selectedGroup = SourceGroups.STREAMING },
                        label = { Text(strings.groupStreaming, maxLines = 1) }
                    )
                    FilterChip(
                        selected = selectedGroup == SourceGroups.COMMUNITY,
                        onClick = { selectedGroup = SourceGroups.COMMUNITY },
                        label = { Text(strings.groupCommunity, maxLines = 1) }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, domain, searchPath, selectedGroup) },
                enabled = domain.isNotBlank()
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        }
    )
}

@Composable
fun EditSourceDomainDialog(
    target: ScrapingTargetEntity,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    var domain by remember(target.id) { mutableStateOf(target.activeDomain) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${target.name} • ${strings.editDomainTitle}") },
        text = {
            OutlinedTextField(
                value = domain,
                onValueChange = { domain = it },
                label = { Text(strings.editDomainHint) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(domain) },
                enabled = domain.isNotBlank()
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        }
    )
}
