package com.example.ui.screens

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.DiscoverCatalogRegistry
import com.example.data.local.ThemeMode
import com.example.data.local.UserPreferences
import com.example.i18n.AppLanguage
import com.example.i18n.AppStrings
import com.example.ui.viewmodel.CloudSyncUiState
import com.example.worker.NotificationHelper

internal fun LazyListScope.settingsGeneralSection(
    strings: AppStrings,
    preferences: UserPreferences,
    commentCount: Int,
    tmdbInput: String,
    onTmdbInputChange: (String) -> Unit,
    tvdbInput: String,
    onTvdbInputChange: (String) -> Unit,
    omdbInput: String,
    onOmdbInputChange: (String) -> Unit,
    traktInput: String,
    onTraktInputChange: (String) -> Unit,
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
    val isTr = preferences.language == AppLanguage.TR
    val hasTmdbKey = preferences.tmdbApiKey.isNotBlank()

    // 1. APPEARANCE & LANGUAGE (clean single grouped sheet)
    item(key = "settings_appearance_group") {
        SettingsGroupCard(
            eyebrow = if (isTr) "Görünüm" else "Appearance"
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = strings.languageLabel,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
            }

            SettingsHairlineDivider()

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = strings.themeModeLabel,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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

            SettingsHairlineDivider()

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (isTr) "Başlık Hizalama" else "Header Alignment",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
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
    }

    // 2. UNIFIED DISCOVER CATALOG (TMDB primary + Cinemeta/TVMaze automatic keyless fallback)
    item(key = "settings_catalog_group") {
        val activeCount = DiscoverCatalogRegistry.allOptions.count { it.id in preferences.enabledDiscoverCatalogs }
        val isDefaultSelection = preferences.enabledDiscoverCatalogs == DiscoverCatalogRegistry.defaultEnabledIds

        SettingsGroupCard(
            eyebrow = if (isTr) "Keşfet Kataloğu" else "Discover Catalog",
            trailingHeader = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SettingsStatusPill(
                        text = if (hasTmdbKey) "TMDB + TVMaze" else "Cinemeta + TVMaze",
                        containerColor = if (hasTmdbKey) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        contentColor = if (hasTmdbKey) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        }
                    )
                    if (!isDefaultSelection) {
                        TextButton(
                            onClick = { onSetDiscoverCatalogs(DiscoverCatalogRegistry.defaultEnabledIds) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.testTag("settings_discover_reset_btn")
                        ) {
                            Text(
                                text = if (isTr) "Sıfırla" else "Reset",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }
        ) {
            DiscoverCatalogRegistry.allOptions.forEachIndexed { index, option ->
                if (index > 0) SettingsHairlineDivider()
                val enabled = option.id in preferences.enabledDiscoverCatalogs
                val canDisable = !enabled || activeCount > 1

                SettingsActionRow(
                    title = if (isTr) option.titleTr else option.titleEn,
                    subtitle = if (isTr) option.subtitleTr else option.subtitleEn,
                    onClick = {
                        if (canDisable) onToggleDiscoverCatalog(option.id)
                    },
                    modifier = Modifier.testTag("catalog_row_${option.id}"),
                    trailing = {
                        Switch(
                            checked = enabled,
                            onCheckedChange = {
                                if (canDisable) onToggleDiscoverCatalog(option.id)
                            },
                            enabled = canDisable,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onSecondary,
                                checkedTrackColor = MaterialTheme.colorScheme.secondary
                            ),
                            modifier = Modifier.testTag("catalog_switch_${option.id}")
                        )
                    }
                )
            }

            SettingsHairlineDivider()

            // Collapsible TMDB & Optional Metadata Keys right where it belongs
            var keysExpanded by rememberSaveable { mutableStateOf(false) }
            var showExtraKeys by rememberSaveable { mutableStateOf(false) }

            SettingsActionRow(
                icon = Icons.Outlined.Key,
                iconTint = MaterialTheme.colorScheme.secondary,
                title = if (isTr) "TMDB & Meta Anahtarları" else "TMDB & Metadata Keys",
                subtitle = if (hasTmdbKey) {
                    if (isTr) "TMDB aktif — Türkçe katalog ve platform seçkisi açık"
                    else "TMDB active — localized catalogs & streaming picks enabled"
                } else {
                    if (isTr) "İsteğe bağlı • Şu an anahtarsız Cinemeta kullanılıyor"
                    else "Optional • Currently using zero-key Cinemeta"
                },
                onClick = { keysExpanded = !keysExpanded },
                modifier = Modifier.testTag("settings_keys_expand_row"),
                trailing = {
                    Icon(
                        imageVector = if (keysExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            )

            AnimatedVisibility(
                visible = keysExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp, top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MetadataKeyTextField(
                        providerName = if (isTr) "TMDB (Önerilen)" else "TMDB (Recommended)",
                        isConfigured = preferences.tmdbApiKey.isNotBlank(),
                        value = tmdbInput,
                        onValueChange = onTmdbInputChange,
                        hint = strings.tmdbKeyHint,
                        testTag = "settings_key_tmdb"
                    )

                    TextButton(
                        onClick = { showExtraKeys = !showExtraKeys },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        modifier = Modifier.testTag("settings_extra_keys_toggle")
                    ) {
                        Text(
                            text = if (showExtraKeys) {
                                if (isTr) "Diğer anahtarları gizle" else "Hide other keys"
                            } else {
                                if (isTr) "Diğer anahtarlar (TVDB, OMDb, Trakt)" else "Other keys (TVDB, OMDb, Trakt)"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    AnimatedVisibility(visible = showExtraKeys) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                        }
                    }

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
        }
    }

    // 3. NOTIFICATIONS (clean collapsible controls when enabled)
    item(key = "settings_notifications_group") {
        val context = LocalContext.current
        SettingsGroupCard(
            eyebrow = strings.notificationsTitle
        ) {
            SettingsActionRow(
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
            )

            AnimatedVisibility(
                visible = preferences.notificationsEnabled,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsHairlineDivider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.checkIntervalLabel,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !NotificationHelper.hasNotificationPermission(context)
                                    ) {
                                        onRequestNotificationPermission()
                                    } else {
                                        onSendTestNotification()
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.testTag("test_notification_button")
                            ) {
                                Text(
                                    text = if (isTr) "Test Et" else "Send Test",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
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
                    }
                }
            }
        }
    }

    // 4. ACCOUNT & DATA (Cloud Sync + Clear Feed combined cleanly)
    item(key = "settings_account_data_group") {
        SettingsGroupCard(
            eyebrow = if (isTr) "Hesap & Veri" else "Account & Data",
            trailingHeader = if (cloudSyncState.isSignedIn) {
                {
                    SettingsStatusPill(
                        text = "${cloudSyncState.sharedCount} ${strings.sharedCountFormat}",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            } else null,
            modifier = Modifier.testTag("settings_cloud_sync_card")
        ) {
            if (!cloudSyncState.isSignedIn) {
                SettingsActionRow(
                    icon = Icons.Outlined.CloudSync,
                    iconTint = MaterialTheme.colorScheme.primary,
                    title = strings.cloudSyncTitle,
                    subtitle = strings.signInRequiredDesc
                )
                FilledTonalButton(
                    onClick = onSignInWithGoogle,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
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
                SettingsActionRow(
                    icon = Icons.Outlined.CloudSync,
                    iconTint = MaterialTheme.colorScheme.primary,
                    title = cloudSyncState.userDisplayName.ifBlank { strings.cloudSyncTitle },
                    subtitle = strings.cloudSyncSubtitle,
                    trailing = {
                        TextButton(
                            onClick = onSignOutFromGoogle,
                            modifier = Modifier.testTag("google_sign_out_button")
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
                )

                SettingsHairlineDivider()

                SettingsActionRow(
                    title = strings.autoShareLabel,
                    subtitle = strings.autoShareDesc,
                    trailing = {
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
                )

                FilledTonalButton(
                    onClick = onSyncSharedCommentsNow,
                    enabled = !cloudSyncState.isSyncing,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                        .height(48.dp)
                        .testTag("cloud_sync_now_btn")
                ) {
                    if (cloudSyncState.isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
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
                        Text(strings.syncNowLabel, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            cloudSyncState.lastError?.takeIf { it.isNotBlank() }?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
                )
            }

            SettingsHairlineDivider()

            SettingsActionRow(
                icon = Icons.Outlined.DeleteSweep,
                iconTint = MaterialTheme.colorScheme.error,
                title = strings.clearFeedTitle,
                subtitle = if (commentCount > 0) {
                    "$commentCount ${strings.commentsFound}"
                } else {
                    if (isTr) "Akış zaten boş" else "Feed is already empty"
                },
                titleColor = if (commentCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = if (commentCount > 0) onOpenClearFeedDialog else null,
                modifier = Modifier.testTag("settings_clear_feed_button"),
                trailing = if (commentCount > 0) {
                    {
                        SettingsStatusPill(
                            text = if (isTr) "Temizle" else "Clear",
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                } else null
            )
        }
    }
}
