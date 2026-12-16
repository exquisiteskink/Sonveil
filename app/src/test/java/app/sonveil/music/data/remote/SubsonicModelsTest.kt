package app.sonveil.music.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SubsonicModelsTest {
    @Test fun displayNameIgnoresBlankLegacyTitle() {
        assertEquals("Album", AlbumID3(id = "a", name = "", title = "").displayName)
        assertEquals("Legacy", AlbumID3(id = "a", name = "", title = "Legacy").displayName)
        assertEquals("Album", AlbumWithSongs(id = "a", name = "", title = " ").displayName)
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
