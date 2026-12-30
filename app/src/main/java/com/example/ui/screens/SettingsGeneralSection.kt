package com.example.ui.screens

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.DiscoverCatalogRegistry
import com.example.data.local.DiscoverProvider
import com.example.data.local.ScrapingTargetEntity
import com.example.data.local.ThemeMode
import com.example.data.local.UserPreferences
import com.example.i18n.AppLanguage
import com.example.i18n.AppStrings
import com.example.ui.viewmodel.CloudSyncUiState
import com.example.worker.NotificationHelper

@OptIn(ExperimentalLayoutApi::class)
internal fun LazyListScope.settingsGeneralSection(
    strings: AppStrings,
    preferences: UserPreferences,
    targets: List<ScrapingTargetEntity>,
    pendingVerificationTargets: List<ScrapingTargetEntity>,
    commentCount: Int,
    tmdbInput: String,
    onTmdbInputChange: (String) -> Unit,
    tvdbInput: String,
    onTvdbInputChange: (String) -> Unit,
    omdbInput: String,
    onOmdbInputChange: (String) -> Unit,
    traktInput: String,
    onTraktInputChange: (String) -> Unit,
    onStartVerificationTasks: (List<ScrapingTargetEntity>) -> Unit,
    onToggleDiscoverCatalog: (String) -> Unit,
    onSetDiscoverCatalogs: (Set<String>) -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetHeaderTitleOnRight: (Boolean) -> Unit = {},
    onSetNotificationsEnabled: (Boolean) -> Unit,
    onSetCheckIntervalHours: (Int) -> Unit,
    onSendTestNotification: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onSaveApiKeys: (tmdb: String, tvdb: String, omdb: String, trakt: String) -> Unit,
    onOpenClearFeedDialog: () -> Unit,
    cloudSyncState: CloudSyncUiState = CloudSyncUiState(),
    onSignInWithGoogle: () -> Unit = {},
    onSignOutFromGoogle: () -> Unit = {},
    onSetCloudAutoSyncEnabled: (Boolean) -> Unit = {},
    onSyncSharedCommentsNow: () -> Unit = {}
) {
    // === GENERAL SETTINGS & DISCOVER CATALOGS (Unified Visual Language) ===
    // 0a. Verification Tasks Queue Card (kept at top of General settings)
    item(key = "verification_tasks_card") {
        val hasPending = pendingVerificationTargets.isNotEmpty()
        val previewNames = remember(pendingVerificationTargets) {
            pendingVerificationTargets.take(4).joinToString(", ") { it.name } +
                if (pendingVerificationTargets.size > 4) "…" else ""
        }
        SettingsSectionCard(
            icon = Icons.Outlined.Shield,
            iconTint = if (hasPending) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
            borderColor = if (hasPending) {
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
            title = strings.verificationTasksTitle,
            subtitle = if (hasPending) {
                "${pendingVerificationTargets.size} ${strings.cfPendingCountSuffix} • $previewNames"
            } else {
                strings.verificationTasksAllDone
            },
            modifier = Modifier.testTag("settings_verification_tasks_card")
        ) {
            Text(
                text = strings.verificationTasksDesc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = {
                    val queueTargets = if (hasPending) {
                        pendingVerificationTargets
                    } else {
                        targets.filter { it.isEnabled }
                    }
                    onStartVerificationTasks(queueTargets)
                },
                enabled = targets.any { it.isEnabled },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (hasPending) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    contentColor = if (hasPending) {
                        MaterialTheme.colorScheme.onSecondary
                    } else {
                        MaterialTheme.colorScheme.onPrimary
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("settings_start_verification_tasks_btn")
            ) {
                Icon(
                    imageVector = Icons.Outlined.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (hasPending) {
                        "${strings.verificationTasksStart} (${pendingVerificationTargets.size})"
                    } else {
                        "${strings.verificationTasksReverifyAll} (${targets.count { it.isEnabled }})"
                    },
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    // 0b. Live Shared Comment Database (Firestore + Google Sign-In)
    item(key = "cloud_sync_card") {
        SettingsSectionCard(
            icon = Icons.Outlined.CloudSync,
            iconTint = if (cloudSyncState.isSignedIn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
            borderColor = if (cloudSyncState.isSignedIn) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
            title = strings.cloudSyncTitle,
            subtitle = strings.cloudSyncSubtitle,
            trailing = if (cloudSyncState.isSignedIn) {
                {
                    Text(
                        text = "${cloudSyncState.sharedCount} ${strings.sharedCountFormat}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            } else null,
            modifier = Modifier.testTag("settings_cloud_sync_card")
        ) {
            if (!cloudSyncState.isSignedIn) {
                Text(
                    text = strings.signInRequiredDesc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onSignInWithGoogle,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("google_sign_in_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AccountCircle,
                        contentDescription = strings.signInWithGoogle,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.signInWithGoogle,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${strings.cloudSignedInAs} ${cloudSyncState.userDisplayName}",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onSignOutFromGoogle,
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .testTag("google_sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Logout,
                            contentDescription = strings.signOutLabel,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = strings.signOutLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    androidx.compose.foundation.layout.Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = strings.autoShareLabel,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = strings.autoShareDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = preferences.cloudAutoSyncEnabled,
                        onCheckedChange = onSetCloudAutoSyncEnabled,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.testTag("cloud_auto_share_switch")
                    )
                }

                Button(
                    onClick = onSyncSharedCommentsNow,
                    enabled = !cloudSyncState.isSyncing,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("cloud_sync_now_btn")
                ) {
                    if (cloudSyncState.isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onSecondary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.cloudSyncingLabel, fontWeight = FontWeight.SemiBold)
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.CloudSync,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strings.syncNowLabel,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            cloudSyncState.lastError?.takeIf { it.isNotBlank() }?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    // 1. Discover Catalogs (Active selections at the top + Cinemeta default, Trakt, Letterboxd, Nuvio)
    item {
        val isTr = preferences.language == AppLanguage.TR
        val allCatalogIds = remember { DiscoverCatalogRegistry.allOptions.map { it.id }.toSet() }
        val allCatalogsSelected = preferences.enabledDiscoverCatalogs.containsAll(allCatalogIds)
        val activeCatalogOptions = remember(preferences.enabledDiscoverCatalogs) {
            DiscoverCatalogRegistry.allOptions.filter { it.id in preferences.enabledDiscoverCatalogs }
        }
        val providerGroups = remember(preferences.enabledDiscoverCatalogs) {
            listOf(
                DiscoverProvider.CINEMETA,
                DiscoverProvider.TRAKT,
                DiscoverProvider.LETTERBOXD,
                DiscoverProvider.NUVIO
            ).map { provider ->
                val options = DiscoverCatalogRegistry.allOptions
                    .filter { it.provider == provider }
                    .sortedByDescending { it.id in preferences.enabledDiscoverCatalogs }
                provider to options
            }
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
            if (activeCatalogOptions.isNotEmpty()) {
                Text(
                    text = "${strings.activeSelectionsLabel} (${activeCatalogOptions.size})",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("settings_active_catalogs_header")
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    activeCatalogOptions.forEach { option ->
                        CatalogMultiSelectPill(
                            label = if (isTr) option.titleTr else option.titleEn,
                            selected = true,
                            onClick = { onToggleDiscoverCatalog(option.id) },
                            testTag = "active_catalog_chip_${option.id}"
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            }

            providerGroups.forEachIndexed { index, (provider, options) ->
                if (index > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                }
                Text(
                    text = provider.label,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = if (provider == DiscoverProvider.TRAKT || provider == DiscoverProvider.LETTERBOXD) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    options.forEach { option ->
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
    }

    // 2. Language & Appearance (unified segmented controls)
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

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            val isTr = preferences.language == AppLanguage.TR
            Text(
                text = if (isTr) "Başlık Hizalama" else "Header Alignment",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
            )
            Text(
                text = if (isTr) {
                    "Sağda: küçük alt başlık solda, ana başlık sağda. Solda: ana başlık solda, alt başlık sağda."
                } else {
                    "Right: subtitle left, main title right. Left: main title left, subtitle right."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SettingsSegmentedBar(
                options = listOf(
                    SegmentOption("RIGHT", if (isTr) "Sağda" else "Right", null, "header_align_right_chip"),
                    SegmentOption("LEFT", if (isTr) "Solda" else "Left", null, "header_align_left_chip")
                ),
                selectedKey = if (preferences.headerTitleOnRight) "RIGHT" else "LEFT",
                onSelect = { key -> onSetHeaderTitleOnRight(key == "RIGHT") }
            )
        }
    }

    // 3. Notifications & Check Interval
    item {
        val context = LocalContext.current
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
                            onRequestNotificationPermission()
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
                        onRequestNotificationPermission()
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

    // 4. Optional Metadata API Keys (TMDB / TheTVDB / OMDb / Trakt)
    item {
        SettingsSectionCard(
            icon = Icons.Outlined.Key,
            iconTint = MaterialTheme.colorScheme.secondary,
            title = strings.optionalKeysTitle,
            subtitle = strings.optionalKeysDesc
        ) {
            Text(
                text = strings.keylessMetadataNote,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )

            MetadataKeyTextField(
                providerName = "TMDB",
                isConfigured = preferences.tmdbApiKey.isNotBlank(),
                value = tmdbInput,
                onValueChange = onTmdbInputChange,
                hint = strings.tmdbKeyHint,
                testTag = "settings_key_tmdb"
            )
            MetadataKeyTextField(
                providerName = "TheTVDB",
                isConfigured = preferences.tvdbApiKey.isNotBlank(),
                value = tvdbInput,
                onValueChange = onTvdbInputChange,
                hint = strings.tvdbKeyHint,
                testTag = "settings_key_tvdb"
            )
            MetadataKeyTextField(
                providerName = "OMDb",
                isConfigured = preferences.omdbApiKey.isNotBlank(),
                value = omdbInput,
                onValueChange = onOmdbInputChange,
                hint = strings.omdbKeyHint,
                testTag = "settings_key_omdb"
            )
            MetadataKeyTextField(
                providerName = "Trakt",
                isConfigured = preferences.traktClientId.isNotBlank(),
                value = traktInput,
                onValueChange = onTraktInputChange,
                hint = strings.traktClientIdHint,
                testTag = "settings_key_trakt"
            )

            Button(
                onClick = { onSaveApiKeys(tmdbInput, tvdbInput, omdbInput, traktInput) },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("settings_save_keys_btn")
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
                onClick = onOpenClearFeedDialog,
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
