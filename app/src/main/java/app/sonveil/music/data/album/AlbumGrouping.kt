package app.sonveil.music.data.album

import app.sonveil.music.data.remote.AlbumID3
import java.text.Normalizer
import java.util.Locale

data class AlbumGroup(
    val key: String,
    val albums: List<AlbumID3>,
) {
    val primary: AlbumID3 get() = albums.first()
    val albumIds: List<String> = albums.map { it.id }

    /**
     * Aggregate view used by shelves and lists; the full merged track list is loaded by
     * AlbumRepository. Pass [mergedSongCount]/[mergedDuration] when the deduplicated track
     * list has been loaded so the summary cannot disagree with AlbumScreen.
     */
    fun displayAlbum(
        mergedSongCount: Int? = null,
        mergedDuration: Int? = null,
    ): AlbumID3 {
        val base = primary
        if (albums.size == 1) return base
        val titleSource = albums.firstOrNull { rawTitle(it).isNotEmpty() }
        val coverIds = albums.mapNotNull { it.coverArt?.takeIf { value -> value.isNotBlank() } }.distinct()
        val cover = coverIds.firstOrNull()
        val year = albums.firstOrNull { it.year > 0 }?.year ?: base.year
        val genre = base.genre?.takeIf { it.isNotBlank() }
            ?: albums.firstNotNullOfOrNull { it.genre?.takeIf { value -> value.isNotBlank() } }
        val labels = albums.flatMap { it.recordLabels }
            .distinctBy { it.name.trim().lowercase(Locale.ROOT) }
        val totalSongs = albums.sumOf { it.songCount }
        val totalDuration = albums.sumOf { it.duration }
        return base.copy(
            name = titleSource?.displayName ?: base.displayName,
            artist = base.artist?.takeIf { it.isNotBlank() }
                ?: albums.firstNotNullOfOrNull { it.artist?.takeIf { value -> value.isNotBlank() } },
            artistId = base.artistId?.takeIf { it.isNotBlank() }
                ?: albums.firstNotNullOfOrNull { it.artistId?.takeIf { value -> value.isNotBlank() } },
            coverArt = cover ?: base.coverArt,
            groupCoverArtIds = coverIds,
            songCount = mergedSongCount ?: totalSongs.takeIf { it > 0 } ?: base.songCount,
            duration = mergedDuration ?: totalDuration.takeIf { it > 0 } ?: base.duration,
            playCount = albums.maxOfOrNull { it.playCount } ?: base.playCount,
            year = year,
            genre = genre,
            starred = base.starred?.takeIf { it.isNotBlank() }
                ?: albums.firstNotNullOfOrNull { it.starred?.takeIf { value -> value.isNotBlank() } },
            musicBrainzId = base.musicBrainzId?.takeIf { it.isNotBlank() }
                ?: albums.firstNotNullOfOrNull { it.musicBrainzId?.takeIf { value -> value.isNotBlank() } },
            releaseDate = base.releaseDate?.takeIf { it.isNotBlank() }
                ?: albums.firstNotNullOfOrNull { it.releaseDate?.takeIf { value -> value.isNotBlank() } },
            originalReleaseDate = base.originalReleaseDate?.takeIf { it.isNotBlank() }
                ?: albums.firstNotNullOfOrNull { it.originalReleaseDate?.takeIf { value -> value.isNotBlank() } },
            isCompilation = base.isCompilation ?: albums.firstNotNullOfOrNull { it.isCompilation },
            version = base.version?.takeIf { it.isNotBlank() }
                ?: albums.firstNotNullOfOrNull { it.version?.takeIf { value -> value.isNotBlank() } },
            sortName = base.sortName?.takeIf { it.isNotBlank() }
                ?: albums.firstNotNullOfOrNull { it.sortName?.takeIf { value -> value.isNotBlank() } },
            displayArtist = base.displayArtist?.takeIf { it.isNotBlank() }
                ?: albums.firstNotNullOfOrNull { it.displayArtist?.takeIf { value -> value.isNotBlank() } },
            artists = if (base.artists.isNotEmpty()) base.artists
                else albums.firstNotNullOfOrNull { it.artists.takeIf { list -> list.isNotEmpty() } }.orEmpty(),
            musicFolderId = base.musicFolderId?.takeIf { it.isNotBlank() }
                ?: albums.firstNotNullOfOrNull { it.musicFolderId?.takeIf { value -> value.isNotBlank() } },
            isGrouped = true,
            recordLabels = if (labels.isNotEmpty()) labels else base.recordLabels,
        )
    }

    private fun rawTitle(album: AlbumID3): String =
        album.name.takeIf { it.isNotBlank() }
            ?: album.title?.takeIf { it.isNotBlank() }
            ?: album.album?.takeIf { it.isNotBlank() }
            ?: ""
}

object AlbumGrouping {
    private val DISC_SUFFIX = Regex("""\s+(?:disc|cd)\s*\d+\s*$""", RegexOption.IGNORE_CASE)
    private val WHITESPACE = Regex("""\s+""")

