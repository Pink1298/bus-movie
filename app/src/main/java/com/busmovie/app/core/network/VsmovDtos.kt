package com.busmovie.app.core.network

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Decodes any JSON primitive to String?, safely returning null when PHP/Laravel APIs serialize
 * an empty field as `{}` (JsonObject), `[]` (JsonArray), or `null`.
 */
object LenientStringSerializer : KSerializer<String?> {
    @OptIn(ExperimentalSerializationApi::class)
    override val descriptor: SerialDescriptor = String.serializer().nullable.descriptor

    @OptIn(ExperimentalSerializationApi::class)
    override fun serialize(encoder: Encoder, value: String?) {
        if (value == null) encoder.encodeNull() else encoder.encodeString(value)
    }

    override fun deserialize(decoder: Decoder): String? {
        val jsonDecoder = decoder as? JsonDecoder ?: return decoder.decodeString()
        val element = jsonDecoder.decodeJsonElement()
        return (element as? JsonPrimitive)?.takeUnless { it is JsonNull }?.contentOrNull
    }
}

object LenientStringListSerializer : KSerializer<List<String>> {
    private val listDelegate = ListSerializer(String.serializer())
    override val descriptor: SerialDescriptor = listDelegate.descriptor

    override fun serialize(encoder: Encoder, value: List<String>) {
        listDelegate.serialize(encoder, value)
    }

    override fun deserialize(decoder: Decoder): List<String> {
        val jsonDecoder = decoder as? JsonDecoder ?: return emptyList()
        return when (val element = jsonDecoder.decodeJsonElement()) {
            is JsonArray -> element.mapNotNull { (it as? JsonPrimitive)?.takeUnless { p -> p is JsonNull }?.contentOrNull }
            is JsonPrimitive -> element.takeUnless { it is JsonNull }?.contentOrNull?.let { listOf(it) }.orEmpty()
            else -> emptyList()
        }
    }
}

open class LenientListSerializer<T>(
    private val elementSerializer: KSerializer<T>
) : KSerializer<List<T>> {
    private val listDelegate = ListSerializer(elementSerializer)
    override val descriptor: SerialDescriptor = listDelegate.descriptor

    override fun serialize(encoder: Encoder, value: List<T>) {
        listDelegate.serialize(encoder, value)
    }

    override fun deserialize(decoder: Decoder): List<T> {
        val jsonDecoder = decoder as? JsonDecoder ?: return emptyList()
        val element = jsonDecoder.decodeJsonElement()
        if (element !is JsonArray) return emptyList()
        return element.mapNotNull { item ->
            runCatching { jsonDecoder.json.decodeFromJsonElement(elementSerializer, item) }.getOrNull()
        }
    }
}

open class LenientObjectSerializer<T : Any>(
    private val delegate: KSerializer<T>,
    serialName: String
) : KSerializer<T?> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor(serialName)

    @OptIn(ExperimentalSerializationApi::class)
    override fun serialize(encoder: Encoder, value: T?) {
        if (value == null) encoder.encodeNull() else delegate.serialize(encoder, value)
    }

    override fun deserialize(decoder: Decoder): T? {
        val jsonDecoder = decoder as? JsonDecoder ?: return null
        val element = jsonDecoder.decodeJsonElement()
        if (element !is JsonObject) return null
        return runCatching { jsonDecoder.json.decodeFromJsonElement(delegate, element) }.getOrNull()
    }
}

object LenientMovieSummaryListSerializer : LenientListSerializer<VsmovMovieSummaryDto>(VsmovMovieSummaryDto.serializer())
object LenientTaxonListSerializer : LenientListSerializer<VsmovTaxonDto>(VsmovTaxonDto.serializer())
object LenientEpisodeServerListSerializer : LenientListSerializer<VsmovEpisodeServerDto>(VsmovEpisodeServerDto.serializer())
object LenientEpisodeDataListSerializer : LenientListSerializer<VsmovEpisodeDataDto>(VsmovEpisodeDataDto.serializer())

