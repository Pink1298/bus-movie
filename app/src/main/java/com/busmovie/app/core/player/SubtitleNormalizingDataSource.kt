package com.busmovie.app.core.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset

/**
 * Pure Kotlin subtitle normalizer that converts raw SRT, BOM-prefixed VTT,
 * comma-millisecond VTT, or SSA-tagged cues into strict Media3-compatible WebVTT.
 */
object SubtitleContentNormalizer {
    private val ssaOverrideRegex = Regex("""\{\\[^}]*\}""")
    private val whitespaceRegex = Regex("""\s+""")

    fun isNormalizableSubtitleRequest(uriPath: String?, contentType: String?): Boolean {
        val lowerType = contentType.orEmpty().substringBefore(';').trim().lowercase()
        if (lowerType == "text/vtt" || lowerType == "application/x-subrip") {
            return true
        }
        val cleanPath = uriPath.orEmpty()
            .substringBefore('?')
            .substringBefore('#')
            .trim()
            .lowercase()
        if (cleanPath.endsWith(".ass") || cleanPath.endsWith(".ssa") ||
            cleanPath.endsWith(".m3u8") || cleanPath.endsWith(".png") || cleanPath.endsWith(".ts")
        ) {
            return false
        }
        return cleanPath.endsWith(".vtt") ||
            cleanPath.endsWith(".srt") ||
            cleanPath.contains("/subtitle/")
    }

    fun inferMimeType(url: String): String {
        val cleanPath = url.trim()
            .substringBefore('?')
            .substringBefore('#')
            .lowercase()
        return if (cleanPath.endsWith(".ass") || cleanPath.endsWith(".ssa")) {
            MimeTypes.TEXT_SSA
        } else {
            MimeTypes.TEXT_VTT
        }
    }

    fun decodeSubtitleBytes(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        return when {
            bytes.size >= 3 &&
                bytes[0] == 0xEF.toByte() &&
                bytes[1] == 0xBB.toByte() &&
                bytes[2] == 0xBF.toByte() -> {
                String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
            }
            bytes.size >= 2 &&
                bytes[0] == 0xFF.toByte() &&
                bytes[1] == 0xFE.toByte() -> {
                String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            }
            bytes.size >= 2 &&
                bytes[0] == 0xFE.toByte() &&
                bytes[1] == 0xFF.toByte() -> {
                String(bytes, 2, bytes.size - 2, Charset.forName("UTF-16BE"))
            }
            else -> String(bytes, Charsets.UTF_8)
        }
    }

    fun normalizeToWebVtt(raw: String): String {
        val cleaned = raw
            .replace("\uFEFF", "")
            .replace("\u0000", "")
            .replace("\r\n", "\n")
            .replace('\r', '\n')

        val rawLines = cleaned.split('\n').dropWhile { it.isBlank() }.toMutableList()
        if (rawLines.isEmpty()) {
            return "WEBVTT\n\n"
        }

        val firstTrimmed = rawLines[0].trim()
        if (!firstTrimmed.startsWith("WEBVTT", ignoreCase = true)) {
            rawLines.add(0, "")
            rawLines.add(0, "WEBVTT")
        } else {
            // Preserve any optional header text after WEBVTT while ensuring standard casing
            val suffix = firstTrimmed.substring(6)
            rawLines[0] = "WEBVTT$suffix"
            if (rawLines.size > 1 && rawLines[1].isNotBlank()) {
                val second = rawLines[1].trim()
                val third = rawLines.getOrNull(2).orEmpty()
                if (second.all { it.isDigit() } || second.contains("-->") || third.contains("-->")) {
                    rawLines.add(1, "")
                }
            }
        }

        val out = ArrayList<String>(rawLines.size + 2)
        for (line in rawLines) {
            if (line.contains("-->")) {
                out.add(normalizeCueTimingLine(line))
            } else {
                out.add(ssaOverrideRegex.replace(line, ""))
            }
        }
        return out.joinToString("\n")
    }

    private fun normalizeCueTimingLine(line: String): String {
        val arrowIdx = line.indexOf("-->")
        if (arrowIdx < 0) return line
        val left = line.substring(0, arrowIdx).trim()
        val right = line.substring(arrowIdx + 3).trim()
        if (left.isEmpty() || right.isEmpty()) return line.replace(',', '.')

        val leftToken = left.split(whitespaceRegex, limit = 2)[0]
        val rightParts = right.split(whitespaceRegex, limit = 2)
        val rightToken = rightParts[0]
        val settings = rightParts.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }

        val normStart = normalizeTimestamp(leftToken)
        val normEnd = normalizeTimestamp(rightToken)
        return buildString {
            append(normStart)
            append(" --> ")
            append(normEnd)
            if (settings != null) {
                append(' ')
                append(settings)
            }
        }
    }

    private fun normalizeTimestamp(token: String): String {
        val dotNormalized = token.trim().replace(',', '.')
        val colonParts = dotNormalized.split(':')
        if (colonParts.isEmpty() || colonParts.size > 3) return dotNormalized

        val lastPart = colonParts.last()
        val secAndMs = lastPart.split('.', limit = 2)
        val secStr = secAndMs[0]
        val msStr = secAndMs.getOrNull(1).orEmpty()

        val prefixValid = colonParts.dropLast(1).all { part ->
            part.isNotEmpty() && part.all { it.isDigit() }
        }
        if (!prefixValid || secStr.isEmpty() || !secStr.all { it.isDigit() }) {
            return dotNormalized
        }
        if (msStr.isNotEmpty() && !msStr.all { it.isDigit() }) {
            return dotNormalized
        }

        val msPadded = msStr.padEnd(3, '0').take(3)
        val secPadded = secStr.padStart(2, '0')
        return when (colonParts.size) {
            3 -> {
                val hh = colonParts[0].padStart(2, '0')
                val mm = colonParts[1].padStart(2, '0')
                "$hh:$mm:$secPadded.$msPadded"
            }
            2 -> {
                val mm = colonParts[0].padStart(2, '0')
                "$mm:$secPadded.$msPadded"
            }
            else -> "00:$secPadded.$msPadded"
        }
    }
}

/**
 * Normalizes side-loaded WebVTT/SRT subtitle payloads on-the-fly so Media3's strict
 * WebvttParser never drops cues caused by comma milliseconds, BOM, or missing WEBVTT headers.
 */
@OptIn(UnstableApi::class)
class SubtitleNormalizingDataSource(
    private val upstream: DataSource
) : DataSource {

    class Factory(
        private val upstreamFactory: DataSource.Factory
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            SubtitleNormalizingDataSource(upstreamFactory.createDataSource())
    }

    companion object {
        private const val MAX_SUBTITLE_BYTES = 2 * 1024 * 1024
    }

    private var normalizedBytes: ByteArray? = null
    private var bufPos = 0
    private var upstreamOpened = false
    private var cachedUri: Uri? = null
    private var cachedHeaders: Map<String, List<String>> = emptyMap()

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        normalizedBytes = null
        bufPos = 0
        cachedHeaders = emptyMap()

        val upstreamLen = upstream.open(dataSpec)
        upstreamOpened = true
        cachedUri = upstream.uri ?: dataSpec.uri
        val rawHeaders = upstream.responseHeaders

        val contentType = rawHeaders.entries.firstOrNull { (k, _) ->
            k.equals("content-type", ignoreCase = true)
        }?.value?.firstOrNull()

        if (!SubtitleContentNormalizer.isNormalizableSubtitleRequest(dataSpec.uri.path, contentType)) {
            return upstreamLen
        }

        val baos = ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        var exceededLimit = false
        while (true) {
            val read = upstream.read(chunk, 0, chunk.size)
            if (read == C.RESULT_END_OF_INPUT || read < 0) break
            if (baos.size() + read > MAX_SUBTITLE_BYTES) {
                exceededLimit = true
                break
            }
            baos.write(chunk, 0, read)
        }
        // Always release the upstream HTTP socket immediately after buffering subtitle text.
        upstreamOpened = false
        runCatching { upstream.close() }

        val rawBytes = baos.toByteArray()
        val outBytes = if (exceededLimit) {
            rawBytes
        } else {
            val decoded = SubtitleContentNormalizer.decodeSubtitleBytes(rawBytes)
            SubtitleContentNormalizer.normalizeToWebVtt(decoded).toByteArray(Charsets.UTF_8)
        }

        normalizedBytes = outBytes
        bufPos = if (dataSpec.position > 0L) {
            dataSpec.position.coerceAtMost(outBytes.size.toLong()).toInt()
        } else {
            0
        }

        val sanitizedHeaders = LinkedHashMap<String, List<String>>(rawHeaders.size + 1)
        rawHeaders.forEach { (k, v) ->
            if (!k.equals("content-type", ignoreCase = true) &&
                !k.equals("content-length", ignoreCase = true)
            ) {
                sanitizedHeaders[k] = v
            }
        }
        sanitizedHeaders["Content-Type"] = listOf("text/vtt; charset=utf-8")
        cachedHeaders = sanitizedHeaders

        return (outBytes.size - bufPos).coerceAtLeast(0).toLong()
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val bytes = normalizedBytes ?: return upstream.read(buffer, offset, length)
        if (bufPos >= bytes.size) return C.RESULT_END_OF_INPUT
        val toCopy = minOf(length, bytes.size - bufPos)
        System.arraycopy(bytes, bufPos, buffer, offset, toCopy)
        bufPos += toCopy
        return toCopy
    }

    override fun getUri(): Uri? = cachedUri ?: upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> {
        return if (normalizedBytes != null) cachedHeaders else upstream.responseHeaders
    }

    override fun close() {
        normalizedBytes = null
        bufPos = 0
        cachedUri = null
        cachedHeaders = emptyMap()
        if (upstreamOpened) {
            upstreamOpened = false
            upstream.close()
        }
    }
}
