package app.sonveil.music.data.album

import app.sonveil.music.data.remote.AlbumID3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlbumGroupingTest {
    private fun album(
        id: String,
        name: String = "Album",
        artist: String? = "Artist",
        musicBrainzId: String? = null,
        releaseDate: String? = null,
        originalReleaseDate: String? = null,
        isCompilation: Boolean? = null,
        version: String? = null,
        coverArt: String? = null,
        musicFolderId: String? = null,
        songCount: Int = 1,
        duration: Int = 100,
    ) = AlbumID3(
        id = id,
        name = name,
        artist = artist,
        musicBrainzId = musicBrainzId,
        releaseDate = releaseDate,
        originalReleaseDate = originalReleaseDate,
        isCompilation = isCompilation,
        version = version,
        coverArt = coverArt,
        musicFolderId = musicFolderId,
        songCount = songCount,
        duration = duration,
    )

    @Test fun mergesSameTitleAndArtistAcrossServerIds() {
        val groups = AlbumGrouping.group(listOf(
            album("a1", songCount = 5, duration = 500, coverArt = "ca1"),
            album("a2", songCount = 4, duration = 400, coverArt = "ca2"),
        ))
        assertEquals(1, groups.size)
        assertEquals(listOf("a1", "a2"), groups.single().albumIds)
        val display = groups.single().displayAlbum()
        assertEquals("a1", display.id)
        assertEquals(9, display.songCount)
        assertEquals(900, display.duration)
        assertEquals("ca1", display.coverArt)
        assertEquals(listOf("ca1", "ca2"), display.groupCoverArtIds)
        val merged = groups.single().displayAlbum(mergedSongCount = 8, mergedDuration = 800)
        assertEquals(8, merged.songCount)
        assertEquals(800, merged.duration)
    }

    @Test fun differentMusicFoldersNeverMerge() {
        assertTrue(AlbumGrouping.canMerge(
            album("a1", musicFolderId = "f1"),
            album("a2", musicFolderId = "f1"),
        ))
        assertFalse(AlbumGrouping.canMerge(
            album("a1", musicFolderId = "f1"),
            album("a2", musicFolderId = "f2"),
        ))
        assertEquals(2, AlbumGrouping.group(listOf(
            album("a1", musicFolderId = "f1"),
            album("a2", musicFolderId = "f2"),
        )).size)
        assertFalse(AlbumGrouping.canMerge(
            album("a1", musicFolderId = "f1"),
            album("a2", musicFolderId = null),
        ))
    }

    @Test fun sameNameDifferentArtistIdsDoNotMerge() {
        assertFalse(AlbumGrouping.canMerge(
            album("a1").copy(artistId = "ar1"),
            album("a2").copy(artistId = "ar2"),
        ))
        assertTrue(AlbumGrouping.canMerge(
            album("a1").copy(artistId = "ar1"),
            album("a2").copy(artistId = "ar1"),
        ))
    }

    @Test fun sameTitleDifferentArtistStaysSeparate() {
        val groups = AlbumGrouping.group(listOf(
            album("a1", artist = "Artist One"),
            album("a2", artist = "Artist Two"),
        ))
        assertEquals(2, groups.size)
    }

    @Test fun blankArtistOrTitleNeverAutoMerges() {
        val groups = AlbumGrouping.group(listOf(
            album("a1", artist = ""),
            album("a2", artist = ""),
            album("b1", name = ""),
            album("b2", name = ""),
        ))
        assertEquals(4, groups.size)
    }

    @Test fun sameMusicBrainzIdMergesAcrossMinorMetadataDifferences() {
        val groups = AlbumGrouping.group(listOf(
            album("a1", name = "Album", artist = "Artist", musicBrainzId = "MB-1", releaseDate = "2020"),
            album("a2", name = " album ", artist = "Artist", musicBrainzId = "mb-1", releaseDate = "2020-05-01"),
        ))
        assertEquals(1, groups.size)
    }

    @Test fun sameMusicBrainzIdDoesNotCollapseDifferentlyTitledEditions() {
        val groups = AlbumGrouping.group(listOf(
            album("a1", name = "Album", musicBrainzId = "MB-1"),
            album("a2", name = "Album (Deluxe)", musicBrainzId = "mb-1"),
        ))
        assertEquals(2, groups.size)
    }

    @Test fun yearConflictBlocksFallbackMerge() {
        val groups = AlbumGrouping.group(listOf(
            album("a1", name = "Album", artist = "Artist", releaseDate = null, originalReleaseDate = null),
            album("a2", name = "Album", artist = "Artist", releaseDate = null, originalReleaseDate = null),
        ))
        assertEquals(1, groups.size)
        assertFalse(AlbumGrouping.canMerge(
            album("a1").copy(year = 2001),
            album("a2").copy(year = 2002),
        ))
    }

    @Test fun editionKnownOnOneSideBlocksFallbackMerge() {
        assertFalse(AlbumGrouping.canMerge(
            album("a1", version = "Deluxe"),
            album("a2", version = null),
        ))
    }

    @Test fun albumArtistsArraySuppliesAlbumArtistIdentity() {
        val a1 = album("a1", artist = "Track Artist").copy(
            artists = listOf(app.sonveil.music.data.remote.ArtistID3(id = "ar1", name = "Album Artist")),
        )
        val a2 = album("a2", artist = "Track Artist").copy(displayArtist = "Album Artist")
        assertEquals(1, AlbumGrouping.group(listOf(a1, a2)).size)
    }

    @Test fun conflictingMusicBrainzIdsBlockMerge() {
        val groups = AlbumGrouping.group(listOf(
            album("a1", musicBrainzId = "mb-1"),
            album("a2", musicBrainzId = "mb-2"),
        ))
        assertEquals(2, groups.size)
        assertFalse(AlbumGrouping.canMerge(
            album("a1", musicBrainzId = "mb-1"),
            album("a2", musicBrainzId = "mb-2"),
        ))
    }

    @Test fun conflictingVersionBlocksEvenWithSameMbid() {
        val groups = AlbumGrouping.group(listOf(
            album("a1", musicBrainzId = "mb-1", version = "Standard"),
            album("a2", musicBrainzId = "mb-1", version = "Deluxe"),
        ))
        assertEquals(2, groups.size)
    }

    @Test fun releaseDatesMustBeCompatible() {
        assertTrue(AlbumGrouping.canMerge(
            album("a1", releaseDate = "2020"),
            album("a2", releaseDate = "2020-05-01"),
        ))
        assertFalse(AlbumGrouping.canMerge(
            album("a1", releaseDate = "2020-05-01"),
            album("a2", releaseDate = "2020-05-02"),
        ))
        val groups = AlbumGrouping.group(listOf(
            album("a1", releaseDate = "2020-05-01"),
            album("a2", releaseDate = "2020-05-02"),
        ))
        assertEquals(2, groups.size)
    }

    @Test fun compilationConflictBlocksFallbackMerge() {
        val groups = AlbumGrouping.group(listOf(
            album("a1", isCompilation = false),
            album("a2", isCompilation = true),
        ))
        assertEquals(2, groups.size)
    }

    @Test fun trailingDiscSuffixMergesWithSupportingArtistAndDate() {
        val groups = AlbumGrouping.group(listOf(
            album("a1", name = "Live Show Disc 1", artist = "Band", releaseDate = "2021-03-01"),
            album("a2", name = "Live Show CD 2", artist = "Band", releaseDate = "2021"),
        ))
        assertEquals(1, groups.size)
        assertEquals(listOf("a1", "a2"), groups.single().albumIds)
    }

    @Test fun discSuffixStillRequiresSameArtist() {
        val groups = AlbumGrouping.group(listOf(
            album("a1", name = "Live Show Disc 1", artist = "Band A"),
            album("a2", name = "Live Show Disc 2", artist = "Band B"),
        ))
        assertEquals(2, groups.size)
    }

    @Test fun normalizesCaseAndWhitespace() {
        val groups = AlbumGrouping.group(listOf(
            album("a1", name = "  The   Album ", artist = "The  Artist"),
            album("a2", name = "the album", artist = "the artist"),
        ))
        assertEquals(1, groups.size)
    }

    @Test fun duplicateSameIdIsNotCountedTwice() {
        val groups = AlbumGrouping.group(listOf(
            album("a1", songCount = 5),
            album("a1", songCount = 5),
        ))
        assertEquals(1, groups.size)
        assertEquals(1, groups.single().albums.size)
        assertEquals(5, groups.single().displayAlbum().songCount)
    }
}
