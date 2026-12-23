package com.miniphoto.viewer.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.miniphoto.viewer.R
import com.miniphoto.viewer.data.Photo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

private val videoThumbnailCache = object : LruCache<String, Bitmap>(24 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
}

internal fun formatDuration(durationMillis: Long): String {
    val totalSeconds = (durationMillis / 1_000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

internal fun openVideoExternally(context: Context, video: Photo) {
    val mimeType = video.mimeType.takeIf { it.startsWith("video/") } ?: "video/*"
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(video.uri, mimeType)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.video_open_external)))
    }.onFailure {
        Toast.makeText(context, R.string.video_no_external_app, Toast.LENGTH_SHORT).show()
    }
}

private suspend fun loadVideoThumbnail(context: Context, uri: Uri, width: Int, height: Int): Bitmap? =
    withContext(Dispatchers.IO) {
        val cacheKey = "${uri}_${width}x$height"
        videoThumbnailCache.get(cacheKey)?.let { return@withContext it }
        val bitmap = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.loadThumbnail(uri, Size(width, height), null)
            } else {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                } finally {
                    retriever.release()
                }
            }
        }.getOrNull()
        if (bitmap != null) {
            videoThumbnailCache.put(cacheKey, bitmap)
        }
        bitmap
    }

@Composable
internal fun VideoThumbnail(
    uri: Uri,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    requestWidth: Int = 360,
    requestHeight: Int = 360,
    backgroundColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    placeholderTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    val context = LocalContext.current
    val cacheKey = "${uri}_${requestWidth}x$requestHeight"
    val cachedBitmap = remember(cacheKey) { videoThumbnailCache.get(cacheKey) }
    val bitmap by produceState(initialValue = cachedBitmap, uri, requestWidth, requestHeight) {
        if (value == null) {
            value = loadVideoThumbnail(context, uri, requestWidth, requestHeight)
        }
    }
    Box(
        modifier = modifier.background(backgroundColor),
        contentAlignment = Alignment.Center,
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Videocam,
                contentDescription = contentDescription,
                tint = placeholderTint,
                modifier = Modifier.size(32.dp),
            )
        }
    }
}

private const val AUTO_HIDE_CONTROLS_DELAY_MS = 3_000L
private const val DOUBLE_TAP_SEEK_MS = 10_000L
private const val SEEK_FEEDBACK_DURATION_MS = 700L

private enum class PlaybackState {
    IDLE,
    PREPARING,
    PLAYING,
    PAUSED,
    COMPLETED,
    ERROR,
}

