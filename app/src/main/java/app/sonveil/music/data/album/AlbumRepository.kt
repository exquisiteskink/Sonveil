package app.sonveil.music.data.album

import app.sonveil.music.data.remote.AlbumID3
import app.sonveil.music.data.remote.AlbumWithSongs
import app.sonveil.music.data.remote.SubsonicClient
import app.sonveil.music.data.remote.allowedArtworkUrl
import java.security.MessageDigest
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class AlbumGroupDetail(
    val album: AlbumWithSongs,
    val failedAlbumIds: List<String>,
    val memberAlbumIds: List<String>,
) {
    val incomplete: Boolean get() = failedAlbumIds.isNotEmpty()
}

/**
 * Account-scoped album grouping index and unified album loader.
 * Summaries seen by list screens are indexed immediately; [syncLibraryIndex] sweeps the
 * full library in the background and persists the summary snapshot so fragments split
 * across shelves, pages, artists, and sessions resolve to one display album.
 */
class AlbumRepository(
    private val client: SubsonicClient,
    private val indexStore: AlbumIndexStore? = null,
) {
    private val lock = Any()
    private val syncMutex = Mutex()
    private val albumInfoMutex = Mutex()
    private val albumInfoCache = mutableMapOf<String, List<String>>()
    private val _indexVersion = MutableStateFlow(0)
    val indexVersion: StateFlow<Int> = _indexVersion.asStateFlow()
    private var scopeKey: String? = null
    private var persistedScope: String? = null
    private var lastFullSyncAt: Long = 0L
    private val knownSummaries = LinkedHashMap<String, AlbumID3>()
    private var groupsByMember = emptyMap<String, AlbumGroup>()
    private var indexDirty = true

    fun groupForDisplay(albums: List<AlbumID3>): List<AlbumID3> {
        if (albums.isEmpty()) return emptyList()
        synchronized(lock) {
            syncScopeLocked()
            var changed = false
            for (album in albums) {
                if (album.id.isBlank() || album.isGrouped) continue
                val merged = mergeSummary(knownSummaries[album.id], album)
                if (knownSummaries[album.id] != merged) {
                    knownSummaries[album.id] = merged
                    changed = true
                }
            }
            if (changed) indexDirty = true
            rebuildIndexLocked()
            val displayed = LinkedHashMap<String, AlbumID3>()
            for (album in albums) {
                val group = groupsByMember[album.id]
                if (group != null) {
                    if (group.key !in displayed) displayed[group.key] = group.displayAlbum()
                } else if (album.isGrouped) {
                    displayed[album.id] = album
                }
            }
            return displayed.values.toList()
        }
    }

    fun groupForAlbum(albumId: String): AlbumGroup? {
        synchronized(lock) {
            syncScopeLocked()
            rebuildIndexLocked()
            return groupsByMember[albumId]
        }
    }

    fun displayAlbumFor(albumId: String): AlbumID3? = groupForAlbum(albumId)?.displayAlbum()

    suspend fun loadAlbumGroup(albumId: String): AlbumGroupDetail {
        val knownGroup = groupForAlbum(albumId)
        if (knownGroup != null) return loadMembers(knownGroup.albumIds)

        val firstResults = fetchAlbums(listOf(albumId))
        val first = firstResults.first().getOrNull()
            ?: throw (firstResults.first().exceptionOrNull() ?: IllegalStateException("Album not available"))
        registerSummaries(listOf(first))
        val discovered = groupForAlbum(albumId)
            ?: return AlbumGroupDetail(
                album = mergeLoadedAlbums(listOf(first)),
                failedAlbumIds = emptyList(),
                memberAlbumIds = listOf(albumId),
            )
        return loadMembers(discovered.albumIds, preloaded = mapOf(albumId to first))
    }

    private suspend fun loadMembers(
        memberIds: List<String>,
        preloaded: Map<String, AlbumWithSongs> = emptyMap(),
    ): AlbumGroupDetail {
        val missing = memberIds.filter { it !in preloaded }
        val fetched = fetchAlbums(missing)
        val results = HashMap<String, Result<AlbumWithSongs>>()
        for ((id, album) in preloaded) results[id] = Result.success(album)
        missing.forEachIndexed { index, id -> results[id] = fetched[index] }
        val failed = memberIds.filter { results[it]?.isFailure == true }
        val loaded = memberIds.mapNotNull { results[it]?.getOrNull() }
        if (loaded.isEmpty()) {
            val error = results.values.firstNotNullOfOrNull { it.exceptionOrNull() }
                ?: IllegalStateException("Album not available")
            throw error
        }
        registerSummaries(loaded)
        return AlbumGroupDetail(
            album = mergeLoadedAlbums(loaded),
            failedAlbumIds = failed,
            memberAlbumIds = memberIds,
        )
    }

    private fun registerSummaries(albums: List<AlbumWithSongs>) {
        synchronized(lock) {
            syncScopeLocked()
            var changed = false
            for (album in albums) {
                val summary = album.toSummary()
                val merged = mergeSummary(knownSummaries[summary.id], summary)
                if (knownSummaries[summary.id] != merged) {
                    knownSummaries[summary.id] = merged
                    changed = true
                }
            }
            if (changed) {
                indexDirty = true
                rebuildIndexLocked()
            }
        }
    }

    /**
     * Fetches every album summary from the server (raw alphabetical pagination) and replaces
     * the persisted summary index. Call from a background scope; keeps the current index on failure.
     * Returns true when a full sweep was applied.
     */
    suspend fun syncLibraryIndex(force: Boolean = false): Boolean {
        if (client.credentials == null) return false
        if (!syncMutex.tryLock()) return false
        var savedSnapshot: AlbumIndexSnapshot? = null
        try {
            val scope: String?
            val previousSyncAt: Long
            synchronized(lock) {
                syncScopeLocked()
                scope = scopeKey
                previousSyncAt = lastFullSyncAt
            }
            if (scope == null) return false
            val now = System.currentTimeMillis()
            if (!force && previousSyncAt > 0L && now - previousSyncAt < FULL_SYNC_TTL_MS) return false

            val folders = try {
                client.getMusicFolders()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
            val folderIds: List<String?> = folders
                .map { it.id.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .let { if (it.isEmpty()) listOf(null) else it }
            val fetched = ArrayList<AlbumID3>()
            val seen = HashSet<String>()
            for (folderId in folderIds) {
                var offset = 0
                while (true) {
                    val page = client.getAlbumList2("alphabeticalByName", PAGE_SIZE, offset, folderId)
                    if (page.isEmpty()) break
                    var added = 0
                    for (album in page) {
                        if (album.id.isNotBlank() && seen.add(album.id)) {
                            fetched.add(album)
                            added++
                        }
                    }
                    if (added == 0) break
                    offset += page.size
                    if (offset > MAX_SYNC_ALBUMS) break
                }
            }

            synchronized(lock) {
                if (scopeKey != scope) return false
                syncScopeLocked()
                val previous = knownSummaries
                val next = LinkedHashMap<String, AlbumID3>(fetched.size)
                for (album in fetched) {
                    next[album.id] = mergeSummary(previous[album.id], album)
                }
                knownSummaries.clear()
                knownSummaries.putAll(next)
                groupsByMember = emptyMap()
                indexDirty = true
                lastFullSyncAt = now
                rebuildIndexLocked()
                savedSnapshot = AlbumIndexSnapshot(
                    scopeHash = scopeHash(scope),
                    updatedAt = now,
                    lastFullSyncAt = now,
                    albums = knownSummaries.values.toList(),
                )
            }
            savedSnapshot?.let { snapshot ->
                indexStore?.let { store -> withContext(Dispatchers.IO) { store.save(snapshot) } }
            }
            _indexVersion.value = _indexVersion.value + 1
            return true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return false
        } finally {
            syncMutex.unlock()
        }
    }

    /**
     * Lazily resolves server album-info image URLs after all library cover candidates fail.
     * Tries the album and any known group members; only same-origin URLs are accepted.
     */
    suspend fun albumInfoImageUrls(albumId: String): List<String> {
        if (albumId.isBlank()) return emptyList()
        val memberIds = groupForAlbum(albumId)?.albumIds ?: listOf(albumId)
        albumInfoMutex.withLock {
            val cached = synchronized(lock) { albumInfoCache[albumId] }
            if (cached != null) return cached
            val result = mutableListOf<String>()
            for (id in memberIds) {
                val info = withTimeoutOrNull(10_000L) {
                    try {
                        client.getAlbumInfo2(id)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                }
                if (info == null) continue
                val urls = info.imageUrls
                    .mapNotNull { allowedArtworkUrl(it, client.credentials?.serverUrl) }
                    .distinct()
                if (urls.isNotEmpty()) {
                    result.addAll(urls)
                    break
                }
            }
            val resolved = result.toList()
            synchronized(lock) {
                syncScopeLocked()
                albumInfoCache[albumId] = resolved
            }
            return resolved
        }
    }

    private fun syncScopeLocked() {
        val current = client.credentials?.let {
            "${it.serverUrl.trimEnd('/')}|${it.username}|${it.authMode}|${it.apiKey}"
        }
        if (current != scopeKey) {
            scopeKey = current
            persistedScope = null
            lastFullSyncAt = 0L
            knownSummaries.clear()
            groupsByMember = emptyMap()
            albumInfoCache.clear()
            indexDirty = true
            loadPersistedLocked()
        } else if (current != null && persistedScope != current) {
            loadPersistedLocked()
        }
    }

    private fun loadPersistedLocked() {
        val current = scopeKey ?: return
        if (persistedScope == current) return
        persistedScope = current
        val snapshot = indexStore?.load(scopeHash(current)) ?: return
        if (snapshot.scopeHash != scopeHash(current) || snapshot.version < INDEX_VERSION) return
        for (album in snapshot.albums) {
            if (album.id.isBlank()) continue
            knownSummaries[album.id] = mergeSummary(knownSummaries[album.id], album)
        }
        lastFullSyncAt = snapshot.lastFullSyncAt
        indexDirty = true
        rebuildIndexLocked()
    }

    private fun scopeHash(scope: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(scope.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> (byte.toInt() and 0xff).toString(16).padStart(2, '0') }
            .take(32)

    private fun rebuildIndexLocked() {
        if (!indexDirty) return
        val groups = AlbumGrouping.group(knownSummaries.values.toList())
        val byMember = HashMap<String, AlbumGroup>(knownSummaries.size)
        for (group in groups) {
            for (album in group.albums) byMember[album.id] = group
        }
        groupsByMember = byMember
        indexDirty = false
    }

    private suspend fun fetchAlbums(ids: List<String>): List<Result<AlbumWithSongs>> {
        val semaphore = Semaphore(4)
        return coroutineScope {
            ids.map { id ->
                async {
                    try {
                        semaphore.withPermit { Result.success(client.getAlbum(id)) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Result.failure(e)
                    }
                }
            }.awaitAll()
        }
    }

    private fun mergeSummary(old: AlbumID3?, incoming: AlbumID3): AlbumID3 {
        if (old == null) return incoming
        return incoming.copy(
            name = incoming.name.ifBlank { old.name },
            title = incoming.title?.takeIf { it.isNotBlank() } ?: old.title,
            album = incoming.album?.takeIf { it.isNotBlank() } ?: old.album,
            artist = incoming.artist?.takeIf { it.isNotBlank() } ?: old.artist,
            artistId = incoming.artistId?.takeIf { it.isNotBlank() } ?: old.artistId,
            artists = if (incoming.artists.isNotEmpty()) incoming.artists else old.artists,
            coverArt = incoming.coverArt?.takeIf { it.isNotBlank() } ?: old.coverArt,
            songCount = maxOf(incoming.songCount, old.songCount),
            duration = maxOf(incoming.duration, old.duration),
            playCount = maxOf(incoming.playCount, old.playCount),
            created = incoming.created?.takeIf { it.isNotBlank() } ?: old.created,
            year = incoming.year.takeIf { it > 0 } ?: old.year,
            genre = incoming.genre?.takeIf { it.isNotBlank() } ?: old.genre,
            starred = incoming.starred?.takeIf { it.isNotBlank() } ?: old.starred,
            musicBrainzId = incoming.musicBrainzId?.takeIf { it.isNotBlank() } ?: old.musicBrainzId,
            releaseDate = incoming.releaseDate?.takeIf { it.isNotBlank() } ?: old.releaseDate,
            originalReleaseDate = incoming.originalReleaseDate?.takeIf { it.isNotBlank() } ?: old.originalReleaseDate,
            isCompilation = incoming.isCompilation ?: old.isCompilation,
            version = incoming.version?.takeIf { it.isNotBlank() } ?: old.version,
            sortName = incoming.sortName?.takeIf { it.isNotBlank() } ?: old.sortName,
            displayArtist = incoming.displayArtist?.takeIf { it.isNotBlank() } ?: old.displayArtist,
            musicFolderId = incoming.musicFolderId?.takeIf { it.isNotBlank() } ?: old.musicFolderId,
            recordLabels = if (incoming.recordLabels.isNotEmpty()) incoming.recordLabels else old.recordLabels,
        )
    }

    private fun AlbumWithSongs.toSummary(): AlbumID3 = AlbumID3(
        id = id,
        name = name,
        title = title,
        artist = artist,
        artistId = artistId,
        artists = artists,
        coverArt = coverArt,
        songCount = songCount,
        duration = duration,
        year = year,
        genre = genre,
        starred = starred,
        musicBrainzId = musicBrainzId,
        releaseDate = releaseDate,
        originalReleaseDate = originalReleaseDate,
        isCompilation = isCompilation,
        version = version,
        sortName = sortName,
        displayArtist = displayArtist,
        musicFolderId = musicFolderId,
        recordLabels = recordLabels,
    )

    private companion object {
        const val INDEX_VERSION = 2
        const val PAGE_SIZE = 500
        const val MAX_SYNC_ALBUMS = 100_000
        const val FULL_SYNC_TTL_MS = 6 * 60 * 60 * 1000L
    }

    private fun mergeLoadedAlbums(albums: List<AlbumWithSongs>): AlbumWithSongs {
        val base = albums.first()
        val titleSource = albums.firstOrNull { it.name.isNotBlank() || !it.title.isNullOrBlank() }
        val mergedSongs = albums.flatMap { it.song }.distinctBy { it.id }
        val duration = mergedSongs.sumOf { it.duration }.takeIf { it > 0 }
            ?: albums.sumOf { it.duration }
        val labels = albums.flatMap { it.recordLabels }
            .distinctBy { it.name.trim().lowercase(Locale.ROOT) }
        val cover = albums.firstNotNullOfOrNull { it.coverArt?.takeIf { value -> value.isNotBlank() } }
        return base.copy(
            name = titleSource?.displayName ?: base.displayName,
            title = base.title?.takeIf { it.isNotBlank() }
                ?: albums.firstNotNullOfOrNull { it.title?.takeIf { value -> value.isNotBlank() } },
            artist = base.artist?.takeIf { it.isNotBlank() }
                ?: albums.firstNotNullOfOrNull { it.artist?.takeIf { value -> value.isNotBlank() } },
            artistId = base.artistId?.takeIf { it.isNotBlank() }
                ?: albums.firstNotNullOfOrNull { it.artistId?.takeIf { value -> value.isNotBlank() } },
            artists = albums.flatMap { it.artists }.distinctBy { it.id }
                .ifEmpty { base.artists },
            coverArt = cover ?: base.coverArt,
            songCount = if (mergedSongs.isNotEmpty()) mergedSongs.size else albums.sumOf { it.songCount },
            duration = duration,
            year = albums.firstOrNull { it.year > 0 }?.year ?: base.year,
            genre = base.genre?.takeIf { it.isNotBlank() }
                ?: albums.firstNotNullOfOrNull { it.genre?.takeIf { value -> value.isNotBlank() } },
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
            musicFolderId = base.musicFolderId?.takeIf { it.isNotBlank() }
                ?: albums.firstNotNullOfOrNull { it.musicFolderId?.takeIf { value -> value.isNotBlank() } },
            recordLabels = if (labels.isNotEmpty()) labels else base.recordLabels,
            song = mergedSongs,
        )
    }
}
