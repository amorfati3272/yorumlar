package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddLink
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RemoveDone
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ScrapingTargetEntity
import com.example.data.local.SourceGroups
import com.example.data.local.ThemeMode
import com.example.data.local.UserPreferences
import com.example.data.network.DiscoveredSiteCandidate
import com.example.data.network.DiscoveryScope
import com.example.data.network.DiscoveryUiState
import com.example.data.network.SiteRegistryUiState
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppStrings
import com.example.ui.components.AddCustomSourceDialog
import com.example.ui.components.EditSourceDomainDialog
import com.example.ui.components.EditorialChip
import com.example.ui.components.EditorialChipTone
import com.example.ui.components.EditorialCycleTitle
import com.example.ui.components.EditorialStickyHeaderBar
import com.example.ui.components.EditorialTabBackdrop
import com.example.ui.components.SourceTargetCard
import com.example.ui.components.requiresCloudflareVerification
import com.example.ui.viewmodel.CloudSyncUiState

@Composable
fun SettingsScreen(
    targets: List<ScrapingTargetEntity>,
    commentCount: Int,
    isCheckingDomains: Boolean,
    preferences: UserPreferences,
    initialSection: String = "GENERAL",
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
    discoveryState: DiscoveryUiState = DiscoveryUiState(),
    onDiscoverNewSites: (DiscoveryScope, String) -> Unit = { _, _ -> },
    onAddDiscoveredSite: (DiscoveredSiteCandidate) -> Unit = {},
    onDismissDiscoveredSite: (String) -> Unit = {},
    siteRegistryState: SiteRegistryUiState = SiteRegistryUiState(),
    onSyncSiteConfigsFromGitHub: () -> Unit = {},
    onSyncSiteConfigsFromFirestore: () -> Unit = {},
    onSetHeaderTitleOnRight: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current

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
    var sourceToolsExpanded by rememberSaveable { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingDomainTarget by remember { mutableStateOf<ScrapingTargetEntity?>(null) }
    var showClearFeedDialog by remember { mutableStateOf(false) }

    LaunchedEffect(discoveryState.isScanning, discoveryState.candidates.size) {
        if (discoveryState.isScanning || discoveryState.candidates.isNotEmpty()) {
            sourceToolsExpanded = true
        }
    }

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

    val enabledCount = remember(targets) { targets.count { it.isEnabled } }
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

    val listState = rememberLazyListState()
    val isTr = strings.navDiscover == "Keşfet"
    val alignRight = preferences.headerTitleOnRight
    val (settingsMod, settingsMain) = if (activeSection == "GENERAL") {
        if (isTr) "Genel" to "Ayarlar" else "General" to "Settings"
    } else {
        if (isTr) {
            "Kaynak" to (if (alignRight) "Ayarları" else "Ayarlar")
        } else {
            (if (alignRight) "Source" else "Sources") to "Settings"
        }
    }
    val onCycleSection: () -> Unit = {
        activeSection = if (activeSection == "GENERAL") "SOURCES" else "GENERAL"
    }

    EditorialTabBackdrop(modifier = modifier) {
        Box(
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxSize()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("settings_list"),
                contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Masthead
                item(key = "settings_masthead") {
                    EditorialCycleTitle(
                        modifierText = settingsMod,
                        mainTitle = settingsMain,
                        alignRight = alignRight,
                        cycleCount = 2,
                        activeCycleIndex = if (activeSection == "GENERAL") 0 else 1,
                        cycleKey = activeSection,
                        switchContentDescription = if (isTr) "Ayar bölümünü değiştir" else "Switch settings section",
                        onClick = onCycleSection,
                        titleTestTag = "settings_title_cycle_btn",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    )
                }

                // Clear, borderless section switcher so General & Sources are always 1 tap away
                item(key = "settings_section_switcher") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item(key = "section_general") {
                            EditorialChip(
                                label = if (isTr) "Genel & Katalog" else "General & Catalog",
                                selected = activeSection == "GENERAL",
                                onClick = { activeSection = "GENERAL" },
                                modifier = Modifier.testTag("settings_tab_general")
                            )
                        }
                        item(key = "section_sources") {
                            EditorialChip(
                                label = if (isTr) {
                                    "Kaynaklar ($enabledCount/${targets.size})"
                                } else {
                                    "Sources ($enabledCount/${targets.size})"
                                },
                                selected = activeSection == "SOURCES",
                                onClick = { activeSection = "SOURCES" },
                                tone = EditorialChipTone.SECONDARY,
                                modifier = Modifier.testTag("settings_tab_sources")
                            )
                        }
                    }
                }

                if (activeSection == "GENERAL") {
                    settingsGeneralSection(
                        strings = strings,
                        preferences = preferences,
                        commentCount = commentCount,
                        tmdbInput = tmdbInput,
                        onTmdbInputChange = { tmdbInput = it },
                        tvdbInput = tvdbInput,
                        onTvdbInputChange = { tvdbInput = it },
                        omdbInput = omdbInput,
                        onOmdbInputChange = { omdbInput = it },
                        traktInput = traktInput,
                        onTraktInputChange = { traktInput = it },
                        onToggleDiscoverCatalog = onToggleDiscoverCatalog,
                        onSetDiscoverCatalogs = onSetDiscoverCatalogs,
                        onSetLanguage = onSetLanguage,
                        onSetThemeMode = onSetThemeMode,
                        onSetHeaderTitleOnRight = onSetHeaderTitleOnRight,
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
                } else {
                    // Compact Search + Filter + Add Site in one clean row
                    item(key = "sources_search_bar") {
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
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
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
                                    modifier = Modifier
                                        .size(52.dp)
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

                            Surface(
                                onClick = { showAddDialog = true },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier
                                    .size(52.dp)
                                    .testTag("add_custom_source_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.AddLink,
                                        contentDescription = strings.addCustomSource,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Group chips + Select All toggle in one crisp horizontal row
                    item(key = "sources_group_strip") {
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
                            items(groups, key = { it.first }) { (key, label) ->
                                EditorialChip(
                                    label = label,
                                    selected = selectedGroup == key,
                                    onClick = { selectedGroup = key },
                                    compact = true,
                                    modifier = Modifier.testTag("source_group_chip_$key")
                                )
                            }
                            if (filteredTargets.isNotEmpty()) {
                                item(key = "sources_select_all_chip") {
                                    EditorialChip(
                                        label = if (allFilteredSelected) strings.deselectAllSources else strings.selectAllSources,
                                        selected = allFilteredSelected,
                                        onClick = {
                                            onSetAllTargetsEnabled(
                                                filteredTargets.map { it.id },
                                                !allFilteredSelected
                                            )
                                        },
                                        leadingIcon = if (allFilteredSelected) Icons.Outlined.RemoveDone else Icons.Outlined.DoneAll,
                                        tone = EditorialChipTone.TERTIARY,
                                        compact = true,
                                        modifier = Modifier.testTag("sources_select_all_button")
                                    )
                                }
                            }
                        }
                    }

                    // Slim contextual Cloudflare Verification strip (only appears when action is needed)
                    if (pendingVerificationTargets.isNotEmpty()) {
                        item(key = "sources_cf_verify_banner") {
                            Surface(
                                onClick = { onStartVerificationTasks(pendingVerificationTargets) },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .testTag("settings_start_verification_tasks_btn")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Shield,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                            Text(
                                                text = "${pendingVerificationTargets.size} ${strings.cfPendingCountSuffix}",
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                            Text(
                                                text = pendingVerificationTargets.take(3).joinToString(", ") { it.name },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    SettingsStatusPill(
                                        text = if (isTr) "Doğrula" else "Verify",
                                        containerColor = MaterialTheme.colorScheme.secondary,
                                        contentColor = MaterialTheme.colorScheme.onSecondary
                                    )
                                }
                            }
                        }
                    }

                    // Collapsible Source Tools drawer (keeps the source list clean and immediately visible!)
                    item(key = "sources_tools_drawer") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                SettingsActionRow(
                                    icon = Icons.Outlined.Build,
                                    iconTint = MaterialTheme.colorScheme.primary,
                                    title = if (isTr) "Kaynak Araçları" else "Source Tools",
                                    subtitle = if (isTr) {
                                        "Alan adı testi, kuralları eşitle, yeni site keşfet"
                                    } else {
                                        "Check domains, sync rules, discover new sites"
                                    },
                                    onClick = { sourceToolsExpanded = !sourceToolsExpanded },
                                    modifier = Modifier.testTag("sources_tools_toggle"),
                                    trailing = {
                                        Icon(
                                            imageVector = if (sourceToolsExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                )

                                AnimatedVisibility(
                                    visible = sourceToolsExpanded,
                                    enter = fadeIn() + expandVertically(),
                                    exit = fadeOut() + shrinkVertically()
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        SettingsHairlineDivider()

                                        // Check Domains Row
                                        SettingsActionRow(
                                            icon = Icons.Outlined.Refresh,
                                            iconTint = MaterialTheme.colorScheme.secondary,
                                            title = strings.checkDomainsShort,
                                            subtitle = if (isCheckingDomains) {
                                                strings.checkingDomains
                                            } else {
                                                if (isTr) "Aktif sitelerin erişilebilirliğini test et" else "Test reachability of active domains"
                                            },
                                            onClick = if (!isCheckingDomains) onCheckAllDomains else null,
                                            modifier = Modifier.testTag("check_domains_button"),
                                            trailing = {
                                                if (isCheckingDomains) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(18.dp),
                                                        strokeWidth = 2.dp,
                                                        color = MaterialTheme.colorScheme.secondary
                                                    )
                                                } else {
                                                    SettingsStatusPill(
                                                        text = if (isTr) "Test Et" else "Check",
                                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                                    )
                                                }
                                            }
                                        )

                                        SettingsHairlineDivider()

                                        // Re-verify all enabled Cloudflare sources
                                        SettingsActionRow(
                                            icon = Icons.Outlined.PlayArrow,
                                            iconTint = MaterialTheme.colorScheme.primary,
                                            title = strings.verificationTasksTitle,
                                            subtitle = if (pendingVerificationTargets.isNotEmpty()) {
                                                "${pendingVerificationTargets.size} ${strings.cfPendingCountSuffix}"
                                            } else {
                                                strings.verificationTasksAllDone
                                            },
                                            onClick = {
                                                val queueTargets = pendingVerificationTargets.ifEmpty {
                                                    targets.filter { it.isEnabled }
                                                }
                                                if (queueTargets.isNotEmpty()) {
                                                    onStartVerificationTasks(queueTargets)
                                                }
                                            },
                                            modifier = Modifier.testTag("settings_verification_tasks_card"),
                                            trailing = {
                                                SettingsStatusPill(
                                                    text = "${targets.count { it.isEnabled }}",
                                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        )

                                        SettingsHairlineDivider()

                                        // Declarative Site Rules Sync
                                        SiteRulesInlineSection(
                                            siteRegistryState = siteRegistryState,
                                            isSignedIn = cloudSyncState.isSignedIn,
                                            onSyncGitHub = onSyncSiteConfigsFromGitHub,
                                            onSyncFirestore = onSyncSiteConfigsFromFirestore
                                        )

                                        SettingsHairlineDivider()

                                        // Discover New Sites
                                        SettingsDiscoveryInlineSection(
                                            discoveryState = discoveryState,
                                            language = preferences.language,
                                            onDiscoverSites = onDiscoverNewSites,
                                            onAddDiscoveredSite = onAddDiscoveredSite,
                                            onDismissDiscoveredSite = onDismissDiscoveredSite
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Active Sources List
                    items(filteredTargets, key = { it.id }) { target ->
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