@Composable
internal fun VideoPlayerPage(
    video: Photo,
    isActivePage: Boolean,
    controlsVisible: Boolean,
    bottomBarHeight: Dp = 0.dp,
    onControlsVisibilityChange: (Boolean) -> Unit,
    onPlayingChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val safeDrawingInsets = WindowInsets.safeDrawing
    val horizontalSafePadding = with(density) {
        maxOf(
            safeDrawingInsets.getLeft(this, layoutDirection),
            safeDrawingInsets.getRight(this, layoutDirection),
        ).toDp()
    }
    var playbackState by remember(video.id) { mutableStateOf(PlaybackState.IDLE) }
    var isMuted by remember(video.id) { mutableStateOf(false) }
    var positionMs by remember(video.id) { mutableLongStateOf(0L) }
    var durationMs by remember(video.id) { mutableLongStateOf(video.durationMillis.coerceAtLeast(0L)) }
    var isSeeking by remember(video.id) { mutableStateOf(false) }
    var seekFraction by remember(video.id) { mutableFloatStateOf(0f) }
    var videoViewRef by remember(video.id) { mutableStateOf<VideoView?>(null) }
    var mediaPlayerRef by remember(video.id) { mutableStateOf<MediaPlayer?>(null) }
    var controlInteractionTick by remember(video.id) { mutableIntStateOf(0) }
    var seekFeedbackSeconds by remember(video.id) { mutableStateOf<Int?>(null) }
    var seekFeedbackTick by remember(video.id) { mutableIntStateOf(0) }
    var isFirstFrameRendered by remember(video.id) { mutableStateOf(false) }

    val hasActiveVideo = playbackState != PlaybackState.IDLE && playbackState != PlaybackState.ERROR
    val isPlayingOrPreparing = playbackState == PlaybackState.PLAYING || playbackState == PlaybackState.PREPARING

    fun applyVolume(player: MediaPlayer?, muted: Boolean) {
        val vol = if (muted) 0f else 1f
        runCatching { player?.setVolume(vol, vol) }
    }

    fun seekBy(deltaMs: Long) {
        val view = videoViewRef ?: return
        val total = view.duration.toLong().takeIf { it > 0L } ?: durationMs
        if (total <= 0L) return
        val current = if (playbackState == PlaybackState.COMPLETED) total else view.currentPosition.toLong().coerceAtLeast(0L)
        val targetMs = (current + deltaMs).coerceIn(0L, total)
        view.seekTo(targetMs.toInt())
        positionMs = targetMs
        durationMs = total
        if (playbackState == PlaybackState.COMPLETED && targetMs < total) {
            playbackState = PlaybackState.PAUSED
        }
        seekFeedbackSeconds = if (deltaMs > 0L) 10 else -10
        seekFeedbackTick++
        controlInteractionTick++
    }

    fun startFromIdle() {
        positionMs = 0L
        isFirstFrameRendered = false
        playbackState = PlaybackState.PREPARING
        controlInteractionTick++
    }

    fun togglePlayPauseOrReplay() {
        when (playbackState) {
            PlaybackState.IDLE -> startFromIdle()
            PlaybackState.PLAYING -> {
                videoViewRef?.pause()
                playbackState = PlaybackState.PAUSED
                controlInteractionTick++
            }
            PlaybackState.PAUSED -> {
                videoViewRef?.start()
                playbackState = PlaybackState.PLAYING
                controlInteractionTick++
            }
            PlaybackState.COMPLETED -> {
                val view = videoViewRef
                if (view != null) {
                    view.seekTo(0)
                    view.start()
                    positionMs = 0L
                    playbackState = PlaybackState.PLAYING
                } else {
                    startFromIdle()
                }
                controlInteractionTick++
            }
            PlaybackState.PREPARING, PlaybackState.ERROR -> Unit
        }
    }

    DisposableEffect(isActivePage) {
        if (!isActivePage) {
            playbackState = PlaybackState.IDLE
            isFirstFrameRendered = false
            seekFeedbackSeconds = null
            mediaPlayerRef = null
        }
        onDispose {
            playbackState = PlaybackState.IDLE
            isFirstFrameRendered = false
            seekFeedbackSeconds = null
            videoViewRef = null
            mediaPlayerRef = null
        }
    }

    LaunchedEffect(playbackState, isFirstFrameRendered) {
        if (playbackState == PlaybackState.PLAYING && !isFirstFrameRendered) {
            delay(500L)
            isFirstFrameRendered = true
        }
    }

    LaunchedEffect(mediaPlayerRef, isMuted) {
        applyVolume(mediaPlayerRef, isMuted)
    }

    LaunchedEffect(isActivePage, isPlayingOrPreparing) {
        onPlayingChange(isActivePage && isPlayingOrPreparing)
    }

    LaunchedEffect(videoViewRef, playbackState, isActivePage, isSeeking) {
        val view = videoViewRef ?: return@LaunchedEffect
        if (playbackState != PlaybackState.PLAYING || !isActivePage) return@LaunchedEffect
        while (true) {
            if (!isSeeking) {
                val dur = view.duration.toLong()
                if (dur > 0L) durationMs = dur
                val pos = view.currentPosition.toLong().coerceAtLeast(0L)
                positionMs = if (durationMs > 0L) pos.coerceAtMost(durationMs) else pos
                if (!view.isPlaying && playbackState == PlaybackState.PLAYING) {
                    playbackState = PlaybackState.PAUSED
                }
            }
            delay(250L)
        }
    }

    LaunchedEffect(
        playbackState,
        isActivePage,
        controlsVisible,
        isSeeking,
        controlInteractionTick,
    ) {
        if (playbackState == PlaybackState.PLAYING && isActivePage && controlsVisible && !isSeeking) {
            delay(AUTO_HIDE_CONTROLS_DELAY_MS)
            onControlsVisibilityChange(false)
        }
    }

    LaunchedEffect(seekFeedbackTick) {
        if (seekFeedbackSeconds != null) {
            delay(SEEK_FEEDBACK_DURATION_MS)
            seekFeedbackSeconds = null
        }
    }

    val currentControlsVisible by rememberUpdatedState(controlsVisible)
    val currentPlaybackState by rememberUpdatedState(playbackState)
    val currentOnControlsVisibilityChange by rememberUpdatedState(onControlsVisibilityChange)
    val currentSeekBy by rememberUpdatedState(::seekBy)

    val gestureModifier = if (hasActiveVideo && isActivePage) {
        Modifier.pointerInput(video.id) {
            detectTapGestures(
                onTap = {
                    val nextVisible = !currentControlsVisible
                    currentOnControlsVisibilityChange(nextVisible)
                    if (nextVisible) controlInteractionTick++
                },
                onDoubleTap = { offset ->
                    if (currentPlaybackState == PlaybackState.PREPARING) return@detectTapGestures
                    val isForward = offset.x >= size.width / 2f
                    currentSeekBy(if (isForward) DOUBLE_TAP_SEEK_MS else -DOUBLE_TAP_SEEK_MS)
                },
            )
        }
    } else {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = { onControlsVisibilityChange(!controlsVisible) },
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .then(gestureModifier),
        contentAlignment = Alignment.Center,
    ) {
        if (playbackState == PlaybackState.ERROR) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.video_play_error),
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLarge,
                )
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { startFromIdle() }) {
                        Text(stringResource(R.string.video_play_retry), color = Color.White)
                    }
                    Button(onClick = { openVideoExternally(context, video) }) {
                        Text(stringResource(R.string.video_open_external))
                    }
                }
            }
        } else {
            if (hasActiveVideo && isActivePage) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { viewContext ->
                        val container = FrameLayout(viewContext).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                        }
                        val videoView = VideoView(viewContext).apply {
                            layoutParams = FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.WRAP_CONTENT,
                                Gravity.CENTER,
                            )
                            tag = video.uri
                            setOnPreparedListener { mediaPlayer ->
                                mediaPlayerRef = mediaPlayer
                                mediaPlayer.isLooping = false
                                mediaPlayer.setOnInfoListener { _, what, _ ->
                                    if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                                        isFirstFrameRendered = true
                                        true
                                    } else {
                                        false
                                    }
                                }
                                applyVolume(mediaPlayer, isMuted)
                                val dur = mediaPlayer.duration.toLong()
                                if (dur > 0L) durationMs = dur
                                positionMs = 0L
                                start()
                                playbackState = PlaybackState.PLAYING
                                onControlsVisibilityChange(true)
                                controlInteractionTick++
                            }
                            setOnCompletionListener {
                                val finalDuration = duration.toLong().takeIf { it > 0L } ?: durationMs
                                if (finalDuration > 0L) {
                                    durationMs = finalDuration
                                    positionMs = finalDuration
                                }
                                playbackState = PlaybackState.COMPLETED
                                onControlsVisibilityChange(true)
                            }
                            setOnErrorListener { _, _, _ ->
                                mediaPlayerRef = null
                                isFirstFrameRendered = false
                                playbackState = PlaybackState.ERROR
                                true
                            }
                            setVideoURI(video.uri)
                            requestFocus()
                        }
                        container.addView(videoView)
                        container.tag = videoView
                        videoViewRef = videoView
                        container
                    },
                    update = { container ->
                        val videoView = container.tag as? VideoView ?: return@AndroidView
                        if (videoViewRef !== videoView) {
                            videoViewRef = videoView
                        }
                        if (videoView.tag != video.uri) {
                            videoView.tag = video.uri
                            mediaPlayerRef = null
                            isFirstFrameRendered = false
                            positionMs = 0L
                            durationMs = video.durationMillis.coerceAtLeast(0L)
                            playbackState = PlaybackState.PREPARING
                            videoView.setVideoURI(video.uri)
                            videoView.requestFocus()
                        }
                    },
                    onRelease = { container ->
                        (container.tag as? VideoView)?.stopPlayback()
                        videoViewRef = null
                        mediaPlayerRef = null
                        isFirstFrameRendered = false
                    },
                )
            }

            if (!hasActiveVideo || !isActivePage || !isFirstFrameRendered) {
                VideoThumbnail(
                    uri = video.uri,
                    contentDescription = video.name,
                    contentScale = ContentScale.Fit,
                    requestWidth = 1080,
                    requestHeight = 1080,
                    backgroundColor = Color.Black,
                    placeholderTint = Color.White,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            if (hasActiveVideo && isActivePage) {
                if (playbackState == PlaybackState.PREPARING) {
                    CircularProgressIndicator(color = Color.White)
                }

                seekFeedbackSeconds?.let { seconds ->
                    val isForward = seconds > 0
                    Box(
                        modifier = Modifier
                            .align(if (isForward) Alignment.CenterEnd else Alignment.CenterStart)
                            .padding(horizontal = 32.dp)
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isForward) Icons.Rounded.Forward10 else Icons.Rounded.Replay10,
                            contentDescription = stringResource(
                                if (isForward) R.string.video_seek_forward_10 else R.string.video_seek_backward_10,
                            ),
                            tint = Color.White,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                }

                AnimatedVisibility(
                    visible = controlsVisible && playbackState != PlaybackState.PREPARING,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(40.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (playbackState != PlaybackState.COMPLETED) {
                            CenterCircleButton(
                                size = 52.dp,
                                onClick = { seekBy(-DOUBLE_TAP_SEEK_MS) },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Replay10,
                                    contentDescription = stringResource(R.string.video_seek_backward_10),
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }
                        CenterCircleButton(
                            size = 72.dp,
                            onClick = ::togglePlayPauseOrReplay,
                        ) {
                            val icon = when (playbackState) {
                                PlaybackState.PLAYING -> Icons.Rounded.Pause
                                PlaybackState.COMPLETED -> Icons.Rounded.Replay
                                else -> Icons.Rounded.PlayArrow
                            }
                            val description = when (playbackState) {
                                PlaybackState.PLAYING -> R.string.video_pause_button
                                PlaybackState.COMPLETED -> R.string.video_replay_button
                                else -> R.string.video_play_button
                            }
                            Icon(
                                imageVector = icon,
                                contentDescription = stringResource(description),
                                tint = Color.White,
                                modifier = Modifier.size(40.dp),
                            )
                        }
                        if (playbackState != PlaybackState.COMPLETED) {
                            CenterCircleButton(
                                size = 52.dp,
                                onClick = { seekBy(DOUBLE_TAP_SEEK_MS) },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Forward10,
                                    contentDescription = stringResource(R.string.video_seek_forward_10),
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = controlsVisible && playbackState != PlaybackState.PREPARING,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .then(
                            if (isPlayingOrPreparing) {
                                Modifier.windowInsetsPadding(
                                    WindowInsets.navigationBars.only(WindowInsetsSides.Bottom),
                                )
                            } else {
                                Modifier.padding(bottom = bottomBarHeight)
                            },
                        )
                        .padding(horizontal = horizontalSafePadding + 12.dp, vertical = 8.dp),
                ) {
                    val displayPositionMs = if (isSeeking && durationMs > 0L) {
                        (seekFraction * durationMs).toLong()
                    } else {
                        positionMs
                    }
                    val sliderValue = if (isSeeking) {
                        seekFraction
                    } else if (durationMs > 0L) {
                        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    VideoPlaybackControlBar(
                        playbackState = playbackState,
                        isMuted = isMuted,
                        positionMs = displayPositionMs,
                        durationMs = durationMs,
                        sliderValue = sliderValue,
                        onTogglePlay = ::togglePlayPauseOrReplay,
                        onToggleMute = {
                            isMuted = !isMuted
                            controlInteractionTick++
                        },
                        onSeekChange = { fraction ->
                            isSeeking = true
                            seekFraction = fraction.coerceIn(0f, 1f)
                            controlInteractionTick++
                        },
                        onSeekFinish = {
                            val view = videoViewRef
                            if (view != null && durationMs > 0L) {
                                val targetMs = (seekFraction * durationMs).toLong().coerceIn(0L, durationMs)
                                view.seekTo(targetMs.toInt())
                                positionMs = targetMs
                                if (playbackState == PlaybackState.COMPLETED && targetMs < durationMs) {
                                    playbackState = PlaybackState.PAUSED
                                }
                            }
                            isSeeking = false
                            controlInteractionTick++
                        },
                    )
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CenterCircleButton(
                        size = 76.dp,
                        onClick = ::startFromIdle,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.video_play_button),
                            tint = Color.White,
                            modifier = Modifier.size(46.dp),
                        )
                    }
                    if (durationMs > 0L) {
                        Text(
                            text = formatDuration(durationMs),
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.Black.copy(alpha = 0.45f))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CenterCircleButton(
    size: Dp,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.48f))
            .border(width = 1.dp, color = Color.White.copy(alpha = 0.35f), shape = CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun VideoPlaybackControlBar(
    playbackState: PlaybackState,
    isMuted: Boolean,
    positionMs: Long,
    durationMs: Long,
    sliderValue: Float,
    onTogglePlay: () -> Unit,
    onToggleMute: () -> Unit,
    onSeekChange: (Float) -> Unit,
    onSeekFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val seekBarDescription = stringResource(R.string.video_seek_bar)
    val playIcon = when (playbackState) {
        PlaybackState.PLAYING -> Icons.Rounded.Pause
        PlaybackState.COMPLETED -> Icons.Rounded.Replay
        else -> Icons.Rounded.PlayArrow
    }
    val playDescription = when (playbackState) {
        PlaybackState.PLAYING -> R.string.video_pause_button
        PlaybackState.COMPLETED -> R.string.video_replay_button
        else -> R.string.video_play_button
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.45f))
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        IconButton(onClick = onTogglePlay) {
            Icon(
                imageVector = playIcon,
                contentDescription = stringResource(playDescription),
                tint = Color.White,
            )
        }
        Text(
            text = formatDuration(positionMs),
            color = Color.White,
            style = MaterialTheme.typography.labelMedium,
        )
        Slider(
            value = sliderValue,
            onValueChange = onSeekChange,
            onValueChangeFinished = onSeekFinish,
            enabled = durationMs > 0L,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White,
                inactiveTrackColor = Color.White.copy(alpha = 0.35f),
            ),
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp)
                .semantics { contentDescription = seekBarDescription },
        )
        Text(
            text = formatDuration(durationMs),
            color = Color.White,
            style = MaterialTheme.typography.labelMedium,
        )
        IconButton(onClick = onToggleMute) {
            Icon(
                imageVector = if (isMuted) {
                    Icons.AutoMirrored.Rounded.VolumeOff
                } else {
                    Icons.AutoMirrored.Rounded.VolumeUp
                },
                contentDescription = stringResource(
                    if (isMuted) R.string.video_unmute_button else R.string.video_mute_button,
                ),
                tint = Color.White,
            )
        }
    }
}
