package com.miniphoto.viewer.widget

import androidx.annotation.StringRes
import com.miniphoto.viewer.R

data class NormalizedPoint(val x: Float, val y: Float)

data class CollageFrame(val points: List<NormalizedPoint>)

data class CollageLayoutSpec(
    val id: String,
    @StringRes val nameRes: Int,
    val frames: List<CollageFrame>,
) {
    val frameCount: Int get() = frames.size
}

object CollageLayouts {
    const val SINGLE = "single"
    const val TWO_HORIZONTAL = "two_horizontal"
    const val TWO_VERTICAL = "two_vertical"
    const val ONE_LARGE_TWO_SMALL = "one_large_two_small"
    const val ONE_LARGE_THREE_SMALL = "one_large_three_small"
    const val GRID_2X2 = "grid_2x2"
    const val GRID_3X3 = "grid_3x3"

    val all: List<CollageLayoutSpec> = listOf(
        CollageLayoutSpec(
            id = SINGLE,
            nameRes = R.string.collage_single,
            frames = listOf(rect(0f, 0f, 1f, 1f)),
        ),
        CollageLayoutSpec(
            id = TWO_HORIZONTAL,
            nameRes = R.string.collage_two_horizontal,
            frames = listOf(
                rect(0f, 0f, 0.5f, 1f),
                rect(0.5f, 0f, 1f, 1f),
            ),
        ),
        CollageLayoutSpec(
            id = TWO_VERTICAL,
            nameRes = R.string.collage_two_vertical,
            frames = listOf(
                rect(0f, 0f, 1f, 0.5f),
                rect(0f, 0.5f, 1f, 1f),
            ),
        ),
        CollageLayoutSpec(
            id = ONE_LARGE_TWO_SMALL,
            nameRes = R.string.collage_one_large_two_small,
            frames = listOf(
                rect(0f, 0f, 0.62f, 1f),
                rect(0.62f, 0f, 1f, 0.5f),
                rect(0.62f, 0.5f, 1f, 1f),
            ),
        ),
        CollageLayoutSpec(
            id = ONE_LARGE_THREE_SMALL,
            nameRes = R.string.collage_one_large_three_small,
            frames = listOf(
                rect(0f, 0f, 0.62f, 1f),
                rect(0.62f, 0f, 1f, ONE_THIRD),
                rect(0.62f, ONE_THIRD, 1f, TWO_THIRDS),
                rect(0.62f, TWO_THIRDS, 1f, 1f),
            ),
        ),
        CollageLayoutSpec(
            id = GRID_2X2,
            nameRes = R.string.collage_grid_2x2,
            frames = listOf(
                rect(0f, 0f, 0.5f, 0.5f),
                rect(0.5f, 0f, 1f, 0.5f),
                rect(0f, 0.5f, 0.5f, 1f),
                rect(0.5f, 0.5f, 1f, 1f),
            ),
        ),
        CollageLayoutSpec(
            id = GRID_3X3,
            nameRes = R.string.collage_grid_3x3,
            frames = listOf(
                rect(0f, 0f, ONE_THIRD, ONE_THIRD),
                rect(ONE_THIRD, 0f, TWO_THIRDS, ONE_THIRD),
                rect(TWO_THIRDS, 0f, 1f, ONE_THIRD),
                rect(0f, ONE_THIRD, ONE_THIRD, TWO_THIRDS),
                rect(ONE_THIRD, ONE_THIRD, TWO_THIRDS, TWO_THIRDS),
                rect(TWO_THIRDS, ONE_THIRD, 1f, TWO_THIRDS),
                rect(0f, TWO_THIRDS, ONE_THIRD, 1f),
                rect(ONE_THIRD, TWO_THIRDS, TWO_THIRDS, 1f),
                rect(TWO_THIRDS, TWO_THIRDS, 1f, 1f),
            ),
        ),
    )

    val default: CollageLayoutSpec = all.first()

    fun byId(id: String?): CollageLayoutSpec =
        all.firstOrNull { it.id == id } ?: default

    private fun rect(left: Float, top: Float, right: Float, bottom: Float) = CollageFrame(
        listOf(
            NormalizedPoint(left, top),
            NormalizedPoint(right, top),
            NormalizedPoint(right, bottom),
            NormalizedPoint(left, bottom),
        ),
    )

    private const val ONE_THIRD = 1f / 3f
    private const val TWO_THIRDS = 2f / 3f
}
