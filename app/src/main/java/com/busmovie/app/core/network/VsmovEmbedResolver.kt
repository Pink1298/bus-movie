package com.busmovie.app.core.network

import android.util.Log
import com.busmovie.app.core.model.ExternalSubtitle
import com.busmovie.app.core.model.PlaybackSource
import com.busmovie.app.core.model.StreamType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.net.URLDecoder

object VsmovEmbedHtmlParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val signedFlagRegex = Regex("""enableSignedUrl\s*:\s*(true|false)""")
    private val signedUrlRegex = Regex("""signedMasterUrl\s*:\s*["']([^"']*)["']""")
    private val dataHashRegex = Regex("""data-hash\s*=\s*["']([^"']+)["']""")
    private val subtitlesFieldRegex = Regex("""\bsubtitles\s*:\s*\[""")

    fun isSupportedEmbedHost(embedUrl: String): Boolean {
        val uri = runCatching { URI(embedUrl.trim()) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme != "http" && scheme != "https") return false
        val host = uri.host?.lowercase() ?: return false
        return host == "streamvsmov.com" || host.endsWith(".streamvsmov.com")
    }

    fun parseEmbedHtml(embedUrl: String, html: String): PlaybackSource.DirectStream? {
        val uri = runCatching { URI(embedUrl.trim()) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase()?.takeIf { it == "http" || it == "https" } ?: return null
        val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
        val origin = buildString {
            append(scheme).append("://").append(host)
            if (uri.port > 0) append(':').append(uri.port)
        }

        val signedEnabled = signedFlagRegex.find(html)?.groupValues?.getOrNull(1)
            ?.equals("true", ignoreCase = true) == true
        val rawSignedUrl = signedUrlRegex.find(html)?.groupValues?.getOrNull(1)
            ?.replace("\\/", "/")?.trim().orEmpty()

        val hash = dataHashRegex.find(html)?.groupValues?.getOrNull(1)?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: extractHashFromPath(uri.path)

        val cdnParam = extractQueryParam(uri.rawQuery, "cdn")

        val masterUrl = when {
            signedEnabled && rawSignedUrl.isNotEmpty() -> resolveAgainstOrigin(rawSignedUrl, origin)
            !hash.isNullOrEmpty() -> buildString {
                append(origin).append("/stream/").append(hash).append("/master.m3u8")
                if (!cdnParam.isNullOrEmpty()) {
                    append("?cdn=").append(cdnParam)
                }
            }
            else -> return null
        } ?: return null

        val subtitles = extractSubtitles(html, origin)
        val headers = mapOf(
            "Referer" to "$origin/",
            "Origin" to origin
        )

        return PlaybackSource.DirectStream(
            url = masterUrl,
            streamType = StreamType.HLS,
            headers = headers,
            subtitles = subtitles,
            fallbackEmbedUrl = embedUrl
        )
    }

    private fun extractHashFromPath(path: String?): String? {
        val p = path?.trim('/') ?: return null
        if (!p.startsWith("video/")) return null
        return p.removePrefix("video/").substringBefore('/').takeIf { it.isNotBlank() }
    }

    private fun extractQueryParam(rawQuery: String?, key: String): String? {
        if (rawQuery.isNullOrBlank()) return null
        for (pair in rawQuery.split('&')) {
            val eqIdx = pair.indexOf('=')
            val k = if (eqIdx >= 0) pair.substring(0, eqIdx) else pair
            if (k == key && eqIdx >= 0) {
                val rawVal = pair.substring(eqIdx + 1)
                return runCatching { URLDecoder.decode(rawVal, "UTF-8") }.getOrDefault(rawVal)
                    .takeIf { it.isNotBlank() }
            }
        }
        return null
    }

    private fun resolveAgainstOrigin(rawUrl: String, origin: String): String? {
        val cleaned = rawUrl.trim().replace("\\/", "/").replace(" ", "%20")
        if (cleaned.isEmpty()) return null
        return when {
            cleaned.startsWith("https://", ignoreCase = true) ||
                cleaned.startsWith("http://", ignoreCase = true) -> cleaned
            cleaned.startsWith("//") -> "https:$cleaned"
            cleaned.startsWith("/") -> "$origin$cleaned"
            else -> "$origin/$cleaned"
        }
    }

    private fun extractSubtitles(html: String, origin: String): List<ExternalSubtitle> {
        val match = subtitlesFieldRegex.find(html) ?: return emptyList()
        val arrayStart = match.range.last // index of '['
        val arrayJson = extractBalancedJsonArray(html, arrayStart) ?: return emptyList()
        val parsed = runCatching { json.parseToJsonElement(arrayJson) as? JsonArray }.getOrNull()
            ?: return emptyList()

        val rawItems = parsed.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val rawUrl = obj["url"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val resolvedUrl = resolveAgainstOrigin(rawUrl, origin) ?: return@mapNotNull null
            val rawCode = obj["code"]?.jsonPrimitive?.contentOrNull?.trim()?.lowercase().orEmpty()
            val rawName = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val (lang, label) = mapLanguageAndLabel(rawCode, rawName)
            Triple(resolvedUrl, lang, label)
        }.distinctBy { it.first }
        if (rawItems.isEmpty()) return emptyList()

        val labelCounts = rawItems.groupingBy { it.third }.eachCount()
        val seenLabelIndex = mutableMapOf<String, Int>()
        val disambiguated = rawItems.map { (url, lang, baseLabel) ->
            val uniqueLabel = if ((labelCounts[baseLabel] ?: 0) > 1) {
                val nextNum = (seenLabelIndex[baseLabel] ?: 0) + 1
                seenLabelIndex[baseLabel] = nextNum
                "$baseLabel #$nextNum"
            } else {
                baseLabel
            }
            Triple(url, lang, uniqueLabel)
        }

        val defaultIdx = disambiguated.indexOfFirst { it.second == "vi" }.takeIf { it >= 0 } ?: 0
        return disambiguated.mapIndexed { idx, (url, lang, label) ->
            ExternalSubtitle(
                url = url,
                label = label,
                language = lang,
                isDefault = idx == defaultIdx
            )
        }
    }

    private fun mapLanguageAndLabel(code: String, name: String): Pair<String, String> {
        val lowerCode = code.lowercase()
        val lowerName = name.lowercase()
        return when {
            lowerCode == "vie" || lowerCode == "vi" || lowerCode == "vn" ||
                lowerCode == "vi-vn" || lowerCode == "vietnamese" ||
                lowerName.startsWith("vie") || lowerName.contains("việt") || lowerName.contains("viet") ->
                "vi" to "Tiếng Việt"
            lowerCode == "eng" || lowerCode == "en" || lowerCode == "en-us" ||
                lowerCode == "english" || lowerName.startsWith("eng") || lowerName.contains("english") ->
                "en" to "English"
            lowerCode == "zh" || lowerCode == "chi" || lowerCode == "zho" ||
                lowerCode.startsWith("zh-") || lowerName.contains("chinese") || lowerName.contains("trung") ->
                "zh" to "Tiếng Trung"
            lowerCode == "ko" || lowerCode == "kor" ||
                lowerName.contains("korean") || lowerName.contains("hàn") ->
                "ko" to "Tiếng Hàn"
            lowerCode == "ja" || lowerCode == "jpn" ||
                lowerName.contains("japanese") || lowerName.contains("nhật") ->
                "ja" to "Tiếng Nhật"
            lowerCode == "th" || lowerCode == "tha" ||
                lowerName.contains("thai") || lowerName.contains("thái") ->
                "th" to "Tiếng Thái"
            lowerCode == "fr" || lowerCode == "fre" || lowerCode == "fra" ||
                lowerName.contains("french") || lowerName.contains("pháp") ->
                "fr" to "Tiếng Pháp"
            lowerCode.isNotEmpty() -> lowerCode to lowerCode.uppercase()
            name.isNotEmpty() -> "und" to name
            else -> "und" to "Phụ đề"
        }
    }

    private fun extractBalancedJsonArray(text: String, startBracketIdx: Int): String? {
        if (startBracketIdx !in text.indices || text[startBracketIdx] != '[') return null
        var depth = 0
        var inString = false
        var stringChar = '"'
        var escaped = false
        for (i in startBracketIdx until text.length) {
            val ch = text[i]
            if (inString) {
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == stringChar) {
                    inString = false
                }
            } else {
                when (ch) {
                    '"', '\'' -> {
                        inString = true
                        stringChar = ch
                    }
                    '[' -> depth++
                    ']' -> {
                        depth--
                        if (depth == 0) {
                            return text.substring(startBracketIdx, i + 1)
                        }
                    }
                }
            }
        }
        return null
    }
}

