package com.nb.downloader.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.nb.downloader.BuildConfig
import com.nb.downloader.data.local.AppSettings
import com.nb.downloader.storage.StorageManager
import com.nb.downloader.storage.StorageStats
import com.nb.downloader.ui.components.NBLogoEmblem
import com.nb.downloader.ui.components.NeonGlassCard
import com.nb.downloader.ui.components.SectionHeader
import com.nb.downloader.ui.theme.CyanBorder
import com.nb.downloader.ui.theme.DeepTealContainer
import com.nb.downloader.ui.theme.ElevatedPanel
import com.nb.downloader.ui.theme.IceCyan
import com.nb.downloader.ui.theme.NeonCyan
import com.nb.downloader.ui.theme.ObsidianBlack
import com.nb.downloader.ui.theme.SuccessMint
import com.nb.downloader.ui.theme.TextMuted
import com.nb.downloader.ui.theme.TextPrimary
import com.nb.downloader.ui.theme.TextSecondary

private val QUALITY_PREFERENCE_OPTIONS = listOf(
    "Auto", "2160p", "1440p", "1080p", "720p", "480p", "360p", "Original"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    storageStats: StorageStats,
    onPreferredQualityChange: (String) -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
    onMaxConcurrentChange: (Int) -> Unit,
    onAutoResumeChange: (Boolean) -> Unit,
    onNotificationsToggle: (Boolean) -> Unit,
    onClearTempCache: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var hasNotificationPermission by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
        if (granted) onNotificationsToggle(true)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "SETTINGS",
                        style = MaterialTheme.typography.headlineMedium,
                        color = NeonCyan
                    )
                    Text(
                        text = "Download Engine, Storage & Privacy Controls",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                }
            }

            // Quality Preference
            item {
                SectionHeader(title = "Default Preferred Quality")
                Spacer(modifier = Modifier.height(6.dp))
                NeonGlassCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.HighQuality, contentDescription = null, tint = NeonCyan)
                        Text(
                            text = "Auto-select when offered by the authorized source",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QUALITY_PREFERENCE_OPTIONS.forEach { quality ->
                            val selected = settings.preferredQuality == quality
                            FilterChip(
                                selected = selected,
                                onClick = { onPreferredQualityChange(quality) },
                                modifier = Modifier.testTag("settings_quality_${quality.lowercase()}"),
                                label = { Text(quality, style = MaterialTheme.typography.labelMedium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = DeepTealContainer,
                                    selectedLabelColor = NeonCyan,
                                    containerColor = ObsidianBlack,
                                    labelColor = TextSecondary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = CyanBorder,
                                    selectedBorderColor = NeonCyan
                                )
                            )
                        }
                    }
                }
            }

            // Download & Playback Controls
            item {
                SectionHeader(title = "Download & Player Engine")
                Spacer(modifier = Modifier.height(6.dp))
                NeonGlassCard {
                    SettingSwitchRow(
                        icon = Icons.Default.Wifi,
                        title = "Wi-Fi Only Downloads",
                        subtitle = "Require unmetered Wi-Fi network for WorkManager tasks",
                        checked = settings.wifiOnlyDownloads,
                        onCheckedChange = onWifiOnlyChange,
                        testTag = "settings_wifi_only_switch"
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    SettingSwitchRow(
                        icon = Icons.Default.PlayCircleOutline,
                        title = "Resume Watching Automatically",
                        subtitle = "Continue local videos from last saved timestamp",
                        checked = settings.autoResumePlayback,
                        onCheckedChange = onAutoResumeChange,
                        testTag = "settings_auto_resume_switch"
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    SettingSwitchRow(
                        icon = Icons.Default.Notifications,
                        title = "Download Notifications",
                        subtitle = if (hasNotificationPermission) {
                            "Show live progress & completion alerts"
                        } else {
                            "Grant notification permission to see progress alerts"
                        },
                        checked = settings.downloadNotificationsEnabled && hasNotificationPermission,
                        onCheckedChange = { wantEnabled ->
                            if (wantEnabled && !hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onNotificationsToggle(wantEnabled)
                            }
                        },
                        testTag = "settings_notifications_switch"
                    )

                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Concurrent Downloads Limit",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 2, 3).forEach { count ->
                            val selected = settings.maxConcurrentDownloads == count
                            FilterChip(
                                selected = selected,
                                onClick = { onMaxConcurrentChange(count) },
                                modifier = Modifier.testTag("settings_concurrent_$count"),
                                label = { Text("$count Parallel") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = DeepTealContainer,
                                    selectedLabelColor = NeonCyan,
                                    containerColor = ObsidianBlack,
                                    labelColor = TextSecondary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = CyanBorder,
                                    selectedBorderColor = NeonCyan
                                )
                            )
                        }
                    }
                }
            }

            // Storage Manager
            item {
                SectionHeader(title = "Storage Manager")
                Spacer(modifier = Modifier.height(6.dp))
                NeonGlassCard {
                    val usedFraction = if (storageStats.totalBytes > 0L) {
                        ((storageStats.totalBytes - storageStats.availableBytes).toFloat() / storageStats.totalBytes.toFloat())
                            .coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.Folder, contentDescription = null, tint = NeonCyan)
                        Column {
                            Text(
                                text = "Output Folder: ${storageStats.targetFolderDisplay}",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = "Managed via Android Scoped Storage MediaStore",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { usedFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = NeonCyan,
                        trackColor = ElevatedPanel
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "NB Videos: ${storageStats.nbVideosCount} (${StorageManager.formatBytes(storageStats.nbVideosTotalBytes)})",
                            style = MaterialTheme.typography.labelMedium,
                            color = IceCyan
                        )
                        Text(
                            text = "${StorageManager.formatBytes(storageStats.availableBytes)} free",
                            style = MaterialTheme.typography.labelMedium,
                            color = SuccessMint
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onClearTempCache,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("clear_temp_cache_button"),
                        border = BorderStroke(1.dp, CyanBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = IceCyan)
                    ) {
                        Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Clean Temp Partial Cache (${StorageManager.formatBytes(storageStats.tempCacheBytes)})")
                    }
                }
            }

            // Privacy & Compliance
            item {
                SectionHeader(title = "Privacy & Authorized Use")
                Spacer(modifier = Modifier.height(6.dp))
                NeonGlassCard {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = SuccessMint)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Zero-Upload, Local-Only Architecture",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = "• Downloaded media never leaves your device.\n• Zero user tracking, zero third-party passwords stored.\n• Supports only public direct video URLs and authorized unencrypted HLS streams without DRM or paywall bypass.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            // About & Creator Credit
            item {
                NeonGlassCard(highlighted = true) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        NBLogoEmblem(size = 56.dp)
                        Column {
                            Text(
                                text = "NB Downloader – All in One",
                                style = MaterialTheme.typography.titleMedium,
                                color = NeonCyan,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Version ${BuildConfig.VERSION_NAME} • ${BuildConfig.APPLICATION_ID}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Project Owner & Creator: Nilesh Baria",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = TextPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(icon, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(22.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianBlack,
                checkedTrackColor = NeonCyan,
                uncheckedThumbColor = TextMuted,
                uncheckedTrackColor = ElevatedPanel,
                uncheckedBorderColor = CyanBorder
            )
        )
    }
}
