package com.miniphoto.viewer.widget

import android.content.Context

internal class PhotoWidgetStateStore(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun layoutId(appWidgetId: Int): String =
        preferences.getString(layoutIdKey(appWidgetId), null) ?: CollageLayouts.SINGLE

    fun setLayoutId(appWidgetId: Int, layoutId: String) {
        preferences.edit().putString(layoutIdKey(appWidgetId), layoutId).apply()
    }

    fun photoIndex(appWidgetId: Int): Int = preferences.getInt(indexKey(appWidgetId), 0)

    fun setPhotoIndex(appWidgetId: Int, index: Int) {
        preferences.edit().putInt(indexKey(appWidgetId), index).apply()
    }

    fun hasPhotoId(appWidgetId: Int): Boolean = preferences.contains(photoIdKey(appWidgetId))

    fun photoId(appWidgetId: Int): Long = preferences.getLong(photoIdKey(appWidgetId), NO_PHOTO_ID)

    fun setPhotoId(appWidgetId: Int, photoId: Long) {
        preferences.edit().putLong(photoIdKey(appWidgetId), photoId).apply()
    }

    fun framePhotoId(appWidgetId: Int, frameIndex: Int): Long {
        val key = framePhotoIdKey(appWidgetId, frameIndex)
        if (preferences.contains(key)) {
            return preferences.getLong(key, NO_PHOTO_ID)
        }
        return if (frameIndex == 0) photoId(appWidgetId) else NO_PHOTO_ID
    }

    fun setFramePhotoIds(appWidgetId: Int, photoIds: List<Long>) {
        val edit = preferences.edit()
        photoIds.forEachIndexed { index, photoId ->
            edit.putLong(framePhotoIdKey(appWidgetId, index), photoId)
        }
        val prefix = framePhotoIdPrefix(appWidgetId)
        preferences.all.keys
            .filter { it.startsWith(prefix) }
            .forEach { key ->
                val index = key.removePrefix(prefix).toIntOrNull()
                if (index == null || index >= photoIds.size) edit.remove(key)
            }
        edit.remove(photoIdKey(appWidgetId))
        edit.apply()
    }

    fun controlsVisible(appWidgetId: Int): Boolean =
        preferences.getBoolean(controlsVisibleKey(appWidgetId), false)

    fun setControlsVisible(appWidgetId: Int, visible: Boolean) {
        preferences.edit().putBoolean(controlsVisibleKey(appWidgetId), visible).apply()
    }

    fun remove(appWidgetId: Int) {
        val edit = preferences.edit()
            .remove(indexKey(appWidgetId))
            .remove(photoIdKey(appWidgetId))
            .remove(controlsVisibleKey(appWidgetId))
            .remove(layoutIdKey(appWidgetId))
        val prefix = framePhotoIdPrefix(appWidgetId)
        preferences.all.keys
            .filter { it.startsWith(prefix) }
            .forEach(edit::remove)
        edit.apply()
    }

    private fun indexKey(appWidgetId: Int): String = "photo_index_$appWidgetId"

    private fun photoIdKey(appWidgetId: Int): String = "photo_id_$appWidgetId"

    private fun controlsVisibleKey(appWidgetId: Int): String = "controls_visible_$appWidgetId"

    private fun layoutIdKey(appWidgetId: Int): String = "layout_id_$appWidgetId"

    private fun framePhotoIdPrefix(appWidgetId: Int): String = "frame_photo_id_${appWidgetId}_"

    private fun framePhotoIdKey(appWidgetId: Int, frameIndex: Int): String =
        "${framePhotoIdPrefix(appWidgetId)}$frameIndex"

    companion object {
        const val NO_PHOTO_ID = -1L

        private const val PREFERENCES_NAME = "photo_widget_state"
    }
}
