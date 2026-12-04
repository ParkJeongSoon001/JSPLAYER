package com.sv21c.jsplayer

import org.junit.Assert.assertEquals
import org.junit.Test

class SubtitleSyncTest {

    @Test
    fun `plus advances and minus delays subtitle sync`() {
        assertEquals(-500L, subtitleOffsetAfterSyncButton(0L, isPlusButton = true))
        assertEquals(500L, subtitleOffsetAfterSyncButton(0L, isPlusButton = false))
        assertEquals(-30000L, subtitleOffsetAfterSyncButton(-30000L, isPlusButton = true))
        assertEquals(30000L, subtitleOffsetAfterSyncButton(30000L, isPlusButton = false))
    }

    @Test
    fun `external subtitle sync ignores embedded track readiness changes`() {
        assertEquals(false, shouldUseNativeEmbeddedSubtitleForSync("file:///subs/movie.srt", false))
        assertEquals(false, shouldUseNativeEmbeddedSubtitleForSync("file:///subs/movie.srt", true))
        assertEquals(true, shouldUseNativeEmbeddedSubtitleForSync(null, true))
        assertEquals(false, shouldUseNativeEmbeddedSubtitleForSync(null, false))
    }

    @Test
    fun `SRT sync delays cues and clamps timestamps before zero`() {
        val source = """
            1
            00:00:00,100 --> 00:00:01,100
            First line
        """.trimIndent()

        assertEquals(
            """
                1
                00:00:00,600 --> 00:00:01,600
                First line
            """.trimIndent(),
            adjustSrtTimestamps(source, 500L)
        )
        assertEquals(
            """
                1
                00:00:00,000 --> 00:00:00,600
                First line
            """.trimIndent(),
            adjustSrtTimestamps(source, -500L)
        )
    }

    @Test
    fun `ASS sync updates centisecond timestamps`() {
        val source = "Dialogue: 0,0:00:01.25,0:00:02.50,Default,,0,0,0,,Hello"

        assertEquals(
            "Dialogue: 0,0:00:01.75,0:00:03.00,Default,,0,0,0,,Hello",
            adjustAssTimestamps(source, 500L)
        )
    }

    @Test
    fun `WebVTT sync accepts timestamps without an hour component`() {
        val source = "00:01.200 --> 00:02.300"

        assertEquals(
            "00:00:01.700 --> 00:00:02.800",
            adjustVttTimestamps(source, 500L)
        )
    }
}
