package com.sv21c.jsplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SubtitleSelectionTest {
    @Test
    fun `external sidecar preference is ASS then SMI then SRT`() {
        val candidates = listOf("movie.srt", "movie.smi", "movie.ass")

        assertEquals("movie.ass", preferredSubtitleCandidate(candidates) { subtitleExtensionFrom(it) })
        assertEquals("movie.smi", preferredSubtitleCandidate(candidates.take(2)) { subtitleExtensionFrom(it) })
        assertEquals("movie.srt", preferredSubtitleCandidate(candidates.take(1)) { subtitleExtensionFrom(it) })
    }

    @Test
    fun `format detection handles query strings and SSA alias`() {
        assertEquals("smi", subtitleExtensionFrom("http://host/path/movie.SMI?token=abc"))
        assertEquals("ssa", subtitleExtensionFrom("movie.ssa"))
        assertEquals(0, subtitleFormatPriority("ssa"))
        assertNull(subtitleExtensionFrom("movie.mkv"))
    }

    @Test
    fun `sidecar URL replaces only media extension and preserves query`() {
        assertEquals(
            "http://host/path/movie.ass?token=abc",
            sidecarSubtitleUrl("http://host/path/movie.mkv?token=abc", "ass")
        )
        assertNull(sidecarSubtitleUrl("http://host/path/movie", "smi"))
    }
}