class VsmovEmbedResolver(
    private val okHttpClient: OkHttpClient
) {
    suspend fun resolveToDirectHls(embedUrl: String): PlaybackSource.DirectStream? =
        withContext(Dispatchers.IO) {
            if (!VsmovEmbedHtmlParser.isSupportedEmbedHost(embedUrl)) return@withContext null
            val host = runCatching { URI(embedUrl.trim()).host.orEmpty() }.getOrDefault("")

            repeat(2) { attempt ->
                val resolved = resolveOnce(embedUrl)
                if (resolved != null) {
                    runCatching {
                        Log.i(
                            "BusMoviePlayer",
                            "Resolved direct HLS host=$host subs=${resolved.subtitles.size} attempt=${attempt + 1}"
                        )
                    }
                    return@withContext resolved
                }
                if (attempt == 0) {
                    delay(600L)
                }
            }
            runCatching {
                Log.i("BusMoviePlayer", "Failed to resolve direct HLS host=$host")
            }
            null
        }

    private fun resolveOnce(embedUrl: String): PlaybackSource.DirectStream? {
        val pageReq = Request.Builder()
            .url(embedUrl)
            .header("Referer", "https://vsmov.com/")
            .get()
            .build()

        val html = runCatching {
            okHttpClient.newCall(pageReq).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.string()
            }
        }.getOrNull() ?: return null

        val direct = VsmovEmbedHtmlParser.parseEmbedHtml(embedUrl, html) ?: return null

        val playlistReqBuilder = Request.Builder()
            .url(direct.url)
            .get()
        direct.headers.forEach { (k, v) -> playlistReqBuilder.header(k, v) }

        val isValidM3u8 = runCatching {
            okHttpClient.newCall(playlistReqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use false
                val body = resp.body ?: return@use false
                val buf = ByteArray(256)
                val read = body.byteStream().read(buf)
                if (read <= 0) return@use false
                val head = String(buf, 0, read, Charsets.UTF_8)
                head.contains("#EXTM3U")
            }
        }.getOrDefault(false)

        return if (isValidM3u8) direct else null
    }
}
