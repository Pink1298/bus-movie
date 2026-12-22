package com.busmovie.app.core.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.busmovie.app.core.data.local.QualityCapMode

data class VideoQualityOption(
    val id: String,
    val label: String,
    val height: Int,
    val bitrateBps: Int,
    val isAuto: Boolean = false,
    val groupIndex: Int = -1,
    val trackIndex: Int = -1
)

data class AudioTrackOption(
    val id: String,
    val label: String,
    val language: String?,
    val groupIndex: Int,
    val trackIndex: Int,
    val isSelected: Boolean
)

data class SubtitleTrackOption(
    val id: String,
    val label: String,
    val language: String?,
    val isOff: Boolean = false,
    val groupIndex: Int = -1,
    val trackIndex: Int = -1,
    val isSelected: Boolean = false
)

data class ParsedTrackState(
    val qualities: List<VideoQualityOption>,
    val selectedQualityId: String,
    val audioTracks: List<AudioTrackOption>,
    val subtitleTracks: List<SubtitleTrackOption>,
    val hasVerified4kTrack: Boolean
)

object TrackSelectionPolicy {
    const val AUTO_QUALITY_ID = "auto"

    /**
     * Pure policy helper used by both runtime Media3 track builder and unit tests.
     * Ensures 4K (2160p+) is ONLY offered when an actual stream track >= 2160p exists AND is supported
     * by the device's hardware decoder — never inferred from title or API labels.
     */
    fun buildQualityOptionsFromFormats(
        formats: List<Triple<Int, Int, Boolean>>, // (height, bitrateBps, isSupportedByDevice)
        supportsHardware4k: Boolean
    ): List<VideoQualityOption> {
        val result = mutableListOf(
            VideoQualityOption(
                id = AUTO_QUALITY_ID,
                label = "Tự động (ABR)",
                height = 0,
                bitrateBps = 0,
                isAuto = true
            )
        )

        val unique = formats
            .filter { (h, _, supported) ->
                h > 0 && supported && (h < 2160 || supportsHardware4k)
            }
            .groupBy { it.first }
            .mapValues { (_, list) -> list.maxBy { it.second } }
            .values
            .sortedByDescending { it.first }

        for ((height, bitrate, _) in unique) {
            val resTag = when {
                height >= 2160 -> "4K (${height}p)"
                height >= 1440 -> "2K (${height}p)"
                height >= 1080 -> "Full HD (1080p)"
                height >= 720 -> "HD (720p)"
                else -> "${height}p"
            }
            val kbps = if (bitrate > 0) " · ${bitrate / 1000} kbps" else ""
            result += VideoQualityOption(
                id = "h_${height}",
                label = "$resTag$kbps",
                height = height,
                bitrateBps = bitrate,
                isAuto = false
            )
        }
        return result
    }

    /**
     * Computes effective max (width, height) for Auto ABR mode based on device hardware 4K support,
     * user quality cap preference, and metered/cellular data-saver policy.
     */
    fun effectiveMaxVideoSize(
        capabilities: DeviceDisplayCapabilities,
        capMode: QualityCapMode,
        isMeteredCellular: Boolean,
        limitCellularTo720p: Boolean,
        capToNativeDisplayOnLowRam: Boolean = false
    ): Pair<Int, Int> {
        var maxW = if (capabilities.supportsHardware4kDecode) Int.MAX_VALUE else 1920
        var maxH = if (capabilities.supportsHardware4kDecode) Int.MAX_VALUE else 1080

        if (capMode != QualityCapMode.AUTO_BEST) {
            maxW = minOf(maxW, capMode.maxWidth)
            maxH = minOf(maxH, capMode.maxHeight)
        }
        if (isMeteredCellular && limitCellularTo720p) {
            maxW = minOf(maxW, 1280)
            maxH = minOf(maxH, 720)
        }
        if (capToNativeDisplayOnLowRam &&
            capabilities.isLowRamDevice &&
            capMode == QualityCapMode.AUTO_BEST &&
            capabilities.displayHeight in 360..720
        ) {
            maxW = minOf(maxW, capabilities.displayWidth.coerceAtLeast(1280))
            maxH = minOf(maxH, capabilities.displayHeight.coerceAtLeast(720))
        }
        return maxW to maxH
    }

