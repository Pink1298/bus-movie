package com.busmovie.app

import com.busmovie.app.core.model.StreamType
import com.busmovie.app.core.network.VsmovEmbedHtmlParser
import com.busmovie.app.core.player.PngTsPrefixStripper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VsmovEmbedAndPngTsTest {

    @Test
    fun `isSupportedEmbedHost matches streamvsmov subdomains only`() {
        assertTrue(VsmovEmbedHtmlParser.isSupportedEmbedHost("https://v13.streamvsmov.com/video/abc"))
        assertTrue(VsmovEmbedHtmlParser.isSupportedEmbedHost("https://v8.streamvsmov.com/video/xyz?cdn=p2"))
        assertTrue(VsmovEmbedHtmlParser.isSupportedEmbedHost("https://streamvsmov.com/video/123"))
        assertFalse(VsmovEmbedHtmlParser.isSupportedEmbedHost("https://fake-streamvsmov.com/video/123"))
        assertFalse(VsmovEmbedHtmlParser.isSupportedEmbedHost("https://example.com/embed/123"))
    }

    @Test
    fun `parseEmbedHtml resolves unsigned master m3u8, headers, and Vietnamese default subtitle`() {
        val embedUrl = "https://v13.streamvsmov.com/video/c1d3ae0e-b661-4341-a406-49dbb5a60ff4"
        val html = """
            <div id="rp-player" data-hash="c1d3ae0e-b661-4341-a406-49dbb5a60ff4"></div>
            <script>
              const playerOptions = {
                subtitles: [
                  {"name":"eng 123","type":"local","url":"/video/c1d3ae0e/subtitle/eng.vtt","code":"eng"},
                  {"name":"vie 456","type":"local","url":"/video/c1d3ae0e/subtitle/vie.vtt","code":"vie"}
                ],
                enableSignedUrl: false,
                signedMasterUrl: ""
              };
            </script>
        """.trimIndent()

        val result = VsmovEmbedHtmlParser.parseEmbedHtml(embedUrl, html)
        assertNotNull(result)
        result!!
        assertEquals(StreamType.HLS, result.streamType)
        assertEquals(
            "https://v13.streamvsmov.com/stream/c1d3ae0e-b661-4341-a406-49dbb5a60ff4/master.m3u8",
            result.url
        )
        assertEquals("https://v13.streamvsmov.com/", result.headers["Referer"])
        assertEquals("https://v13.streamvsmov.com", result.headers["Origin"])
        assertEquals(embedUrl, result.fallbackEmbedUrl)
        assertEquals(2, result.subtitles.size)
        assertEquals("en", result.subtitles[0].language)
        assertFalse(result.subtitles[0].isDefault)
        assertEquals("vi", result.subtitles[1].language)
        assertEquals("Tiếng Việt", result.subtitles[1].label)
        assertEquals("https://v13.streamvsmov.com/video/c1d3ae0e/subtitle/vie.vtt", result.subtitles[1].url)
        assertTrue(result.subtitles[1].isDefault)
    }

    @Test
    fun `parseEmbedHtml prefers signedMasterUrl when enableSignedUrl is true and keeps cdn param when unsigned`() {
        val signedEmbed = "https://v1.streamvsmov.com/video/34aed0c2"
        val signedHtml = """
            <div id="rp-player" data-hash="34aed0c2"></div>
            <script>
              const playerOptions = {
                subtitles: [],
                enableSignedUrl: true,
                signedMasterUrl: "https:\/\/v1.streamvsmov.com\/signed\/master.m3u8?token=abc"
              };
            </script>
        """.trimIndent()
        val signedResult = VsmovEmbedHtmlParser.parseEmbedHtml(signedEmbed, signedHtml)
        assertEquals(
            "https://v1.streamvsmov.com/signed/master.m3u8?token=abc",
            signedResult?.url
        )

        val cdnEmbed = "https://v8.streamvsmov.com/video/de9ceb35?cdn=fast1"
        val unsignedHtml = """
            <div id="rp-player" data-hash="de9ceb35"></div>
            <script>const playerOptions = { subtitles: [], enableSignedUrl: false, signedMasterUrl: "" };</script>
        """.trimIndent()
        val cdnResult = VsmovEmbedHtmlParser.parseEmbedHtml(cdnEmbed, unsignedHtml)
        assertEquals(
            "https://v8.streamvsmov.com/stream/de9ceb35/master.m3u8?cdn=fast1",
            cdnResult?.url
        )
    }

    @Test
    fun `PngTsPrefixStripper detects masked PNG offsets, clean TS, and rejects non-TS text`() {
        val fakePngPrefixLen = 495
        val masked = ByteArray(2048)
        // PNG magic header
        masked[0] = 0x89.toByte()
        masked[1] = 0x50
        masked[2] = 0x4E
        masked[3] = 0x47
        masked[4] = 0x0D
        masked[5] = 0x0A
        masked[6] = 0x1A
        masked[7] = 0x0A
        // Three consecutive MPEG-TS sync bytes starting at offset 495
        masked[fakePngPrefixLen] = 0x47
        masked[fakePngPrefixLen + 188] = 0x47
        masked[fakePngPrefixLen + 376] = 0x47
        assertEquals(495, PngTsPrefixStripper.findMaskedTsOffset(masked, masked.size))

        val cleanTs = ByteArray(1024)
        cleanTs[0] = 0x47
        cleanTs[188] = 0x47
        cleanTs[376] = 0x47
        assertEquals(0, PngTsPrefixStripper.findMaskedTsOffset(cleanTs, cleanTs.size))

        val playlist = "#EXTM3U\n#EXT-X-VERSION:3\n".toByteArray()
        assertEquals(-1, PngTsPrefixStripper.findMaskedTsOffset(playlist, playlist.size))
    }
}
