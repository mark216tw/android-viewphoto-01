package com.miniphoto.viewer.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.miniphoto.viewer.R
import com.miniphoto.viewer.data.Photo
import kotlinx.coroutines.Dispatchers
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
    val bitmap by produceState<Bitmap?>(initialValue = null, uri, requestWidth, requestHeight) {
        value = loadVideoThumbnail(context, uri, requestWidth, requestHeight)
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

@Composable
internal fun VideoPlayerPage(
    video: Photo,
    isActivePage: Boolean,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var playing by remember(video.id) { mutableStateOf(false) }
    var preparing by remember(video.id) { mutableStateOf(false) }
    var playbackError by remember(video.id) { mutableStateOf(false) }

    DisposableEffect(isActivePage) {
        if (!isActivePage) {
            playing = false
            preparing = false
        }
        onDispose {
            playing = false
            preparing = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .let { base ->
                if (playing && isActivePage) base else base.clickable(onClick = onTap)
            },
        contentAlignment = Alignment.Center,
    ) {
        when {
            playbackError -> {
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
                        OutlinedButton(onClick = {
                            playbackError = false
                            preparing = true
                            playing = true
                        }) {
                            Text(stringResource(R.string.video_play_retry), color = Color.White)
                        }
                        Button(onClick = { openVideoExternally(context, video) }) {
                            Text(stringResource(R.string.video_open_external))
                        }
                    }
                }
            }
            playing && isActivePage -> {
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
                            val controller = MediaController(viewContext)
                            controller.setAnchorView(container)
                            setMediaController(controller)
                            tag = video.uri
                            setOnPreparedListener { mediaPlayer ->
                                preparing = false
                                mediaPlayer.isLooping = false
                                start()
                                controller.show(3_000)
                            }
                            setOnCompletionListener {
                                playing = false
                                preparing = false
                            }
                            setOnErrorListener { _, _, _ ->
                                preparing = false
                                playing = false
                                playbackError = true
                                true
                            }
                            setVideoURI(video.uri)
                            requestFocus()
                        }
                        container.addView(videoView)
                        container.tag = videoView
                        container
                    },
                    update = { container ->
                        val videoView = container.tag as? VideoView ?: return@AndroidView
                        if (videoView.tag != video.uri) {
                            videoView.tag = video.uri
                            preparing = true
                            playbackError = false
                            videoView.setVideoURI(video.uri)
                            videoView.requestFocus()
                        }
                    },
                    onRelease = { container ->
                        (container.tag as? VideoView)?.stopPlayback()
                    },
                )
                if (preparing) {
                    CircularProgressIndicator(color = Color.White)
                }
            }
            else -> {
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
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.6f))
                        .clickable {
                            playbackError = false
                            preparing = true
                            playing = true
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.video_play_button),
                        tint = Color.White,
                        modifier = Modifier.size(44.dp),
                    )
                }
            }
        }
    }
}
