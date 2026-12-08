package com.busmovie.app

import com.busmovie.app.core.model.AudioVersion
import com.busmovie.app.core.model.PlaybackSource
import com.busmovie.app.core.model.StreamType
import com.busmovie.app.core.network.VsmovEpisodeDataDto
import com.busmovie.app.core.network.VsmovMapper
import com.busmovie.app.core.network.VsmovMovieDetailResponseDto
import com.busmovie.app.core.network.VsmovMovieListResponseDto
import com.busmovie.app.core.network.VsmovTaxonListResponseDto
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VsmovMapperTest {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
    }

    @Test
    fun `maps real search json with string totalItemsPerPage and swapped poster thumb`() {
        val raw = """
            {
              "status": true,
              "items": [
                {
                  "tmdb": {"type":"movie","id":"299534","season":null,"vote_average":"8.2","vote_count":28141},
                  "_id": 51016,
                  "name": "Avengers 4: Hồi Kết",
                  "origin_name": "Avengers: Endgame",
                  "slug": "avengers-4-hoi-ket-178544376755563",
                  "poster_url": "/storage/images/91iy9F1JOG1dvM6M6JNYgvScZpK.jpg",
                  "thumb_url": "https://vsmov.com/storage/images/8go3YE9sBMQaCXEx23j6BAfeuxd.jpg",
                  "year": 2019
                }
              ],
              "pagination": {"totalItems":10,"totalItemsPerPage":"5","currentPage":1,"totalPages":2}
            }
        """.trimIndent()

        val dto = json.decodeFromString<VsmovMovieListResponseDto>(raw)
        val mapped = VsmovMapper.mapMovieList(dto)

        assertEquals(1, mapped.items.size)
        val item = mapped.items.first()
        assertEquals("51016", item.id)
        // thumb_url (2:3 portrait) maps to portraitPosterUrl, relative poster_url normalized to backdrop
        assertEquals("https://vsmov.com/storage/images/8go3YE9sBMQaCXEx23j6BAfeuxd.jpg", item.portraitPosterUrl)
        assertEquals("https://vsmov.com/storage/images/91iy9F1JOG1dvM6M6JNYgvScZpK.jpg", item.landscapeBackdropUrl)
        assertEquals(5, mapped.pagination.itemsPerPage)
        assertEquals(2, mapped.pagination.totalPages)
        assertTrue(mapped.pagination.hasNextPage)
    }

    @Test
    fun `maps years and categories with mixed int and string ids`() {
        val yearsJson = """
            {"status":"success","message":"","data":{"items":[{"_id":"2026","name":"2026","slug":"2026"}]}}
        """.trimIndent()
        val catsJson = """
            {"status":"success","message":"","data":{"items":[{"_id":30,"name":"Hành Động","slug":"hanh-dong"}]}}
        """.trimIndent()

        val years = VsmovMapper.mapTaxons(json.decodeFromString<VsmovTaxonListResponseDto>(yearsJson))
        val cats = VsmovMapper.mapTaxons(json.decodeFromString<VsmovTaxonListResponseDto>(catsJson))

        assertEquals("2026", years.single().id)
        assertEquals("30", cats.single().id)
        assertEquals("hanh-dong", cats.single().slug)
    }

    @Test
    fun `normalizes server whitespace, detects audio version, and isolates embed vs unavailable`() {
        val raw = """
            {
              "status": true,
              "msg": "",
              "movie": {
                "_id": 51016,
                "name": "Avengers 4",
                "slug": "avengers-4",
                "quality": "4K",
                "lang": "Vietsub",
                "year": 2019
              },
              "episodes": [
                {
                  "server_name": "Vietsub\r\n                        #1",
                  "server_data": [
                    {"name":"Full","slug":"tap-full","filename":"Full","link_embed":"https://v6.streamvsmov.com/video/abc"},
                    {"name":"2","slug":"tap-2","filename":"2","link_embed":null}
                  ]
                },
                {
                  "server_name": "Thuyết Minh #1",
                  "server_data": [
                    {"name":"Full","slug":"tap-full","filename":"Full","link_m3u8":"https://cdn.example.com/master.m3u8","link_embed":"https://embed.example.com/1"}
                  ]
                }
              ]
            }
        """.trimIndent()

        val detail = VsmovMapper.mapMovieDetail(json.decodeFromString<VsmovMovieDetailResponseDto>(raw))
        assertNotNull(detail)
        detail!!

        assertEquals("Vietsub #1", detail.servers[0].serverName)
        assertEquals(AudioVersion.VIETSUB, detail.servers[0].audioVersion)
        assertTrue(detail.servers[0].episodes[0].source is PlaybackSource.EmbedOnly)
        assertEquals(PlaybackSource.Unavailable, detail.servers[0].episodes[1].source)

        assertEquals(AudioVersion.THUYET_MINH, detail.servers[1].audioVersion)
        val direct = detail.servers[1].episodes[0].source as PlaybackSource.DirectStream
        assertEquals(StreamType.HLS, direct.streamType)
        assertEquals("https://cdn.example.com/master.m3u8", direct.url)
    }

    @Test
    fun `prioritizes HLS over DASH over MP4`() {
        val source = VsmovMapper.classifyPlaybackSource(
            VsmovEpisodeDataDto(
                name = "1",
                slug = "tap-1",
                linkM3u8 = "https://cdn.example.com/a.m3u8",
                linkDash = "https://cdn.example.com/a.mpd",
                linkMp4 = "https://cdn.example.com/a.mp4",
                linkEmbed = "https://cdn.example.com/embed"
            )
        )
        assertEquals(PlaybackSource.DirectStream("https://cdn.example.com/a.m3u8", StreamType.HLS), source)

        val dashOnly = VsmovMapper.classifyPlaybackSource(
            VsmovEpisodeDataDto(
                name = "1",
                slug = "tap-1",
                linkDash = "https://cdn.example.com/a.mpd",
                linkMp4 = "https://cdn.example.com/a.mp4"
            )
        )
        assertEquals(PlaybackSource.DirectStream("https://cdn.example.com/a.mpd", StreamType.DASH), dashOnly)
    }

    @Test
    fun `handles empty object poster_url like nang-tua-vu-son in list and detail`() {
        val listRaw = """
            {
              "status": true,
              "items": [
                {
                  "tmdb": {"type":"tv","id":"319087","season":null,"vote_average":"0.0","vote_count":0},
                  "_id": 55211,
                  "name": "Nàng Tựa Vu Sơn",
                  "origin_name": "Desire in Reverie",
                  "slug": "nang-tua-vu-son",
                  "poster_url": {},
                  "thumb_url": "https:\/\/vsmov.com\/storage\/images\/u0OI3mZPgcGGYOOZls6lPARHmFR.jpg",
                  "year": 2026
                }
              ],
              "pagination": {"totalItems":1,"totalItemsPerPage":20,"currentPage":1,"totalPages":1}
            }
        """.trimIndent()

        val listDto = json.decodeFromString<VsmovMovieListResponseDto>(listRaw)
        val mappedList = VsmovMapper.mapMovieList(listDto)
        assertEquals(1, mappedList.items.size)
        val summary = mappedList.items.single()
        assertEquals("nang-tua-vu-son", summary.slug)
        assertEquals("https://vsmov.com/storage/images/u0OI3mZPgcGGYOOZls6lPARHmFR.jpg", summary.portraitPosterUrl)
        assertEquals("https://vsmov.com/storage/images/u0OI3mZPgcGGYOOZls6lPARHmFR.jpg", summary.landscapeBackdropUrl)

        val detailRaw = """
            {
              "status": true,
              "msg": "",
              "movie": {
                "_id": 55211,
                "name": "Nàng Tựa Vu Sơn",
                "slug": "nang-tua-vu-son",
                "poster_url": {},
                "thumb_url": "https:\/\/vsmov.com\/storage\/images\/u0OI3mZPgcGGYOOZls6lPARHmFR.jpg",
                "trailer_url": {},
                "actor": {},
                "director": []
              },
              "episodes": []
            }
        """.trimIndent()

        val detailDto = json.decodeFromString<VsmovMovieDetailResponseDto>(detailRaw)
        val detail = VsmovMapper.mapMovieDetail(detailDto)
        assertNotNull(detail)
        assertEquals("https://vsmov.com/storage/images/u0OI3mZPgcGGYOOZls6lPARHmFR.jpg", detail!!.landscapeBackdropUrl)
        assertTrue(detail.actors.isEmpty())
        assertTrue(detail.directors.isEmpty())
    }

    @Test
    fun `handles php json type mismatches and deduplicates duplicate slugs`() {
        val raw = """
            {
              "status": "success",
              "items": [
                {"_id": 1, "name": "Phim A", "slug": "phim-a", "poster_url": [], "thumb_url": {}, "tmdb": []},
                {"_id": 2, "name": "Phim A (trùng)", "slug": "phim-a", "poster_url": "https://vsmov.com/a.jpg", "tmdb": []},
                {"_id": 3, "name": "Phim B", "slug": "phim-b", "poster_url": "https://vsmov.com/b.jpg", "year": {}}
              ],
              "pagination": []
            }
        """.trimIndent()

        val dto = json.decodeFromString<VsmovMovieListResponseDto>(raw)
        val mapped = VsmovMapper.mapMovieList(dto)

        assertEquals(2, mapped.items.size)
        assertEquals("phim-a", mapped.items[0].slug)
        assertEquals("phim-b", mapped.items[1].slug)
        assertEquals(null, mapped.items[1].year)
        assertEquals(1, mapped.pagination.currentPage)
    }

    @Test
    fun `decodes named and numeric html entities in movie synopsis`() {
        val raw = """
            {
              "status": true,
              "msg": "",
              "movie": {
                "_id": 99,
                "name": "Test Entity",
                "slug": "test-entity",
                "content": "<p>It&#039;s a story&#x27;s &ldquo;hero&rdquo; &ndash; fighting &amp; winning&hellip;&nbsp;End.</p>"
              },
              "episodes": []
            }
        """.trimIndent()

        val detail = VsmovMapper.mapMovieDetail(json.decodeFromString<VsmovMovieDetailResponseDto>(raw))
        assertNotNull(detail)
        assertEquals("It's a story's “hero” – fighting & winning… End.", detail!!.synopsis)
    }
}