    fun effectiveMaxHeightForEmbed(
        capabilities: DeviceDisplayCapabilities,
        capMode: QualityCapMode,
        isMeteredCellular: Boolean,
        limitCellularTo720p: Boolean
    ): Int {
        val (_, maxH) = effectiveMaxVideoSize(
            capabilities = capabilities,
            capMode = capMode,
            isMeteredCellular = isMeteredCellular,
            limitCellularTo720p = limitCellularTo720p,
            capToNativeDisplayOnLowRam = true
        )
        return if (maxH == Int.MAX_VALUE) 0 else maxH
    }
}

@OptIn(UnstableApi::class)
object TrackSelectionHelper {

    fun parseTracks(
        tracks: Tracks,
        capabilities: DeviceDisplayCapabilities,
        activeQualityId: String,
        subtitlesEnabled: Boolean
    ): ParsedTrackState {
        val videoQualities = mutableListOf(
            VideoQualityOption(
                id = TrackSelectionPolicy.AUTO_QUALITY_ID,
                label = "Tự động (ABR)",
                height = 0,
                bitrateBps = 0,
                isAuto = true
            )
        )
        val audioOptions = mutableListOf<AudioTrackOption>()
        val subtitleOptions = mutableListOf(
            SubtitleTrackOption(
                id = "sub_off",
                label = "Tắt phụ đề",
                language = null,
                isOff = true,
                isSelected = !subtitlesEnabled
            )
        )

        var has4k = false
        val videoByHeight = mutableMapOf<Int, VideoQualityOption>()
        val rawTextEntries = mutableListOf<Triple<Format, SubtitleTrackOption, Boolean>>()

        tracks.groups.forEachIndexed { groupIdx, group ->
            when (group.type) {
                C.TRACK_TYPE_VIDEO -> {
                    for (trackIdx in 0 until group.length) {
                        val format = group.getTrackFormat(trackIdx)
                        val height = format.height
                        val supported = group.isTrackSupported(trackIdx)
                        if (height <= 0 || !supported) continue
                        if (height >= 2160 && !capabilities.supportsHardware4kDecode) continue
                        if (height >= 2160) has4k = true

                        val bitrate = format.bitrate.coerceAtLeast(0)
                        val existing = videoByHeight[height]
                        if (existing == null || bitrate > existing.bitrateBps) {
                            val resTag = when {
                                height >= 2160 -> "4K (${height}p)"
                                height >= 1440 -> "2K (${height}p)"
                                height >= 1080 -> "Full HD (1080p)"
                                height >= 720 -> "HD (720p)"
                                else -> "${height}p"
                            }
                            val kbps = if (bitrate > 0) " · ${bitrate / 1000} kbps" else ""
                            videoByHeight[height] = VideoQualityOption(
                                id = "h_${height}",
                                label = "$resTag$kbps",
                                height = height,
                                bitrateBps = bitrate,
                                isAuto = false,
                                groupIndex = groupIdx,
                                trackIndex = trackIdx
                            )
                        }
                    }
                }

                C.TRACK_TYPE_AUDIO -> {
                    for (trackIdx in 0 until group.length) {
                        val format = group.getTrackFormat(trackIdx)
                        val label = buildTrackLabel(format, "Âm thanh ${audioOptions.size + 1}")
                        audioOptions += AudioTrackOption(
                            id = "aud_${groupIdx}_$trackIdx",
                            label = label,
                            language = format.language,
                            groupIndex = groupIdx,
                            trackIndex = trackIdx,
                            isSelected = group.isTrackSelected(trackIdx)
                        )
                    }
                }

                C.TRACK_TYPE_TEXT -> {
                    for (trackIdx in 0 until group.length) {
                        val format = group.getTrackFormat(trackIdx)
                        val isUnnamedCea = (format.sampleMimeType == MimeTypes.APPLICATION_CEA608 ||
                            format.sampleMimeType == MimeTypes.APPLICATION_CEA708) &&
                            format.label.isNullOrBlank() &&
                            (format.language.isNullOrBlank() || format.language.equals("und", ignoreCase = true))
                        val isSelected = subtitlesEnabled && group.isTrackSelected(trackIdx)
                        rawTextEntries += Triple(
                            format,
                            SubtitleTrackOption(
                                id = "sub_${groupIdx}_$trackIdx",
                                label = "",
                                language = format.language,
                                isOff = false,
                                groupIndex = groupIdx,
                                trackIndex = trackIdx,
                                isSelected = isSelected
                            ),
                            isUnnamedCea
                        )
                    }
                }
            }
        }

        val hasRealSubtitles = rawTextEntries.any { !it.third }
        val filteredTextEntries = if (hasRealSubtitles) {
            rawTextEntries.filter { !it.third }
        } else {
            rawTextEntries
        }
        filteredTextEntries.forEach { (format, baseOption, _) ->
            val label = buildTrackLabel(format, "Phụ đề ${subtitleOptions.size}")
            subtitleOptions += baseOption.copy(label = label)
        }

        val sortedQualities = listOf(videoQualities.first()) +
            videoByHeight.values.sortedByDescending { it.height }

        val resolvedSelectedQuality = if (sortedQualities.any { it.id == activeQualityId }) {
            activeQualityId
        } else {
            TrackSelectionPolicy.AUTO_QUALITY_ID
        }

        return ParsedTrackState(
            qualities = sortedQualities,
            selectedQualityId = resolvedSelectedQuality,
            audioTracks = audioOptions,
            subtitleTracks = subtitleOptions,
            hasVerified4kTrack = has4k
        )
    }

