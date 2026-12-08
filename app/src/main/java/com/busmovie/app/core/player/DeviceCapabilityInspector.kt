package com.busmovie.app.core.player

import android.app.ActivityManager
import android.content.Context
import android.hardware.display.DisplayManager
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.Build
import android.view.Display

data class DeviceDisplayCapabilities(
    val maxHardwareDecodeHeight: Int,
    val supported4kCodecs: List<String>,
    val displayWidth: Int,
    val displayHeight: Int,
    val isDisplay4k: Boolean,
    val isLowRamDevice: Boolean,
    val totalRamMb: Long
) {
    val supportsHardware4kDecode: Boolean get() = maxHardwareDecodeHeight >= 2160
}

object DeviceCapabilityInspector {
    private val target4kMimeTypes = listOf(
        "video/hevc" to "HEVC/H.265",
        "video/avc" to "AVC/H.264",
        "video/x-vnd.on2.vp9" to "VP9",
        "video/av01" to "AV1"
    )

    fun inspect(context: Context): DeviceDisplayCapabilities {
        val (maxHeight, codecs4k) = inspectVideoDecoders()
        val (dispW, dispH) = inspectPrimaryDisplayResolution(context)
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memInfo)
        val totalRamMb = memInfo.totalMem / (1024L * 1024L)
        val isLowRam = (activityManager?.isLowRamDevice == true) || (totalRamMb in 1L..2300L)

        return DeviceDisplayCapabilities(
            maxHardwareDecodeHeight = maxHeight,
            supported4kCodecs = codecs4k,
            displayWidth = dispW,
            displayHeight = dispH,
            isDisplay4k = dispW >= 3840 || dispH >= 2160,
            isLowRamDevice = isLowRam,
            totalRamMb = totalRamMb
        )
    }

    private fun inspectVideoDecoders(): Pair<Int, List<String>> {
        val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
        var maxHeight = 1080
        val codecs4k = mutableListOf<String>()

        for (info in codecList) {
            if (info.isEncoder) continue
            val isHw = isHardwareDecoder(info)
            if (!isHw) continue

            for ((mime, label) in target4kMimeTypes) {
                if (!info.supportedTypes.any { it.equals(mime, ignoreCase = true) }) continue
                val caps = runCatching { info.getCapabilitiesForType(mime) }.getOrNull() ?: continue
                val videoCaps = caps.videoCapabilities ?: continue
                if (videoCaps.isSizeSupported(3840, 2160)) {
                    maxHeight = maxOf(maxHeight, 2160)
                    if (label !in codecs4k) {
                        codecs4k += label
                    }
                } else if (videoCaps.isSizeSupported(1920, 1080)) {
                    maxHeight = maxOf(maxHeight, 1080)
                }
            }
        }
        return maxHeight to codecs4k
    }

    private fun isHardwareDecoder(info: MediaCodecInfo): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return info.isHardwareAccelerated
        }
        val name = info.name.lowercase()
        val isSoftware = name.startsWith("omx.google.") ||
            name.startsWith("c2.android.") ||
            name.contains(".sw.") ||
            name.contains("ffmpeg")
        return !isSoftware
    }

    private fun inspectPrimaryDisplayResolution(context: Context): Pair<Int, Int> {
        val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
        val mode = display?.mode
        if (mode != null) {
            return mode.physicalWidth to mode.physicalHeight
        }
        val metrics = context.resources.displayMetrics
        return metrics.widthPixels to metrics.heightPixels
    }
}
