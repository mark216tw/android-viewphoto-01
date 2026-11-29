package com.miniphoto.viewer.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.miniphoto.viewer.ui.theme.MiniPhotoTheme
import com.miniphoto.viewer.util.hasImageReadPermission
import com.miniphoto.viewer.util.imageReadPermissions

class WidgetPhotoPickerActivity : ComponentActivity() {
    private val viewModel: WidgetPhotoPickerViewModel by viewModels()
    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appWidgetId = intent.getIntExtra(
            PhotoWidgetProvider.EXTRA_APP_WIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        )
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        viewModel.initialize(appWidgetId)
        enableEdgeToEdge()
        val darkTheme = storeDisplayModeIsDark()
        setContent {
            MiniPhotoTheme(darkTheme = darkTheme) {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                var hasPermission by remember { mutableStateOf(hasImageReadPermission()) }
                val permissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions(),
                ) {
                    hasPermission = hasImageReadPermission()
                }
                LaunchedEffect(hasPermission) {
                    if (hasPermission) viewModel.load()
                }
                WidgetPhotoPickerScreen(
                    state = state,
                    hasPermission = hasPermission,
                    requestPermission = { permissionLauncher.launch(imageReadPermissions()) },
                    onSelectLayout = viewModel::selectLayout,
                    onSelectFrame = viewModel::selectFrame,
                    onSelectPhoto = viewModel::assignPhoto,
                    onRetry = viewModel::load,
                    onClose = { finish() },
                    onDone = ::saveAndClose,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val newAppWidgetId = intent.getIntExtra(
            PhotoWidgetProvider.EXTRA_APP_WIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        )
        if (newAppWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        if (newAppWidgetId != appWidgetId) {
            appWidgetId = newAppWidgetId
            recreate()
        }
    }

    private fun saveAndClose() {
        val state = viewModel.uiState.value
        if (state.framePhotoIds.isEmpty()) {
            finish()
            return
        }
        val store = PhotoWidgetStateStore(this)
        store.setLayoutId(appWidgetId, state.layout.id)
        store.setFramePhotoIds(appWidgetId, state.framePhotoIds)
        PhotoWidgetUpdater.requestUpdate(this)
        setResult(RESULT_OK)
        finish()
    }

    private fun storeDisplayModeIsDark(): Boolean {
        val mode = getSharedPreferences(SETTINGS_NAME, Context.MODE_PRIVATE)
            .getString(DISPLAY_MODE_KEY, null)
        return when (mode) {
            "LIGHT" -> false
            "DARK" -> true
            else -> resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        }
    }

    private companion object {
        const val SETTINGS_NAME = "mini_photo_settings"
        const val DISPLAY_MODE_KEY = "display_mode"
    }
}
