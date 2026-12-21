package com.miniphoto.viewer.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoMediaTest {
    @Test
    fun `formatDuration formats seconds and minutes`() {
        assertEquals("00:00", formatDuration(0L))
        assertEquals("00:09", formatDuration(9_500L))
        assertEquals("01:23", formatDuration(83_000L))
    }

    @Test
    fun `formatDuration formats hours when present`() {
        assertEquals("1:02:03", formatDuration(3_723_000L))
    }
}
