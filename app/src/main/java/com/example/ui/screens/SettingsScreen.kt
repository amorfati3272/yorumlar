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
import com.example.ui.viewmodel.CloudSyncUiState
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
    onStartVerificationTasks: (List<ScrapingTargetEntity>) -> Unit,
    onAddCustomTarget: (name: String, domain: String, searchPath: String, sourceGroup: String) -> Unit,
    onUpdateTargetDomain: (id: String, newDomain: String) -> Unit,
    onDeleteTarget: (String) -> Unit,
    onToggleDiscoverCatalog: (String) -> Unit,
    onSetDiscoverCatalogs: (Set<String>) -> Unit,
    onSetNotificationsEnabled: (Boolean) -> Unit,
    onSetCheckIntervalHours: (Int) -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSaveApiKeys: (tmdb: String, tvdb: String, omdb: String, trakt: String) -> Unit,
    onSendTestNotification: () -> Unit,
    onClearFeed: () -> Unit,
    cloudSyncState: CloudSyncUiState = CloudSyncUiState(),
    onSignInWithGoogle: () -> Unit = {},
    onSignOutFromGoogle: () -> Unit = {},
    onSetCloudAutoSyncEnabled: (Boolean) -> Unit = {},
    onSyncSharedCommentsNow: () -> Unit = {},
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
    var selectedGroup by rememberSaveable { mutableStateOf(SourceGroups.STREAMING) }
    var selectedCategory by remember { mutableStateOf("ALL") }
    var selectedProtection by remember { mutableStateOf("ALL") }
    var filterMenuExpanded by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingDomainTarget by remember { mutableStateOf<ScrapingTargetEntity?>(null) }
    var showClearFeedDialog by remember { mutableStateOf(false) }

    var tmdbInput by remember(preferences.tmdbApiKey) { mutableStateOf(preferences.tmdbApiKey) }
    var tvdbInput by remember(preferences.tvdbApiKey) { mutableStateOf(preferences.tvdbApiKey) }
    var omdbInput by remember(preferences.omdbApiKey) { mutableStateOf(preferences.omdbApiKey) }
    var traktInput by remember(preferences.traktClientId) { mutableStateOf(preferences.traktClientId) }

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
        targets.count { it.isEnabled }
    }
    val pendingVerificationTargets = remember(targets) {
        targets.filter { it.isEnabled && it.requiresCloudflareVerification() }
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
        }.sortedWith(
            compareByDescending<ScrapingTargetEntity> { it.isEnabled && !it.requiresCloudflareVerification() }
                .thenByDescending { it.isEnabled }
                .thenBy { it.name.lowercase() }
        )
    }

    val allFilteredSelected = remember(filteredTargets) {
        filteredTargets.isNotEmpty() && filteredTargets.all { it.isEnabled }
    }

    val groupedDisplay = remember(filteredTargets, selectedGroup) {
        listOf(selectedGroup to filteredTargets)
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

                // Group Filter Pills: strictly Sites & Community (Custom shown only if user saved custom links)
                item {
                    val groups = buildList {
                        add(SourceGroups.STREAMING to "${strings.groupStreaming} ($streamingCount)")
                        add(SourceGroups.COMMUNITY to "${strings.groupCommunity} ($communityCount)")
                        if (customCount > 0) {
                            add(SourceGroups.CUSTOM to "${strings.groupCustom} ($customCount)")
                        }
                    }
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

                        // Select All / Deselect All bar for currently filtered sources
                        Surface(
                            onClick = {
                                onSetAllTargetsEnabled(
                                    filteredTargets.map { it.id },
                                    !allFilteredSelected
                                )
                            },
                            enabled = filteredTargets.isNotEmpty(),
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
                                        imageVector = if (allFilteredSelected) Icons.Outlined.RemoveDone else Icons.Outlined.DoneAll,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (allFilteredSelected) strings.deselectAllSources else strings.selectAllSources,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Text(
                                    text = "${filteredTargets.count { it.isEnabled }}/${filteredTargets.size} ${strings.activeCountSuffix}",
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
                settingsGeneralSection(
                    strings = strings,
                    preferences = preferences,
                    targets = targets,
                    pendingVerificationTargets = pendingVerificationTargets,
                    commentCount = commentCount,
                    tmdbInput = tmdbInput,
                    onTmdbInputChange = { tmdbInput = it },
                    tvdbInput = tvdbInput,
                    onTvdbInputChange = { tvdbInput = it },
                    omdbInput = omdbInput,
                    onOmdbInputChange = { omdbInput = it },
                    traktInput = traktInput,
                    onTraktInputChange = { traktInput = it },
                    onStartVerificationTasks = onStartVerificationTasks,
                    onToggleDiscoverCatalog = onToggleDiscoverCatalog,
                    onSetDiscoverCatalogs = onSetDiscoverCatalogs,
                    onSetLanguage = onSetLanguage,
                    onSetThemeMode = onSetThemeMode,
                    onSetNotificationsEnabled = onSetNotificationsEnabled,
                    onSetCheckIntervalHours = onSetCheckIntervalHours,
                    onSendTestNotification = onSendTestNotification,
                    onRequestNotificationPermission = {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    },
                    onSaveApiKeys = onSaveApiKeys,
                    onOpenClearFeedDialog = { showClearFeedDialog = true },
                    cloudSyncState = cloudSyncState,
                    onSignInWithGoogle = onSignInWithGoogle,
                    onSignOutFromGoogle = onSignOutFromGoogle,
                    onSetCloudAutoSyncEnabled = onSetCloudAutoSyncEnabled,
                    onSyncSharedCommentsNow = onSyncSharedCommentsNow
                )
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

