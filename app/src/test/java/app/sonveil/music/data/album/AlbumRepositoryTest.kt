package app.sonveil.music.data.album

import app.sonveil.music.data.auth.StoredCredentials
import app.sonveil.music.data.remote.AlbumID3
import app.sonveil.music.data.remote.SubsonicClient
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlbumRepositoryTest {
    private fun albumResponse(id: String, name: String, artist: String, mb: String, songs: String): String =
        """{"subsonic-response":{"status":"ok","version":"1.16.1","album":{
            "id":"$id","name":"$name","artist":"$artist","artistId":"ar1","musicBrainzId":"$mb",
            "songCount":2,"duration":200,"song":[$songs]
        }}}"""

    private fun song(id: String, title: String, albumId: String, track: Int, duration: Int = 100): String =
        """{"id":"$id","title":"$title","artist":"Artist","artistId":"ar1","albumId":"$albumId","album":"Album","discNumber":1,"track":$track,"duration":$duration}"""

    private fun album(id: String): AlbumID3 = AlbumID3(
        id = id, name = "Album", artist = "Artist", artistId = "ar1", musicBrainzId = "mb-1",
        songCount = 2, duration = 200,
    )

    private fun serve(server: MockWebServer, responses: Map<String, MockResponse>) {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val id = request.requestUrl?.queryParameter("id")
                return responses[id] ?: MockResponse().setResponseCode(500)
            }
        }
    }

    private fun clientFor(server: MockWebServer, username: String = "user"): SubsonicClient {
        val client = SubsonicClient()
        client.credentials = StoredCredentials("http://localhost:${server.port}/", username, "password", allowInsecureLanHttp = true)
        return client
    }


    private class FakeAlbumIndexStore : AlbumIndexStore {
        var saved: AlbumIndexSnapshot? = null
        var loads = 0
        override fun load(scopeHash: String): AlbumIndexSnapshot? {
            loads++
            return saved?.takeIf { it.scopeHash == scopeHash }
        }
        override fun save(snapshot: AlbumIndexSnapshot) {
            saved = snapshot
        }
    }

    private fun albumJson(id: String, name: String = "Album", artist: String = "Artist", mb: String? = "mb-1"): String =
        buildString {
            append("{\"id\":\"$id\",\"name\":\"$name\",\"artist\":\"$artist\"")
            if (mb != null) append(",\"musicBrainzId\":\"$mb\"")
            append("}")
        }

    private fun albumListResponse(vararg albums: String): String =
        """{"subsonic-response":{"status":"ok","version":"1.16.1","albumList2":{"album":[${albums.joinToString(",")}]}}}"""

    @Test fun fullSyncPaginatesPersistsAndRestoresIndex() = runBlocking {
        MockWebServer().use { server ->
            var failList = false
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val url = request.requestUrl ?: return MockResponse().setResponseCode(500)
                    if (url.encodedPath == "/rest/getMusicFolders") {
                        return MockResponse().setBody(
                            """{"subsonic-response":{"status":"ok","version":"1.16.1","musicFolders":{"musicFolder":[{"id":"f1","name":"Music"}]}}}""",
                        )
                    }
                    if (url.encodedPath != "/rest/getAlbumList2") return MockResponse().setResponseCode(404)
                    if (failList) return MockResponse().setResponseCode(500)
                    val offset = url.queryParameter("offset")?.toIntOrNull() ?: 0
                    val body = when (offset) {
                        0 -> albumListResponse(albumJson("a1"), albumJson("a2"))
                        2 -> albumListResponse(albumJson("a3", "Other", "Other Artist", "mb-3"))
                        else -> albumListResponse()
                    }
                    return MockResponse().setBody(body)
                }
            }
            server.start()
            val store = FakeAlbumIndexStore()
            val client = clientFor(server)
            val repo = AlbumRepository(client, store)
            assertTrue(repo.syncLibraryIndex(force = true))
            assertEquals(4, server.requestCount)
            assertEquals(1, repo.indexVersion.value)
            assertEquals(setOf("a1", "a2", "a3"), store.saved!!.albums.map { it.id }.toSet())
            assertEquals(listOf("f1", "f1", "f1"), store.saved!!.albums.map { it.musicFolderId })
            assertEquals(2, repo.groupForAlbum("a1")?.albums?.size)

            val foldersRequest = server.takeRequest()
            assertEquals("/rest/getMusicFolders", foldersRequest.requestUrl?.encodedPath)
            val first = server.takeRequest()
            assertEquals("/rest/getAlbumList2", first.requestUrl?.encodedPath)
            assertEquals("alphabeticalByName", first.requestUrl?.queryParameter("type"))
            assertEquals("500", first.requestUrl?.queryParameter("size"))
            assertEquals("0", first.requestUrl?.queryParameter("offset"))
            assertEquals("f1", first.requestUrl?.queryParameter("musicFolderId"))

            assertFalse(repo.syncLibraryIndex())
            assertEquals(4, server.requestCount)

            val restored = AlbumRepository(client, store)
            restored.hydrateIndex()
            assertEquals(1, restored.indexVersion.value)
            assertEquals(setOf("a1", "a2"), restored.groupForAlbum("a1")?.albums?.map { it.id }?.toSet())
            assertEquals(1, restored.groupForAlbum("a3")?.albums?.size)
            assertEquals(4, server.requestCount)

            failList = true
            assertFalse(repo.syncLibraryIndex(force = true))
            assertEquals(2, repo.groupForAlbum("a1")?.albums?.size)
            assertEquals(setOf("a1", "a2", "a3"), store.saved!!.albums.map { it.id }.toSet())
        }
    }

    @Test fun albumIndexSnapshotRoundTrips() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true }
        val snapshot = AlbumIndexSnapshot(
            scopeHash = "scope-hash",
            updatedAt = 123L,
            lastFullSyncAt = 456L,
            albums = listOf(
                AlbumID3(
                    id = "a1", name = "Album", artist = "Artist", musicBrainzId = "mb-1",
                    releaseDate = "2020-05-01", isCompilation = false, version = "Deluxe",
                ),
            ),
        )
        val decoded = json.decodeFromString<AlbumIndexSnapshot>(json.encodeToString(snapshot))
        assertEquals(snapshot, decoded)
    }

    @Test fun albumInfoImagesEmptyFailureIsNotCached() = runBlocking {
        MockWebServer().use { server ->
            var fail = true
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    if (request.requestUrl?.encodedPath != "/rest/getAlbumInfo2") {
                        return MockResponse().setResponseCode(404)
                    }
                    if (fail) return MockResponse().setResponseCode(500)
                    return MockResponse().setBody(
                        """{"subsonic-response":{"status":"ok","version":"1.16.1","albumInfo":{
                            "largeImageUrl":"http://localhost:${server.port}/play/art/large.jpg"
                        }}}""",
                    )
                }
            }
            server.start()
            val repo = AlbumRepository(clientFor(server))
            assertEquals(emptyList<String>(), repo.albumInfoImageUrls("a1"))
            fail = false
            assertEquals(listOf("http://localhost:${server.port}/play/art/large.jpg"), repo.albumInfoImageUrls("a1"))
            assertEquals(2, server.requestCount)
        }
    }

    @Test fun albumInfoImagesFallbackToSameOriginCandidatesAndCache() = runBlocking {
        MockWebServer().use { server ->
            val requestedIds = mutableListOf<String?>()
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    if (request.requestUrl?.encodedPath != "/rest/getAlbumInfo2") {
                        return MockResponse().setResponseCode(404)
                    }
                    val id = request.requestUrl?.queryParameter("id")
                    requestedIds += id
                    val body = when (id) {
                        "a1" -> """{"subsonic-response":{"status":"ok","version":"1.16.1","albumInfo":{
                            "smallImageUrl":"http://localhost:${server.port}/play/art/small.jpg",
                            "mediumImageUrl":"http://localhost:${server.port}/play/art/medium.jpg",
                            "largeImageUrl":"http://localhost:${server.port}/play/art/large.jpg"
                        }}}"""
                        else -> """{"subsonic-response":{"status":"ok","version":"1.16.1","albumInfo":{
                            "largeImageUrl":"https://external.example/cover.jpg"
                        }}}"""
                    }
                    return MockResponse().setBody(body)
                }
            }
            server.start()
            val repo = AlbumRepository(clientFor(server))
            repo.groupForDisplay(listOf(album("a1"), album("a2")))

            val urls = repo.albumInfoImageUrls("a2")
            assertEquals(
                listOf(
                    "http://localhost:${server.port}/play/art/large.jpg",
                    "http://localhost:${server.port}/play/art/medium.jpg",
                    "http://localhost:${server.port}/play/art/small.jpg",
                ),
                urls,
            )
            assertEquals(listOf("a1"), requestedIds)
            assertEquals(urls, repo.albumInfoImageUrls("a2"))
            assertEquals(1, server.requestCount)
        }
    }

    @Test fun albumInfoImagesRejectExternalAndTryNextGroupMember() = runBlocking {
        MockWebServer().use { server ->
            val requestedIds = mutableListOf<String?>()
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    if (request.requestUrl?.encodedPath != "/rest/getAlbumInfo2") {
                        return MockResponse().setResponseCode(404)
                    }
                    val id = request.requestUrl?.queryParameter("id")
                    requestedIds += id
                    val body = when (id) {
                        "a1" -> """{"subsonic-response":{"status":"ok","version":"1.16.1","albumInfo":{
                            "largeImageUrl":"https://external.example/cover.jpg"
                        }}}"""
                        else -> """{"subsonic-response":{"status":"ok","version":"1.16.1","albumInfo":{
                            "mediumImageUrl":"http://localhost:${server.port}/play/art/medium.jpg"
                        }}}"""
                    }
                    return MockResponse().setBody(body)
                }
            }
            server.start()
            val repo = AlbumRepository(clientFor(server))
            repo.groupForDisplay(listOf(album("a1"), album("a2")))

            val urls = repo.albumInfoImageUrls("a1")
            assertEquals(listOf("http://localhost:${server.port}/play/art/medium.jpg"), urls)
            assertEquals(listOf("a1", "a2"), requestedIds)
        }
    }

    @Test fun repeatedlyGroupingDisplayAlbumsDoesNotInflateCounts() {
        MockWebServer().use { server ->
            server.start()
            val repo = AlbumRepository(clientFor(server))
            val first = repo.groupForDisplay(listOf(album("a1"), album("a2")))
            assertEquals(1, first.size)
            assertEquals(4, first.single().songCount)
            assertEquals(400, first.single().duration)
            val display = first.single()
            repeat(3) {
                val regrouped = repo.groupForDisplay(listOf(display))
                assertEquals(1, regrouped.size)
                assertEquals(4, regrouped.single().songCount)
                assertEquals(400, regrouped.single().duration)
                assertEquals(4, repo.groupForAlbum("a1")?.displayAlbum()?.songCount)
            }
        }
    }

    @Test fun loadsAllGroupMembersAndDedupesSharedSongs() = runBlocking {
        MockWebServer().use { server ->
            serve(server, mapOf(
                "a1" to MockResponse().setBody(albumResponse(
                    "a1", "Album", "Artist", "mb-1",
                    listOf(song("s1", "One", "a1", 1), song("s2", "Two", "a1", 2)).joinToString(","),
                )),
                "a2" to MockResponse().setBody(albumResponse(
                    "a2", "Album", "Artist", "mb-1",
                    listOf(song("s2", "Two", "a2", 2), song("s3", "Three", "a2", 3)).joinToString(","),
                )),
            ))
            server.start()
            val repo = AlbumRepository(clientFor(server))
            val display = repo.groupForDisplay(listOf(album("a1"), album("a2")))
            assertEquals(1, display.size)
            assertEquals(2, repo.groupForAlbum("a2")?.albums?.size)

            val detail = repo.loadAlbumGroup("a2")
            assertEquals(listOf("a1", "a2"), detail.memberAlbumIds)
            assertEquals(listOf("s1", "s2", "s3"), detail.album.song.map { it.id })
            assertEquals(3, detail.album.songCount)
            assertEquals(300, detail.album.duration)
            assertFalse(detail.incomplete)
            val loadedDisplay = repo.groupForDisplay(listOf(album("a1"), album("a2")))
            assertEquals(3, loadedDisplay.single().songCount)
            assertEquals(300, loadedDisplay.single().duration)
            assertEquals(setOf("a1", "a2"), setOf(
                server.takeRequest().requestUrl?.queryParameter("id"),
                server.takeRequest().requestUrl?.queryParameter("id"),
            ))
        }
    }

    @Test fun partialMemberFailureReportsIncompleteAlbum() = runBlocking {
        MockWebServer().use { server ->
            serve(server, mapOf(
                "a1" to MockResponse().setBody(albumResponse(
                    "a1", "Album", "Artist", "mb-1", song("s1", "One", "a1", 1),
                )),
                "a2" to MockResponse().setResponseCode(500),
            ))
            server.start()
            val repo = AlbumRepository(clientFor(server))
            repo.groupForDisplay(listOf(album("a1"), album("a2")))

            val detail = repo.loadAlbumGroup("a1")
            assertEquals(listOf("s1"), detail.album.song.map { it.id })
            assertEquals(listOf("a2"), detail.failedAlbumIds)
            assertTrue(detail.incomplete)
        }
    }

    @Test fun allMembersFailingThrows() = runBlocking {
        MockWebServer().use { server ->
            serve(server, emptyMap())
            server.start()
            val repo = AlbumRepository(clientFor(server))
            var threw = false
            try {
                repo.loadAlbumGroup("missing")
            } catch (_: Exception) {
                threw = true
            }
            assertTrue(threw)
        }
    }

    @Test fun emptyFullSyncDoesNotWipeExistingIndex() = runBlocking {
        MockWebServer().use { server ->
            var empty = false
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val url = request.requestUrl ?: return MockResponse().setResponseCode(500)
                    if (url.encodedPath == "/rest/getMusicFolders") {
                        return MockResponse().setBody(
                            """{"subsonic-response":{"status":"ok","version":"1.16.1","musicFolders":{"musicFolder":[{"id":"f1","name":"Music"}]}}}""",
                        )
                    }
                    if (url.encodedPath != "/rest/getAlbumList2") return MockResponse().setResponseCode(404)
                    if (empty) return MockResponse().setBody(albumListResponse())
                    return MockResponse().setBody(albumListResponse(albumJson("a1")))
                }
            }
            server.start()
            val repo = AlbumRepository(clientFor(server))
            assertTrue(repo.syncLibraryIndex(force = true))
            assertEquals(1, repo.groupForAlbum("a1")?.albums?.size)
            empty = true
            assertFalse(repo.syncLibraryIndex(force = true))
            assertEquals(1, repo.groupForAlbum("a1")?.albums?.size)
        }
    }

    @Test fun groupingIndexIsClearedWhenAccountChanges() {
        MockWebServer().use { server ->
            server.start()
            val client = clientFor(server, "first")
            val repo = AlbumRepository(client)
            repo.groupForDisplay(listOf(album("a1")))
            repo.groupForDisplay(listOf(album("a1"), album("a2")))
            assertEquals(2, repo.groupForAlbum("a1")?.albums?.size)
            client.credentials = StoredCredentials(
                "http://localhost:${server.port}/", "second", "password", allowInsecureLanHttp = true,
            )
            repo.groupForDisplay(listOf(album("a1")))
            assertEquals(1, repo.groupForAlbum("a1")?.albums?.size)
        }
    }
}
