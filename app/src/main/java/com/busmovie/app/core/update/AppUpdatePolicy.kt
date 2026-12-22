package com.busmovie.app.core.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

data class AppUpdateInfo(
    val versionCode: Int?,
    val versionName: String,
    val apkUrl: String,
    val sha256: String? = null,
    val releaseNotes: String = "",
    val mandatory: Boolean = false,
    val fileSizeBytes: Long? = null
)

object AppUpdatePolicy {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val leadingVersionPrefixRegex = Regex("^[vV]\\s*")
    private val versionCoreRegex = Regex("""^(\d+(?:\.\d+)*)""")

    fun parseUpdateManifestJson(rawJson: String): AppUpdateInfo? {
        val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
            ?: return null
        val versionName = root.str("versionName")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val apkUrl = root.str("apkUrl")?.trim()?.takeIf { isValidHttpsUrl(it) } ?: return null
        val versionCode = root.int("versionCode")?.takeIf { it > 0 }
        val sha256 = root.str("sha256")?.trim()?.takeIf { it.isNotEmpty() }
        val releaseNotes = root.str("releaseNotes")?.trim().orEmpty()
        val mandatory = root.bool("mandatory") ?: false
        val fileSizeBytes = root.long("fileSizeBytes")?.takeIf { it > 0L }

        return AppUpdateInfo(
            versionCode = versionCode,
            versionName = normalizeVersionName(versionName),
            apkUrl = apkUrl,
            sha256 = sha256,
            releaseNotes = releaseNotes,
            mandatory = mandatory,
            fileSizeBytes = fileSizeBytes
        )
    }

    fun parseGitHubLatestReleaseJson(rawJson: String): AppUpdateInfo? {
        val root = runCatching { json.parseToJsonElement(rawJson) as? JsonObject }.getOrNull()
            ?: return null
        if (root.bool("draft") == true || root.bool("prerelease") == true) {
            return null
        }

        val tagName = root.str("tag_name")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val assets = root["assets"] as? JsonArray ?: return null
        val apkAsset = assets.firstNotNullOfOrNull { elem ->
            val obj = elem as? JsonObject ?: return@firstNotNullOfOrNull null
            val name = obj.str("name").orEmpty().lowercase()
            val url = obj.str("browser_download_url")?.trim().orEmpty()
            if (name.endsWith(".apk") && isValidHttpsUrl(url)) {
                obj to url
            } else {
                null
            }
        } ?: return null

        val (assetObj, downloadUrl) = apkAsset
        val body = root.str("body")?.trim().orEmpty()
        val size = assetObj.long("size")?.takeIf { it > 0L }
        val digest = assetObj.str("digest")?.trim()
            ?.removePrefix("sha256:")
            ?.takeIf { it.isNotEmpty() }

        return AppUpdateInfo(
            versionCode = null,
            versionName = normalizeVersionName(tagName),
            apkUrl = downloadUrl,
            sha256 = digest,
            releaseNotes = body,
            mandatory = false,
            fileSizeBytes = size
        )
    }

    fun isNewerVersion(
        candidate: AppUpdateInfo,
        currentVersionCode: Int,
        currentVersionName: String
    ): Boolean {
        if (!isValidHttpsUrl(candidate.apkUrl)) return false
        val code = candidate.versionCode
        return if (code != null && code > 0) {
            code > currentVersionCode ||
                (code == currentVersionCode && compareSemVer(candidate.versionName, currentVersionName) > 0)
        } else {
            compareSemVer(candidate.versionName, currentVersionName) > 0
        }
    }

    fun compareSemVer(a: String, b: String): Int {
        val partsA = parseNumericSegments(a)
        val partsB = parseNumericSegments(b)
        val maxLen = maxOf(partsA.size, partsB.size)
        for (i in 0 until maxLen) {
            val segA = partsA.getOrElse(i) { 0 }
            val segB = partsB.getOrElse(i) { 0 }
            if (segA != segB) return segA.compareTo(segB)
        }
        return 0
    }

    fun sha256Matches(expectedHex: String?, actualHex: String): Boolean {
        val expected = expectedHex?.trim()?.lowercase().orEmpty()
        if (expected.isEmpty()) return true
        return expected == actualHex.trim().lowercase()
    }

    fun isValidHttpsUrl(url: String): Boolean =
        url.trim().startsWith("https://", ignoreCase = true)

    fun normalizeVersionName(raw: String): String =
        raw.trim().replace(leadingVersionPrefixRegex, "")

    private fun parseNumericSegments(version: String): List<Int> {
        val cleaned = normalizeVersionName(version)
        val core = versionCoreRegex.find(cleaned)?.groupValues?.getOrNull(1) ?: return emptyList()
        return core.split('.').mapNotNull { it.toIntOrNull() }
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.contentOrNull

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.let {
            it.intOrNull ?: it.contentOrNull?.trim()?.toIntOrNull()
        }

    private fun JsonObject.long(key: String): Long? =
        (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.let {
            it.longOrNull ?: it.contentOrNull?.trim()?.toLongOrNull()
        }

    private fun JsonObject.bool(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.let {
            it.booleanOrNull ?: it.contentOrNull?.trim()?.toBooleanStrictOrNull()
        }
}
