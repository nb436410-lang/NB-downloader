package com.nb.downloader.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nb.downloader.data.local.DownloadRecord
import com.nb.downloader.data.local.StreamType
import com.nb.downloader.network.VideoQualityOption
import com.nb.downloader.storage.StorageManager
import com.nb.downloader.storage.StorageStats
import com.nb.downloader.ui.components.DownloadStatusBadge
import com.nb.downloader.ui.components.NBLogoEmblem
import com.nb.downloader.ui.components.NeonGlassCard
import com.nb.downloader.ui.components.SectionHeader
import com.nb.downloader.ui.components.TechSpecChip
import com.nb.downloader.ui.theme.CyanBorder
import com.nb.downloader.ui.theme.DeepTealContainer
import com.nb.downloader.ui.theme.ElevatedPanel
import com.nb.downloader.ui.theme.ErrorContainer
import com.nb.downloader.ui.theme.ErrorCoral
import com.nb.downloader.ui.theme.IceCyan
import com.nb.downloader.ui.theme.MidnightSurface
import com.nb.downloader.ui.theme.NeonCyan
import com.nb.downloader.ui.theme.ObsidianBlack
import com.nb.downloader.ui.theme.SuccessMint
import com.nb.downloader.ui.theme.TextMuted
import com.nb.downloader.ui.theme.TextPrimary
import com.nb.downloader.ui.theme.TextSecondary
import com.nb.downloader.ui.theme.WarningAmber
import com.nb.downloader.ui.theme.WarningContainer
import com.nb.downloader.ui.viewmodel.LinkCheckUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    linkInput: String,
    linkCheckState: LinkCheckUiState,
    activeDownloads: List<DownloadRecord>,
    totalDownloadsCount: Int,
    storageStats: StorageStats,
    onLinkInputChanged: (String) -> Unit,
    onPasteText: (String?) -> Unit,
    onClearLink: () -> Unit,
    onCheckLink: () -> Unit,
    onSelectQuality: (VideoQualityOption) -> Unit,
    onStartDownload: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboardManager = LocalClipboardManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        DeepTealContainer.copy(alpha = 0.25f),
                        ObsidianBlack,
                        ObsidianBlack
                    )
                )
            ),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Brand Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        NBLogoEmblem(size = 54.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "NB DOWNLOADER",
                                style = MaterialTheme.typography.headlineMedium,
                                color = NeonCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "ALL IN ONE • AUTHORIZED MEDIA ENGINE",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = onOpenDownloads,
                            modifier = Modifier.testTag("home_history_shortcut_icon")
                        ) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = "Open Download History",
                                tint = IceCyan
                            )
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("home_settings_shortcut_icon")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Open Settings",
                                tint = IceCyan
                            )
                        }
                    }
                }
            }

            // Link Input Panel
            item {
                NeonGlassCard(highlighted = true) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Link,
                            contentDescription = null,
                            tint = NeonCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Media Link Processor",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Paste a direct HTTPS MP4/WebM/MKV URL or an authorized unencrypted HLS (.m3u8) stream link.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedTextField(
                        value = linkInput,
                        onValueChange = onLinkInputChanged,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("paste_link_input"),
                        placeholder = {
                            Text(
                                text = "https://example.com/video.mp4 or .m3u8",
                                color = TextMuted,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Search
                        ),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                keyboardController?.hide()
                                onCheckLink()
                            }
                        ),
                        trailingIcon = {
                            if (linkInput.isNotEmpty()) {
                                IconButton(
                                    onClick = onClearLink,
                                    modifier = Modifier.testTag("inline_clear_link_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = "Clear URL input",
                                        tint = TextSecondary
                                    )
                                }
                            }
                        },
                        shape = MaterialTheme.shapes.medium,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = NeonCyan,
                            unfocusedBorderColor = CyanBorder,
                            focusedContainerColor = ObsidianBlack.copy(alpha = 0.7f),
                            unfocusedContainerColor = ObsidianBlack.copy(alpha = 0.55f),
                            cursorColor = NeonCyan,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val text = clipboardManager.getText()?.text
                                onPasteText(text)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("paste_clipboard_button"),
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, CyanBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = IceCyan)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentPaste,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Paste")
                        }

                        OutlinedButton(
                            onClick = onClearLink,
                            enabled = linkInput.isNotEmpty() || linkCheckState !is LinkCheckUiState.Idle,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("clear_link_button"),
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, CyanBorder.copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Clear")
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    val isInspecting = linkCheckState is LinkCheckUiState.Checking ||
                        linkCheckState is LinkCheckUiState.FollowingRedirect

                    Button(
                        onClick = {
                            keyboardController?.hide()
                            onCheckLink()
                        },
                        enabled = linkInput.isNotBlank() && !isInspecting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("check_link_button"),
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonCyan,
                            contentColor = ObsidianBlack,
                            disabledContainerColor = CyanBorder.copy(alpha = 0.45f),
                            disabledContentColor = TextMuted
                        )
                    ) {
                        when (linkCheckState) {
                            is LinkCheckUiState.Checking -> {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = ObsidianBlack
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Checking Link...", fontWeight = FontWeight.Bold)
                            }
                            is LinkCheckUiState.FollowingRedirect -> {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = ObsidianBlack
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Following Redirect (${linkCheckState.hop}/${linkCheckState.maxHops})...", fontWeight = FontWeight.Bold)
                            }
                            else -> {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Check Link", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Link Detection Result & Quality Selector
            item {
                AnimatedContent(
                    targetState = linkCheckState,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "link_check_result"
                ) { state ->
                    when (state) {
                        is LinkCheckUiState.Idle -> {
                            NeonGlassCard {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Shield,
                                        contentDescription = null,
                                        tint = NeonCyan,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "Authorized Direct & HLS Support",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TextPrimary
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "Share links directly to NB Downloader from any browser or paste public MP4 / unencrypted M3U8 URLs. Saves directly to Movies/NB Downloader.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                    }
                                }
                            }
                        }

                        is LinkCheckUiState.Checking -> {
                            NeonGlassCard(modifier = Modifier.testTag("checking_link_card")) {
                                Text(
                                    text = "Checking link...",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = NeonCyan
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Inspecting remote headers, Content-Type, and available media streams...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = IceCyan
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = NeonCyan,
                                    trackColor = ElevatedPanel
                                )
                            }
                        }

                        is LinkCheckUiState.FollowingRedirect -> {
                            NeonGlassCard(
                                highlighted = true,
                                modifier = Modifier.testTag("following_redirect_card")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.SwapHoriz,
                                        contentDescription = "Following redirect",
                                        tint = NeonCyan,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "Following redirect (${state.hop}/${state.maxHops})",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = NeonCyan
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "HTTP ${state.statusCode} → ${state.targetHost}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = IceCyan,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = NeonCyan,
                                    trackColor = ElevatedPanel
                                )
                            }
                        }

                        is LinkCheckUiState.Unsupported -> {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("unsupported_link_banner"),
                                shape = MaterialTheme.shapes.large,
                                color = WarningContainer,
                                border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.65f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.WarningAmber,
                                        contentDescription = "Unsupported source",
                                        tint = WarningAmber,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "Unsupported Source",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = WarningAmber
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = state.reason,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextPrimary
                                        )
                                    }
                                }
                            }
                        }

                        is LinkCheckUiState.AccessRestricted -> {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("access_restricted_banner"),
                                shape = MaterialTheme.shapes.large,
                                color = ErrorContainer,
                                border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.7f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = "Access restricted",
                                        tint = ErrorCoral,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "Access Restricted",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = ErrorCoral
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = state.reason,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextPrimary
                                        )
                                    }
                                }
                            }
                        }

                        is LinkCheckUiState.Error -> {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("error_link_banner"),
                                shape = MaterialTheme.shapes.large,
                                color = ErrorContainer,
                                border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.7f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ErrorOutline,
                                        contentDescription = "Link error",
                                        tint = ErrorCoral,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Column {
                                        Text(
                                            text = state.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = ErrorCoral
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = state.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextPrimary
                                        )
                                    }
                                }
                            }
                        }

                        is LinkCheckUiState.Detected -> {
                            NeonGlassCard(
                                highlighted = true,
                                modifier = Modifier.testTag("detected_media_card")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Source detected",
                                        tint = SuccessMint,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = if (state.info.streamType == StreamType.HLS_M3U8) {
                                            "Source Detected • Authorized HLS Stream"
                                        } else {
                                            "Source Detected • Direct Media Available"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = SuccessMint
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))

                                Text(
                                    text = state.info.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(8.dp))

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val formatLabel = when (state.info.streamType) {
                                        StreamType.DIRECT_MP4 -> "DIRECT MP4"
                                        StreamType.HLS_M3U8 -> "HLS M3U8"
                                        StreamType.DIRECT_VIDEO -> "DIRECT VIDEO"
                                    }
                                    TechSpecChip(label = formatLabel, icon = Icons.Default.HighQuality)
                                    TechSpecChip(
                                        label = if (state.selectedQuality.supportsRange) "PAUSE/RESUME OK" else "SINGLE-PASS",
                                        accent = if (state.selectedQuality.supportsRange) SuccessMint else WarningAmber
                                    )
                                    if (state.info.redirectCount > 0) {
                                        TechSpecChip(
                                            label = "REDIRECTED (${state.info.redirectCount} HOP${if (state.info.redirectCount > 1) "S" else ""})",
                                            icon = Icons.Default.SwapHoriz,
                                            accent = IceCyan
                                        )
                                    }
                                    if (state.info.durationSeconds > 0.0) {
                                        TechSpecChip(
                                            label = StorageManager.formatDuration((state.info.durationSeconds * 1000).toLong()),
                                            accent = IceCyan
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = "Available Qualities (${state.info.qualities.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextSecondary
                                )
                                Spacer(modifier = Modifier.height(8.dp))

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    state.info.qualities.forEach { option ->
                                        val selected = option.label == state.selectedQuality.label &&
                                            option.streamUrl == state.selectedQuality.streamUrl
                                        val sizeSuffix = if (option.estimatedSizeBytes > 0L) {
                                            " • ~${StorageManager.formatBytes(option.estimatedSizeBytes)}"
                                        } else {
                                            ""
                                        }
                                        FilterChip(
                                            selected = selected,
                                            onClick = { onSelectQuality(option) },
                                            modifier = Modifier.testTag("quality_chip_${option.label.lowercase()}"),
                                            label = {
                                                Text(
                                                    text = "${option.label}$sizeSuffix",
                                                    style = MaterialTheme.typography.labelMedium
                                                )
                                            },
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

                                Spacer(modifier = Modifier.height(14.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Selected: ${state.selectedQuality.label}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = IceCyan
                                    )
                                    Text(
                                        text = if (state.selectedQuality.estimatedSizeBytes > 0L) {
                                            "Est. ${StorageManager.formatBytes(state.selectedQuality.estimatedSizeBytes)}"
                                        } else {
                                            "Size reported on stream"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextSecondary
                                    )
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                Button(
                                    onClick = onStartDownload,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("start_download_button"),
                                    shape = MaterialTheme.shapes.medium,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = NeonCyan,
                                        contentColor = ObsidianBlack
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Download (${state.selectedQuality.label})",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Live Download Status Panel
            item {
                SectionHeader(
                    title = "Download Status",
                    trailing = {
                        Text(
                            text = "View All ($totalDownloadsCount)",
                            style = MaterialTheme.typography.labelLarge,
                            color = NeonCyan,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onOpenDownloads)
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                .testTag("home_view_all_downloads")
                        )
                    }
                )
            }

            item {
                val primaryActive = activeDownloads.firstOrNull()
                NeonGlassCard(
                    modifier = Modifier.testTag("home_download_status_card")
                ) {
                    if (primaryActive != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = primaryActive.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            DownloadStatusBadge(status = primaryActive.downloadStatus)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { (primaryActive.progressPercent / 100f).coerceIn(0f, 1f) },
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
                                text = "${primaryActive.progressPercent}% • ${primaryActive.qualityLabel}",
                                style = MaterialTheme.typography.labelMedium,
                                color = IceCyan
                            )
                            Text(
                                text = StorageManager.formatSpeed(primaryActive.speedBytesPerSec),
                                style = MaterialTheme.typography.labelMedium,
                                color = NeonCyan
                            )
                        }
                        AnimatedVisibility(visible = activeDownloads.size > 1) {
                            Text(
                                text = "+ ${activeDownloads.size - 1} more active task(s) in queue",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Speed,
                                    contentDescription = null,
                                    tint = NeonCyan,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column {
                                    Text(
                                        text = "Engine Idle • Ready",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "${storageStats.nbVideosCount} videos in ${storageStats.targetFolderDisplay} • ${StorageManager.formatBytes(storageStats.availableBytes)} free",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Quick Shortcuts: Download History & Settings
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(MaterialTheme.shapes.large)
                            .clickable(onClick = onOpenDownloads)
                            .testTag("shortcut_download_history"),
                        shape = MaterialTheme.shapes.large,
                        color = MidnightSurface,
                        border = BorderStroke(1.dp, CyanBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = null,
                                tint = NeonCyan,
                                modifier = Modifier.size(22.dp)
                            )
                            Column {
                                Text(
                                    text = "History",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "$totalDownloadsCount items",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(MaterialTheme.shapes.large)
                            .clickable(onClick = onOpenSettings)
                            .testTag("shortcut_settings"),
                        shape = MaterialTheme.shapes.large,
                        color = MidnightSurface,
                        border = BorderStroke(1.dp, CyanBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = null,
                                tint = NeonCyan,
                                modifier = Modifier.size(22.dp)
                            )
                            Column {
                                Text(
                                    text = "Settings",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Storage & Quality",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            // Storage destination footer note
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Folder,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Saves locally to Movies/NB Downloader • By Nilesh Baria",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
        }
    }
}
