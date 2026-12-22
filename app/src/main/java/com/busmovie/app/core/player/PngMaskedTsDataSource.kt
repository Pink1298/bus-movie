package com.busmovie.app.core.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener

object PngTsPrefixStripper {
    const val TS_PACKET_SIZE = 188
    const val TS_SYNC_BYTE: Byte = 0x47
    private const val MAX_SCAN_OFFSET = 8192

    private val PNG_MAGIC = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    private val JPEG_MAGIC = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
    private val GIF_MAGIC = byteArrayOf(0x47, 0x49, 0x46, 0x38)
    private val RIFF_MAGIC = byteArrayOf(0x52, 0x49, 0x46, 0x46)
    private val BMP_MAGIC = byteArrayOf(0x42, 0x4D)

    fun findMaskedTsOffset(buffer: ByteArray, length: Int): Int {
        if (length < TS_PACKET_SIZE * 2 + 1) return -1

        if (isTripleTsSyncAt(buffer, length, 0)) {
            return 0
        }

        if (!looksLikeImageHeader(buffer, length)) {
            return -1
        }

        val maxStart = minOf(length - TS_PACKET_SIZE * 2 - 1, MAX_SCAN_OFFSET)
        for (i in 1..maxStart) {
            if (isTripleTsSyncAt(buffer, length, i)) {
                return i
            }
        }
        return -1
    }

    private fun isTripleTsSyncAt(buffer: ByteArray, length: Int, offset: Int): Boolean {
        if (offset < 0 || offset + TS_PACKET_SIZE * 2 >= length) return false
        return buffer[offset] == TS_SYNC_BYTE &&
            buffer[offset + TS_PACKET_SIZE] == TS_SYNC_BYTE &&
            buffer[offset + TS_PACKET_SIZE * 2] == TS_SYNC_BYTE
    }

    private fun looksLikeImageHeader(buffer: ByteArray, length: Int): Boolean {
        if (startsWith(buffer, length, PNG_MAGIC) ||
            startsWith(buffer, length, JPEG_MAGIC) ||
            startsWith(buffer, length, GIF_MAGIC) ||
            startsWith(buffer, length, RIFF_MAGIC) ||
            startsWith(buffer, length, BMP_MAGIC)
        ) {
            return true
        }
        val b0 = buffer[0].toInt() and 0xFF
        return (b0 and 0x80) != 0
    }

    private fun startsWith(buffer: ByteArray, length: Int, magic: ByteArray): Boolean {
        if (length < magic.size) return false
        for (i in magic.indices) {
            if (buffer[i] != magic[i]) return false
        }
        return true
    }
}

/**
 * Strips disguised image headers (such as fake `.png` prefixes used on HLS CDN segments) so
 * Media3's MPEG-TS extractor immediately sees clean `0x47` TS sync packets at byte 0.
 */
@OptIn(UnstableApi::class)
class PngMaskedTsDataSource(
    private val upstream: DataSource
) : DataSource {

    class Factory(
        private val upstreamFactory: DataSource.Factory
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            PngMaskedTsDataSource(upstreamFactory.createDataSource())
    }

    private val lookahead = ByteArray(16 * 1024)
    private var bufPos = 0
    private var bufLimit = 0
    private var strippedPrefix = false
    private var opened = false

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        bufPos = 0
        bufLimit = 0
        strippedPrefix = false

        val upstreamLen = upstream.open(dataSpec)
        opened = true

        if (dataSpec.position != 0L || !shouldInspectForMaskedTs(dataSpec.uri, upstream.responseHeaders)) {
            return upstreamLen
        }

        var filled = 0
        while (filled < 8192) {
            val n = upstream.read(lookahead, filled, lookahead.size - filled)
            if (n == C.RESULT_END_OF_INPUT || n < 0) break
            filled += n
        }

        val tsOffset = PngTsPrefixStripper.findMaskedTsOffset(lookahead, filled)
        if (tsOffset > 0) {
            strippedPrefix = true
            bufPos = tsOffset
            bufLimit = filled
            return if (upstreamLen != C.LENGTH_UNSET.toLong()) {
                (upstreamLen - tsOffset).coerceAtLeast(0L)
            } else {
                C.LENGTH_UNSET.toLong()
            }
        }

        bufPos = 0
        bufLimit = filled
        return upstreamLen
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bufPos < bufLimit) {
            val toCopy = minOf(length, bufLimit - bufPos)
            System.arraycopy(lookahead, bufPos, buffer, offset, toCopy)
            bufPos += toCopy
            return toCopy
        }
        return upstream.read(buffer, offset, length)
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> {
        val raw = upstream.responseHeaders
        if (!strippedPrefix) return raw
        val sanitized = LinkedHashMap<String, List<String>>(raw.size + 1)
        raw.forEach { (k, v) ->
            if (!k.equals("content-type", ignoreCase = true) &&
                !k.equals("content-length", ignoreCase = true)
            ) {
                sanitized[k] = v
            }
        }
        sanitized["Content-Type"] = listOf("video/mp2t")
        return sanitized
    }

    override fun close() {
        bufPos = 0
        bufLimit = 0
        strippedPrefix = false
        if (opened) {
            opened = false
            upstream.close()
        }
    }

    private fun shouldInspectForMaskedTs(uri: Uri, headers: Map<String, List<String>>): Boolean {
        val path = uri.path?.lowercase().orEmpty()
        if (path.endsWith(".png") || path.endsWith(".jpg") || path.endsWith(".jpeg") ||
            path.endsWith(".gif") || path.endsWith(".webp") || path.endsWith(".bmp")
        ) {
            return true
        }
        return headers.entries.any { (k, values) ->
            k.equals("content-type", ignoreCase = true) &&
                values.any { it.trim().lowercase().startsWith("image/") }
        }
    }
}
