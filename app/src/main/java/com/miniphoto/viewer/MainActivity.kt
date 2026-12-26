package com.miniphoto.viewer

import android.Manifest
import android.app.RecoverableSecurityException
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.miniphoto.viewer.ui.GalleryApp
import com.miniphoto.viewer.ui.theme.MiniPhotoTheme
import com.miniphoto.viewer.util.hasFullVideoReadPermission
import com.miniphoto.viewer.util.hasImageReadPermission
import com.miniphoto.viewer.util.hasVideoReadPermission
import com.miniphoto.viewer.util.mediaReadPermissions
import com.miniphoto.viewer.widget.PhotoWidgetUpdater
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()
    private var pendingRecoverableDeleteUri: Uri? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        handleExternalIntent(intent)
        setContent {
            val displayMode by viewModel.displayMode.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (displayMode) {
                DisplayMode.SYSTEM -> systemDark
                DisplayMode.LIGHT -> false
                DisplayMode.DARK -> true
            }
            var photoViewerVisible by remember { mutableStateOf(false) }
            var photoViewerControlsVisible by remember { mutableStateOf(true) }
            val photoViewerFullscreen = photoViewerVisible && !photoViewerControlsVisible
            val view = LocalView.current
            SideEffect {
                val statusBarStyle = when {
                    photoViewerVisible -> SystemBarStyle.dark(AndroidColor.BLACK)
                    darkTheme -> SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    else -> SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                }
                val navigationBarStyle = when {
                    photoViewerVisible -> SystemBarStyle.dark(AndroidColor.BLACK)
                    darkTheme -> SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    else -> SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = statusBarStyle,
                    navigationBarStyle = navigationBarStyle,
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    window.isNavigationBarContrastEnforced = !photoViewerVisible
                }
                @Suppress("DEPRECATION")
                if (photoViewerVisible) {
                    window.statusBarColor = AndroidColor.BLACK
                    window.navigationBarColor = AndroidColor.BLACK
                }
                WindowCompat.getInsetsController(window, view).apply {
                    val useLightIcons = !darkTheme && !photoViewerVisible
                    isAppearanceLightStatusBars = useLightIcons
                    isAppearanceLightNavigationBars = useLightIcons
                }
            }
            LaunchedEffect(photoViewerVisible, photoViewerFullscreen) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                if (photoViewerFullscreen) {
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                } else {
                    controller.show(WindowInsetsCompat.Type.systemBars())
                }
                if (!photoViewerVisible) {
                    requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
            }

            MiniPhotoTheme(darkTheme = darkTheme) {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                val folderMedia by viewModel.folderMedia.collectAsStateWithLifecycle()
                val externalPhotoRequest by viewModel.externalPhotoRequest.collectAsStateWithLifecycle()
                val permissionGranted by viewModel.hasImagePermission.collectAsStateWithLifecycle()
                val videoPermissionGranted by viewModel.hasVideoPermission.collectAsStateWithLifecycle()
                val fullVideoPermissionGranted by viewModel.hasFullVideoPermission.collectAsStateWithLifecycle()
                val writePermissionGranted by viewModel.hasWritePermission.collectAsStateWithLifecycle()
                var pendingDeleteUri by remember { mutableStateOf<Uri?>(null) }
                val permissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions()
                ) {
                    val imageGranted = hasImagePermission()
                    val videoGranted = hasVideoPermission()
                    val fullVideoGranted = hasFullVideoPermission()
                    viewModel.setImagePermission(imageGranted)
                    viewModel.setVideoPermission(videoGranted)
                    viewModel.setFullVideoPermission(fullVideoGranted)
                    if (imageGranted || videoGranted) viewModel.refresh()
                    PhotoWidgetUpdater.requestUpdate(this@MainActivity)
                }
                val writePermissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { granted -> viewModel.setWritePermission(granted) }
                val deleteLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.StartIntentSenderForResult()
                ) { result ->
                    val pendingUri = pendingRecoverableDeleteUri
                    pendingRecoverableDeleteUri = null
                    if (result.resultCode == RESULT_OK) {
                        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q && pendingUri != null) {
                            retryDeleteOnAndroid10(pendingUri)
                        } else {
                            viewModel.refresh()
                        }
                    }
                }
                LaunchedEffect(writePermissionGranted) {
                    if (writePermissionGranted) {
                        pendingDeleteUri?.let { uri ->
                            pendingDeleteUri = null
                            deletePhoto(uri, deleteLauncher::launch)
                        }
                    }
                }

                GalleryApp(
                    state = state,
                    folderMedia = folderMedia,
                    hasPermission = permissionGranted || videoPermissionGranted,
                    hasVideoPermission = videoPermissionGranted,
                    hasFullVideoPermission = fullVideoPermissionGranted,
                    loadFolderMedia = viewModel::loadFolderMedia,
                    requestPermission = { permissionLauncher.launch(mediaReadPermissions()) },
                    refresh = viewModel::refresh,
                    loadMore = viewModel::loadMore,
                    share = { sharePhoto(it) },
                    delete = { uri ->
                        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P && !writePermissionGranted) {
                            pendingDeleteUri = uri
                            writePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        } else {
                            deletePhoto(uri, deleteLauncher::launch)
                        }
                    },
                    externalPhotoRequest = externalPhotoRequest,
                    clearExternalPhoto = viewModel::clearExternalPhoto,
                    displayMode = displayMode,
                    setDisplayMode = viewModel::setDisplayMode,
                    setPhotoViewerVisible = { photoViewerVisible = it },
                    setPhotoViewerControlsVisible = { photoViewerControlsVisible = it },
                    toggleViewerOrientation = ::toggleViewerOrientation,
                    finishExternal = ::finishExternal,
                    externalEditSaved = ::finishExternalEdit,
                    writePermissionGranted = writePermissionGranted,
                    requestWritePermission = {
                        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
                            writePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        }
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val imageGranted = hasImagePermission()
        val videoGranted = hasVideoPermission()
        val fullVideoGranted = hasFullVideoPermission()
        viewModel.setImagePermission(imageGranted)
        viewModel.setVideoPermission(videoGranted)
        viewModel.setFullVideoPermission(fullVideoGranted)
        viewModel.setWritePermission(hasWritePermission())
        if (imageGranted || videoGranted) viewModel.refresh()
        PhotoWidgetUpdater.requestUpdate(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleExternalIntent(intent)
    }

    private fun handleExternalIntent(intent: Intent?) {
        val mode = when (intent?.action) {
            Intent.ACTION_VIEW -> ExternalOpenMode.VIEW
            Intent.ACTION_EDIT -> ExternalOpenMode.EDIT
            Intent.ACTION_SEND -> ExternalOpenMode.VIEW
            else -> return
        }
        val uri = if (intent.action == Intent.ACTION_SEND) {
            IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
        } else {
            intent.data
        }
        uri?.let { viewModel.openExternalPhoto(it, mode) }
    }

    private fun finishExternal() {
        setResult(RESULT_CANCELED)
        finish()
    }

    private fun toggleViewerOrientation() {
        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        requestedOrientation = if (isLandscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    private fun finishExternalEdit(uri: Uri) {
        setResult(RESULT_OK, Intent().apply {
            data = uri
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        })
        finish()
    }

    private fun hasImagePermission(): Boolean = hasImageReadPermission()

    private fun hasVideoPermission(): Boolean = hasVideoReadPermission()

    private fun hasFullVideoPermission(): Boolean = hasFullVideoReadPermission()

    private fun hasWritePermission(): Boolean = Build.VERSION.SDK_INT > Build.VERSION_CODES.P ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
            PackageManager.PERMISSION_GRANTED

    private fun sharePhoto(uri: Uri) {
        val mimeType = contentResolver.getType(uri) ?: "image/*"
        val chooserTitle = if (mimeType.startsWith("video/")) "分享影片" else "分享圖片"
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }, chooserTitle))
    }

    private fun deletePhoto(uri: Uri, launchRequest: (IntentSenderRequest) -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val sender = MediaStore.createDeleteRequest(contentResolver, listOf(uri)).intentSender
                launchRequest(IntentSenderRequest.Builder(sender).build())
            } catch (error: SecurityException) {
                showDeleteError("無法請求刪除圖片")
            }
            return
        }
        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
            deletePhotoOnAndroid10(uri, launchRequest)
            return
        }
        lifecycleScope.launch {
            try {
                val deleted = withContext(kotlinx.coroutines.Dispatchers.IO) {
                    contentResolver.delete(uri, null, null)
                }
                if (deleted > 0) viewModel.refresh() else showDeleteError("找不到要刪除的圖片")
            } catch (error: SecurityException) {
                showDeleteError("沒有刪除圖片的權限")
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun deletePhotoOnAndroid10(uri: Uri, launchRequest: (IntentSenderRequest) -> Unit) {
        lifecycleScope.launch {
            try {
                val deleted = withContext(kotlinx.coroutines.Dispatchers.IO) {
                    contentResolver.delete(uri, null, null)
                }
                if (deleted > 0) viewModel.refresh() else showDeleteError("找不到要刪除的圖片")
            } catch (error: RecoverableSecurityException) {
                pendingRecoverableDeleteUri = uri
                launchRequest(IntentSenderRequest.Builder(error.userAction.actionIntent.intentSender).build())
            } catch (error: SecurityException) {
                showDeleteError("沒有刪除圖片的權限")
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun retryDeleteOnAndroid10(uri: Uri) {
        lifecycleScope.launch {
            try {
                val deleted = withContext(kotlinx.coroutines.Dispatchers.IO) {
                    contentResolver.delete(uri, null, null)
                }
                if (deleted > 0) viewModel.refresh() else showDeleteError("找不到要刪除的圖片")
            } catch (error: SecurityException) {
                showDeleteError("沒有刪除圖片的權限")
            }
        }
    }

    private fun showDeleteError(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}
