package com.busmovie.app

import com.busmovie.app.ui.player.EmbedUrlPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmbedUrlPolicyTest {

    private val embedUrl = "https://v8.streamvsmov.com/video/a3eba946-5772-4a89-a383-120959592557"

    @Test
    fun `allows initial embed host, vsmov subdomains, blob, and about blank`() {
        assertTrue(EmbedUrlPolicy.isAllowedNavigation(embedUrl, embedUrl))
        assertTrue(EmbedUrlPolicy.isAllowedNavigation("https://v6.streamvsmov.com/video/123", embedUrl))
        assertTrue(EmbedUrlPolicy.isAllowedNavigation("https://vsmov.com/embed", embedUrl))
        assertTrue(EmbedUrlPolicy.isAllowedNavigation("blob:https://v8.streamvsmov.com/abc", embedUrl))
        assertTrue(EmbedUrlPolicy.isAllowedNavigation("about:blank", embedUrl))
    }

    @Test
    fun `blocks third party ad and popup redirects`() {
        assertFalse(EmbedUrlPolicy.isAllowedNavigation("https://ads.example.com/popup", embedUrl))
        assertFalse(EmbedUrlPolicy.isAllowedNavigation("https://fake-streamvsmov.com/phishing", embedUrl))
        assertFalse(EmbedUrlPolicy.isAllowedNavigation("intent://open/#Intent;end", embedUrl))
        assertFalse(EmbedUrlPolicy.isAllowedNavigation("", embedUrl))
    }
}
