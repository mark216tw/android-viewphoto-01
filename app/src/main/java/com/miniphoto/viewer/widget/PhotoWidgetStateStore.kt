package com.miniphoto.viewer.widget

import android.content.Context

internal class PhotoWidgetStateStore(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun photoIndex(appWidgetId: Int): Int = preferences.getInt(indexKey(appWidgetId), 0)

    fun setPhotoIndex(appWidgetId: Int, index: Int) {
        preferences.edit().putInt(indexKey(appWidgetId), index).apply()
    }

    fun hasPhotoId(appWidgetId: Int): Boolean = preferences.contains(photoIdKey(appWidgetId))

    fun photoId(appWidgetId: Int): Long = preferences.getLong(photoIdKey(appWidgetId), NO_PHOTO_ID)

    fun setPhotoId(appWidgetId: Int, photoId: Long) {
        preferences.edit().putLong(photoIdKey(appWidgetId), photoId).apply()
    }

    fun controlsVisible(appWidgetId: Int): Boolean =
        preferences.getBoolean(controlsVisibleKey(appWidgetId), false)

    fun setControlsVisible(appWidgetId: Int, visible: Boolean) {
        preferences.edit().putBoolean(controlsVisibleKey(appWidgetId), visible).apply()
    }

    fun remove(appWidgetId: Int) {
        preferences.edit()
            .remove(indexKey(appWidgetId))
            .remove(photoIdKey(appWidgetId))
            .remove(controlsVisibleKey(appWidgetId))
            .apply()
    }

    private fun indexKey(appWidgetId: Int): String = "photo_index_$appWidgetId"

    private fun photoIdKey(appWidgetId: Int): String = "photo_id_$appWidgetId"

    private fun controlsVisibleKey(appWidgetId: Int): String = "controls_visible_$appWidgetId"

    companion object {
        const val NO_PHOTO_ID = -1L

        private const val PREFERENCES_NAME = "photo_widget_state"
    }
}
