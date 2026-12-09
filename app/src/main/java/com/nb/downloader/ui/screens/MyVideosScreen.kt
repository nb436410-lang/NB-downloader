package com.nb.downloader.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nb.downloader.data.local.PlaybackPositionEntity
import com.nb.downloader.storage.LocalVideoItem
import com.nb.downloader.storage.StorageManager
import com.nb.downloader.storage.StorageStats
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
import com.nb.downloader.ui.theme.TextPrimary
import com.nb.downloader.ui.theme.TextSecondary

@Composable
fun MyVideosScreen(
    videos: List<LocalVideoItem>,
    playbackPositions: Map<String, PlaybackPositionEntity>,
    storageStats: StorageStats,
    onRefresh: () -> Unit,
    onPlayVideo: (LocalVideoItem) -> Unit,
    onImportLocalVideo: (Uri) -> Unit,
    onDeleteVideo: (LocalVideoItem) -> Unit,
    modifier: Modifier = Modifier
) {
    var pendingDelete by remember { mutableStateOf<LocalVideoItem?>(null) }

    // Zero-permission Android Photo Picker for importing any local device video
    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onImportLocalVideo(uri)
        }
    }

    LaunchedEffect(Unit) {
        onRefresh()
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
                        text = "MY VIDEOS",
                        style = MaterialTheme.typography.headlineMedium,
                        color = NeonCyan
                    )
                    Text(
                        text = "${videos.size} playable video(s) • ${storageStats.targetFolderDisplay}",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.testTag("refresh_videos_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh local library",
                            tint = IceCyan
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            videoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("import_local_video_button"),
                        border = BorderStroke(1.dp, NeonCyan),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonCyan)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Import")
                    }
                }
            }

            // Storage Folder Summary
            NeonGlassCard(
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Folder,
                            contentDescription = null,
                            tint = NeonCyan,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = storageStats.targetFolderDisplay,
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = "Library: ${StorageManager.formatBytes(storageStats.nbVideosTotalBytes)} • Free: ${StorageManager.formatBytes(storageStats.availableBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (videos.isEmpty()) {
                NBEmptyState(
                    icon = Icons.Default.VideoLibrary,
                    title = "Your Video Vault is Empty",
                    subtitle = "Completed downloads appear automatically in Movies/NB Downloader, or import any local video from your device to play in Media3 ExoPlayer.",
                    action = {
                        Button(
                            onClick = {
                                videoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            modifier = Modifier.testTag("empty_import_video_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NeonCyan,
                                contentColor = ObsidianBlack
                            )
                        ) {
                            Icon(Icons.Default.Movie, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Play Local Video", fontWeight = FontWeight.Bold)
                        }
                    }
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(videos, key = { it.uriString }) { video ->
                        val savedPos = playbackPositions[video.uriString]
                        LocalVideoCard(
                            video = video,
                            savedPosition = savedPos,
                            onPlay = { onPlayVideo(video) },
                            onDelete = { pendingDelete = video }
                        )
                    }
                }
            }
        }
    }

    pendingDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = ElevatedPanel,
            title = { Text("Delete Video", color = TextPrimary) },
            text = {
                Text(
                    text = if (item.isFromNBFolder) {
                        "Permanently delete \"${item.title}\" from Movies/NB Downloader?"
                    } else {
                        "Remove \"${item.title}\" from NB Downloader library?"
                    },
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteVideo(item)
                        pendingDelete = null
                    },
                    modifier = Modifier.testTag("confirm_delete_local_video")
                ) {
                    Text("Delete", color = ErrorCoral)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun LocalVideoCard(
    video: LocalVideoItem,
    savedPosition: PlaybackPositionEntity?,
    onPlay: () -> Unit,
    onDelete: () -> Unit
) {
    val resumeFraction = remember(savedPosition, video.durationMs) {
        val dur = savedPosition?.durationMs?.takeIf { it > 0L } ?: video.durationMs
        if (savedPosition != null && savedPosition.positionMs > 2_000L && dur > 0L) {
            (savedPosition.positionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onPlay)
            .testTag("local_video_card"),
        shape = MaterialTheme.shapes.large,
        color = MidnightSurface,
        border = BorderStroke(1.dp, CyanBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Futuristic thumbnail tile
                Box(
                    modifier = Modifier
                        .size(width = 84.dp, height = 56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(DeepTealContainer, ObsidianBlack)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Play ${video.title}",
                        tint = NeonCyan,
                        modifier = Modifier.size(30.dp)
                    )
                    if (video.durationMs > 0L) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp),
                            shape = RoundedCornerShape(4.dp),
                            color = ObsidianBlack.copy(alpha = 0.85f)
                        ) {
                            Text(
                                text = StorageManager.formatDuration(video.durationMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextPrimary,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = video.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TechSpecChip(label = video.resolutionLabel, accent = NeonCyan)
                        Text(
                            text = StorageManager.formatBytes(video.sizeBytes),
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                    }
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Delete ${video.title}",
                        tint = ErrorCoral
                    )
                }
            }

            if (resumeFraction > 0f && savedPosition != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Resume at ${StorageManager.formatDuration(savedPosition.positionMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = IceCyan
                    )
                    Text(
                        text = "${(resumeFraction * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonCyan
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { resumeFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = NeonCyan,
                    trackColor = ElevatedPanel
                )
            }
        }
    }
}
