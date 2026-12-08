package com.busmovie.app

import com.busmovie.app.core.network.UrlSanitizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class UrlSanitizerTest {
    @Test
    fun `redacts sensitive query parameters and userinfo while preserving safe params`() {
        val raw = "https://user:secret@cdn.example.com/hls/master.m3u8?quality=2160&token=abc123&sig=xyz&expires=99999"
        val sanitized = UrlSanitizer.sanitize(raw)

        assertFalse(sanitized.contains("abc123"))
        assertFalse(sanitized.contains("xyz"))
        assertFalse(sanitized.contains("99999"))
        assertFalse(sanitized.contains("secret"))
        assertEquals(
            "https://***@cdn.example.com/hls/master.m3u8?quality=2160&token=***&sig=***&expires=***",
            sanitized
        )
    }
}
