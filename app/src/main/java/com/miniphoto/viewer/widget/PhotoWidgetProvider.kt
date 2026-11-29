package com.miniphoto.viewer.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.RemoteViews
import com.miniphoto.viewer.MainActivity
import com.miniphoto.viewer.R
import com.miniphoto.viewer.data.Photo
import com.miniphoto.viewer.data.PhotoRepository
import com.miniphoto.viewer.util.hasImageReadPermission
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val widgetUpdateMutex = Mutex()
private const val CONTROLS_VISIBLE_MILLIS = 4_000L

private object WidgetControlsAutoHide {
    private val handler = Handler(Looper.getMainLooper())
    private val tasks = mutableMapOf<Int, Runnable>()

    fun schedule(context: Context, appWidgetId: Int) {
        val appContext = context.applicationContext
        handler.post {
            tasks.remove(appWidgetId)?.let(handler::removeCallbacks)
            val task = Runnable {
                tasks.remove(appWidgetId)
                appContext.sendBroadcast(
                    Intent(appContext, PhotoWidgetProvider::class.java).apply {
                        action = PhotoWidgetProvider.ACTION_HIDE_CONTROLS
                        putExtra(PhotoWidgetProvider.EXTRA_APP_WIDGET_ID, appWidgetId)
                    },
                )
            }
            tasks[appWidgetId] = task
            handler.postDelayed(task, CONTROLS_VISIBLE_MILLIS)
        }
    }

    fun cancel(appWidgetId: Int) {
        handler.post { tasks.remove(appWidgetId)?.let(handler::removeCallbacks) }
    }
}

