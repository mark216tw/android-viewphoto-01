package com.miniphoto.viewer.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoWidgetLogicTest {
    @Test
    fun `negative index clamps to first photo`() {
        assertEquals(0, clampPhotoIndex(-3, 5))
    }

    @Test
    fun `index past the end clamps to last photo`() {
        assertEquals(4, clampPhotoIndex(9, 5))
    }

    @Test
    fun `empty photo list clamps to zero`() {
        assertEquals(0, clampPhotoIndex(2, 0))
    }

    @Test
    fun `index inside bounds is unchanged`() {
        assertEquals(2, clampPhotoIndex(2, 5))
    }

    @Test
    fun `next from the last photo stays on the last photo`() {
        assertEquals(4, stepPhotoIndex(4, 5, 1))
    }

    @Test
    fun `previous from the first photo stays on the first photo`() {
        assertEquals(0, stepPhotoIndex(0, 5, -1))
    }

    @Test
    fun `stepping forward moves one photo`() {
        assertEquals(3, stepPhotoIndex(2, 5, 1))
    }

    @Test
    fun `pinned photo keeps its index when a newer photo is inserted`() {
        val ids = listOf(99L, 7L, 5L, 3L)
        assertEquals(2, resolveSelectedPhotoIndex(ids, selectedId = 5L, legacyIndex = 1, hasStoredId = true))
    }

    @Test
    fun `follow newest resolves to the first photo`() {
        val ids = listOf(99L, 7L, 5L)
        assertEquals(0, resolveSelectedPhotoIndex(ids, selectedId = -1L, legacyIndex = 2, hasStoredId = true))
    }

    @Test
    fun `deleted pinned photo falls back to the newest photo`() {
        val ids = listOf(99L, 7L, 5L)
        assertEquals(0, resolveSelectedPhotoIndex(ids, selectedId = 42L, legacyIndex = 1, hasStoredId = true))
    }

    @Test
    fun `legacy position above zero maps to the same index`() {
        val ids = listOf(99L, 7L, 5L, 3L)
        assertEquals(2, resolveSelectedPhotoIndex(ids, selectedId = -1L, legacyIndex = 2, hasStoredId = false))
    }

    @Test
    fun `legacy position zero follows the newest photo`() {
        val ids = listOf(99L, 7L, 5L)
        assertEquals(0, resolveSelectedPhotoIndex(ids, selectedId = -1L, legacyIndex = 0, hasStoredId = false))
    }

    @Test
    fun `legacy position past the end is clamped`() {
        val ids = listOf(99L, 7L, 5L)
        assertEquals(2, resolveSelectedPhotoIndex(ids, selectedId = -1L, legacyIndex = 9, hasStoredId = false))
    }

    @Test
    fun `empty list always resolves to zero`() {
        assertEquals(0, resolveSelectedPhotoIndex(emptyList(), selectedId = 5L, legacyIndex = 3, hasStoredId = true))
    }

    @Test
    fun `sample size keeps decoded image at or above target`() {
        assertEquals(4, calculateSampleSize(4000, 3000, 512))
        assertEquals(4, calculateSampleSize(2048, 1536, 512))
    }

    @Test
    fun `sample size stays one when no shrinking is needed`() {
        assertEquals(1, calculateSampleSize(640, 480, 512))
        assertEquals(1, calculateSampleSize(1000, 1000, 512))
    }

    @Test
    fun `sample size handles invalid input`() {
        assertEquals(1, calculateSampleSize(0, 480, 512))
        assertEquals(1, calculateSampleSize(640, 480, 0))
    }

    @Test
    fun `preset ids are unique`() {
        val ids = CollageLayouts.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun `every preset has at least one valid frame`() {
        CollageLayouts.all.forEach { layout ->
            assertTrue(layout.frameCount >= 1)
            layout.frames.forEach { frame ->
                assertTrue(frame.points.size >= 3)
                frame.points.forEach { point ->
                    assertTrue(point.x in 0f..1f)
                    assertTrue(point.y in 0f..1f)
                }
            }
        }
    }

    @Test
    fun `default preset is a single frame`() {
        assertEquals(CollageLayouts.SINGLE, CollageLayouts.default.id)
        assertEquals(1, CollageLayouts.default.frameCount)
    }

    @Test
    fun `unknown layout id falls back to default`() {
        assertEquals(CollageLayouts.SINGLE, CollageLayouts.byId("missing").id)
        assertEquals(CollageLayouts.SINGLE, CollageLayouts.byId(null).id)
    }

    @Test
    fun `frame resolution uses the explicit photo`() {
        assertEquals(
            2,
            resolveFramePhotoIndex(listOf(99L, 7L, 5L), frameIndex = 0, selectedId = 5L),
        )
    }

    @Test
    fun `unassigned frame follows its frame index`() {
        val ids = listOf(99L, 7L, 5L, 3L)
        assertEquals(0, resolveFramePhotoIndex(ids, frameIndex = 0, selectedId = -1L))
        assertEquals(2, resolveFramePhotoIndex(ids, frameIndex = 2, selectedId = -1L))
    }

    @Test
    fun `frame index past the end uses the last photo`() {
        assertEquals(
            2,
            resolveFramePhotoIndex(listOf(99L, 7L, 5L), frameIndex = 9, selectedId = -1L),
        )
    }

    @Test
    fun `deleted photo falls back to the frame index`() {
        assertEquals(
            1,
            resolveFramePhotoIndex(listOf(99L, 7L, 5L), frameIndex = 1, selectedId = 42L),
        )
    }

    @Test
    fun `empty photo list has no frame photo`() {
        assertEquals(-1, resolveFramePhotoIndex(emptyList(), frameIndex = 0, selectedId = 5L))
    }

    @Test
    fun `portrait widget uses min width and max height`() {
        val size = calculateWidgetBitmapSize(
            minWidthDp = 200,
            maxWidthDp = 300,
            minHeightDp = 100,
            maxHeightDp = 180,
            isPortrait = true,
            density = 2f,
            fallbackEdgePx = 512,
        )
        assertEquals(400 to 360, size)
    }

    @Test
    fun `landscape widget uses max width and min height`() {
        val size = calculateWidgetBitmapSize(
            minWidthDp = 200,
            maxWidthDp = 300,
            minHeightDp = 100,
            maxHeightDp = 180,
            isPortrait = false,
            density = 2f,
            fallbackEdgePx = 512,
        )
        assertEquals(600 to 200, size)
    }

    @Test
    fun `missing widget dimensions fall back to a square`() {
        val size = calculateWidgetBitmapSize(
            minWidthDp = 0,
            maxWidthDp = 0,
            minHeightDp = 0,
            maxHeightDp = 0,
            isPortrait = true,
            density = 2f,
            fallbackEdgePx = 512,
        )
        assertEquals(512 to 512, size)
    }

    @Test
    fun `invalid density falls back to a square`() {
        val size = calculateWidgetBitmapSize(
            minWidthDp = 200,
            maxWidthDp = 300,
            minHeightDp = 100,
            maxHeightDp = 180,
            isPortrait = true,
            density = 0f,
            fallbackEdgePx = 512,
        )
        assertEquals(512 to 512, size)
    }

    @Test
    fun `widget size never drops below one pixel`() {
        val size = calculateWidgetBitmapSize(
            minWidthDp = 1,
            maxWidthDp = 1,
            minHeightDp = 1,
            maxHeightDp = 1,
            isPortrait = true,
            density = 0.1f,
            fallbackEdgePx = 512,
        )
        assertEquals(1 to 1, size)
    }
}
