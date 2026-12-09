package com.nb.downloader.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nb.downloader.data.local.DownloadRecord
import com.nb.downloader.data.local.DownloadStatus
import com.nb.downloader.storage.StorageManager
import com.nb.downloader.ui.components.DownloadStatusBadge
import com.nb.downloader.ui.components.NBEmptyState
import com.nb.downloader.ui.components.NeonGlassCard
import com.nb.downloader.ui.components.TechSpecChip
import com.nb.downloader.ui.theme.CyanBorder
import com.nb.downloader.ui.theme.DeepTealContainer
import com.nb.downloader.ui.theme.ElevatedPanel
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

private enum class DownloadFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    COMPLETED("Completed"),
    FAILED("Failed")
}

@Composable
fun DownloadScreen(
    downloads: List<DownloadRecord>,
    onPause: (DownloadRecord) -> Unit,
    onResume: (DownloadRecord) -> Unit,
    onCancel: (DownloadRecord) -> Unit,
    onRetry: (DownloadRecord) -> Unit,
    onPlay: (DownloadRecord) -> Unit,
    onDelete: (DownloadRecord, Boolean) -> Unit,
    onClearFinishedHistory: () -> Unit,
    onGoHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedFilter by remember { mutableStateOf(DownloadFilter.ALL) }
    var pendingDeleteRecord by remember { mutableStateOf<DownloadRecord?>(null) }

    val filteredDownloads = remember(downloads, selectedFilter) {
        when (selectedFilter) {
            DownloadFilter.ALL -> downloads
            DownloadFilter.ACTIVE -> downloads.filter {
                it.downloadStatus in setOf(DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING, DownloadStatus.PAUSED)
            }
            DownloadFilter.COMPLETED -> downloads.filter { it.downloadStatus == DownloadStatus.COMPLETED }
            DownloadFilter.FAILED -> downloads.filter {
                it.downloadStatus in setOf(DownloadStatus.FAILED, DownloadStatus.CANCELED)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "DOWNLOADS",
                        style = MaterialTheme.typography.headlineMedium,
                        color = NeonCyan
                    )
                    Text(
                        text = "${downloads.count { it.downloadStatus == DownloadStatus.DOWNLOADING || it.downloadStatus == DownloadStatus.QUEUED }} active • ${downloads.size} total",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                }

                if (downloads.any { it.downloadStatus in setOf(DownloadStatus.COMPLETED, DownloadStatus.FAILED, DownloadStatus.CANCELED) }) {
                    IconButton(
                        onClick = onClearFinishedHistory,
                        modifier = Modifier.testTag("clear_finished_history_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = "Clear finished download history",
                            tint = IceCyan
                        )
                    }
                }
            }

            // Filter Chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(DownloadFilter.entries) { filter ->
                    val selected = filter == selectedFilter
                    FilterChip(
                        selected = selected,
                        onClick = { selectedFilter = filter },
                        modifier = Modifier.testTag("download_filter_${filter.name.lowercase()}"),
                        label = { Text(filter.label, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = DeepTealContainer,
                            selectedLabelColor = NeonCyan,
                            containerColor = MidnightSurface,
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

            Spacer(modifier = Modifier.height(10.dp))

            if (filteredDownloads.isEmpty()) {
                NBEmptyState(
                    icon = Icons.Default.Download,
                    title = if (selectedFilter == DownloadFilter.ALL) "No Downloads Yet" else "No ${selectedFilter.label} Downloads",
                    subtitle = "Paste an authorized direct MP4 or HLS (.m3u8) URL on Home to start background WorkManager downloads.",
                    action = {
                        Button(
                            onClick = onGoHome,
                            modifier = Modifier.testTag("downloads_go_home_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NeonCyan,
                                contentColor = ObsidianBlack
                            )
                        ) {
                            Text("Paste Video Link", fontWeight = FontWeight.Bold)
                        }
                    }
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filteredDownloads, key = { it.id }) { record ->
                        DownloadItemCard(
                            record = record,
                            onPause = { onPause(record) },
                            onResume = { onResume(record) },
                            onCancel = { onCancel(record) },
                            onRetry = { onRetry(record) },
                            onPlay = { onPlay(record) },
                            onDeleteClick = { pendingDeleteRecord = record }
                        )
                    }
                }
            }
        }
    }

    pendingDeleteRecord?.let { record ->
        AlertDialog(
            onDismissRequest = { pendingDeleteRecord = null },
            containerColor = ElevatedPanel,
            title = { Text("Remove Download", color = TextPrimary) },
            text = {
                Text(
                    text = "Choose whether to remove \"${record.title}\" from download history only or also delete the saved video file.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                if (!record.localMediaUri.isNullOrBlank()) {
                    TextButton(
                        onClick = {
                            onDelete(record, true)
                            pendingDeleteRecord = null
                        },
                        modifier = Modifier.testTag("confirm_delete_file_button")
                    ) {
                        Text("Delete File", color = ErrorCoral)
                    }
                }
                TextButton(
                    onClick = {
                        onDelete(record, false)
                        pendingDeleteRecord = null
                    },
                    modifier = Modifier.testTag("confirm_delete_history_button")
                ) {
                    Text("Remove Record", color = NeonCyan)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteRecord = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun DownloadItemCard(
    record: DownloadRecord,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onPlay: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val status = record.downloadStatus
    NeonGlassCard(
        highlighted = status == DownloadStatus.DOWNLOADING,
        modifier = Modifier.testTag("download_item_card_${record.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TechSpecChip(label = record.qualityLabel, accent = IceCyan)
                    if (record.supportsRange && status != DownloadStatus.COMPLETED) {
                        TechSpecChip(label = "RANGE RESUME", accent = SuccessMint)
                    }
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            DownloadStatusBadge(status = status)
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (status in setOf(DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING, DownloadStatus.PAUSED)) {
            if (record.totalBytes > 0L || record.progressPercent > 0) {
                LinearProgressIndicator(
                    progress = { (record.progressPercent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = if (status == DownloadStatus.PAUSED) WarningAmber else NeonCyan,
                    trackColor = ElevatedPanel
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = NeonCyan,
                    trackColor = ElevatedPanel
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val sizeInfo = if (record.totalBytes > 0L) {
                    "${StorageManager.formatBytes(record.bytesDownloaded)} / ${StorageManager.formatBytes(record.totalBytes)}"
                } else {
                    StorageManager.formatBytes(record.bytesDownloaded)
                }
                Text(
                    text = "${record.progressPercent}% • $sizeInfo",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                Text(
                    text = if (status == DownloadStatus.DOWNLOADING) {
                        StorageManager.formatSpeed(record.speedBytesPerSec)
                    } else {
                        status.name
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (status == DownloadStatus.DOWNLOADING) NeonCyan else WarningAmber
                )
            }
        } else if (status == DownloadStatus.COMPLETED) {
            Text(
                text = "Saved to Movies/NB Downloader • ${StorageManager.formatBytes(record.bytesDownloaded)}",
                style = MaterialTheme.typography.bodySmall,
                color = SuccessMint
            )
        } else if (!record.errorMessage.isNullOrBlank()) {
            Text(
                text = record.errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = ErrorCoral
            )
        }

        if (!record.supportsRange && status == DownloadStatus.DOWNLOADING) {
            Text(
                text = "Pause unavailable: source server does not advertise HTTP Range requests.",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when (status) {
                DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> {
                    if (record.supportsRange) {
                        OutlinedButton(
                            onClick = onPause,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("pause_download_button"),
                            border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = WarningAmber)
                        ) {
                            Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Pause")
                        }
                    }
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("cancel_download_button"),
                        border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorCoral)
                    ) {
                        Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Cancel")
                    }
                }

                DownloadStatus.PAUSED -> {
                    Button(
                        onClick = onResume,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("resume_download_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonCyan,
                            contentColor = ObsidianBlack
                        )
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Resume", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        border = BorderStroke(1.dp, ErrorCoral.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorCoral)
                    ) {
                        Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Cancel")
                    }
                }

                DownloadStatus.COMPLETED -> {
                    Button(
                        onClick = onPlay,
                        enabled = !record.localMediaUri.isNullOrBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("play_completed_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonCyan,
                            contentColor = ObsidianBlack
                        )
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Play Video", fontWeight = FontWeight.Bold)
                    }
                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete download record",
                            tint = ErrorCoral
                        )
                    }
                }

                DownloadStatus.FAILED, DownloadStatus.CANCELED -> {
                    Button(
                        onClick = onRetry,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("retry_download_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DeepTealContainer,
                            contentColor = NeonCyan
                        )
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Retry")
                    }
                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Remove failed item",
                            tint = TextSecondary
                        )
                    }
                }
            }
        }
    }
}
