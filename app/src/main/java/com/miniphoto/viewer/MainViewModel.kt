package com.miniphoto.viewer

import android.app.Application
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.miniphoto.viewer.data.Photo
import com.miniphoto.viewer.data.PhotoPage
import com.miniphoto.viewer.data.PhotoRepository
import com.miniphoto.viewer.data.mergeMediaByDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class DisplayMode {
    SYSTEM,
    LIGHT,
    DARK;

    companion object {
        fun fromStoredValue(value: String?): DisplayMode = entries.firstOrNull { it.name == value } ?: SYSTEM
    }
}

enum class ExternalOpenMode { VIEW, EDIT }

data class ExternalPhotoRequest(
    val photo: Photo,
    val mode: ExternalOpenMode,
)

data class GalleryUiState(
    val photos: List<Photo> = emptyList(),
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val hasMore: Boolean = true,
    val error: String? = null,
)

data class FolderMediaState(
    val bucketId: String? = null,
    val items: List<Photo> = emptyList(),
    val loading: Boolean = false,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = PhotoRepository(application)
    private val preferences = application.getSharedPreferences(SETTINGS_NAME, Context.MODE_PRIVATE)
    private val _uiState = MutableStateFlow(GalleryUiState())
    val uiState: StateFlow<GalleryUiState> = _uiState.asStateFlow()
    private val _folderMedia = MutableStateFlow(FolderMediaState())
    val folderMedia: StateFlow<FolderMediaState> = _folderMedia.asStateFlow()
    private val _externalPhotoRequest = MutableStateFlow<ExternalPhotoRequest?>(null)
    val externalPhotoRequest: StateFlow<ExternalPhotoRequest?> = _externalPhotoRequest.asStateFlow()
    private val _hasImagePermission = MutableStateFlow(false)
    val hasImagePermission: StateFlow<Boolean> = _hasImagePermission.asStateFlow()
    private val _hasVideoPermission = MutableStateFlow(false)
    val hasVideoPermission: StateFlow<Boolean> = _hasVideoPermission.asStateFlow()
    private val _hasFullVideoPermission = MutableStateFlow(false)
    val hasFullVideoPermission: StateFlow<Boolean> = _hasFullVideoPermission.asStateFlow()
    private val _hasWritePermission = MutableStateFlow(true)
    val hasWritePermission: StateFlow<Boolean> = _hasWritePermission.asStateFlow()
    private var pageJob: Job? = null
    private var folderJob: Job? = null
    private var observerJob: Job? = null
    private var nextPhotoOffset = 0
    private var nextVideoOffset = 0
    private var hasMorePhotos = true
    private var hasMoreVideos = true
    private val _displayMode = MutableStateFlow(
        DisplayMode.fromStoredValue(preferences.getString(DISPLAY_MODE_KEY, null))
    )
    val displayMode: StateFlow<DisplayMode> = _displayMode.asStateFlow()
    private val mediaObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            observerJob?.cancel()
            observerJob = viewModelScope.launch {
                delay(MEDIA_CHANGE_DEBOUNCE_MILLIS)
                if (_hasImagePermission.value || _hasVideoPermission.value) refresh()
            }
        }
    }

    init {
        repository.registerPhotoObserver(mediaObserver)
    }

    fun refresh() {
        pageJob?.cancel()
        val canReadImages = _hasImagePermission.value
        val canReadVideos = _hasVideoPermission.value
        nextPhotoOffset = 0
        nextVideoOffset = 0
        hasMorePhotos = canReadImages
        hasMoreVideos = canReadVideos
        val currentPhotos = _uiState.value.photos
        val refreshPhotoLimit = maxOf(PAGE_SIZE, currentPhotos.count { !it.isVideo })
        val refreshVideoLimit = maxOf(PAGE_SIZE, currentPhotos.count { it.isVideo })
        pageJob = viewModelScope.launch {
            _uiState.update { it.copy(loading = true, loadingMore = false, error = null) }
            try {
                val photoPage = if (canReadImages) {
                    loadPhotoPageSafely(offset = 0, limit = refreshPhotoLimit)
                } else {
                    PhotoPage(emptyList(), false)
                }
                val videoPage = if (canReadVideos) {
                    loadVideoPageSafely(offset = 0, limit = refreshVideoLimit)
                } else {
                    PhotoPage(emptyList(), false)
                }
                nextPhotoOffset = photoPage.photos.size
                nextVideoOffset = videoPage.photos.size
                hasMorePhotos = photoPage.hasMore
                hasMoreVideos = videoPage.hasMore
                _uiState.value = GalleryUiState(
                    photos = mergeMediaByDate(photoPage.photos, videoPage.photos),
                    hasMore = hasMorePhotos || hasMoreVideos,
                )
                _folderMedia.value.bucketId?.let { loadFolderMedia(it) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(loading = false, error = error.message ?: "無法讀取媒體")
                }
            }
        }
    }

    fun loadMore() {
        val state = _uiState.value
        val canLoadAny = _hasImagePermission.value || _hasVideoPermission.value
        if (!canLoadAny || state.loading || state.loadingMore || !state.hasMore || pageJob?.isActive == true) {
            return
        }
        pageJob = viewModelScope.launch {
            _uiState.update { it.copy(loadingMore = true, error = null) }
            try {
                val photoPage = if (_hasImagePermission.value && hasMorePhotos) {
                    loadPhotoPageSafely(offset = nextPhotoOffset, limit = PAGE_SIZE)
                } else {
                    PhotoPage(emptyList(), false)
                }
                val videoPage = if (_hasVideoPermission.value && hasMoreVideos) {
                    loadVideoPageSafely(offset = nextVideoOffset, limit = PAGE_SIZE)
                } else {
                    PhotoPage(emptyList(), false)
                }
                nextPhotoOffset += photoPage.photos.size
                nextVideoOffset += videoPage.photos.size
                hasMorePhotos = photoPage.hasMore
                hasMoreVideos = videoPage.hasMore
                _uiState.update { current ->
                    current.copy(
                        photos = mergeMediaByDate(current.photos, photoPage.photos + videoPage.photos),
                        loadingMore = false,
                        hasMore = hasMorePhotos || hasMoreVideos,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(loadingMore = false, error = error.message ?: "無法載入更多媒體")
                }
            }
        }
    }

    fun loadFolderMedia(bucketId: String?) {
        folderJob?.cancel()
        if (bucketId == null) {
            _folderMedia.value = FolderMediaState()
            return
        }
        val canReadImages = _hasImagePermission.value
        val canReadVideos = _hasVideoPermission.value
        folderJob = viewModelScope.launch {
            _folderMedia.update { current ->
                if (current.bucketId == bucketId) current.copy(loading = true)
                else FolderMediaState(bucketId = bucketId, loading = true)
            }
            try {
                val items = repository.loadFolderMedia(
                    bucketId = bucketId,
                    includeImages = canReadImages,
                    includeVideos = canReadVideos,
                )
                _folderMedia.value = FolderMediaState(
                    bucketId = bucketId,
                    items = items,
                    loading = false,
                )
            } catch (error: CancellationException) {
                throw error
            } catch (error: SecurityException) {
                val fallback = if (canReadImages) {
                    runCatching {
                        repository.loadFolderMedia(bucketId, includeImages = true, includeVideos = false)
                    }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
                _folderMedia.value = FolderMediaState(
                    bucketId = bucketId,
                    items = fallback,
                    loading = false,
                )
            }
        }
    }

    private suspend fun loadPhotoPageSafely(offset: Int, limit: Int): PhotoPage =
        try {
            repository.loadPhotos(offset = offset, limit = limit)
        } catch (error: SecurityException) {
            PhotoPage(emptyList(), false)
        }

    private suspend fun loadVideoPageSafely(offset: Int, limit: Int): PhotoPage =
        try {
            repository.loadVideos(offset = offset, limit = limit)
        } catch (error: SecurityException) {
            PhotoPage(emptyList(), false)
        }

    fun openExternalPhoto(uri: Uri, mode: ExternalOpenMode) {
        viewModelScope.launch {
            runCatching { repository.loadExternalPhoto(uri) }
                .onSuccess { _externalPhotoRequest.value = ExternalPhotoRequest(it, mode) }
                .onFailure { error ->
                    _uiState.update { it.copy(error = error.message ?: "無法開啟圖片") }
                }
        }
    }

    fun clearExternalPhoto() {
        _externalPhotoRequest.value = null
    }

    fun setImagePermission(granted: Boolean) {
        _hasImagePermission.value = granted
    }

    fun setVideoPermission(granted: Boolean) {
        _hasVideoPermission.value = granted
    }

    fun setFullVideoPermission(granted: Boolean) {
        _hasFullVideoPermission.value = granted
    }

    fun setWritePermission(granted: Boolean) {
        _hasWritePermission.value = granted
    }

    fun setDisplayMode(mode: DisplayMode) {
        _displayMode.value = mode
        preferences.edit().putString(DISPLAY_MODE_KEY, mode.name).apply()
    }

    override fun onCleared() {
        repository.unregisterPhotoObserver(mediaObserver)
        super.onCleared()
    }

    private companion object {
        const val PAGE_SIZE = 120
        const val MEDIA_CHANGE_DEBOUNCE_MILLIS = 350L
        const val SETTINGS_NAME = "mini_photo_settings"
        const val DISPLAY_MODE_KEY = "display_mode"
    }
}