object LenientPaginationSerializer : LenientObjectSerializer<VsmovPaginationDto>(VsmovPaginationDto.serializer(), "LenientPagination")
object LenientTaxonDataSerializer : LenientObjectSerializer<VsmovTaxonDataDto>(VsmovTaxonDataDto.serializer(), "LenientTaxonData")
object LenientTmdbSerializer : LenientObjectSerializer<VsmovTmdbDto>(VsmovTmdbDto.serializer(), "LenientTmdb")
object LenientMovieDetailSerializer : LenientObjectSerializer<VsmovMovieDetailDto>(VsmovMovieDetailDto.serializer(), "LenientMovieDetail")

@Serializable
data class VsmovMovieListResponseDto(
    val status: JsonElement? = null,
    @Serializable(with = LenientMovieSummaryListSerializer::class)
    val items: List<VsmovMovieSummaryDto> = emptyList(),
    @Serializable(with = LenientStringSerializer::class)
    val pathImage: String? = null,
    @Serializable(with = LenientPaginationSerializer::class)
    val pagination: VsmovPaginationDto? = null
)

@Serializable
data class VsmovTaxonListResponseDto(
    val status: JsonElement? = null,
    @Serializable(with = LenientStringSerializer::class)
    val message: String? = null,
    @Serializable(with = LenientTaxonDataSerializer::class)
    val data: VsmovTaxonDataDto? = null,
    @Serializable(with = LenientTaxonListSerializer::class)
    val items: List<VsmovTaxonDto> = emptyList()
)

@Serializable
data class VsmovTaxonDataDto(
    @Serializable(with = LenientTaxonListSerializer::class)
    val items: List<VsmovTaxonDto> = emptyList()
)

@Serializable
data class VsmovTaxonDto(
    @SerialName("_id") val rawId: JsonElement? = null,
    val id: JsonElement? = null,
    @Serializable(with = LenientStringSerializer::class)
    val name: String? = null,
    @Serializable(with = LenientStringSerializer::class)
    val slug: String? = null
)

@Serializable
data class VsmovPaginationDto(
    val totalItems: JsonElement? = null,
    val totalItemsPerPage: JsonElement? = null,
    val currentPage: JsonElement? = null,
    val totalPages: JsonElement? = null
)

@Serializable
data class VsmovTmdbDto(
    @Serializable(with = LenientStringSerializer::class)
    val type: String? = null,
    val id: JsonElement? = null,
    val season: JsonElement? = null,
    @SerialName("vote_average") val voteAverage: JsonElement? = null,
    @SerialName("vote_count") val voteCount: JsonElement? = null
)

@Serializable
data class VsmovMovieSummaryDto(
    @SerialName("_id") val rawId: JsonElement? = null,
    @Serializable(with = LenientStringSerializer::class)
    val name: String? = null,
    @SerialName("origin_name")
    @Serializable(with = LenientStringSerializer::class)
    val originName: String? = null,
    @Serializable(with = LenientStringSerializer::class)
    val slug: String? = null,
    @SerialName("poster_url")
    @Serializable(with = LenientStringSerializer::class)
    val posterUrl: String? = null,
    @SerialName("thumb_url")
    @Serializable(with = LenientStringSerializer::class)
    val thumbUrl: String? = null,
    val year: JsonElement? = null,
    @Serializable(with = LenientTmdbSerializer::class)
    val tmdb: VsmovTmdbDto? = null
)

@Serializable
data class VsmovMovieDetailResponseDto(
    val status: JsonElement? = null,
    @Serializable(with = LenientStringSerializer::class)
    val msg: String? = null,
    @Serializable(with = LenientMovieDetailSerializer::class)
    val movie: VsmovMovieDetailDto? = null,
    @Serializable(with = LenientEpisodeServerListSerializer::class)
    val episodes: List<VsmovEpisodeServerDto> = emptyList()
)

