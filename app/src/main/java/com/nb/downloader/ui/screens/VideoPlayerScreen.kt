package com.nb.downloader.ui.screens

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.util.Rational
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.PlayerView
import com.nb.downloader.data.local.PlaybackPositionEntity
import com.nb.downloader.storage.LocalVideoItem
import com.nb.downloader.storage.StorageManager
import com.nb.downloader.ui.components.NBEmptyState
import com.nb.downloader.ui.components.NeonGlassCard
import com.nb.downloader.ui.components.TechSpecChip
import com.nb.downloader.ui.theme.CyanBorder
import com.nb.downloader.ui.theme.DeepTealContainer
import com.nb.downloader.ui.theme.ElevatedPanel
import com.nb.downloader.ui.theme.IceCyan
import com.nb.downloader.ui.theme.MidnightSurface
import com.nb.downloader.ui.theme.NeonCyan
import com.nb.downloader.ui.theme.ObsidianBlack
import com.nb.downloader.ui.theme.TextPrimary
import com.nb.downloader.ui.theme.TextSecondary
import com.nb.downloader.ui.viewmodel.PlayerSessionState
import kotlinx.coroutines.delay
import java.util.Locale

private val PLAYBACK_SPEEDS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)

private data class SubtitleTrackOption(
    val id: String,
    val label: String,
    val group: TrackGroup?,
    val trackIndex: Int
)

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    playerSession: PlayerSessionState,
    localVideos: List<LocalVideoItem>,
    autoResumeEnabled: Boolean,
    isInPiPMode: Boolean,
    isFullscreen: Boolean,
    onFullscreenChanged: (Boolean) -> Unit,
    onPreviousEpisode: () -> Unit,
    onNextEpisode: () -> Unit,
    onSelectLocalVideo: (LocalVideoItem) -> Unit,
    onImportLocalVideo: (Uri) -> Unit,
    onSavePlaybackPosition: (String, String, Long, Long, Float) -> Unit,
    onLoadPlaybackPosition: suspend (String) -> PlaybackPositionEntity?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current

    val currentMedia = playerSession.currentItem

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onImportLocalVideo(uri)
        }
    }

    // Back button exits fullscreen landscape first
    BackHandler(enabled = isFullscreen) {
        onFullscreenChanged(false)
    }

    // Manage system bars and landscape orientation during fullscreen
    DisposableEffect(isFullscreen, activity) {
        if (activity != null) {
            val windowInsetsController = WindowCompat.getInsetsController(activity.window, view)
            windowInsetsController.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (isFullscreen) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                windowInsetsController.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                windowInsetsController.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            if (activity != null && isFullscreen) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                WindowCompat.getInsetsController(activity.window, view)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    if (currentMedia == null) {
        PlayerEmptyLauncher(
            localVideos = localVideos,
            onSelectLocalVideo = onSelectLocalVideo,
            onPickLocalVideo = {
                videoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                )
            },
            modifier = modifier
        )
        return
    }

    val trackSelector = remember(context) { DefaultTrackSelector(context) }
    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context)
            .setTrackSelector(trackSelector)
            .setSeekBackIncrementMs(10_000L)
            .setSeekForwardIncrementMs(10_000L)
            .build()
    }

    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val maxVolume = remember(audioManager) {
        audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    }

    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var currentPositionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var controlsVisible by remember { mutableStateOf(true) }

    var showSpeedDialog by remember { mutableStateOf(false) }
    var showSubtitleDialog by remember { mutableStateOf(false) }
    var showAudioBrightnessDialog by remember { mutableStateOf(false) }

    var subtitleOptions by remember {
        mutableStateOf(listOf(SubtitleTrackOption("off", "Off (No Subtitles)", null, -1)))
    }
    var selectedSubtitleId by remember { mutableStateOf("off") }

    var brightnessLevel by remember {
        mutableFloatStateOf(
            activity?.window?.attributes?.screenBrightness?.takeIf { it in 0.01f..1.0f } ?: 0.65f
        )
    }
    var volumeLevel by remember {
        mutableFloatStateOf(
            audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume.toFloat()
        )
    }
    var hudIndicatorText by remember { mutableStateOf<String?>(null) }

    val supportsPiP = remember(context) {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }

    // Load media & apply saved resume position
    LaunchedEffect(currentMedia.uriString) {
        val saved = onLoadPlaybackPosition(currentMedia.uriString)
        val item = MediaItem.fromUri(Uri.parse(currentMedia.uriString))
        exoPlayer.setMediaItem(item)
        exoPlayer.prepare()
        if (autoResumeEnabled && saved != null && saved.positionMs > 2_000L) {
            exoPlayer.seekTo(saved.positionMs)
            playbackSpeed = saved.playbackSpeed.coerceIn(0.5f, 2.0f)
            exoPlayer.playbackParameters = PlaybackParameters(playbackSpeed)
        } else {
            playbackSpeed = 1.0f
            exoPlayer.playbackParameters = PlaybackParameters(1.0f)
        }
        exoPlayer.playWhenReady = true
    }

    // ExoPlayer state & subtitle tracks listener
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (exoPlayer.duration > 0L) {
                    durationMs = exoPlayer.duration
                }
                if (playbackState == Player.STATE_ENDED && playerSession.hasNext) {
                    onNextEpisode()
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                val options = mutableListOf(
                    SubtitleTrackOption("off", "Off (No Subtitles)", null, -1)
                )
                var activeId = "off"
                tracks.groups.forEachIndexed { groupIdx, group ->
                    if (group.type == C.TRACK_TYPE_TEXT) {
                        for (trackIdx in 0 until group.length) {
                            if (group.isTrackSupported(trackIdx)) {
                                val fmt = group.getTrackFormat(trackIdx)
                                val lang = fmt.language?.let { Locale.forLanguageTag(it).displayLanguage }
                                    ?.takeIf { it.isNotBlank() }
                                val label = fmt.label ?: lang ?: "Subtitle Track ${options.size}"
                                val id = "text_${groupIdx}_$trackIdx"
                                options += SubtitleTrackOption(
                                    id = id,
                                    label = label,
                                    group = group.mediaTrackGroup,
                                    trackIndex = trackIdx
                                )
                                if (group.isTrackSelected(trackIdx)) {
                                    activeId = id
                                }
                            }
                        }
                    }
                }
                subtitleOptions = options
                selectedSubtitleId = activeId
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            val pos = exoPlayer.currentPosition
            val dur = exoPlayer.duration
            if (dur > 0L) {
                onSavePlaybackPosition(currentMedia.uriString, currentMedia.title, pos, dur, playbackSpeed)
            }
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Pause when backgrounded (unless in PiP mode)
    DisposableEffect(lifecycleOwner, isInPiPMode) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && !isInPiPMode) {
                exoPlayer.pause()
                if (exoPlayer.duration > 0L) {
                    onSavePlaybackPosition(
                        currentMedia.uriString,
                        currentMedia.title,
                        exoPlayer.currentPosition,
                        exoPlayer.duration,
                        playbackSpeed
                    )
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Periodic position polling + periodic resume-position persistence
    LaunchedEffect(exoPlayer, currentMedia.uriString) {
        var tick = 0
        while (true) {
            currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            if (exoPlayer.duration > 0L) {
                durationMs = exoPlayer.duration
            }
            tick++
            if (tick % 10 == 0 && durationMs > 0L && currentPositionMs > 0L) {
                onSavePlaybackPosition(
                    currentMedia.uriString,
                    currentMedia.title,
                    currentPositionMs,
                    durationMs,
                    playbackSpeed
                )
            }
            delay(500L)
        }
    }

    // Auto-hide HUD pill
    LaunchedEffect(hudIndicatorText) {
        if (hudIndicatorText != null) {
            delay(1_200L)
            hudIndicatorText = null
        }
    }

    // Auto-hide controls after 4s while playing
    LaunchedEffect(controlsVisible, isPlaying) {
        if (controlsVisible && isPlaying) {
            delay(4_000L)
            controlsVisible = false
        }
    }

    fun applyBrightness(newLevel: Float) {
        val clamped = newLevel.coerceIn(0.05f, 1.0f)
        brightnessLevel = clamped
        activity?.window?.let { win ->
            val attrs = win.attributes
            attrs.screenBrightness = clamped
            win.attributes = attrs
        }
        hudIndicatorText = "Brightness ${(clamped * 100).toInt()}%"
    }

    fun applyVolume(newLevel: Float) {
        val clamped = newLevel.coerceIn(0.0f, 1.0f)
        volumeLevel = clamped
        val targetStep = (clamped * maxVolume).toInt().coerceIn(0, maxVolume)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetStep, 0)
        hudIndicatorText = "Volume ${(clamped * 100).toInt()}%"
    }

    fun enterPiP() {
        if (supportsPiP && activity != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            runCatching { activity.enterPictureInPictureMode(params) }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        // Video Viewport Container
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isFullscreen || isInPiPMode) Modifier.fillMaxSize()
                    else Modifier.aspectRatio(16f / 9f)
                )
                .background(ObsidianBlack)
                .pointerInput(isInPiPMode) {
                    if (isInPiPMode) return@pointerInput
                    detectTapGestures(
                        onTap = { controlsVisible = !controlsVisible },
                        onDoubleTap = { offset ->
                            if (offset.x < size.width / 2f) {
                                exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                                hudIndicatorText = "-10s"
                            } else {
                                exoPlayer.seekTo(exoPlayer.currentPosition + 10_000L)
                                hudIndicatorText = "+10s"
                            }
                        }
                    )
                }
                .pointerInput(isInPiPMode) {
                    if (isInPiPMode) return@pointerInput
                    detectVerticalDragGestures { change, dragAmount ->
                        val delta = -dragAmount / size.height.coerceAtLeast(1)
                        if (change.position.x < size.width / 2f) {
                            applyBrightness(brightnessLevel + delta)
                        } else {
                            applyVolume(volumeLevel + delta)
                        }
                    }
                }
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        keepScreenOn = true
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        player = exoPlayer
                    }
                },
                update = { playerView ->
                    if (playerView.player !== exoPlayer) {
                        playerView.player = exoPlayer
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("media3_player_view")
            )

            if (isBuffering && !isInPiPMode) {
                CircularProgressIndicator(
                    color = NeonCyan,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            // Brightness / Volume / Seek HUD
            if (!isInPiPMode && hudIndicatorText != null) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 18.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = ObsidianBlack.copy(alpha = 0.82f),
                    border = BorderStroke(1.dp, NeonCyan)
                ) {
                    Text(
                        text = hudIndicatorText.orEmpty(),
                        style = MaterialTheme.typography.labelLarge,
                        color = NeonCyan,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
            }

            // Custom Futuristic Player Overlay Controls
            androidx.compose.animation.AnimatedVisibility(
                visible = controlsVisible && !isInPiPMode,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    ObsidianBlack.copy(alpha = 0.78f),
                                    Color.Transparent,
                                    ObsidianBlack.copy(alpha = 0.88f)
                                )
                            )
                        )
                ) {
                    // Top Bar: Back, Title, Speed, Subtitles, Brightness/Volume, PiP
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                if (isFullscreen) onFullscreenChanged(false) else onBack()
                            },
                            modifier = Modifier.testTag("player_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = TextPrimary
                            )
                        }
                        Text(
                            text = currentMedia.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { showSpeedDialog = true },
                            modifier = Modifier.testTag("player_speed_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Speed,
                                contentDescription = "Playback speed",
                                tint = NeonCyan
                            )
                        }
                        IconButton(
                            onClick = { showSubtitleDialog = true },
                            modifier = Modifier.testTag("player_subtitles_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ClosedCaption,
                                contentDescription = "Select subtitles",
                                tint = if (selectedSubtitleId != "off") NeonCyan else TextPrimary
                            )
                        }
                        IconButton(
                            onClick = { showAudioBrightnessDialog = true },
                            modifier = Modifier.testTag("player_brightness_volume_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "Brightness and volume controls",
                                tint = TextPrimary
                            )
                        }
                        if (supportsPiP) {
                            IconButton(
                                onClick = { enterPiP() },
                                modifier = Modifier.testTag("player_pip_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PictureInPictureAlt,
                                    contentDescription = "Picture in Picture",
                                    tint = IceCyan
                                )
                            }
                        }
                    }

                    // Center Transport Row: Prev, -10s, Play/Pause, +10s, Next
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onPreviousEpisode,
                            enabled = playerSession.hasPrevious,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("player_prev_episode_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.SkipPrevious,
                                contentDescription = "Previous video",
                                tint = if (playerSession.hasPrevious) TextPrimary else TextPrimary.copy(alpha = 0.35f),
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                                hudIndicatorText = "-10s"
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("player_rewind_10_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Replay10,
                                contentDescription = "Rewind 10 seconds",
                                tint = TextPrimary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Surface(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .clickable {
                                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                }
                                .testTag("player_play_pause_button"),
                            shape = CircleShape,
                            color = NeonCyan
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = ObsidianBlack,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                exoPlayer.seekTo(exoPlayer.currentPosition + 10_000L)
                                hudIndicatorText = "+10s"
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("player_forward_10_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Forward10,
                                contentDescription = "Forward 10 seconds",
                                tint = TextPrimary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        IconButton(
                            onClick = onNextEpisode,
                            enabled = playerSession.hasNext,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("player_next_episode_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.SkipNext,
                                contentDescription = "Next video",
                                tint = if (playerSession.hasNext) TextPrimary else TextPrimary.copy(alpha = 0.35f),
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }

                    // Bottom Scrubber & Fullscreen Toggle
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        val sliderMax = durationMs.coerceAtLeast(1L).toFloat()
                        Slider(
                            value = currentPositionMs.coerceAtMost(durationMs.coerceAtLeast(0L)).toFloat(),
                            onValueChange = { targetMs ->
                                currentPositionMs = targetMs.toLong()
                                exoPlayer.seekTo(targetMs.toLong())
                            },
                            valueRange = 0f..sliderMax,
                            colors = SliderDefaults.colors(
                                thumbColor = NeonCyan,
                                activeTrackColor = NeonCyan,
                                inactiveTrackColor = TextPrimary.copy(alpha = 0.3f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(26.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${StorageManager.formatDuration(currentPositionMs)} / ${StorageManager.formatDuration(durationMs)} • ${playbackSpeed}x",
                                style = MaterialTheme.typography.labelMedium,
                                color = IceCyan
                            )
                            IconButton(
                                onClick = { onFullscreenChanged(!isFullscreen) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("player_fullscreen_button")
                            ) {
                                Icon(
                                    imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                    contentDescription = if (isFullscreen) "Exit fullscreen" else "Enter landscape fullscreen",
                                    tint = NeonCyan
                                )
                            }
                        }
                    }
                }
            }
        }

        // Portrait Info, Controls Summary & Up-Next Queue
        if (!isFullscreen && !isInPiPMode) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 680.dp),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        NeonGlassCard(highlighted = true) {
                            Text(
                                text = currentMedia.title,
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary
                            )
                            if (currentMedia.subtitle.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = currentMedia.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TechSpecChip(label = "SPEED ${playbackSpeed}x", accent = NeonCyan)
                                TechSpecChip(
                                    label = if (selectedSubtitleId == "off") "CC OFF" else "CC ON",
                                    accent = IceCyan
                                )
                                if (supportsPiP) {
                                    TechSpecChip(label = "PiP READY", accent = IceCyan)
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Tip: Swipe left side for brightness, right side for volume, double-tap left/right to skip ±10s.",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }

                    if (localVideos.isNotEmpty()) {
                        item {
                            Text(
                                text = "UP NEXT / MY VIDEOS (${localVideos.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = NeonCyan
                            )
                        }
                        items(localVideos, key = { it.uriString }) { video ->
                            val isCurrent = video.uriString == currentMedia.uriString
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable { onSelectLocalVideo(video) },
                                shape = MaterialTheme.shapes.medium,
                                color = if (isCurrent) DeepTealContainer else MidnightSurface,
                                border = BorderStroke(1.dp, if (isCurrent) NeonCyan else CyanBorder)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        tint = if (isCurrent) NeonCyan else TextSecondary
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = video.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (isCurrent) NeonCyan else TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${video.resolutionLabel} • ${StorageManager.formatDuration(video.durationMs)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Playback Speed Dialog (0.5x – 2.0x)
    if (showSpeedDialog) {
        AlertDialog(
            onDismissRequest = { showSpeedDialog = false },
            containerColor = ElevatedPanel,
            title = { Text("Playback Speed", color = TextPrimary) },
            text = {
                Column {
                    PLAYBACK_SPEEDS.forEach { speed ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    playbackSpeed = speed
                                    exoPlayer.playbackParameters = PlaybackParameters(speed)
                                    showSpeedDialog = false
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = playbackSpeed == speed,
                                onClick = {
                                    playbackSpeed = speed
                                    exoPlayer.playbackParameters = PlaybackParameters(speed)
                                    showSpeedDialog = false
                                },
                                colors = RadioButtonDefaults.colors(selectedColor = NeonCyan)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${speed}x" + if (speed == 1.0f) " (Normal)" else "",
                                color = TextPrimary
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSpeedDialog = false }) {
                    Text("Close", color = NeonCyan)
                }
            }
        )
    }

    // Subtitle Selection Dialog
    if (showSubtitleDialog) {
        AlertDialog(
            onDismissRequest = { showSubtitleDialog = false },
            containerColor = ElevatedPanel,
            title = { Text("Subtitles / Captions", color = TextPrimary) },
            text = {
                Column {
                    subtitleOptions.forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedSubtitleId = option.id
                                    val builder = exoPlayer.trackSelectionParameters.buildUpon()
                                    if (option.group == null) {
                                        builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                    } else {
                                        builder
                                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                            .setOverrideForType(
                                                TrackSelectionOverride(option.group, option.trackIndex)
                                            )
                                    }
                                    exoPlayer.trackSelectionParameters = builder.build()
                                    showSubtitleDialog = false
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedSubtitleId == option.id,
                                onClick = null,
                                colors = RadioButtonDefaults.colors(selectedColor = NeonCyan)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = option.label, color = TextPrimary)
                        }
                    }
                    if (subtitleOptions.size == 1) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "No embedded subtitle tracks detected in this video.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSubtitleDialog = false }) {
                    Text("Done", color = NeonCyan)
                }
            }
        )
    }

    // Precision Brightness & Volume Dialog
    if (showAudioBrightnessDialog) {
        AlertDialog(
            onDismissRequest = { showAudioBrightnessDialog = false },
            containerColor = ElevatedPanel,
            title = { Text("Brightness & Volume", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.BrightnessHigh, contentDescription = null, tint = NeonCyan)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Brightness ${(brightnessLevel * 100).toInt()}%", color = TextPrimary)
                    }
                    Slider(
                        value = brightnessLevel,
                        onValueChange = { applyBrightness(it) },
                        valueRange = 0.05f..1.0f,
                        colors = SliderDefaults.colors(thumbColor = NeonCyan, activeTrackColor = NeonCyan)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = NeonCyan)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Volume ${(volumeLevel * 100).toInt()}%", color = TextPrimary)
                    }
                    Slider(
                        value = volumeLevel,
                        onValueChange = { applyVolume(it) },
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(thumbColor = NeonCyan, activeTrackColor = NeonCyan)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showAudioBrightnessDialog = false }) {
                    Text("Done", color = NeonCyan)
                }
            }
        )
    }
}

@Composable
private fun PlayerEmptyLauncher(
    localVideos: List<LocalVideoItem>,
    onSelectLocalVideo: (LocalVideoItem) -> Unit,
    onPickLocalVideo: () -> Unit,
    modifier: Modifier = Modifier
) {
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
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    text = "VIDEO PLAYER",
                    style = MaterialTheme.typography.headlineMedium,
                    color = NeonCyan
                )
                Text(
                    text = "Media3 ExoPlayer • 0.5x–2x • PiP • Subtitles • Resume",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
            }
            if (localVideos.isEmpty()) {
                item {
                    NBEmptyState(
                        icon = Icons.Default.Movie,
                        title = "No Video Loaded",
                        subtitle = "Select a downloaded video from My Videos or pick any local video on your phone to launch Media3 ExoPlayer.",
                        action = {
                            Button(
                                onClick = onPickLocalVideo,
                                modifier = Modifier.testTag("player_pick_local_video_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = NeonCyan,
                                    contentColor = ObsidianBlack
                                )
                            ) {
                                Text("Open Local Video", fontWeight = FontWeight.Bold)
                            }
                        }
                    )
                }
            } else {
                item {
                    Button(
                        onClick = onPickLocalVideo,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("player_pick_local_video_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonCyan,
                            contentColor = ObsidianBlack
                        )
                    ) {
                        Icon(Icons.Default.Movie, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Open Another Local Video", fontWeight = FontWeight.Bold)
                    }
                }
                items(localVideos, key = { it.uriString }) { video ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.large)
                            .clickable { onSelectLocalVideo(video) },
                        shape = MaterialTheme.shapes.large,
                        color = MidnightSurface,
                        border = BorderStroke(1.dp, CyanBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = NeonCyan)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = video.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${video.resolutionLabel} • ${StorageManager.formatBytes(video.sizeBytes)} • ${StorageManager.formatDuration(video.durationMs)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
