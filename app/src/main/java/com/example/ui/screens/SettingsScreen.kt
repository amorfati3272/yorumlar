package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddLink
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RemoveDone
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.DiscoverCatalogRegistry
import com.example.data.local.DiscoverProvider
import com.example.data.local.ScrapingTargetEntity
import com.example.data.local.SourceGroups
import com.example.data.local.ThemeMode
import com.example.data.local.UserPreferences
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppStrings
import com.example.ui.components.AddCustomSourceDialog
import com.example.ui.components.EditSourceDomainDialog
import com.example.ui.components.SourceTargetCard
import com.example.ui.components.requiresCloudflareVerification
import com.example.worker.NotificationHelper

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    targets: List<ScrapingTargetEntity>,
    commentCount: Int,
    isCheckingDomains: Boolean,
    preferences: UserPreferences,
    initialSection: String = "SOURCES",
    initialSectionNonce: Int = 0,
    onToggleTarget: (String, Boolean) -> Unit,
    onSetAllTargetsEnabled: (List<String>, Boolean) -> Unit,
    onCheckAllDomains: () -> Unit,
    onSolveCloudflare: (ScrapingTargetEntity) -> Unit,
    onAddCustomTarget: (name: String, domain: String, searchPath: String, sourceGroup: String) -> Unit,
    onUpdateTargetDomain: (id: String, newDomain: String) -> Unit,
    onDeleteTarget: (String) -> Unit,
    onToggleDiscoverCatalog: (String) -> Unit,
    onSetDiscoverCatalogs: (Set<String>) -> Unit,
    onSetNotificationsEnabled: (Boolean) -> Unit,
    onSetCheckIntervalHours: (Int) -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSaveApiKeys: (trakt: String, omdb: String) -> Unit,
    onSendTestNotification: () -> Unit,
    onClearFeed: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current

    var activeSection by rememberSaveable { mutableStateOf(initialSection) }
    var lastHandledNonce by rememberSaveable { mutableIntStateOf(initialSectionNonce) }
    LaunchedEffect(initialSection, initialSectionNonce) {
        if (initialSectionNonce != lastHandledNonce) {
            activeSection = initialSection
            lastHandledNonce = initialSectionNonce
        }
    }

    var sourceSearch by remember { mutableStateOf("") }
    var selectedGroup by remember { mutableStateOf("ALL") }
    var selectedCategory by remember { mutableStateOf("ALL") }
    var selectedProtection by remember { mutableStateOf("ALL") }
    var filterMenuExpanded by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingDomainTarget by remember { mutableStateOf<ScrapingTargetEntity?>(null) }
    var showClearFeedDialog by remember { mutableStateOf(false) }

    var traktInput by remember(preferences.traktClientId) { mutableStateOf(preferences.traktClientId) }
    var omdbInput by remember(preferences.omdbApiKey) { mutableStateOf(preferences.omdbApiKey) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onSetNotificationsEnabled(true)
            onSendTestNotification()
        } else {
            onSetNotificationsEnabled(false)
        }
    }

    val enabledCount = remember(targets) {
        targets.count { it.isEnabled && !it.requiresCloudflareVerification() }
    }
    val streamingCount = remember(targets) { targets.count { it.sourceGroup == SourceGroups.STREAMING } }
    val communityCount = remember(targets) { targets.count { it.sourceGroup == SourceGroups.COMMUNITY } }
    val customCount = remember(targets) { targets.count { it.sourceGroup == SourceGroups.CUSTOM } }
    val activeFilterCount = (if (selectedCategory != "ALL") 1 else 0) + (if (selectedProtection != "ALL") 1 else 0)

    val filteredTargets = remember(targets, sourceSearch, selectedGroup, selectedCategory, selectedProtection) {
        val q = sourceSearch.trim()
        targets.filter { t ->
            val searchOk = q.isBlank() ||
                t.name.contains(q, ignoreCase = true) ||
                t.activeDomain.contains(q, ignoreCase = true) ||
                t.categoriesCsv.contains(q, ignoreCase = true)
            val groupOk = selectedGroup == "ALL" || t.sourceGroup == selectedGroup
            val catOk = selectedCategory == "ALL" ||
                t.categoriesCsv.contains(selectedCategory, ignoreCase = true)
            val protOk = selectedProtection == "ALL" ||
                t.protectionType.equals(selectedProtection, ignoreCase = true) ||
                t.status.equals(selectedProtection, ignoreCase = true)
            searchOk && groupOk && catOk && protOk
        }
    }

    val readyFilteredTargets = remember(filteredTargets) {
        filteredTargets.filterNot { it.requiresCloudflareVerification() }
    }
    val allReadySelected = remember(readyFilteredTargets) {
        readyFilteredTargets.isNotEmpty() && readyFilteredTargets.all { it.isEnabled }
    }

    val groupedDisplay = remember(filteredTargets, selectedGroup) {
        if (selectedGroup == "ALL") {
            listOf(
                SourceGroups.STREAMING to filteredTargets.filter { it.sourceGroup == SourceGroups.STREAMING },
                SourceGroups.COMMUNITY to filteredTargets.filter { it.sourceGroup == SourceGroups.COMMUNITY },
                SourceGroups.CUSTOM to filteredTargets.filter { it.sourceGroup == SourceGroups.CUSTOM }
            ).filter { it.second.isNotEmpty() }
        } else {
            listOf(selectedGroup to filteredTargets)
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .testTag("settings_list"),
            contentPadding = PaddingValues(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Clean Header (language switch lives cleanly inside General Settings with unified styling)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Text(
                        text = strings.settingsTitle,
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "$enabledCount/${targets.size} ${strings.activeCountSuffix} • ${strings.settingsSubtitle}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Primary Unified Segmented Tabs: Siteler | Genel
            item {
                SettingsSegmentedBar(
                    options = listOf(
                        SegmentOption("SOURCES", "${strings.settingsTabSources} (${targets.size})", Icons.Outlined.Hub, "settings_tab_sources"),
                        SegmentOption("GENERAL", strings.settingsTabGeneral, Icons.Outlined.Tune, "settings_tab_general")
                    ),
                    selectedKey = activeSection,
                    onSelect = { activeSection = it },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            if (activeSection == "SOURCES") {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.settingsTabSources,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "$enabledCount/${targets.size} ${strings.activeCountSuffix}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                // Compact Search + Filter Popover Bar
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = sourceSearch,
                            onValueChange = { sourceSearch = it },
                            placeholder = {
                                Text(
                                    text = strings.searchSourcesHint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(19.dp))
                            },
                            trailingIcon = {
                                if (sourceSearch.isNotBlank()) {
                                    IconButton(onClick = { sourceSearch = "" }) {
                                        Icon(Icons.Outlined.Clear, contentDescription = strings.cancel, modifier = Modifier.size(18.dp))
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sources_search_input")
                        )

                        Box {
                            Surface(
                                onClick = { filterMenuExpanded = true },
                                shape = RoundedCornerShape(14.dp),
                                color = if (activeFilterCount > 0) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (activeFilterCount > 0) {
                                        MaterialTheme.colorScheme.secondary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    }
                                ),
                                modifier = Modifier
                                    .size(54.dp)
                                    .testTag("sources_filter_menu_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.FilterList,
                                        contentDescription = strings.filtersLabel,
                                        tint = if (activeFilterCount > 0) {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(21.dp)
                                    )
                                    if (activeFilterCount > 0) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(10.dp)
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.secondary)
                                        )
                                    }
                                }
                            }

                            DropdownMenu(
                                expanded = filterMenuExpanded,
                                onDismissRequest = { filterMenuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "${strings.protectionFilter}: ${strings.allProtections}",
                                            fontWeight = if (selectedProtection == "ALL") FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        selectedProtection = "ALL"
                                        selectedCategory = "ALL"
                                        filterMenuExpanded = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "Cloudflare",
                                            fontWeight = if (selectedProtection == "CLOUDFLARE") FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        selectedProtection = if (selectedProtection == "CLOUDFLARE") "ALL" else "CLOUDFLARE"
                                        filterMenuExpanded = false
                                    }
                                )
                                HorizontalDivider()
                                listOf("Global", "Dizi", "Film", "Topluluk", "Eleştiri").forEach { cat ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                cat,
                                                fontWeight = if (selectedCategory == cat) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        onClick = {
                                            selectedCategory = if (selectedCategory == cat) "ALL" else cat
                                            filterMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Group Filter Pills
                item {
                    val groups = listOf(
                        "ALL" to "${strings.groupAll} (${targets.size})",
                        SourceGroups.STREAMING to "${strings.groupStreaming} ($streamingCount)",
                        SourceGroups.COMMUNITY to "${strings.groupCommunity} ($communityCount)",
                        SourceGroups.CUSTOM to "${strings.groupCustom}${if (customCount > 0) " ($customCount)" else ""}"
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(groups) { (key, label) ->
                            val isSelected = selectedGroup == key
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedGroup = key },
                                label = {
                                    Text(
                                        text = label,
                                        maxLines = 1,
                                        softWrap = false,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSelected,
                                    borderColor = MaterialTheme.colorScheme.outlineVariant,
                                    selectedBorderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
                                ),
                                modifier = Modifier.testTag("source_group_chip_$key")
                            )
                        }
                    }
                }

                // Action Toolbar: Check Active Domains + Select All / Deselect All + Add Site
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = onCheckAllDomains,
                                enabled = !isCheckingDomains,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("check_domains_button")
                            ) {
                                if (isCheckingDomains) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(strings.checkingDomains, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                } else {
                                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = strings.checkDomainsShort,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = { showAddDialog = true },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                contentPadding = PaddingValues(horizontal = 14.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("add_custom_source_button")
                            ) {
                                Icon(Icons.Outlined.AddLink, contentDescription = strings.addCustomSource, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.addSiteShort, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        // Select All / Deselect All bar for currently filtered ready sources
                        Surface(
                            onClick = {
                                onSetAllTargetsEnabled(
                                    filteredTargets.map { it.id },
                                    !allReadySelected
                                )
                            },
                            enabled = readyFilteredTargets.isNotEmpty(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("sources_select_all_button")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (allReadySelected) Icons.Outlined.RemoveDone else Icons.Outlined.DoneAll,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (allReadySelected) strings.deselectAllSources else strings.selectAllSources,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Text(
                                    text = "${readyFilteredTargets.count { it.isEnabled }}/${readyFilteredTargets.size} ${strings.activeCountSuffix}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                groupedDisplay.forEach { (groupKey, groupTargets) ->
                    item(key = "header_$groupKey") {
                        val (sectionTitle, sectionSubtitle, accentColor) = when (groupKey) {
                            SourceGroups.COMMUNITY -> Triple(
                                strings.groupCommunity,
                                "Reddit, IMDb, Letterboxd, Beyazperde, 22 Dakika, Ekşi…",
                                MaterialTheme.colorScheme.secondary
                            )
                            SourceGroups.CUSTOM -> Triple(
                                strings.groupCustom,
                                "",
                                MaterialTheme.colorScheme.tertiary
                            )
                            else -> Triple(
                                strings.groupStreaming,
                                "YabancıDizi, HDFilmCehennemi, Dizibox, SezonlukDizi…",
                                MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sectionTitle,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = accentColor
                                )
                                if (sectionSubtitle.isNotBlank()) {
                                    Text(
                                        text = sectionSubtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Text(
                                text = "${groupTargets.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    items(groupTargets, key = { it.id }) { target ->
                        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                            SourceTargetCard(
                                target = target,
                                onToggle = { enabled -> onToggleTarget(target.id, enabled) },
                                onSolveCloudflare = { onSolveCloudflare(target) },
                                onEditDomain = { editingDomainTarget = target },
                                onDelete = if (target.isCustom) ({ onDeleteTarget(target.id) }) else null
                            )
                        }
                    }
                }
            } else {
                // === GENERAL SETTINGS & DISCOVER CATALOGS (Unified Visual Language) ===
                item {
                    Text(
                        text = strings.settingsTabGeneral,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    )
                }

                // 1. Discover Catalogs (Cinemeta & Nuvio multi-select)
                item {
                    val isTr = preferences.language == AppLanguage.TR
                    val allCatalogIds = remember { DiscoverCatalogRegistry.allOptions.map { it.id }.toSet() }
                    val allCatalogsSelected = preferences.enabledDiscoverCatalogs.containsAll(allCatalogIds)
                    val cinemetaOptions = remember {
                        DiscoverCatalogRegistry.allOptions.filter { it.provider == DiscoverProvider.CINEMETA }
                    }
                    val nuvioOptions = remember {
                        DiscoverCatalogRegistry.allOptions.filter { it.provider == DiscoverProvider.NUVIO }
                    }

                    SettingsSectionCard(
                        icon = Icons.Outlined.Explore,
                        iconTint = MaterialTheme.colorScheme.secondary,
                        title = strings.discoverCatalogsTitle,
                        subtitle = strings.discoverCatalogsDesc,
                        trailing = {
                            TextButton(
                                onClick = {
                                    if (allCatalogsSelected) {
                                        onSetDiscoverCatalogs(DiscoverCatalogRegistry.defaultEnabledIds)
                                    } else {
                                        onSetDiscoverCatalogs(allCatalogIds)
                                    }
                                },
                                modifier = Modifier.testTag("settings_discover_select_all")
                            ) {
                                Text(
                                    text = if (allCatalogsSelected) strings.deselectAllSources else strings.selectAllSources,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    ) {
                        Text(
                            text = "Cinemeta",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.secondary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            cinemetaOptions.forEach { option ->
                                val selected = option.id in preferences.enabledDiscoverCatalogs
                                CatalogMultiSelectPill(
                                    label = if (isTr) option.titleTr else option.titleEn,
                                    selected = selected,
                                    onClick = { onToggleDiscoverCatalog(option.id) },
                                    testTag = "catalog_chip_${option.id}"
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        Text(
                            text = "Nuvio",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            nuvioOptions.forEach { option ->
                                val selected = option.id in preferences.enabledDiscoverCatalogs
                                CatalogMultiSelectPill(
                                    label = if (isTr) option.titleTr else option.titleEn,
                                    selected = selected,
                                    onClick = { onToggleDiscoverCatalog(option.id) },
                                    testTag = "catalog_chip_${option.id}"
                                )
                            }
                        }
                    }
                }

                // 2. Language & Appearance (unified segmented controls!)
                item {
                    SettingsSectionCard(
                        icon = Icons.Outlined.Language,
                        iconTint = MaterialTheme.colorScheme.secondary,
                        title = strings.languageLabel,
                        subtitle = "${strings.themeModeLabel} • ${preferences.language.displayName}"
                    ) {
                        SettingsSegmentedBar(
                            options = listOf(
                                SegmentOption(AppLanguage.TR.code, "Türkçe", null, "lang_chip_tr"),
                                SegmentOption(AppLanguage.EN.code, "English", null, "lang_chip_en")
                            ),
                            selectedKey = preferences.language.code,
                            onSelect = { code ->
                                onSetLanguage(if (code == AppLanguage.EN.code) AppLanguage.EN else AppLanguage.TR)
                            }
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Palette,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = strings.themeModeLabel,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }

                        SettingsSegmentedBar(
                            options = listOf(
                                SegmentOption(ThemeMode.DARK.name, strings.themeDark, null, "theme_chip_dark"),
                                SegmentOption(ThemeMode.LIGHT.name, strings.themeLight, null, "theme_chip_light"),
                                SegmentOption(ThemeMode.SYSTEM.name, strings.themeSystem, null, "theme_chip_system")
                            ),
                            selectedKey = preferences.themeMode.name,
                            onSelect = { name ->
                                onSetThemeMode(runCatching { ThemeMode.valueOf(name) }.getOrDefault(ThemeMode.DARK))
                            }
                        )
                    }
                }

                // 3. Notifications & Check Interval (unified segmented control!)
                item {
                    SettingsSectionCard(
                        icon = Icons.Outlined.NotificationsActive,
                        iconTint = MaterialTheme.colorScheme.secondary,
                        title = strings.notificationsTitle,
                        subtitle = strings.notificationsDesc,
                        trailing = {
                            Switch(
                                checked = preferences.notificationsEnabled,
                                onCheckedChange = { wantEnable ->
                                    if (wantEnable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !NotificationHelper.hasNotificationPermission(context)
                                    ) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        onSetNotificationsEnabled(wantEnable)
                                    }
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MaterialTheme.colorScheme.onSecondary,
                                    checkedTrackColor = MaterialTheme.colorScheme.secondary
                                ),
                                modifier = Modifier.testTag("notifications_toggle_switch")
                            )
                        }
                    ) {
                        Text(
                            text = strings.checkIntervalLabel,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                        SettingsSegmentedBar(
                            options = listOf(
                                SegmentOption("1", strings.hours1, null, "interval_chip_1"),
                                SegmentOption("6", strings.hours6, null, "interval_chip_6"),
                                SegmentOption("12", strings.hours12, null, "interval_chip_12"),
                                SegmentOption("24", strings.hours24, null, "interval_chip_24")
                            ),
                            selectedKey = preferences.checkIntervalHours.toString(),
                            onSelect = { hoursStr -> hoursStr.toIntOrNull()?.let(onSetCheckIntervalHours) }
                        )

                        OutlinedButton(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !NotificationHelper.hasNotificationPermission(context)
                                ) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    onSendTestNotification()
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("test_notification_button")
                        ) {
                            Text(strings.testNotification, fontWeight = FontWeight.Medium)
                        }
                    }
                }

                // 4. Optional API Keys (Trakt / OMDb)
                item {
                    SettingsSectionCard(
                        icon = Icons.Outlined.Key,
                        iconTint = MaterialTheme.colorScheme.secondary,
                        title = strings.optionalKeysTitle,
                        subtitle = strings.optionalKeysDesc
                    ) {
                        OutlinedTextField(
                            value = traktInput,
                            onValueChange = { traktInput = it },
                            label = { Text(strings.traktClientIdHint) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = omdbInput,
                            onValueChange = { omdbInput = it },
                            label = { Text(strings.omdbKeyHint) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { onSaveApiKeys(traktInput, omdbInput) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text(strings.saveKeys, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // 5. Clear Feed / Data Management Card
                item {
                    SettingsSectionCard(
                        icon = Icons.Outlined.DeleteSweep,
                        iconTint = MaterialTheme.colorScheme.error,
                        borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.35f),
                        title = strings.clearFeedTitle,
                        subtitle = strings.clearFeedDesc,
                        trailing = {
                            Text(
                                text = "$commentCount ${strings.commentsFound}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    ) {
                        OutlinedButton(
                            onClick = { showClearFeedDialog = true },
                            enabled = commentCount > 0,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                1.dp,
                                if (commentCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_clear_feed_button")
                        ) {
                            Icon(Icons.Outlined.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${strings.clearFeedButton}${if (commentCount > 0) " ($commentCount)" else ""}",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddCustomSourceDialog(
            onConfirm = { name, domain, path, group ->
                onAddCustomTarget(name, domain, path, group)
                showAddDialog = false
            },
            onDismiss = { showAddDialog = false }
        )
    }

    editingDomainTarget?.let { targetToEdit ->
        EditSourceDomainDialog(
            target = targetToEdit,
            onConfirm = { newDomain ->
                onUpdateTargetDomain(targetToEdit.id, newDomain)
                editingDomainTarget = null
            },
            onDismiss = { editingDomainTarget = null }
        )
    }

    if (showClearFeedDialog) {
        AlertDialog(
            onDismissRequest = { showClearFeedDialog = false },
            title = { Text(strings.clearFeedConfirmTitle) },
            text = { Text(strings.clearFeedConfirmBody) },
            confirmButton = {
                Button(
                    onClick = {
                        onClearFeed()
                        showClearFeedDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("settings_clear_feed_confirm_button")
                ) {
                    Text(strings.clearFeedConfirmAction)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearFeedDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

private data class SegmentOption(
    val key: String,
    val label: String,
    val icon: ImageVector? = null,
    val testTag: String? = null
)

@Composable
private fun SettingsSegmentedBar(
    options: List<SegmentOption>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEach { option ->
                val isSelected = option.key == selectedKey
                Surface(
                    onClick = { onSelect(option.key) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .let { mod -> option.testTag?.let { mod.testTag(it) } ?: mod }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (option.icon != null) {
                            Icon(
                                imageVector = option.icon,
                                contentDescription = null,
                                tint = if (isSelected) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                        shape = RoundedCornerShape(12.dp),
                        color = iconTint.copy(alpha = 0.14f),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = iconTint,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (subtitle.isNotBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (trailing != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    trailing()
                }
            }
            content()
        }
    }
}

@Composable
private fun CatalogMultiSelectPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (selected) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1
            )
        }
    }
}
