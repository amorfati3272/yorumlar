package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.network.CloudflareChallengeTask
import com.example.i18n.LocalAppStrings
import com.example.ui.theme.StatusCloudflare

@Composable
fun rememberShimmerBrush(): Brush {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_offset"
    )
    val base = MaterialTheme.colorScheme.surfaceContainerHigh
    val highlight = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    return Brush.linearGradient(
        colors = listOf(base, highlight, base),
        start = Offset(progress - 300f, 0f),
        end = Offset(progress, 260f)
    )
}

@Composable
fun ShimmerBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp)
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(rememberShimmerBrush())
    )
}

@Composable
fun PosterAsyncImage(
    url: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    fallbackIcon: ImageVector = Icons.Outlined.Movie
) {
    val context = LocalContext.current
    var isLoaded by remember(url) { mutableStateOf(false) }
    var isError by remember(url) { mutableStateOf(false) }

    Box(modifier = modifier) {
        if (url.isBlank() || isError) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = fallbackIcon,
                    contentDescription = contentDescription,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(28.dp)
                )
            }
        } else {
            if (!isLoaded) {
                ShimmerBox(
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(0.dp)
                )
            }
            val request = remember(url) {
                ImageRequest.Builder(context)
                    .data(url)
                    .crossfade(280)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = contentDescription,
                contentScale = contentScale,
                alignment = alignment,
                onSuccess = { isLoaded = true },
                onError = { isError = true },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
fun DiscoverLoadingSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("discover_loading_skeleton"),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        ShimmerBox(
            shape = RoundedCornerShape(26.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(316.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            repeat(4) {
                ShimmerBox(
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .width(74.dp)
                        .height(36.dp)
                )
            }
        }
        repeat(2) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ShimmerBox(
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .width(164.dp)
                        .height(18.dp)
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    userScrollEnabled = false
                ) {
                    items(4) {
                        Column(
                            modifier = Modifier.width(130.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ShimmerBox(
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(2f / 3f)
                            )
                            ShimmerBox(
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth(0.78f)
                                    .height(12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CinemaEmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    actionIcon: ImageVector? = null,
    onAction: (() -> Unit)? = null,
    actionTestTag: String? = null
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.size(60.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(4.dp))
                FilledTonalButton(
                    onClick = onAction,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .let { m -> if (actionTestTag != null) m.testTag(actionTestTag) else m }
                ) {
                    if (actionIcon != null) {
                        Icon(
                            imageVector = actionIcon,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(actionLabel, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun LiveScanProgressCard(
    completedSources: Int,
    totalSources: Int,
    foundComments: Int,
    title: String,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val safeTotal = totalSources.coerceAtLeast(1)
    val fraction = (completedSources.toFloat() / safeTotal.toFloat()).coerceIn(0f, 1f)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("live_scan_progress_card")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title.ifBlank { strings.scanningStatus },
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )
                Text(
                    text = "$completedSources/$totalSources ${strings.scanProgressSourcesActiveSuffix}",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false
                )
            }
            if (totalSources > 0) {
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            }
            Text(
                text = if (foundComments > 0) {
                    "$foundComments ${strings.scanProgressNewCommentsFound}"
                } else {
                    strings.scanningStatus
                },
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = if (foundComments > 0) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CloudflarePendingStrip(
    tasks: List<CloudflareChallengeTask>,
    onSolveTask: (CloudflareChallengeTask) -> Unit,
    modifier: Modifier = Modifier,
    onVerifyAll: ((List<CloudflareChallengeTask>) -> Unit)? = null
) {
    if (tasks.isEmpty()) return
    val strings = LocalAppStrings.current
    val isTr = strings.navDiscover == "Keşfet"
    var expanded by rememberSaveable(tasks.size) { mutableStateOf(tasks.size <= 1) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, StatusCloudflare.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("cloudflare_pending_strip")
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { expanded = !expanded }
                    .testTag("cloudflare_strip_toggle"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shield,
                        contentDescription = null,
                        tint = StatusCloudflare,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = "${tasks.size} ${strings.cfPendingCountSuffix}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = strings.solveCloudflare,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (tasks.size > 1 && onVerifyAll != null) {
                        FilledTonalButton(
                            onClick = { onVerifyAll(tasks) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("cloudflare_verify_all_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Shield,
                                contentDescription = null,
                                tint = StatusCloudflare,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isTr) {
                                    "Tümünü Sırayla Doğrula (${tasks.size})"
                                } else {
                                    "Verify All in Queue (${tasks.size})"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 2
                            )
                        }
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        tasks.forEach { cfTask ->
                            AssistChip(
                                onClick = { onSolveTask(cfTask) },
                                shape = RoundedCornerShape(12.dp),
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = StatusCloudflare.copy(alpha = 0.16f),
                                    labelColor = MaterialTheme.colorScheme.onSurface,
                                    leadingIconContentColor = StatusCloudflare
                                ),
                                border = null,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Shield,
                                        contentDescription = null,
                                        tint = StatusCloudflare,
                                        modifier = Modifier.size(15.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = "${cfTask.targetName} • ${strings.solveCloudflare}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium)
                                    )
                                },
                                modifier = Modifier.testTag("quick_cf_chip_${cfTask.targetId}")
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScanDiagnosticsStrip(
    reports: List<com.example.data.network.SourceScanReport>,
    isTurkish: Boolean,
    modifier: Modifier = Modifier,
    isRepairingDomains: Boolean = false,
    onRepairFailingDomains: ((List<String>) -> Unit)? = null
) {
    val hitReports = remember(reports) {
        reports.filter { it.commentCount > 0 }
            .sortedWith(compareByDescending<com.example.data.network.SourceScanReport> { it.newCommentCount }.thenByDescending { it.commentCount })
    }
    val actualErrorReports = remember(reports) {
        reports.filter { !it.needsCloudflare && it.commentCount == 0 && isActualDomainFailure(it.error) }
    }
    val noMatchReports = remember(reports) {
        reports.filter {
            !it.needsCloudflare &&
                it.commentCount == 0 &&
                !it.error.isNullOrBlank() &&
                !isActualDomainFailure(it.error)
        }
    }
    if (hitReports.isEmpty() && actualErrorReports.isEmpty() && noMatchReports.isEmpty()) return

    var showErrors by rememberSaveable(reports.size) {
        mutableStateOf(false)
    }

    val headerText = remember(hitReports.size, actualErrorReports.size, noMatchReports.size, isTurkish) {
        if (isTurkish) {
            buildList {
                add("${hitReports.size} sitede yorum bulundu")
                if (noMatchReports.isNotEmpty()) add("${noMatchReports.size} sitede eşleşme yok")
                if (actualErrorReports.isNotEmpty()) add("${actualErrorReports.size} bağlantı hatası")
            }.joinToString(" • ")
        } else {
            buildList {
                add("${hitReports.size} returned comments")
                if (noMatchReports.isNotEmpty()) add("${noMatchReports.size} empty")
                if (actualErrorReports.isNotEmpty()) add("${actualErrorReports.size} failed")
            }.joinToString(" • ")
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("scan_diagnostics_strip")
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { showErrors = !showErrors }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    hitReports.isNotEmpty() -> com.example.ui.theme.SentimentPositive
                                    actualErrorReports.isNotEmpty() -> com.example.ui.theme.SentimentNegative
                                    else -> com.example.ui.theme.SentimentNeutral
                                }
                            )
                    )
                    Text(
                        text = headerText,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2
                    )
                }
                Icon(
                    imageVector = if (showErrors) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = if (isTurkish) "Tarama detayları" else "Scan diagnostics",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (hitReports.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = if (showErrors && (actualErrorReports.isNotEmpty() || noMatchReports.isNotEmpty())) 6.dp else 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    hitReports.forEach { rep ->
                        val countBadge = if (rep.newCommentCount > 0) {
                            "+${rep.newCommentCount}"
                        } else if (isTurkish) {
                            "${rep.commentCount} (mevcut)"
                        } else {
                            "${rep.commentCount} (saved)"
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(com.example.ui.theme.SentimentPositive)
                                )
                                Text(
                                    text = "${rep.sourceName}: $countBadge",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = showErrors && (actualErrorReports.isNotEmpty() || noMatchReports.isNotEmpty())) {
                val dnsOrBlockedCount = actualErrorReports.count { rep ->
                    val err = rep.error.orEmpty().lowercase()
                    err.contains("unable to resolve host") || err.contains("blocked/seized") || err.contains("unknownhost")
                }
                val visibleDetails = remember(actualErrorReports, noMatchReports) {
                    actualErrorReports + noMatchReports
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        visibleDetails.forEach { rep ->
                            val isFailure = isActualDomainFailure(rep.error)
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isFailure) {
                                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isFailure) {
                                                    com.example.ui.theme.SentimentNegative
                                                } else {
                                                    com.example.ui.theme.SentimentNeutral
                                                }
                                            )
                                    )
                                    Text(
                                        text = "${rep.sourceName}: ${formatScanError(rep.error.orEmpty(), isTurkish)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2
                                    )
                                }
                            }
                        }
                    }
                    if (dnsOrBlockedCount >= 2) {
                        Text(
                            text = if (isTurkish) {
                                "İpucu: DNS veya erişim engeli için aşağıdaki butonla bozuk alan adlarını onarın ya da cihazınızda Özel DNS (ör. dns.google) deneyin."
                            } else {
                                "Tip: Use the repair button below to auto-find working mirrors, or try Private DNS on your device."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                            modifier = Modifier.padding(horizontal = 2.dp)
                        )
                    }
                    if (onRepairFailingDomains != null && actualErrorReports.isNotEmpty()) {
                        FilledTonalButton(
                            onClick = {
                                onRepairFailingDomains(actualErrorReports.map { it.sourceName }.distinct())
                            },
                            enabled = !isRepairingDomains,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("scan_repair_domains_btn")
                        ) {
                            if (isRepairingDomains) {
                                CinemaWaveIndicator(compact = true)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isTurkish) "Alternatif aynalar taranıyor…" else "Testing backup mirrors…",
                                    maxLines = 2
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Build,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isTurkish) {
                                        "Siteleri Test Et ve Onar (${actualErrorReports.size})"
                                    } else {
                                        "Test & Fix Failing Sites (${actualErrorReports.size})"
                                    },
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 2,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private val UNKNOWN_HOST_REGEX = Regex("(?i)unable to resolve host\\s+\"?([^\":\\s]+)\"?")

internal fun isActualDomainFailure(error: String?): Boolean {
    val clean = error?.trim().orEmpty()
    if (clean.isEmpty()) return false
    val lower = clean.lowercase()
    if (lower.contains("no matching title") ||
        lower.contains("no matching threads") ||
        lower.contains("0 comments") ||
        lower.contains("no mal reviews") ||
        lower.contains("no anilist reviews") ||
        lower.contains("0 web comments") ||
        lower.contains("0 trakt comments") ||
        lower.contains("0 imdb reviews") ||
        lower.contains("0 letterboxd reviews") ||
        lower.contains("0 tmdb reviews") ||
        lower.contains("0 beyazperde reviews") ||
        lower.contains("0 rottentomatoes reviews") ||
        lower.contains("0 metacritic reviews") ||
        lower.contains("0 ekşi entries") ||
        lower.contains("0 sinemalar reviews") ||
        lower == "imdb id not found"
    ) {
        return false
    }
    return true
}

internal fun formatScanError(raw: String, isTurkish: Boolean): String {
    val clean = raw.trim()
    if (clean.isEmpty()) return if (isTurkish) "Boş yanıt" else "Empty"
    val lower = clean.lowercase()
    return when {
        lower.contains("cleartext") ->
            if (isTurkish) "HTTP yönlendirmesi engellendi" else "Blocked HTTP redirect"
        lower.contains("unable to resolve host") || lower.contains("unknownhost") -> {
            val host = UNKNOWN_HOST_REGEX.find(clean)?.groupValues?.getOrNull(1)?.removePrefix("www.").orEmpty()
            if (host.isNotBlank()) {
                if (isTurkish) "DNS çözülemedi ($host)" else "DNS failed ($host)"
            } else {
                if (isTurkish) "DNS çözülemedi" else "DNS failed"
            }
        }
        lower.contains("blocked/seized") ->
            if (isTurkish) "Engelli / kapalı" else "Blocked / seized"
        lower.contains("timeout") || lower.contains("timed out") ->
            if (isTurkish) "Zaman aşımı" else "Timed out"
        lower.startsWith("http 404") ->
            if (isTurkish) "Bulunamadı (404)" else "Not found (404)"
        lower.startsWith("http 403") ->
            if (isTurkish) "Erişim engeli (403)" else "Forbidden (403)"
        lower.startsWith("http 5") ->
            if (isTurkish) "Sunucu hatası ($clean)" else "Server error ($clean)"
        lower.contains("0 comments") ->
            if (isTurkish) "Yorum yok" else "No comments"
        lower.contains("no matching title") || lower.contains("no matching threads") ->
            if (isTurkish) "Yapım bulunamadı" else "Title not found"
        else -> clean.take(48)
    }
}


