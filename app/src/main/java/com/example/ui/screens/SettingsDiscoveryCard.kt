package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.network.DiscoveredSiteCandidate
import com.example.data.network.DiscoveryScope
import com.example.data.network.DiscoveryUiState
import com.example.i18n.AppLanguage

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsDiscoveryCard(
    discoveryState: DiscoveryUiState,
    language: AppLanguage,
    onDiscoverSites: (DiscoveryScope, String) -> Unit,
    onAddDiscoveredSite: (DiscoveredSiteCandidate) -> Unit,
    onDismissDiscoveredSite: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isTr = language == AppLanguage.TR
    var expanded by rememberSaveable { mutableStateOf(false) }
    var selectedScope by rememberSaveable { mutableStateOf(discoveryState.scope) }
    var seedTitle by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(discoveryState.isScanning, discoveryState.candidates.size, discoveryState.errorMessage) {
        if (discoveryState.isScanning || discoveryState.candidates.isNotEmpty() || !discoveryState.errorMessage.isNullOrBlank()) {
            expanded = true
        }
    }

    val scopeOptions = remember(isTr) {
        listOf(
            DiscoveryScope.SERIES to if (isTr) "Dizi" else "Series",
            DiscoveryScope.MOVIES to if (isTr) "Film" else "Movies",
            DiscoveryScope.FORUMS to if (isTr) "Forum / Blog" else "Forums / Blogs"
        )
    }

    val subtitle = when {
        discoveryState.isScanning -> if (isTr) "Aktif siteler aranıyor ve yorumlar test ediliyor…" else "Searching active sites and testing comments…"
        discoveryState.candidates.isNotEmpty() -> if (isTr) "${discoveryState.candidates.size} yeni aday site eklenecek" else "${discoveryState.candidates.size} new candidate site(s) ready"
        else -> if (isTr) "\"izle yorumlar\" sorgularıyla yeni aktif siteler bul" else "Find active sites with search + live comment scoring"
    }

    SettingsSectionCard(
        icon = Icons.Outlined.TravelExplore,
        iconTint = MaterialTheme.colorScheme.tertiary,
        title = if (isTr) "Yeni Site Keşfet" else "Discover New Sites",
        subtitle = subtitle,
        borderColor = if (discoveryState.candidates.isNotEmpty()) {
            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.outlineVariant
        },
        trailing = {
            IconButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.testTag("discovery_toggle_button")
            ) {
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = if (expanded) {
                        if (isTr) "Daralt" else "Collapse"
                    } else {
                        if (isTr) "Genişlet" else "Expand"
                    },
                    modifier = Modifier.size(20.dp)
                )
            }
        },
        modifier = modifier
    ) {
        AnimatedVisibility(visible = expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    scopeOptions.forEach { (scope, label) ->
                        val isSelected = selectedScope == scope
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedScope = scope },
                            label = {
                                Text(
                                    text = label,
                                    maxLines = 1,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer
                            ),
                            modifier = Modifier.testTag("discovery_scope_${scope.name.lowercase()}")
                        )
                    }
                }

                OutlinedTextField(
                    value = seedTitle,
                    onValueChange = { seedTitle = it },
                    placeholder = {
                        Text(
                            text = if (isTr) "Örnek başlık (isteğe bağlı, ör. Dexter)" else "Seed title (optional, e.g. Dexter)",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("discovery_seed_input")
                )

                FilledTonalButton(
                    onClick = { onDiscoverSites(selectedScope, seedTitle) },
                    enabled = !discoveryState.isScanning,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("discovery_scan_button")
                ) {
                    if (discoveryState.isScanning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isTr) "Siteler taranıyor ve test ediliyor…" else "Scanning & scoring sites…")
                    } else {
                        Icon(Icons.Outlined.TravelExplore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isTr) "Aktif Siteleri Bul" else "Find Active Sites",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                discoveryState.errorMessage?.takeIf { it.isNotBlank() }?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (discoveryState.candidates.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = if (isTr) "Önerilen Siteler (${discoveryState.candidates.size})" else "Suggested Sites (${discoveryState.candidates.size})",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        discoveryState.candidates.forEach { candidate ->
                            DiscoveredSiteRow(
                                candidate = candidate,
                                isTr = isTr,
                                onAdd = { onAddDiscoveredSite(candidate) },
                                onDismiss = { onDismissDiscoveredSite(candidate.domain) }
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
private fun DiscoveredSiteRow(
    candidate: DiscoveredSiteCandidate,
    isTr: Boolean,
    onAdd: () -> Unit,
    onDismiss: () -> Unit
) {
    val signalLabel = when (candidate.commentSignal) {
        "HTML_PARSED" -> if (isTr) "${candidate.parsedCommentCount} yorum test edildi" else "${candidate.parsedCommentCount} comments parsed"
        "DISQUS" -> "Disqus"
        "AJAX_COMMENTS" -> if (isTr) "AJAX yorum formu" else "AJAX comment form"
        "WORDPRESS" -> "WordPress"
        "CF_CHECK" -> "Cloudflare"
        else -> if (isTr) "Yorum yapısı belirsiz" else "No static comments"
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            1.dp,
            if (candidate.parsedCommentCount > 0) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("discovered_site_${candidate.domain}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = candidate.suggestedName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${candidate.domain} • ${candidate.searchPathTemplate}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (candidate.parsedCommentCount > 0) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                    ) {
                        Text(
                            text = signalLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = if (candidate.parsedCommentCount > 0) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = if (isTr) "Skor ${candidate.score}" else "Score ${candidate.score}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("dismiss_discovered_${candidate.domain}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = if (isTr) "Öneriyi kaldır" else "Dismiss suggestion",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            FilledTonalButton(
                onClick = onAdd,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("add_discovered_${candidate.domain}")
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (isTr) "Ekle" else "Add", maxLines = 1)
            }
        }
    }
}