    fun applyQuality(
        trackSelector: DefaultTrackSelector,
        tracks: Tracks,
        option: VideoQualityOption,
        capabilities: DeviceDisplayCapabilities,
        autoMaxVideoSize: Pair<Int, Int>? = null
    ) {
        val builder = trackSelector.buildUponParameters()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)

        if (option.isAuto) {
            val (maxW, maxH) = autoMaxVideoSize ?: if (capabilities.supportsHardware4kDecode) {
                Int.MAX_VALUE to Int.MAX_VALUE
            } else {
                1920 to 1080
            }
            if (maxW == Int.MAX_VALUE && maxH == Int.MAX_VALUE) {
                builder.clearVideoSizeConstraints()
            } else {
                builder.setMaxVideoSize(maxW, maxH)
            }
        } else {
            val group = tracks.groups.getOrNull(option.groupIndex)
            if (group != null && option.trackIndex in 0 until group.length) {
                builder.addOverride(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            } else {
                builder.setMaxVideoSize(Int.MAX_VALUE, option.height)
            }
        }
        trackSelector.setParameters(builder.build())
    }

    fun downgradeFrom4kTo1080p(trackSelector: DefaultTrackSelector) {
        val builder = trackSelector.buildUponParameters()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            .setMaxVideoSize(1920, 1080)
        trackSelector.setParameters(builder.build())
    }

    fun applyAudioTrack(
        trackSelector: DefaultTrackSelector,
        tracks: Tracks,
        option: AudioTrackOption
    ) {
        val group = tracks.groups.getOrNull(option.groupIndex) ?: return
        if (option.trackIndex !in 0 until group.length) return
        val builder = trackSelector.buildUponParameters()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .addOverride(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
        trackSelector.setParameters(builder.build())
    }

    fun applySubtitleTrack(
        trackSelector: DefaultTrackSelector,
        tracks: Tracks,
        option: SubtitleTrackOption
    ) {
        val builder = trackSelector.buildUponParameters()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)

        if (option.isOff) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            val group = tracks.groups.getOrNull(option.groupIndex)
            if (group != null && option.trackIndex in 0 until group.length) {
                builder.addOverride(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            }
        }
        trackSelector.setParameters(builder.build())
    }

    private fun buildTrackLabel(format: Format, fallback: String): String {
        val lang = format.language?.uppercase()?.takeIf { it != "UND" }
        val label = format.label?.trim()?.takeIf { it.isNotEmpty() }
        return when {
            label != null && lang != null -> "$label ($lang)"
            label != null -> label
            lang != null -> lang
            else -> fallback
        }
    }
}