    fun group(albums: List<AlbumID3>): List<AlbumGroup> {
        val unique = LinkedHashMap<String, AlbumID3>()
        albums.forEach { if (it.id.isNotBlank()) unique.putIfAbsent(it.id, it) }
        val groups = mutableListOf<MutableList<AlbumID3>>()
        val buckets = mutableMapOf<String, MutableSet<Int>>()
        for (album in unique.values) {
            val keys = albumKeys(album)
            val candidates = LinkedHashSet<Int>()
            keys.forEach { key -> buckets[key]?.let { candidates.addAll(it) } }
            val match = candidates.firstOrNull { idx -> groups[idx].all { member -> canMerge(member, album) } }
            val groupIndex = match ?: groups.size.also { groups.add(mutableListOf()) }
            groups[groupIndex].add(album)
            keys.forEach { key -> buckets.getOrPut(key) { LinkedHashSet() }.add(groupIndex) }
        }
        return groups.map { members ->
            val first = members.first()
            AlbumGroup(key = "album:${first.id}", albums = members.toList())
        }
    }

    fun canMerge(a: AlbumID3, b: AlbumID3): Boolean {
        if (a.id == b.id) return true
        val folderA = a.musicFolderId?.trim()?.takeIf { it.isNotEmpty() }
        val folderB = b.musicFolderId?.trim()?.takeIf { it.isNotEmpty() }
        if (folderA != folderB) return false
        val artistIdsA = artistIds(a)
        val artistIdsB = artistIds(b)
        if (artistIdsA.isNotEmpty() && artistIdsB.isNotEmpty() && artistIdsA.intersect(artistIdsB).isEmpty()) return false
        val mbA = normalizedMbid(a)
        val mbB = normalizedMbid(b)
        if (!editionsCompatible(a, b) || !datesCompatible(a, b) || !compilationsCompatible(a, b)) return false
        val titleA = matchingTitle(a)
        val titleB = matchingTitle(b)
        if (titleA.isNotEmpty() && titleB.isNotEmpty() && titleA != titleB) return false
        if (mbA != null && mbB != null) {
            if (mbA != mbB) return false
            // A shared generic MusicBrainz ID may be a release-group ID; do not collapse
            // differently titled editions. If one title is missing, the MB ID is the evidence.
            return true
        }
        if (titleA.isEmpty() || titleB.isEmpty() || titleA != titleB) return false
        val artistA = artistKey(a)
        val artistB = artistKey(b)
        return artistA.isNotEmpty() && artistA == artistB
    }

    private fun albumKeys(album: AlbumID3): List<String> {
        val keys = mutableListOf<String>()
        normalizedMbid(album)?.let { keys += "m:$it" }
        val title = matchingTitle(album)
        val artist = artistKey(album)
        if (title.isNotEmpty() && artist.isNotEmpty()) keys += "f:$artist\u0000$title"
        return keys
    }

    private fun normalizedMbid(album: AlbumID3): String? =
        album.musicBrainzId?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }

    private fun matchingTitle(album: AlbumID3): String {
        val raw = album.name.takeIf { it.isNotBlank() }
            ?: album.title?.takeIf { it.isNotBlank() }
            ?: album.album?.takeIf { it.isNotBlank() }
            ?: return ""
        val normalized = normalize(raw)
        return DISC_SUFFIX.replace(normalized, "").trim()
    }

    private fun artistIds(album: AlbumID3): Set<String> = buildSet {
        album.artistId?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
        for (artist in album.artists) {
            artist.id.trim().takeIf { it.isNotEmpty() }?.let(::add)
        }
    }

    private fun artistKey(album: AlbumID3): String {
        val raw = album.displayArtist?.takeIf { it.isNotBlank() }
            ?: album.artists.map { it.name.trim() }.filter { it.isNotEmpty() }
                .joinToString(", ").takeIf { it.isNotEmpty() }
            ?: album.artist?.takeIf { it.isNotBlank() }
            ?: return ""
        return normalize(raw)
    }

    private fun editionsCompatible(a: AlbumID3, b: AlbumID3): Boolean {
        val versionA = a.version?.let(::normalize).orEmpty()
        val versionB = b.version?.let(::normalize).orEmpty()
        return if (versionA.isEmpty() && versionB.isEmpty()) true else versionA == versionB
    }

    private fun datesCompatible(a: AlbumID3, b: AlbumID3): Boolean {
        val dateA = effectiveDate(a)
        val dateB = effectiveDate(b)
        if (dateA.isEmpty() || dateB.isEmpty()) return true
        if (dateA == dateB) return true
        return dateA.startsWith(dateB) || dateB.startsWith(dateA)
    }

    private fun effectiveDate(album: AlbumID3): String =
        (album.releaseDate?.takeIf { it.isNotBlank() }
            ?: album.originalReleaseDate?.takeIf { it.isNotBlank() }
            ?: album.year.takeIf { it > 0 }?.toString()
            ?: "").trim().lowercase(Locale.ROOT)

    private fun compilationsCompatible(a: AlbumID3, b: AlbumID3): Boolean {
        val compA = a.isCompilation
        val compB = b.isCompilation
        return compA == null || compB == null || compA == compB
    }

    private fun normalize(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
            .replace(WHITESPACE, " ")
            .trim()
}
