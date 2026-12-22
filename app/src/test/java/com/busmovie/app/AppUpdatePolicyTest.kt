package com.busmovie.app

import com.busmovie.app.core.update.AppUpdateInfo
import com.busmovie.app.core.update.AppUpdatePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdatePolicyTest {

    @Test
    fun `compareSemVer compares dotted versions with optional v prefix and suffixes`() {
        assertTrue(AppUpdatePolicy.compareSemVer("1.0.1", "1.0.0") > 0)
        assertTrue(AppUpdatePolicy.compareSemVer("v1.10.0", "v1.2.9") > 0)
        assertEquals(0, AppUpdatePolicy.compareSemVer("v1.0.0", "1.0.0"))
        assertTrue(AppUpdatePolicy.compareSemVer("1.2.0", "1.2") == 0)
        assertTrue(AppUpdatePolicy.compareSemVer("1.2.1", "1.2") > 0)
        assertTrue(AppUpdatePolicy.compareSemVer("1.0.0", "1.0.1-beta") < 0)
    }

    @Test
    fun `isNewerVersion checks versionCode first, falls back to semver, and requires https url`() {
        val newerCode = AppUpdateInfo(
            versionCode = 2,
            versionName = "1.0.0",
            apkUrl = "https://github.com/Pink1298/bus-movie/releases/download/v1.0.1/BusMovie.apk"
        )
        assertTrue(AppUpdatePolicy.isNewerVersion(newerCode, currentVersionCode = 1, currentVersionName = "1.0.0"))

        val sameCodeNewerName = AppUpdateInfo(
            versionCode = 1,
            versionName = "1.0.1",
            apkUrl = "https://example.com/app.apk"
        )
        assertTrue(AppUpdatePolicy.isNewerVersion(sameCodeNewerName, currentVersionCode = 1, currentVersionName = "1.0.0"))

        val olderCode = AppUpdateInfo(
            versionCode = 1,
            versionName = "1.0.0",
            apkUrl = "https://example.com/app.apk"
        )
        assertFalse(AppUpdatePolicy.isNewerVersion(olderCode, currentVersionCode = 2, currentVersionName = "1.0.0"))

        val noCodeNewerName = AppUpdateInfo(
            versionCode = null,
            versionName = "1.1.0",
            apkUrl = "https://example.com/app.apk"
        )
        assertTrue(AppUpdatePolicy.isNewerVersion(noCodeNewerName, currentVersionCode = 1, currentVersionName = "1.0.0"))

        val insecureHttp = AppUpdateInfo(
            versionCode = 9,
            versionName = "9.0.0",
            apkUrl = "http://example.com/app.apk"
        )
        assertFalse(AppUpdatePolicy.isNewerVersion(insecureHttp, currentVersionCode = 1, currentVersionName = "1.0.0"))
    }

    @Test
    fun `parseUpdateManifestJson parses complete and minimal manifests and rejects invalid urls`() {
        val fullJson = """
            {
              "versionCode": 2,
              "versionName": "v1.1.0",
              "apkUrl": "https://github.com/Pink1298/bus-movie/releases/download/v1.1.0/BusMovie-v1.1.0-release.apk",
              "sha256": "ABCDEF1234",
              "releaseNotes": "- Sửa lỗi phụ đề\n- Thêm KKPhim",
              "mandatory": true,
              "fileSizeBytes": 3400000
            }
        """.trimIndent()
        val parsed = AppUpdatePolicy.parseUpdateManifestJson(fullJson)
        assertNotNull(parsed)
        parsed!!
        assertEquals(2, parsed.versionCode)
        assertEquals("1.1.0", parsed.versionName)
        assertEquals("ABCDEF1234", parsed.sha256)
        assertTrue(parsed.mandatory)
        assertEquals(3400000L, parsed.fileSizeBytes)

        val minimalJson = """
            {
              "versionName": "1.0.1",
              "apkUrl": "https://example.com/busmovie.apk"
            }
        """.trimIndent()
        val minimal = AppUpdatePolicy.parseUpdateManifestJson(minimalJson)
        assertNotNull(minimal)
        assertNull(minimal!!.versionCode)
        assertFalse(minimal.mandatory)

        val badUrlJson = """{"versionName":"1.0.1","apkUrl":"http://example.com/app.apk"}"""
        assertNull(AppUpdatePolicy.parseUpdateManifestJson(badUrlJson))
    }

    @Test
    fun `parseGitHubLatestReleaseJson extracts apk asset and ignores draft or prerelease`() {
        val releaseJson = """
            {
              "tag_name": "v1.2.0",
              "draft": false,
              "prerelease": false,
              "body": "Bản cập nhật mới nhất",
              "assets": [
                {"name": "checksums.txt", "browser_download_url": "https://github.com/a/b/checksums.txt", "size": 128},
                {"name": "BusMovie-v1.2.0-release.apk", "browser_download_url": "https://github.com/a/b/BusMovie-v1.2.0-release.apk", "size": 3350000, "digest": "sha256:0011aabb"}
              ]
            }
        """.trimIndent()
        val parsed = AppUpdatePolicy.parseGitHubLatestReleaseJson(releaseJson)
        assertNotNull(parsed)
        parsed!!
        assertEquals("1.2.0", parsed.versionName)
        assertEquals("https://github.com/a/b/BusMovie-v1.2.0-release.apk", parsed.apkUrl)
        assertEquals("0011aabb", parsed.sha256)
        assertEquals(3350000L, parsed.fileSizeBytes)
        assertEquals("Bản cập nhật mới nhất", parsed.releaseNotes)

        val prereleaseJson = releaseJson.replace("\"prerelease\": false", "\"prerelease\": true")
        assertNull(AppUpdatePolicy.parseGitHubLatestReleaseJson(prereleaseJson))

        val draftJson = releaseJson.replace("\"draft\": false", "\"draft\": true")
        assertNull(AppUpdatePolicy.parseGitHubLatestReleaseJson(draftJson))
    }

    @Test
    fun `sha256Matches accepts blank expected hash and compares case-insensitively`() {
        assertTrue(AppUpdatePolicy.sha256Matches(null, "abcd"))
        assertTrue(AppUpdatePolicy.sha256Matches("   ", "abcd"))
        assertTrue(AppUpdatePolicy.sha256Matches("ABCD1234", "abcd1234"))
        assertFalse(AppUpdatePolicy.sha256Matches("ABCD1234", "abcd1235"))
    }
}