class PhotoWidgetProvider : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_SHOW_CONTROLS -> {
                updateAsync(context) { showControls(context, intent) }
            }

            ACTION_HIDE_CONTROLS -> {
                updateAsync(context) { hideControls(context, intent) }
            }

            AppWidgetManager.ACTION_APPWIDGET_UPDATE -> {
                val appWidgetIds = intent
                    .getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS)
                    ?: intArrayOf()
                updateAsync(context) {
                    appWidgetIds.forEach { appWidgetId ->
                        PhotoWidgetStateStore(context).setControlsVisible(appWidgetId, false)
                        WidgetControlsAutoHide.cancel(appWidgetId)
                        renderWidget(context, appWidgetId)
                    }
                }
            }

            AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED -> {
                val appWidgetId = intent.getIntExtra(
                    AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID,
                )
                if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
                    super.onReceive(context, intent)
                } else {
                    updateAsync(context) {
                        PhotoWidgetStateStore(context).setControlsVisible(appWidgetId, false)
                        WidgetControlsAutoHide.cancel(appWidgetId)
                        renderWidget(context, appWidgetId)
                    }
                }
            }

            AppWidgetManager.ACTION_APPWIDGET_DELETED -> {
                intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS)
                    ?.forEach { PhotoWidgetStateStore(context).remove(it) }
                super.onReceive(context, intent)
            }

            else -> super.onReceive(context, intent)
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach {
            PhotoWidgetStateStore(context).remove(it)
            WidgetControlsAutoHide.cancel(it)
        }
    }

    private fun updateAsync(context: Context, block: suspend () -> Unit) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                widgetUpdateMutex.withLock { block() }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun showControls(context: Context, intent: Intent) {
        val appWidgetId = intent.getIntExtra(
            EXTRA_APP_WIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        )
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        PhotoWidgetStateStore(context).setControlsVisible(appWidgetId, true)
        renderWidget(context, appWidgetId)
        WidgetControlsAutoHide.schedule(context, appWidgetId)
    }

    private suspend fun hideControls(context: Context, intent: Intent) {
        val appWidgetId = intent.getIntExtra(
            EXTRA_APP_WIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        )
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        PhotoWidgetStateStore(context).setControlsVisible(appWidgetId, false)
        WidgetControlsAutoHide.cancel(appWidgetId)
        renderWidget(context, appWidgetId)
    }

    private suspend fun loadWidgetPhotos(context: Context): List<Photo>? =
        try {
            PhotoRepository(context).loadPhotos(offset = 0, limit = WIDGET_PHOTO_LIMIT).photos
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            null
        }

    private suspend fun renderWidget(
        context: Context,
        appWidgetId: Int,
        photosOverride: List<Photo>? = null,
    ) {
        val manager = AppWidgetManager.getInstance(context)
        if (appWidgetId !in manager.getAppWidgetIds(widgetComponent(context))) return

        val store = PhotoWidgetStateStore(context)
        val controlsVisible = store.controlsVisible(appWidgetId)
        val views = RemoteViews(context.packageName, R.layout.photo_widget)
        views.setOnClickPendingIntent(
            R.id.widget_root,
            openAppPendingIntent(context, appWidgetId),
        )
        views.setOnClickPendingIntent(
            R.id.widget_controls,
            actionPendingIntent(context, appWidgetId, ACTION_SHOW_CONTROLS),
        )
        views.setOnClickPendingIntent(
            R.id.widget_picker,
            openPickerPendingIntent(context, appWidgetId),
        )

        if (!context.hasImageReadPermission()) {
            showMessage(
                views = views,
                message = context.getString(R.string.widget_permission_required),
                controlsRowVisible = false,
                controlsVisible = false,
            )
            manager.updateAppWidget(appWidgetId, views)
            return
        }

        val photos = photosOverride ?: loadWidgetPhotos(context)

        if (photos == null) {
            showMessage(
                views = views,
                message = context.getString(R.string.widget_load_error),
                controlsRowVisible = true,
                controlsVisible = controlsVisible,
            )
            manager.updateAppWidget(appWidgetId, views)
            return
        }

        if (photos.isEmpty()) {
            store.setPhotoId(appWidgetId, PhotoWidgetStateStore.NO_PHOTO_ID)
            store.setPhotoIndex(appWidgetId, 0)
            showMessage(
                views = views,
                message = context.getString(R.string.widget_empty),
                controlsRowVisible = true,
                controlsVisible = controlsVisible,
            )
            manager.updateAppWidget(appWidgetId, views)
            return
        }

        val layout = CollageLayouts.byId(store.layoutId(appWidgetId))
        val framePhotoIds = resolveFramePhotoIds(
            store = store,
            appWidgetId = appWidgetId,
            layout = layout,
            photos = photos,
        )
        val (targetWidthPx, targetHeightPx) = widgetTargetSizePx(context, manager, appWidgetId)
        val bitmap = runCatching {
            CollageRenderer.render(
                context = context,
                photos = photos,
                layout = layout,
                framePhotoIds = framePhotoIds,
                targetWidthPx = targetWidthPx,
                targetHeightPx = targetHeightPx,
            )
        }.getOrNull()

        if (bitmap == null) {
            showMessage(
                views = views,
                message = context.getString(R.string.widget_load_error),
                controlsRowVisible = true,
                controlsVisible = controlsVisible,
            )
        } else {
            views.setImageViewBitmap(R.id.widget_image, bitmap)
            views.setViewVisibility(R.id.widget_image, View.VISIBLE)
            views.setViewVisibility(R.id.widget_message, View.GONE)
            views.setViewVisibility(R.id.widget_controls, View.VISIBLE)
            applyControlsVisibility(views, controlsVisible)
            views.setContentDescription(
                R.id.widget_image,
                context.getString(
                    R.string.widget_collage_content_description,
                    context.getString(layout.nameRes),
                ),
            )
        }
        manager.updateAppWidget(appWidgetId, views)
    }

    private fun widgetTargetSizePx(
        context: Context,
        manager: AppWidgetManager,
        appWidgetId: Int,
    ): Pair<Int, Int> {
        val options = manager.getAppWidgetOptions(appWidgetId)
        return calculateWidgetBitmapSize(
            minWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH),
            maxWidthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH),
            minHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT),
            maxHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT),
            isPortrait = context.resources.configuration.orientation ==
                Configuration.ORIENTATION_PORTRAIT,
            density = context.resources.displayMetrics.density,
            fallbackEdgePx = WIDGET_BITMAP_EDGE_PX,
        )
    }

    private fun resolveFramePhotoIds(
        store: PhotoWidgetStateStore,
        appWidgetId: Int,
        layout: CollageLayoutSpec,
        photos: List<Photo>,
    ): List<Long> {
        val framePhotoIds = MutableList(layout.frameCount) { frameIndex ->
            store.framePhotoId(appWidgetId, frameIndex)
        }
        if (layout.id == CollageLayouts.SINGLE &&
            framePhotoIds[0] == PhotoWidgetStateStore.NO_PHOTO_ID &&
            !store.hasPhotoId(appWidgetId) &&
            store.photoIndex(appWidgetId) > 0
        ) {
            photos.getOrNull(store.photoIndex(appWidgetId))?.let {
                framePhotoIds[0] = it.id
            }
        }
        return framePhotoIds
    }

    private fun showMessage(
        views: RemoteViews,
        message: String,
        controlsRowVisible: Boolean,
        controlsVisible: Boolean,
    ) {
        views.setViewVisibility(R.id.widget_image, View.GONE)
        views.setViewVisibility(R.id.widget_message, View.VISIBLE)
        views.setTextViewText(R.id.widget_message, message)
        views.setViewVisibility(
            R.id.widget_controls,
            if (controlsRowVisible) View.VISIBLE else View.GONE,
        )
        applyControlsVisibility(views, controlsVisible)
    }

    private fun applyControlsVisibility(views: RemoteViews, visible: Boolean) {
        val visibility = if (visible) View.VISIBLE else View.INVISIBLE
        views.setViewVisibility(R.id.widget_picker, visibility)
    }

    private fun actionPendingIntent(
        context: Context,
        appWidgetId: Int,
        action: String,
    ): PendingIntent {
        val intent = Intent(context, PhotoWidgetProvider::class.java).apply {
            this.action = action
            putExtra(EXTRA_APP_WIDGET_ID, appWidgetId)
        }
        return PendingIntent.getBroadcast(
            context,
            appWidgetId * REQUEST_CODE_STRIDE + SHOW_CONTROLS_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun openPickerPendingIntent(context: Context, appWidgetId: Int): PendingIntent {
        val intent = Intent(context, WidgetPhotoPickerActivity::class.java).apply {
            putExtra(EXTRA_APP_WIDGET_ID, appWidgetId)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return PendingIntent.getActivity(
            context,
            appWidgetId * REQUEST_CODE_STRIDE + PICKER_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun openAppPendingIntent(context: Context, appWidgetId: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            appWidgetId * REQUEST_CODE_STRIDE + OPEN_APP_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun widgetComponent(context: Context): ComponentName =
        ComponentName(context, PhotoWidgetProvider::class.java)

    companion object {
        const val ACTION_SHOW_CONTROLS = "com.miniphoto.viewer.widget.action.SHOW_CONTROLS"
        const val ACTION_HIDE_CONTROLS = "com.miniphoto.viewer.widget.action.HIDE_CONTROLS"
        const val EXTRA_APP_WIDGET_ID = "com.miniphoto.viewer.widget.extra.APP_WIDGET_ID"

        const val WIDGET_PHOTO_LIMIT = 500
        private const val WIDGET_BITMAP_EDGE_PX = 512
        private const val REQUEST_CODE_STRIDE = 10
        private const val OPEN_APP_CODE = 6
        private const val PICKER_CODE = 7
        private const val SHOW_CONTROLS_CODE = 4
    }
}
