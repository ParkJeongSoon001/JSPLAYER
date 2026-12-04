package com.sv21c.jsplayer

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DlnaSubtitleConversionTest {
    @Test
    fun convertsAssDialogueToSrtAndPreservesCommasInText() {
        val ass = """[Script Info]
            |[Events]
            |Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            |Dialogue: 0,0:00:01.25,0:00:02.50,Default,,0,0,0,,{\i1}안녕, 반가워!\N두 번째 줄
        """.trimMargin()

        val srt = convertAssToSrt(ass)

        assertTrue(srt.contains("00:00:01,250 --> 00:00:02,500"))
        assertTrue(srt.contains("안녕, 반가워!\n두 번째 줄"))
        assertFalse(srt.contains("{\\i1}"))
    }
}
