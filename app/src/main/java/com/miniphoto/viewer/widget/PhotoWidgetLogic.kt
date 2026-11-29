package com.miniphoto.viewer.widget

import kotlin.math.max
import kotlin.math.roundToInt

internal fun clampPhotoIndex(index: Int, photoCount: Int): Int = when {
    photoCount <= 0 -> 0
    index < 0 -> 0
    index >= photoCount -> photoCount - 1
    else -> index
}

internal fun stepPhotoIndex(index: Int, photoCount: Int, step: Int): Int =
    clampPhotoIndex(index + step, photoCount)

internal fun resolveSelectedPhotoIndex(
    photoIds: List<Long>,
    selectedId: Long,
    legacyIndex: Int,
    hasStoredId: Boolean,
): Int {
    if (photoIds.isEmpty()) return 0
    if (!hasStoredId) {
        return if (legacyIndex <= 0) 0 else clampPhotoIndex(legacyIndex, photoIds.size)
    }
    if (selectedId < 0L) return 0
    val index = photoIds.indexOf(selectedId)
    return if (index >= 0) index else 0
}

internal fun resolveFramePhotoIndex(
    photoIds: List<Long>,
    frameIndex: Int,
    selectedId: Long,
): Int {
    if (photoIds.isEmpty()) return -1
    if (selectedId != PhotoWidgetStateStore.NO_PHOTO_ID) {
        val index = photoIds.indexOf(selectedId)
        if (index >= 0) return index
    }
    return frameIndex.coerceIn(0, photoIds.lastIndex)
}

internal fun calculateWidgetBitmapSize(
    minWidthDp: Int,
    maxWidthDp: Int,
    minHeightDp: Int,
    maxHeightDp: Int,
    isPortrait: Boolean,
    density: Float,
    fallbackEdgePx: Int,
): Pair<Int, Int> {
    val fallback = fallbackEdgePx.coerceAtLeast(1)
    if (density <= 0f) return fallback to fallback

    val widthDp = if (isPortrait) minWidthDp else maxWidthDp
    val heightDp = if (isPortrait) maxHeightDp else minHeightDp
    if (widthDp <= 0 || heightDp <= 0) return fallback to fallback

    val widthPx = (widthDp * density).roundToInt().coerceAtLeast(1)
    val heightPx = (heightDp * density).roundToInt().coerceAtLeast(1)
    return widthPx to heightPx
}

internal fun calculateSampleSize(width: Int, height: Int, targetEdgePx: Int): Int {
    if (width <= 0 || height <= 0 || targetEdgePx <= 0) return 1
    val maxEdge = max(width, height)
    var sample = 1
    while (maxEdge / (sample * 2) >= targetEdgePx) {
        sample *= 2
    }
    return sample
}
