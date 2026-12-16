package app.sonveil.music.data.remote

import app.sonveil.music.data.auth.StoredCredentials
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MetadataRepositoryTest {
    @Test fun biographyDecodesHtmlEntitiesAndTags() = runBlocking {
        val metadata = MetadataRepository(SubsonicClient())
        val bio = "<a href=\"https://last.fm\">Artist &amp; Band</a>&nbsp;&#39;Live&#39; &quot;Set&quot;<br/>Second&#x20;line"
        assertEquals("Artist & Band 'Live' \"Set\" Second line", metadata.biography("Artist", bio))
        assertNull(metadata.biography("Artist", " <p>&nbsp;</p> "))
        assertNull(metadata.biography("Artist", null))
    }

    @Test fun popularLibrarySongsFallsBackToSearchWhenTopSongsIsSparse() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""{"subsonic-response":{"status":"ok","version":"1.16.1","topSongs":{"song":[
                {"id":"top-1","title":"Top One","artist":"The Band","artistId":"ar-1","playCount":9},
                {"id":"top-2","title":"Top Two","artist":"The Band","artistId":"ar-1","playCount":8}
            ]}}}"""))
            server.enqueue(MockResponse().setBody("""{"subsonic-response":{"status":"ok","version":"1.16.1","searchResult3":{"song":[
                {"id":"s-1","title":"Search One","artist":"The Band","artistId":"ar-1","playCount":4},
                {"id":"s-2","title":"Feature Song","artist":"The Band feat. Guest","playCount":3},
                {"id":"s-3","title":"Other Artist","artist":"The Band","artistId":"ar-2","playCount":99},
                {"id":"s-4","title":"Unrelated","artist":"Someone Else","playCount":7}
            ]}}}"""))
            server.start()
            val client = SubsonicClient()
            client.credentials = StoredCredentials(server.url("/").toString(), "user", "password", allowInsecureLanHttp = true)
            val metadata = MetadataRepository(client)

            val result = metadata.popularLibrarySongs("The Band", artistId = "ar-1")
            assertEquals(listOf("top-1", "top-2", "s-1", "s-2"), result.map { it.id })
            assertEquals(2, server.requestCount)
            assertEquals("/rest/getTopSongs", server.takeRequest().requestUrl!!.encodedPath)
            assertEquals("/rest/search3", server.takeRequest().requestUrl!!.encodedPath)
        }
    }

    @Test fun popularLibrarySongsFiltersProvidedLibrarySongs() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""{"subsonic-response":{"status":"ok","version":"1.16.1","topSongs":{"song":[]}}}"""))
            server.start()
            val client = SubsonicClient()
            client.credentials = StoredCredentials(server.url("/").toString(), "user", "password", allowInsecureLanHttp = true)
            val metadata = MetadataRepository(client)
            val librarySongs = listOf(
                Song(id = "a", title = "A", artist = "The Band", artistId = "ar-1", playCount = 2),
                Song(id = "b", title = "B", artist = "The Band", artistId = "ar-2", playCount = 9),
                Song(id = "c", title = "C", artist = "The Band feat. Guest", playCount = 5),
            )

            val result = metadata.popularLibrarySongs("The Band", artistId = "ar-1", librarySongs = librarySongs)
            assertEquals(listOf("c", "a"), result.map { it.id })
            assertEquals(1, server.requestCount)
        }
    }
}