@Serializable
data class VsmovMovieDetailDto(
    @SerialName("_id") val rawId: JsonElement? = null,
    @Serializable(with = LenientStringSerializer::class)
    val name: String? = null,
    @SerialName("origin_name")
    @Serializable(with = LenientStringSerializer::class)
    val originName: String? = null,
    @Serializable(with = LenientStringSerializer::class)
    val slug: String? = null,
    @Serializable(with = LenientStringSerializer::class)
    val content: String? = null,
    @Serializable(with = LenientStringSerializer::class)
    val type: String? = null,
    @Serializable(with = LenientStringSerializer::class)
    val status: String? = null,
    @SerialName("poster_url")
    @Serializable(with = LenientStringSerializer::class)
    val posterUrl: String? = null,
    @SerialName("thumb_url")
    @Serializable(with = LenientStringSerializer::class)
    val thumbUrl: String? = null,
    @SerialName("trailer_url")
    @Serializable(with = LenientStringSerializer::class)
    val trailerUrl: String? = null,
    @Serializable(with = LenientStringSerializer::class)
    val time: String? = null,
    @SerialName("episode_current")
    @Serializable(with = LenientStringSerializer::class)
    val episodeCurrent: String? = null,
    @SerialName("episode_total")
    @Serializable(with = LenientStringSerializer::class)
    val episodeTotal: String? = null,
    @Serializable(with = LenientStringSerializer::class)
    val quality: String? = null,
    @Serializable(with = LenientStringSerializer::class)
    val lang: String? = null,
    val year: JsonElement? = null,
    val view: JsonElement? = null,
    @Serializable(with = LenientStringListSerializer::class)
    val actor: List<String> = emptyList(),
    @Serializable(with = LenientStringListSerializer::class)
    val director: List<String> = emptyList(),
    @Serializable(with = LenientTaxonListSerializer::class)
    val category: List<VsmovTaxonDto> = emptyList(),
    @Serializable(with = LenientTaxonListSerializer::class)
    val country: List<VsmovTaxonDto> = emptyList(),
    @Serializable(with = LenientTmdbSerializer::class)
    val tmdb: VsmovTmdbDto? = null
)

@Serializable
data class VsmovEpisodeServerDto(
    @SerialName("server_name")
    @Serializable(with = LenientStringSerializer::class)
    val serverName: String? = null,
    @SerialName("server_data")
    @Serializable(with = LenientEpisodeDataListSerializer::class)
    val serverData: List<VsmovEpisodeDataDto> = emptyList()
)

@Serializable
data class VsmovEpisodeDataDto(
    @Serializable(with = LenientStringSerializer::class)
    val name: String? = null,
    @Serializable(with = LenientStringSerializer::class)
    val slug: String? = null,
    @Serializable(with = LenientStringSerializer::class)
    val filename: String? = null,
    @SerialName("link_embed")
    @Serializable(with = LenientStringSerializer::class)
    val linkEmbed: String? = null,
    @SerialName("link_m3u8")
    @Serializable(with = LenientStringSerializer::class)
    val linkM3u8: String? = null,
    @SerialName("link_mp4")
    @Serializable(with = LenientStringSerializer::class)
    val linkMp4: String? = null,
    @SerialName("link_dash")
    @Serializable(with = LenientStringSerializer::class)
    val linkDash: String? = null,
    @SerialName("link_mpd")
    @Serializable(with = LenientStringSerializer::class)
    val linkMpd: String? = null
)

internal fun JsonElement?.asStringOrNull(): String? =
    (this as? JsonPrimitive)?.takeUnless { it is JsonNull }?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

internal fun JsonElement?.asIntOrNull(): Int? =
    (this as? JsonPrimitive)?.takeUnless { it is JsonNull }?.let { it.intOrNull ?: it.contentOrNull?.trim()?.toIntOrNull() }

internal fun JsonElement?.asLongOrNull(): Long? =
    (this as? JsonPrimitive)?.takeUnless { it is JsonNull }?.contentOrNull?.trim()?.toLongOrNull()

internal fun JsonElement?.asDoubleOrNull(): Double? =
    (this as? JsonPrimitive)?.takeUnless { it is JsonNull }?.contentOrNull?.trim()?.toDoubleOrNull()
