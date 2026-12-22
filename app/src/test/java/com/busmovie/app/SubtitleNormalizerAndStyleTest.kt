package com.busmovie.app

import androidx.media3.common.MimeTypes
import com.busmovie.app.core.data.local.SubtitleBackgroundOpacity
import com.busmovie.app.core.data.local.SubtitleEdgeStyle
import com.busmovie.app.core.data.local.SubtitleStylePreferences
import com.busmovie.app.core.data.local.SubtitleTextColor
import com.busmovie.app.core.data.local.SubtitleTextSize
import com.busmovie.app.core.data.local.SubtitleVerticalPosition
import com.busmovie.app.core.network.VsmovEmbedHtmlParser
import com.busmovie.app.core.player.SubtitleContentNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleNormalizerAndStyleTest {

    @Test
    fun `normalizeToWebVtt converts VSMOV comma timestamps inside WEBVTT to strict dot format`() {
        val vsmovBrokenVtt = """
            WEBVTT

            1
            00:01:04,779 --> 00:01:07,490
            BÊN NGOÀI LAS VEGAS 9 DẶM

            2
            00:01:55,621 --> 00:01:56,706 align:middle
            Tổng đài?
        """.trimIndent()

        val normalized = SubtitleContentNormalizer.normalizeToWebVtt(vsmovBrokenVtt)
        assertTrue(normalized.startsWith("WEBVTT\n\n"))
        assertTrue(normalized.contains("00:01:04.779 --> 00:01:07.490"))
        assertTrue(normalized.contains("00:01:55.621 --> 00:01:56.706 align:middle"))
        assertFalse(normalized.contains(",779"))
    }

    @Test
    fun `normalizeToWebVtt handles raw SRT without WEBVTT header, BOM, CRLF, short timestamps, and ASS tags`() {
        val rawSrt = "\uFEFF\r\n1\r\n0:1:4,5 --> 0:1:6,50\r\n{\\an8}Xin chào <b>bạn</b>\r\n\r\n2\r\n1:02 --> 01:05,1234\r\nDòng hai"
        val normalized = SubtitleContentNormalizer.normalizeToWebVtt(rawSrt)

        assertTrue(normalized.startsWith("WEBVTT\n\n"))
        assertFalse(normalized.contains('\uFEFF'))
        assertFalse(normalized.contains('\r'))
        assertTrue(normalized.contains("00:01:04.500 --> 00:01:06.500"))
        assertTrue(normalized.contains("01:02.000 --> 01:05.123"))
        assertTrue(normalized.contains("Xin chào <b>bạn</b>"))
        assertFalse(normalized.contains("{\\an8}"))
    }

    @Test
    fun `decodeSubtitleBytes handles UTF-8 BOM and UTF-16LE BOM cleanly`() {
        val utf8BomBytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
            "WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nTiếng Việt".toByteArray(Charsets.UTF_8)
        assertEquals(
            "WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nTiếng Việt",
            SubtitleContentNormalizer.decodeSubtitleBytes(utf8BomBytes)
        )

        val utf16LeBytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) +
            "WEBVTT".toByteArray(Charsets.UTF_16LE)
        assertEquals("WEBVTT", SubtitleContentNormalizer.decodeSubtitleBytes(utf16LeBytes))
    }

    @Test
    fun `isNormalizableSubtitleRequest and inferMimeType classify VTT, SRT, ASS, HLS, and PNG correctly`() {
        assertTrue(SubtitleContentNormalizer.isNormalizableSubtitleRequest("/video/abc/subtitle/vie.vtt", null))
        assertTrue(SubtitleContentNormalizer.isNormalizableSubtitleRequest("/video/abc/subtitle/vie.srt", null))
        assertTrue(SubtitleContentNormalizer.isNormalizableSubtitleRequest("/other/file", "text/vtt; charset=utf-8"))
        assertFalse(SubtitleContentNormalizer.isNormalizableSubtitleRequest("/video/abc/subtitle/vie.ass", null))
        assertFalse(SubtitleContentNormalizer.isNormalizableSubtitleRequest("/stream/abc/master.m3u8", "application/vnd.apple.mpegurl"))
        assertFalse(SubtitleContentNormalizer.isNormalizableSubtitleRequest("/seg/001.png", "image/png"))

        assertEquals(MimeTypes.TEXT_VTT, SubtitleContentNormalizer.inferMimeType("https://v11.streamvsmov.com/sub/a.vtt?v=1"))
        assertEquals(MimeTypes.TEXT_VTT, SubtitleContentNormalizer.inferMimeType("https://v11.streamvsmov.com/sub/a.srt"))
        assertEquals(MimeTypes.TEXT_SSA, SubtitleContentNormalizer.inferMimeType("https://v11.streamvsmov.com/sub/a.ass"))
    }

    @Test
    fun `VsmovEmbedHtmlParser deduplicates URLs, encodes spaces, handles vn code, and disambiguates duplicate labels`() {
        val embedUrl = "https://v11.streamvsmov.com/video/6e496ba6"
        val html = """
            <div id="rp-player" data-hash="6e496ba6"></div>
            <script>
              const playerOptions = {
                subtitles: [
                  {"name":"Tiếng Việt 1","url":"/video/6e496ba6/subtitle/vie one.vtt","code":"vn"},
                  {"name":"Tiếng Việt 2","url":"/video/6e496ba6/subtitle/vie_two.vtt","code":"vie"},
                  {"name":"Duplicate","url":"/video/6e496ba6/subtitle/vie_two.vtt","code":"vie"},
                  {"name":"English","url":"/video/6e496ba6/subtitle/eng.vtt","code":"eng"}
                ],
                enableSignedUrl: false,
                signedMasterUrl: ""
              };
            </script>
        """.trimIndent()

        val parsed = VsmovEmbedHtmlParser.parseEmbedHtml(embedUrl, html)
        assertNotNull(parsed)
        val subs = parsed!!.subtitles
        assertEquals(3, subs.size)
        assertEquals("https://v11.streamvsmov.com/video/6e496ba6/subtitle/vie%20one.vtt", subs[0].url)
        assertEquals("vi", subs[0].language)
        assertEquals("Tiếng Việt #1", subs[0].label)
        assertTrue(subs[0].isDefault)

        assertEquals("vi", subs[1].language)
        assertEquals("Tiếng Việt #2", subs[1].label)
        assertFalse(subs[1].isDefault)

        assertEquals("en", subs[2].language)
        assertEquals("English", subs[2].label)
    }

    @Test
    fun `SubtitleStylePreferences enum keys round-trip cleanly and fallback to defaults`() {
        val defaults = SubtitleStylePreferences()
        assertEquals(SubtitleTextSize.MEDIUM, defaults.textSize)
        assertEquals(SubtitleTextColor.WHITE, defaults.textColor)
        assertEquals(SubtitleBackgroundOpacity.DARK, defaults.backgroundOpacity)
        assertEquals(SubtitleEdgeStyle.DROP_SHADOW, defaults.edgeStyle)
        assertEquals(SubtitleVerticalPosition.MEDIUM, defaults.verticalPosition)

        SubtitleTextSize.entries.forEach { assertEquals(it, SubtitleTextSize.fromKey(it.key)) }
        SubtitleTextColor.entries.forEach { assertEquals(it, SubtitleTextColor.fromKey(it.key)) }
        SubtitleBackgroundOpacity.entries.forEach { assertEquals(it, SubtitleBackgroundOpacity.fromKey(it.key)) }
        SubtitleEdgeStyle.entries.forEach { assertEquals(it, SubtitleEdgeStyle.fromKey(it.key)) }
        SubtitleVerticalPosition.entries.forEach { assertEquals(it, SubtitleVerticalPosition.fromKey(it.key)) }

        assertEquals(SubtitleTextSize.MEDIUM, SubtitleTextSize.fromKey("unknown"))
        assertEquals(SubtitleTextColor.WHITE, SubtitleTextColor.fromKey(null))
        assertEquals(SubtitleBackgroundOpacity.DARK, SubtitleBackgroundOpacity.fromKey("invalid"))
        assertEquals(SubtitleEdgeStyle.DROP_SHADOW, SubtitleEdgeStyle.fromKey(""))
        assertEquals(SubtitleVerticalPosition.MEDIUM, SubtitleVerticalPosition.fromKey("bad"))
    }

    @Test
    fun `SubtitleVerticalPosition computes strictly increasing bottom padding in pixels`() {
        assertEquals(0, SubtitleVerticalPosition.VERY_HIGH.computeBottomPaddingPx(0))
        assertEquals(0, SubtitleVerticalPosition.HIGH.computeBottomPaddingPx(-100))

        for (height in listOf(720, 1080)) {
            val lowPx = SubtitleVerticalPosition.LOW.computeBottomPaddingPx(height)
            val mediumPx = SubtitleVerticalPosition.MEDIUM.computeBottomPaddingPx(height)
            val highPx = SubtitleVerticalPosition.HIGH.computeBottomPaddingPx(height)
            val veryHighPx = SubtitleVerticalPosition.VERY_HIGH.computeBottomPaddingPx(height)
            assertTrue("Expected LOW > 0 for $height", lowPx > 0)
            assertTrue("Expected LOW < MEDIUM < HIGH < VERY_HIGH for $height", lowPx < mediumPx && mediumPx < highPx && highPx < veryHighPx)
        }
    }
}
