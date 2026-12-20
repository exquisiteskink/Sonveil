package app.sonveil.music.data.remote

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SubsonicModelsTest {
    @Test fun displayNameIgnoresBlankLegacyTitle() {
        assertEquals("Album", AlbumID3(id = "a", name = "", title = "").displayName)
        assertEquals("Legacy", AlbumID3(id = "a", name = "", title = "Legacy").displayName)
        assertEquals("Album", AlbumWithSongs(id = "a", name = "", title = " ").displayName)
    }

    @Test fun albumInfoOrdersImageUrlsAndSkipsBlanks() {
        val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
        val info = json.decodeFromString<AlbumInfo>(
            """{"notes":"Notes","largeImageUrl":"https://music.example/large.jpg","smallImageUrl":" ","mediumImageUrl":"https://music.example/medium.jpg"}""",
        )
        assertEquals(
            listOf("https://music.example/large.jpg", "https://music.example/medium.jpg"),
            info.imageUrls,
        )
    }

    @Test fun albumId3AndWithSongsDecodeNumericMusicFolderIdAndItemDates() {
        val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
        val body = """{"id":"a1","musicFolderId":1,"releaseDate":{"year":2001,"month":3,"day":10},"originalReleaseDate":{"year":1999,"month":12}}"""
        val album = json.decodeFromString<AlbumID3>(body)
        assertEquals("1", album.musicFolderId)
        assertEquals("2001-03-10", album.releaseDate)
        assertEquals("1999-12", album.originalReleaseDate)
        val full = json.decodeFromString<AlbumWithSongs>(body)
        assertEquals("1", full.musicFolderId)
        assertEquals("2001-03-10", full.releaseDate)
        assertEquals("1999-12", full.originalReleaseDate)
    }

    @Test fun albumPathsMatchRealNavidromeStyleResponse() {
        val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }
        val album = json.decodeFromString<AlbumID3>(
            """{"id":"ad0f112b6dcf83de5e9cae85d07f0d35","name":"8-bit lagerfeuer","version":"Deluxe Edition","artist":"pornophonique","year":2007,"coverArt":"al-ad0f","starred":"2023-03-22T01:51:06Z","duration":1954,"playCount":97,"genre":"Hip-Hop","created":"2023-03-10T02:19:35Z","artistId":"91c3901ac465b9efc439e4be4270c2b6","songCount":8,"played":"2023-03-28T00:45:13Z","userRating":4,"recordLabels":[{"name":"Sony"}],"musicBrainzId":"189002e7-3285-4e2e-92a3-7f6c30d407a2","genres":[{"name":"Hip-Hop"}],"artists":[{"id":"ar-1","name":"Artist 1"}],"displayArtist":"Artist 1","releaseDate":{"year":2001,"month":3,"day":10},"originalReleaseDate":{"year":2001,"month":3,"day":10},"isCompilation":false,"musicFolderId":1}""",
        )
        assertEquals("8-bit lagerfeuer", album.name)
        assertEquals("1", album.musicFolderId)
        assertEquals("2001-03-10", album.releaseDate)
        assertEquals("Artist 1", album.displayArtist)
        assertEquals("ar-1", album.artists.single().id)
    }

    @Test fun sampleRateLabelKeepsFractionalKhz() {
        assertEquals("44.1 kHz", Song(id = "a", samplingRate = 44_100).sampleRateLabel)
        assertEquals("22.05 kHz", Song(id = "a", samplingRate = 22_050).sampleRateLabel)
        assertEquals("11.025 kHz", Song(id = "a", samplingRate = 11_025).sampleRateLabel)
        assertEquals("48 kHz", Song(id = "a", samplingRate = 48_000).sampleRateLabel)
        assertEquals("960 Hz", Song(id = "a", samplingRate = 960).sampleRateLabel)
        assertNull(Song(id = "a").sampleRateLabel)
    }
}
