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

    @Test fun albumId3AndWithSongsDecodeNumericMusicFolderId() {
        val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
        val album = json.decodeFromString<AlbumID3>("""{"id":"a1","musicFolderId":1}""")
        assertEquals("1", album.musicFolderId)
        val full = json.decodeFromString<AlbumWithSongs>("""{"id":"a1","musicFolderId":1}""")
        assertEquals("1", full.musicFolderId)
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
