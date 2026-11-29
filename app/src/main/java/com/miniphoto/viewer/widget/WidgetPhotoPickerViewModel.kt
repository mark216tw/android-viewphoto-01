package com.miniphoto.viewer.widget

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.miniphoto.viewer.data.Photo
import com.miniphoto.viewer.data.PhotoRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WidgetPhotoPickerUiState(
    val photos: List<Photo> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
)

class WidgetPhotoPickerViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = PhotoRepository(application)
    private val _uiState = MutableStateFlow(WidgetPhotoPickerUiState())
    val uiState: StateFlow<WidgetPhotoPickerUiState> = _uiState.asStateFlow()

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = null) }
            try {
                val photos = repository.loadPhotos(
                    offset = 0,
                    limit = PhotoWidgetProvider.WIDGET_PHOTO_LIMIT,
                ).photos
                _uiState.value = WidgetPhotoPickerUiState(photos = photos)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(loading = false, error = error.message ?: "無法讀取圖片")
                }
            }
        }
    }
}
