package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AddLink
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.ScrapingTargetEntity
import com.example.i18n.LocalAppStrings
import com.example.ui.theme.StatusActive
import com.example.ui.theme.StatusCloudflare
import com.example.ui.theme.StatusOffline
import com.example.ui.theme.StatusRedirected
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SourcesScreen(
    targets: List<ScrapingTargetEntity>,
    isCheckingDomains: Boolean,
    onToggleTarget: (String, Boolean) -> Unit,
    onCheckAllDomains: () -> Unit,
    onSolveCloudflare: (ScrapingTargetEntity) -> Unit,
    onAddCustomTarget: (name: String, domain: String, searchPath: String, category: String) -> Unit,
    onDeleteTarget: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    var selectedCategory by remember { mutableStateOf("ALL") }
    var selectedProtection by remember { mutableStateOf("ALL") }
    var categoryMenuExpanded by remember { mutableStateOf(false) }
    var protectionMenuExpanded by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }

    val filteredTargets = remember(targets, selectedCategory, selectedProtection) {
        targets.filter { t ->
            val catOk = selectedCategory == "ALL" ||
                t.categoriesCsv.contains(selectedCategory, ignoreCase = true)
            val protOk = selectedProtection == "ALL" ||
                t.protectionType.equals(selectedProtection, ignoreCase = true) ||
                t.status.equals(selectedProtection, ignoreCase = true)
            catOk && protOk
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = strings.sourcesTitle,
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = strings.sourcesSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Filter bar matching screenshot top bar: Kategori ▾ | Koruma ▾
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box {
                        FilterChip(
                            selected = selectedCategory != "ALL",
                            onClick = { categoryMenuExpanded = true },
                            leadingIcon = {
                                Icon(
                                    Icons.Outlined.Category,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    if (selectedCategory == "ALL") strings.categoryFilter else selectedCategory
                                )
                            },
                            modifier = Modifier.testTag("sources_category_filter")
                        )
                        DropdownMenu(
                            expanded = categoryMenuExpanded,
                            onDismissRequest = { categoryMenuExpanded = false }
                        ) {
                            listOf("ALL" to strings.allCategories, "Dizi" to "Dizi", "Film" to "Film", "Yabancı" to "Yabancı", "Özel" to "Özel")
                                .forEach { (key, label) ->
                                    DropdownMenuItem(
                                        text = { Text(label) },
                                        onClick = {
                                            selectedCategory = key
                                            categoryMenuExpanded = false
                                        }
                                    )
                                }
                        }
                    }

                    Box {
                        FilterChip(
                            selected = selectedProtection != "ALL",
                            onClick = { protectionMenuExpanded = true },
                            leadingIcon = {
                                Icon(
                                    Icons.Outlined.Shield,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    if (selectedProtection == "ALL") strings.protectionFilter else selectedProtection
                                )
                            },
                            modifier = Modifier.testTag("sources_protection_filter")
                        )
                        DropdownMenu(
                            expanded = protectionMenuExpanded,
                            onDismissRequest = { protectionMenuExpanded = false }
                        ) {
                            listOf("ALL" to strings.allProtections, "CLOUDFLARE" to "Cloudflare", "NONE" to strings.statusActive)
                                .forEach { (key, label) ->
                                    DropdownMenuItem(
                                        text = { Text(label) },
                                        onClick = {
                                            selectedProtection = key
                                            protectionMenuExpanded = false
                                        }
                                    )
                                }
                        }
                    }
                }
            }

            // Action row: Check Active Domains + Add Custom Site
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onCheckAllDomains,
                        enabled = !isCheckingDomains,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("check_domains_button")
                    ) {
                        if (isCheckingDomains) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.checkingDomains)
                        } else {
                            Icon(
                                Icons.Outlined.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.checkDomainsNow)
                        }
                    }

                    OutlinedButton(
                        onClick = { showAddDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("add_custom_source_button")
                    ) {
                        Icon(
                            Icons.Outlined.AddLink,
                            contentDescription = strings.addCustomSource,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.addCustomSource)
                    }
                }
            }

            items(filteredTargets, key = { it.id }) { target ->
                SourceTargetCard(
                    target = target,
                    onToggle = { enabled -> onToggleTarget(target.id, enabled) },
                    onSolveCloudflare = { onSolveCloudflare(target) },
                    onDelete = if (target.isCustom) ({ onDeleteTarget(target.id) }) else null
                )
            }
        }
    }

    if (showAddDialog) {
        AddCustomSourceDialog(
            onConfirm = { name, domain, path ->
                onAddCustomTarget(name, domain, path, "Özel")
                showAddDialog = false
            },
            onDismiss = { showAddDialog = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SourceTargetCard(
    target: ScrapingTargetEntity,
    onToggle: (Boolean) -> Unit,
    onSolveCloudflare: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val strings = LocalAppStrings.current
    val (statusLabel, statusColor) = when (target.status) {
        "ACTIVE" -> strings.statusActive to StatusActive
        "REDIRECTED" -> strings.statusRedirected to StatusRedirected
        "CLOUDFLARE" -> strings.statusCloudflare to StatusCloudflare
        "OFFLINE" -> strings.statusOffline to StatusOffline
        else -> (if (target.protectionType == "CLOUDFLARE") strings.statusCloudflare else "—") to
            MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("source_card_${target.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = target.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = target.activeDomain,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                        if (target.latencyMs > 0L) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${target.latencyMs}${strings.latencyMs}",
                                style = MaterialTheme.typography.labelSmall,
                                color = statusColor
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onDelete != null) {
                        IconButton(onClick = onDelete) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = strings.delete,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Switch(
                        checked = target.isEnabled,
                        onCheckedChange = onToggle,
                        modifier = Modifier.testTag("source_switch_${target.id}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                target.categoriesCsv.split(",")
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .forEach { cat ->
                        PillChip(
                            text = cat,
                            bg = MaterialTheme.colorScheme.surfaceContainerHigh,
                            fg = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                PillChip(
                    text = statusLabel,
                    bg = statusColor.copy(alpha = 0.16f),
                    fg = statusColor
                )

                if (target.hasValidCfCookie) {
                    PillChip(
                        text = strings.clearedBadge,
                        bg = StatusActive.copy(alpha = 0.18f),
                        fg = StatusActive
                    )
                }
            }

            if (target.protectionType == "CLOUDFLARE" || target.status == "CLOUDFLARE") {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val lastChecked = if (target.lastCheckedAt > 0L) {
                        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
                        "${strings.lastCheckedPrefix} ${fmt.format(Date(target.lastCheckedAt))}"
                    } else ""
                    Text(
                        text = lastChecked,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(
                        onClick = onSolveCloudflare,
                        modifier = Modifier.testTag("solve_cf_btn_${target.id}")
                    ) {
                        Text(strings.solveCloudflare)
                    }
                }
            }
        }
    }
}

@Composable
private fun PillChip(text: String, bg: Color, fg: Color) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bg
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun AddCustomSourceDialog(
    onConfirm: (name: String, domain: String, path: String) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    var name by remember { mutableStateOf("") }
    var domain by remember { mutableStateOf("") }
    var searchPath by remember { mutableStateOf("/?s={query}") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.addCustomSource) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Site Adı / Name") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = domain,
                    onValueChange = { domain = it },
                    label = { Text("Domain (ör. yabancidizi.news)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = searchPath,
                    onValueChange = { searchPath = it },
                    label = { Text("Arama Yolu (/?s={query})") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, domain, searchPath) },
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
