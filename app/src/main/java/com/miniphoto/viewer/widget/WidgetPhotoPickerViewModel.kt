package com.miniphoto.viewer.widget

import android.app.Application
import android.appwidget.AppWidgetManager
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.miniphoto.viewer.R
import com.miniphoto.viewer.data.Photo
import com.miniphoto.viewer.data.PhotoRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class WidgetPhotoPickerUiState(
    val photos: List<Photo> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val layout: CollageLayoutSpec = CollageLayouts.default,
    val framePhotoIds: List<Long> = emptyList(),
    val activeFrame: Int = 0,
    val preview: Bitmap? = null,
)

class WidgetPhotoPickerViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = PhotoRepository(application)
    private val _uiState = MutableStateFlow(WidgetPhotoPickerUiState())
    val uiState: StateFlow<WidgetPhotoPickerUiState> = _uiState.asStateFlow()

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private var previewJob: Job? = null

    fun initialize(appWidgetId: Int) {
        if (this.appWidgetId == appWidgetId) return
        this.appWidgetId = appWidgetId
        val store = PhotoWidgetStateStore(getApplication())
        val layout = CollageLayouts.byId(store.layoutId(appWidgetId))
        val framePhotoIds = List(layout.frameCount) { frameIndex ->
            store.framePhotoId(appWidgetId, frameIndex)
        }
        _uiState.update {
            it.copy(
                layout = layout,
                framePhotoIds = framePhotoIds,
                activeFrame = 0,
                loading = true,
                error = null,
                preview = null,
            )
        }
        refreshPreview()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null) }
            try {
                val photos = repository.loadPhotos(
                    offset = 0,
                    limit = PhotoWidgetProvider.WIDGET_PHOTO_LIMIT,
                ).photos
                _uiState.update {
                    it.copy(photos = photos, loading = false, error = null)
                }
                refreshPreview()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        loading = false,
                        error = error.message
                            ?: getApplication<Application>().getString(R.string.picker_load_error_title),
                    )
                }
            }
        }
    }

    fun selectLayout(layout: CollageLayoutSpec) {
        _uiState.update { state ->
            if (state.layout.id == layout.id) return@update state
            val framePhotoIds = List(layout.frameCount) { frameIndex ->
                state.framePhotoIds.getOrElse(frameIndex) { PhotoWidgetStateStore.NO_PHOTO_ID }
            }
            state.copy(
                layout = layout,
                framePhotoIds = framePhotoIds,
                activeFrame = state.activeFrame.coerceIn(0, layout.frameCount - 1),
            )
        }
        refreshPreview()
    }

    fun selectFrame(frameIndex: Int) {
        _uiState.update { state ->
            if (frameIndex !in 0 until state.layout.frameCount) {
                state
            } else {
                state.copy(activeFrame = frameIndex)
            }
        }
    }

    fun assignPhoto(photo: Photo) {
        _uiState.update { state ->
            if (state.framePhotoIds.isEmpty()) return@update state
            val active = state.activeFrame.coerceIn(0, state.framePhotoIds.lastIndex)
            val framePhotoIds = state.framePhotoIds.toMutableList()
            framePhotoIds[active] = photo.id
            val nextIndex = (active + 1) % framePhotoIds.size
            val nextActive = if (framePhotoIds[nextIndex] == PhotoWidgetStateStore.NO_PHOTO_ID) {
                nextIndex
            } else {
                active
            }
            state.copy(framePhotoIds = framePhotoIds, activeFrame = nextActive)
        }
        refreshPreview()
    }

    private fun refreshPreview() {
        previewJob?.cancel()
        val state = _uiState.value
        if (state.photos.isEmpty() || state.framePhotoIds.isEmpty()) {
            _uiState.update { it.copy(preview = null) }
            return
        }
        previewJob = viewModelScope.launch(Dispatchers.IO) {
            val bitmap = runCatching {
                CollageRenderer.render(
                    context = getApplication(),
                    photos = state.photos,
                    layout = state.layout,
                    framePhotoIds = state.framePhotoIds,
                    targetWidthPx = PREVIEW_SIZE_PX,
                    targetHeightPx = PREVIEW_SIZE_PX,
                )
            }.getOrNull()
            if (!isActive) {
                bitmap?.recycle()
                return@launch
            }
            _uiState.update { it.copy(preview = bitmap) }
        }
    }

    private companion object {
        const val PREVIEW_SIZE_PX = 512
    }
}
