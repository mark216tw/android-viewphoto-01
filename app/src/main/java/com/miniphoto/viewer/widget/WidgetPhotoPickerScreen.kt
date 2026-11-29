package com.miniphoto.viewer.widget

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.miniphoto.viewer.R
import com.miniphoto.viewer.data.Photo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WidgetPhotoPickerScreen(
    state: WidgetPhotoPickerUiState,
    hasPermission: Boolean,
    requestPermission: () -> Unit,
    onSelectLayout: (CollageLayoutSpec) -> Unit,
    onSelectFrame: (Int) -> Unit,
    onSelectPhoto: (Photo) -> Unit,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    onDone: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.picker_title)) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.picker_back),
                        )
                    }
                },
                actions = {
                    TextButton(
                        onClick = onDone,
                        enabled = state.photos.isNotEmpty(),
                    ) {
                        Text(stringResource(R.string.picker_done))
                    }
                },
            )
        },
    ) { padding ->
        when {
            !hasPermission -> PickerMessageState(
                title = stringResource(R.string.picker_permission_title),
                message = stringResource(R.string.picker_permission_message),
                action = stringResource(R.string.picker_permission_action),
                onClick = requestPermission,
                modifier = Modifier.padding(padding),
            )
            state.loading && state.photos.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }
            state.error != null && state.photos.isEmpty() -> PickerMessageState(
                title = stringResource(R.string.picker_load_error_title),
                message = state.error,
                action = stringResource(R.string.picker_retry),
                onClick = onRetry,
                modifier = Modifier.padding(padding),
            )
            state.photos.isEmpty() -> PickerMessageState(
                title = stringResource(R.string.picker_empty_title),
                message = stringResource(R.string.picker_empty_message),
                action = stringResource(R.string.picker_refresh),
                onClick = onRetry,
                modifier = Modifier.padding(padding),
            )
            else -> PickerContent(
                state = state,
                onSelectLayout = onSelectLayout,
                onSelectFrame = onSelectFrame,
                onSelectPhoto = onSelectPhoto,
                modifier = Modifier.padding(padding),
            )
        }
    }
}

@Composable
private fun PickerContent(
    state: WidgetPhotoPickerUiState,
    onSelectLayout: (CollageLayoutSpec) -> Unit,
    onSelectFrame: (Int) -> Unit,
    onSelectPhoto: (Photo) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        SectionTitle(stringResource(R.string.picker_layout_section))
        LayoutSelector(
            selectedLayout = state.layout,
            onSelectLayout = onSelectLayout,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            val preview = state.preview
            if (preview != null) {
                val image = remember(preview) { preview.asImageBitmap() }
                androidx.compose.foundation.Image(
                    bitmap = image,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                LayoutThumbnail(
                    layout = state.layout,
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                )
            }
        }
        SectionTitle(stringResource(R.string.picker_frame_section))
        FrameStrip(
            state = state,
            onSelectFrame = onSelectFrame,
        )
        Text(
            text = stringResource(R.string.picker_tap_frame_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        PickerGrid(
            photos = state.photos,
            selectedPhotoId = resolvedFramePhotoId(state, state.activeFrame),
            onSelect = onSelectPhoto,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
    )
}

@Composable
private fun LayoutSelector(
    selectedLayout: CollageLayoutSpec,
    onSelectLayout: (CollageLayoutSpec) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(CollageLayouts.all, key = { it.id }) { layout ->
            val selected = layout.id == selectedLayout.id
            val shape = RoundedCornerShape(12.dp)
            Column(
                modifier = Modifier
                    .width(84.dp)
                    .clip(shape)
                    .background(
                        if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                    )
                    .then(
                        if (selected) {
                            Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape)
                        } else {
                            Modifier
                        },
                    )
                    .clickable(
                        onClickLabel = stringResource(layout.nameRes),
                        onClick = { onSelectLayout(layout) },
                    )
                    .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                LayoutThumbnail(
                    layout = layout,
                    modifier = Modifier.size(56.dp),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(layout.nameRes),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun LayoutThumbnail(
    layout: CollageLayoutSpec,
    modifier: Modifier = Modifier,
) {
    val frameColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
    val borderColor = MaterialTheme.colorScheme.primary
    Canvas(modifier = modifier) {
        val stroke = 1.5.dp.toPx()
        layout.frames.forEach { frame ->
            val path = Path()
            frame.points.forEachIndexed { index, point ->
                val x = point.x * size.width
                val y = point.y * size.height
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, color = frameColor)
            drawPath(path, color = borderColor, style = Stroke(width = stroke))
        }
    }
}

@Composable
private fun FrameStrip(
    state: WidgetPhotoPickerUiState,
    onSelectFrame: (Int) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(state.layout.frameCount) { index ->
            val active = index == state.activeFrame
            val photoId = resolvedFramePhotoId(state, index)
            val photo = state.photos.firstOrNull { it.id == photoId }
            val label = stringResource(R.string.picker_frame_label, index + 1)
            val shape = RoundedCornerShape(8.dp)
            Column(
                modifier = Modifier
                    .width(76.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClickLabel = label) { onSelectFrame(index) }
                    .padding(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(shape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .then(
                            if (active) {
                                Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape)
                            } else {
                                Modifier
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (photo != null) {
                        AsyncImage(
                            model = photo.uri,
                            contentDescription = photo.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Image,
                            contentDescription = stringResource(R.string.picker_photo_placeholder),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun PickerGrid(
    photos: List<Photo>,
    selectedPhotoId: Long,
    onSelect: (Photo) -> Unit,
    modifier: Modifier = Modifier,
) {
    val gridState = rememberLazyGridState()
    LaunchedEffect(photos, selectedPhotoId) {
        val index = photos.indexOfFirst { it.id == selectedPhotoId }
        if (index >= 0) gridState.scrollToItem(index)
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(108.dp),
        state = gridState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 6.dp, end = 6.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        items(photos, key = { it.id }) { photo ->
            val selected = photo.id == selectedPhotoId
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(124.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .then(
                        if (selected) {
                            Modifier.border(
                                width = 3.dp,
                                color = MaterialTheme.colorScheme.primary,
                                shape = RoundedCornerShape(6.dp),
                            )
                        } else {
                            Modifier
                        },
                    )
                    .clickable { onSelect(photo) },
            ) {
                AsyncImage(
                    model = photo.uri,
                    contentDescription = photo.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = stringResource(R.string.picker_selected),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(24.dp),
                    )
                }
            }
        }
    }
}

private fun resolvedFramePhotoId(
    state: WidgetPhotoPickerUiState,
    frameIndex: Int,
): Long {
    val photoIds = state.photos.map { it.id }
    val index = resolveFramePhotoIndex(
        photoIds = photoIds,
        frameIndex = frameIndex,
        selectedId = state.framePhotoIds.getOrElse(frameIndex) {
            PhotoWidgetStateStore.NO_PHOTO_ID
        },
    )
    return photoIds.getOrNull(index) ?: PhotoWidgetStateStore.NO_PHOTO_ID
}

@Composable
private fun PickerMessageState(
    title: String,
    message: String,
    action: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Image,
            contentDescription = null,
            modifier = Modifier.size(72.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(20.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(message, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(24.dp))
        Button(onClick = onClick) { Text(action) }
    }
}
